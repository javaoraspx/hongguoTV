#!/usr/bin/env python3
"""Fork-specific release publisher for the tablet-touch build.

Runs only inside GitHub Actions. It builds nothing by itself: scripts/build-kotlin.sh must have
already produced the signed APKs. This script validates them, writes update.json, and publishes
the release assets. It is intentionally separate from the upstream release_tv.py so syncing
upstream code never conflicts with the tablet-touch fork changes.
"""
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
REPOSITORY = os.environ.get('GITHUB_REPOSITORY', 'javaoraspx/hongguoTV')
PACKAGE = 'com.hongguotv.nativeapp'
CERTIFICATE = 'de213a3104f373e85072503b56b91bd6c8f8d0dd04f55e377388eb3b35225a31'
MAX_APK_BYTES = 80 * 1024 * 1024
NOTES = (
    '- 同步上游 N3urda/hongguoTV 至 0.16.35：修复搜索 HTTP 444 与分页、搜索仓库注入、分集暂不可用提示、触摸焦点响应改进。\n'
    '- 保留 fork 手机触摸操作：单击显隐控制层、双击播放/暂停、长按临时 2 倍速、上滑上一集/下滑下一集、左缘右滑返回。\n'
    '- 进度条可直接拖动定位，画面拖动实时预览进度；HUD「‹ 返回」按钮与首页双击退出。\n'
    '- 应用内更新检查已指向当前 fork 仓库的 Release。'
)

# (build subdirectory, release suffix, minSdk)
VARIANTS = (
    ('', 'android5', 21),
    ('platform/', 'android6', 23),
    ('platform/', 'android6-arm32-v7a', 23),
    ('platform/', 'android6-arm64-v8a', 23),
)


def require(condition, message):
    if not condition:
        raise ValueError(message)


def run(*args):
    return subprocess.check_output(args, cwd=ROOT, text=True).strip()


def version_tuple(tag):
    match = re.fullmatch(r'kotlin-v(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)', tag)
    require(match is not None, 'Expected tag kotlin-vMAJOR.MINOR.PATCH')
    return tuple(map(int, match.groups()))


def source_version(text, tag):
    version_tuple(tag)
    name = re.search(r'versionName\s*=.*\?:\s*"([^"]+)"', text)
    code = re.search(r'versionCode\s*=.*\?:\s*(\d+)', text)
    sdk = re.search(r'minSdk\s*=\s*(\d+)', text)
    require(name and code and sdk, 'Missing source version or SDK')
    require(tag == 'kotlin-v' + name[1], 'Tag does not match source versionName')
    require(0 < int(code[1]) <= 2147483647, 'Invalid versionCode')
    require(int(sdk[1]) == 21, 'APK must retain API21 compatibility')
    return name[1], int(code[1])


def sha256(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def built_apk(subdir, suffix):
    name = {
        'android5': 'app-release.apk',
        'android6': 'app-universal-release.apk',
        'android6-arm32-v7a': 'app-armeabi-v7a-release.apk',
        'android6-arm64-v8a': 'app-arm64-v8a-release.apk',
    }[suffix]
    return ROOT / 'kotlin-tv/app/build' / subdir / 'outputs/apk/release' / name


def verify_apk(path, version, code, sdk):
    buildtools = Path(os.environ['ANDROID_HOME']) / 'build-tools' / os.environ.get('ANDROID_BUILD_TOOLS', '36.0.0')
    require(path.is_file(), 'Missing APK: ' + str(path))
    size = path.stat().st_size
    require(0 < size <= MAX_APK_BYTES, 'APK size out of range: ' + path.name)
    badging = run(str(buildtools / 'aapt'), 'dump', 'badging', str(path))
    package = re.search(r"^package: name='([^']+)' versionCode='([^']+)' versionName='([^']+)'", badging, re.M)
    require(package and package.groups() == (PACKAGE, str(code), version), 'APK package/version mismatch')
    minimum = re.search(r"^sdkVersion:'(\d+)'", badging, re.M)
    require(minimum and minimum[1] == str(sdk), 'APK minSdk mismatch')
    signature = run(str(buildtools / 'apksigner'), 'verify', '--verbose', '--min-sdk-version',
                    str(sdk), '--print-certs', str(path))
    certs = re.findall(r'^Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]+)$', signature, re.M)
    require([c.lower() for c in certs] == [CERTIFICATE], 'APK must use the tablet-touch signing certificate')
    require(re.search(r'^Verified using v1 scheme .*: true$', signature, re.M), 'v1 signing required')
    require(re.search(r'^Verified using v2 scheme .*: true$', signature, re.M), 'v2 signing required')
    return size, sha256(path)


def prepare(tag):
    version, code = source_version((ROOT / 'kotlin-tv/app/build.gradle.kts').read_text(), tag)
    commit = run('git', 'rev-parse', 'HEAD')
    require(re.fullmatch(r'[0-9a-f]{40}', commit) is not None, 'Invalid commit')
    out = ROOT / 'outputs'
    out.mkdir(exist_ok=True)

    apks = []
    for subdir, suffix, sdk in VARIANTS:
        source = built_apk(subdir, suffix)
        size, digest = verify_apk(source, version, code, sdk)
        target = out / f'hongguotv-kotlin-{version}-{suffix}.apk'
        shutil.copy2(source, target)
        apks.append((suffix, target, size, digest))

    universal = next(item for item in apks if item[0] == 'android5')
    platform = next(item for item in apks if item[0] == 'android6')
    data = dict(
        schema=1,
        packageName=PACKAGE,
        versionCode=code,
        versionName=version,
        minSdk=21,
        tag=tag,
        sourceCommit=commit,
        apk=dict(name=universal[1].name, size=universal[2], sha256=universal[3]),
        platformApk=dict(name=platform[1].name, size=platform[2], sha256=platform[3]),
        notes=NOTES,
    )
    manifest = out / 'update.json'
    manifest.write_text(json.dumps(data, ensure_ascii=False, indent=2) + '\n')
    files = [item[1] for item in apks] + [manifest]
    checks = out / 'SHA256SUMS'
    checks.write_text(''.join(f'{sha256(p)}  {p.name}\n' for p in files))
    notes = out / 'release-notes.md'
    notes.write_text(
        f'hongguoTV {version}（平板触摸版，versionCode {code}）\n\n{NOTES}\n\n'
        f'源码提交：{commit}。含 Android 5 兼容包与 Android 6+ 通用/ARM32/ARM64 包。\n'
    )
    return data, [*files, checks, notes]


def api(endpoint, *args):
    return json.loads(run('gh', 'api', f'repos/{REPOSITORY}/{endpoint}', *args))


def release_by_tag(tag):
    return api('releases/tags/' + tag)


def publish(tag):
    require(os.environ.get('GITHUB_ACTIONS') == 'true', 'Publishing is only allowed inside GitHub Actions')
    require(os.environ.get('GITHUB_REPOSITORY') == REPOSITORY,
            'Publishing only allowed from ' + REPOSITORY)
    require(os.environ.get('GITHUB_REF') == 'refs/tags/' + tag, 'Publishing only allowed from the release tag')
    version_tuple(tag)
    data, files = prepare(tag)

    # Idempotent: an already published release is left untouched.
    try:
        existing = release_by_tag(tag)
        if not existing['draft']:
            print('Release already published; keeping assets unchanged.')
            return
    except subprocess.CalledProcessError:
        existing = None

    notes = ROOT / 'outputs/release-notes.md'
    if existing is None:
        run('gh', 'release', 'create', tag, '--repo', REPOSITORY, '--verify-tag',
            '--title', f'hongguoTV {data["versionName"]}（平板触摸版）', '--notes-file', str(notes), '--draft')
    else:
        require(existing['target_commitish'] == data['sourceCommit'], 'Draft belongs to a different commit')

    run('gh', 'release', 'upload', tag, '--repo', REPOSITORY, *map(str, files), '--clobber')
    run('gh', 'release', 'edit', tag, '--repo', REPOSITORY, '--draft=false', '--latest=true',
        '--notes-file', str(notes))

    result = release_by_tag(tag)
    require(not result['draft'], 'Release did not publish')
    asset_names = {asset['name'] for asset in result['assets']}
    require(asset_names == {path.name for path in files}, 'Uploaded asset set mismatch: ' + str(asset_names))
    print(f'Published {tag}: apk sha256={data["apk"]["sha256"]}')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('action', choices=['validate', 'prepare', 'publish'])
    parser.add_argument('tag')
    args = parser.parse_args()
    if args.action == 'validate':
        print(source_version((ROOT / 'kotlin-tv/app/build.gradle.kts').read_text(), args.tag))
    elif args.action == 'prepare':
        print(prepare(args.tag)[0])
    else:
        publish(args.tag)


if __name__ == '__main__':
    main()
