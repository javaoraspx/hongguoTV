# TV 功能同步（2026-11-11）

> 下文按阶段记录当时结果；合入 main 后的 Android 5 兼容、更新渠道和最终验证见 [MAIN_INTEGRATION.md](MAIN_INTEGRATION.md)。

来源：[tsukiyo-zero/hongguoTV](https://github.com/tsukiyo-zero/hongguoTV/tree/49532eb2110dcbf66814ca250d43f222e7193895)，固定提交 `49532eb2110dcbf66814ca250d43f222e7193895`（上游 TV 0.1.30）。同步 Kotlin TV 的应用、核心协议和自动测试，GPL 与依赖声明见 NOTICE.md。本分支未同步 Mac 客户端、伴机服务端及上游发布自动化。

## 已接入的功能

- 设置 → 账户：红果扫码登录；登录态经账号接口校验后使用 Android Keystore 加密保存。退出或换号清理旧账号云端列表，本机记录独立保留。
- 收藏、观看历史：本机／账户分栏，账户收藏读取与增删、账户历史续播及正式观看进度同步。
- 账户预约：区分待上线和已上线；详情的相关作品／全部季支持预约待上线作品。
- 推荐首集试播、全部／真人／漫剧／AI 分类筛选、三栏遥控搜索和联想词、连续列表与多类型排行榜。
- 相关季浏览与可选跨季连播；评论、时间轴弹幕及显示设置。
- 完整播放签名、匿名设备会话、播放重试预算、解码能力选流、音画同步与预加载修复。
- 设置页与遥控焦点优化，启动页、首页试播、时钟偏好，以及安装器兼容性修复。

## 本仓库适配

保留包名 `com.hongguotv.nativeapp`、原应用图标和名称、原签名配置、Android 8 最低要求与 `N3urda/hongguoTV-updates` 更新渠道。本次是开发分支同步，版本仍为 0.9.0 / 9；未发布正式版，未改变安装设备。

上游界面不再提供旧「稍后看」和片单备份恢复入口，底层数据仍保留。原有版本说明中的这些入口不适用于本开发分支。伴机客户端随播放实现同步，但需另行部署上游兼容伴机，本次不交付或验证该服务。

## 验证

本轮检查完成：

- `:core:test`：279 项通过。
- `:app:testDebugUnitTest`：184 项通过，3 项 Android 6 专用测试显式跳过；其余测试按当前 Android 8 最低支持范围适配，签名兼容测试另覆盖 API 28/29。
- `:app:lintDebug :app:lintRelease`：均为 0 错误、89 警告（含上游兼容/废弃 API、文本和可访问性提醒），未将其列为已解决。
- `:app:assembleDebug :app:assembleRelease`：成功。
- 官网 `/passport/web/get_qrcode/` 只读实测 `message=success`、`error_code=0`，返回二维码及会话令牌；未扫码，未保存令牌。
- 测试包：`outputs/hongguotv-login-reservations-20261111-test.apk`，签名与本机旧 0.9.0 包一致；包名 `com.hongguotv.nativeapp`，versionCode 9，最低 API 26。
- SHA256：`fad132a378e1acb0d2486e6391472b942770e2ebb0ecbcca1ea968e750b900c1`。

测试包保持开发版本号；若电视已安装云端编号 10000 以上的新包，Android 会阻止降级，不能直接覆盖本包，不应为测试卸载清除记录。需按设备已安装编号另行构建测试包。代码同步不等于真实账号验收：扫码确认、预约结果与手机端一致性、退出换号、真实电视播放与遥控器均须实际验证。当前没有连接 Android 设备，本轮未发送短信、使用账号或写入平台预约。

## 登录后显示修复（2026-11-11）

- 设置账户状态改为响应账号变更原位更新，登录和退出均及时刷新，保留焦点和当前弹窗；离开页面清理视图引用。
- 收藏、历史及已上线预约的焦点预览和卡片共用集数计算，仍区分本机／账号来源，待上线预约不混入播放集数。
- Android 回归 185 项通过、3 项 Android 6 专用测试跳过；Release lint 0 错误、89 警告；签名包构建成功。新增状态更新与焦点保持测试，并补充收藏旧集数冲突的预览回归。
- 已在 API 36 TV 模拟器保留登录态覆盖安装：账户收藏 40 部可读取，同一作品预览和卡片均显示 300 集；设置页显示「当前已登录红果账户」。登录／退出瞬间的原位更新由回归测试验证，未退出用户的真实账号。
- 修复测试包：`outputs/hongguotv-login-display-fixes-20261111-test.apk`，继续保持 0.9.0 / 9，未正式发布。

## 平板触摸层：fork 本地改动与上游同步策略

本 fork 在安卓播放界面增加了接近 bilibili / 腾讯视频手机端的触摸操作：单击显示/隐藏控制层、双击播放/暂停、水平拖动实时预览并松手提交进度、长按临时 2 倍速播放并松手还原、上滑上一集/下滑下一集、从左侧边缘右滑返回、HUD 顶部返回按钮；首页触摸用户双击返回退出。所有本地改动集中在下列位置，同步上游时精确保留即可，**核心播放协议代码不保留任何本地改动**。

| 位置 | 本地改动 | 同步策略 |
| --- | --- | --- |
| `app/src/main/kotlin/com/hongguotv/nativeapp/TouchGestureMap.kt` | 新增：手势→KeyEvent 纯映射、拖动 seek 数学计算 | 整文件保留 |
| `app/src/main/kotlin/com/hongguotv/nativeapp/TouchPlaybackOverlay.kt` | 新增：PlayerView 触摸层，拖动 seek、边缘返回、长按 2 倍速、单击/双击/上下滑动 | 整文件保留 |
| `app/src/main/kotlin/com/hongguotv/nativeapp/MainActivity.kt` | `// >>> tablet-touch:start` / `// <<< tablet-touch:end` 包裹的 hook：触摸层实例、seekDragHost、监听改挂 PlayerView、可拖动 SeekBar、拖动时进度预览与实时进度条、触摸点按切换 HUD、禁用上游 PlayerView 的 onClick（避免双触发）、画面拖动预览镜像到上游 touchSeekBar、HUD 返回按钮、触摸会话判断、首页双击退出 | 按标记保留：标记内用本地版本，标记外用上游版本 |
| `core/src/main/kotlin/com/hongguotv/core/AppUpdates.kt` | 更新源常量改为 `javaoraspx/hongguoTV` | 仅保留这一行（带 `tablet-touch` 标记） |
| `core/src/test/kotlin/com/hongguotv/core/AppUpdatesTest.kt` | 下载链接断言指向 fork 仓库 | 保留这一行 |
| `tools/test_release_contract.py` | 更新源仓库断言与当前版本断言 | 按标记保留 |

**手机端交互行为**：

- 触摸监听只挂在 `PlayerView` 上，HUD 按钮仍使用原生点击，避免一次点击被两层同时消费。
- 水平拖动视频画面时，进度条与提示文字实时预览目标时间，松手才真正 seek；拖动不会误触单击/双击。
- 长按画面只切换当前播放器为 2 倍速，松手还原按下前速度；不修改全局默认倍速设置，也不再发送连续快进键。
- 上滑切到上一集，下滑切到下一集；横向 quick fling 仍按距离 seek。
- 左边缘右滑和 HUD「‹ 返回」都优先关闭弹层/面板，否则返回详情页。
- 真实触摸才会开启首页双击退出；遥控器用户仍沿用原有焦点导航与确认退出逻辑。
- 上游新增的 `touchSeekBar` / `toggleTouchControls()` 属于上游触摸 UI，默认保留；其中 `PlayerView` 的 `setOnClickListener { toggleTouchControls() }` 在 `tablet-touch` 标记内被禁用，因为 fork 的单击已通过触摸层合成 MENU 键处理，避免同一次点击切换两次。画面水平拖动的预览会镜像到可见的 `touchSeekBar`，两套进度条互不干扰。
- 上游 0.16.32 新增的 `installEpisodeSwipe()`（上下滑切集，内部同样调用 `setOnTouchListener`）也在 `tablet-touch` 标记内被禁用：它会覆盖 fork 的 `touchOverlay.listener`，且上下滑切集已由 `TouchPlaybackOverlay` 实现。上游的 `EpisodeSwipe.kt` 文件本身保留（跟随上游），只是不调用。
- TV 遥控的 `confirmExit()`、播放协议/画质/网速/弹幕/主题等核心改动均随上游更新，不在 fork 内改。

**同步步骤**：

1. `git fetch upstream && git rebase upstream/main`（或 merge）。
2. 遇到冲突时，`MainActivity.kt` 及上表中带 `tablet-touch` 标记的文件：标记内保留本 fork 的触摸改动，标记外全部采用上游版本。
3. `core/` 下的播放协议、签名、设备注册、端点代码（`MobilePlayback.kt`、`PlayRetry.kt`、`DeviceRegister.kt`、`DeviceRegistrar.kt`、`Signer.kt`、`V5Constants.kt` 等）**一律采用上游版本**，不做本地保留；唯一例外是 `AppUpdates.kt` 的更新源常量。
4. 同步后运行 `:core:test`、`:app:testDebugUnitTest` 与 `tools/test_release_contract.py`，确认 `TouchGestureMapTest`、`TouchPlaybackOverlayTest`、`PhoneBackNavigationTest` 和发布契约测试通过。

**发布流程**：

- 上游 `.github/workflows/kotlin-release.yml` 与 `scripts/release_tv.py` 保持原样，其仓库限制使它在 fork 中不会运行。
- fork 使用 `.github/workflows/kotlin-tablet-release.yml` 配合 `scripts/release_tablet.py`：由 Actions 构建 APK、校验新签名、生成 `update.json`、创建并发布 Release。签名密钥以 base64 形式随仓库存放于 `.github/tablet-signing.jks.b64`，不依赖上游 secrets。
- 上游 0.16.34/0.16.35 的搜索 HTTP 444 修复、搜索仓库注入（`searchRepository`）、分集暂不可用提示（`EpisodeDirectoryUnavailableException`）与触摸焦点响应（`isFocusableInTouchMode = false`、`focusInTouchMode` 参数移除）均跟随上游采用；本次 `MainActivity.kt` 无冲突，12 处 `tablet-touch` 标记块自动保留。
- 上游 0.16.36 的解码失败降级重构（`PlaybackQualityRecovery.reduceAfterDecoderFailure`、按当前播放源计算 `decoderScope`、`recreateView = true` 重建播放器）与内容仓库改进均跟随上游采用；本次 `MainActivity.kt` 无冲突自动合并，12 处 `tablet-touch` 标记块完好保留。
- 上游 0.16.37 的网站异常恢复（搜索/翻页/剧集详情）、`repository.detail(series)` 签名调整及内容仓库/探测改进均跟随上游采用；本次 `MainActivity.kt` 无冲突自动合并，12 处 `tablet-touch` 标记块完好保留。
- 发布由 Actions 完成，助手不手动上传 APK；每次发版只需推送代码与 `kotlin-vX.Y.Z` 标签。当前版本为 `0.16.38 / 59`（已同步上游 0.16.37 的全部核心改动）。
