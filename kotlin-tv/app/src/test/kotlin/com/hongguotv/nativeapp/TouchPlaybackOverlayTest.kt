// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.app.Activity
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Capturing host so we can observe the KeyEvents the overlay synthesizes. */
class KeyCaptureActivity : Activity() {
    val events = mutableListOf<KeyEvent>()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        events.add(event)
        return true
    }
}

/** Recording seek-drag host to verify continuous seek preview and commit. */
class RecordingSeekHost : SeekDragHost {
    var fraction = 0.3f
    val previews = mutableListOf<Float>()
    val commits = mutableListOf<Float>()
    val speedHolds = mutableListOf<Boolean>()
    var edgeBacks = 0

    override fun currentFraction(): Float = fraction
    override fun onSeekDrag(fraction: Float, commit: Boolean) {
        if (commit) commits.add(fraction) else previews.add(fraction)
    }
    override fun onBackFromEdge() { edgeBacks++ }
    override fun onSpeedHold(active: Boolean) { speedHolds.add(active) }
}

/**
 * Runtime verification of the tablet/phone touch layer without a device: gestures are converted
 * into the KeyEvents MainActivity understands, continuous drag-seek previews then commits, the
 * left edge goes back, a held long press temporarily boosts speed, and the enable switch is honoured.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [23])
class TouchPlaybackOverlayTest {

    private data class Fixture(
        val view: View,
        val activity: KeyCaptureActivity,
        val host: RecordingSeekHost,
    ) {
        val codes get() = activity.events.map { it.keyCode }
    }

    private fun fixture(enabled: Boolean = true, withHost: Boolean = true): Fixture {
        val activity = Robolectric.buildActivity(KeyCaptureActivity::class.java).setup().get()
        val view = View(activity)
        view.layout(0, 0, 1000, 600)
        val host = RecordingSeekHost()
        val overlay = TouchPlaybackOverlay(activity, host.takeIf { withHost }) { enabled }
        view.setOnTouchListener(overlay.listener)
        return Fixture(view, activity, host)
    }

    private fun swipe(view: View, fromX: Float, fromY: Float, toX: Float, toY: Float) {
        val down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, fromX, fromY, 0)
        val move = MotionEvent.obtain(0, 50, MotionEvent.ACTION_MOVE, toX, toY, 0)
        val up = MotionEvent.obtain(0, 100, MotionEvent.ACTION_UP, toX, toY, 0)
        view.dispatchTouchEvent(down)
        view.dispatchTouchEvent(move)
        view.dispatchTouchEvent(up)
        down.recycle(); move.recycle(); up.recycle()
    }

    @Test
    fun horizontalDragSeeksContinuouslyThenCommits() {
        val f = fixture()
        val down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 500f, 300f, 0)
        f.view.dispatchTouchEvent(down)
        val move1 = MotionEvent.obtain(0, 30, MotionEvent.ACTION_MOVE, 600f, 300f, 0)
        val move2 = MotionEvent.obtain(0, 60, MotionEvent.ACTION_MOVE, 700f, 300f, 0)
        f.view.dispatchTouchEvent(move1)
        f.view.dispatchTouchEvent(move2)
        val up = MotionEvent.obtain(0, 100, MotionEvent.ACTION_UP, 700f, 300f, 0)
        f.view.dispatchTouchEvent(up)

        // 0.3 origin + 200px / 1000px width = 0.5
        assertTrue("拖动应实时预览", f.host.previews.size >= 2)
        assertEquals(0.5f, f.host.commits.single(), 0.001f)
        assertTrue("拖动 seek 不应再发固定步长快进键", f.codes.isEmpty())
        down.recycle(); move1.recycle(); move2.recycle(); up.recycle()
    }

    @Test
    fun dragDoesNotTriggerTapOrDoubleTap() {
        val f = fixture()
        swipe(f.view, 300f, 300f, 700f, 300f) // 400px horizontal drag
        assertFalse("拖动不应误触发单击菜单键", f.codes.contains(KeyEvent.KEYCODE_MENU))
        assertFalse("拖动不应误触发双击播放键", f.codes.contains(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
    }

    @Test
    fun leftEdgeSwipeGoesBack() {
        val f = fixture()
        val down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 20f, 300f, 0)
        val move = MotionEvent.obtain(0, 50, MotionEvent.ACTION_MOVE, 500f, 300f, 0)
        val up = MotionEvent.obtain(0, 100, MotionEvent.ACTION_UP, 500f, 300f, 0)
        f.view.dispatchTouchEvent(down)
        f.view.dispatchTouchEvent(move)
        f.view.dispatchTouchEvent(up)
        assertEquals(1, f.host.edgeBacks)
        assertTrue("边缘返回不应触发 seek", f.host.commits.isEmpty())
        down.recycle(); move.recycle(); up.recycle()
    }

    @Test
    fun verticalSwipeSendsEpisodeKeysInPhoneDirection() {
        val f = fixture()
        swipe(f.view, 100f, 400f, 100f, 100f) // up -> previous episode
        assertTrue(f.codes.contains(KeyEvent.KEYCODE_MEDIA_PREVIOUS))

        val g = fixture()
        swipe(g.view, 100f, 100f, 100f, 400f) // down -> next episode
        assertTrue(g.codes.contains(KeyEvent.KEYCODE_MEDIA_NEXT))
    }

    @Test
    fun disabledOverlayDoesNotConsumeOrSendKeys() {
        val f = fixture(enabled = false)
        val handled = f.view.dispatchTouchEvent(
            MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 100f, 100f, 0)
        )
        assertFalse(handled)
        assertTrue(f.codes.isEmpty())
        assertTrue(f.host.previews.isEmpty())
    }

    @Test
    fun synthesizedKeysAreMarkedAsTouchscreenInput() {
        val f = fixture()
        swipe(f.view, 100f, 400f, 100f, 100f) // vertical -> episode key
        assertTrue(f.activity.events.isNotEmpty())
        assertTrue(f.activity.events.all { it.source and InputDevice.SOURCE_TOUCHSCREEN != 0 })
    }

    @Test
    fun longPressBoostsSpeedUntilFingerLifts() {
        val f = fixture()
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 500f, 300f, 0)
        f.view.dispatchTouchEvent(down)
        shadowOf(Looper.getMainLooper()).idleFor(700, TimeUnit.MILLISECONDS)

        assertEquals(listOf(true), f.host.speedHolds)
        assertTrue("长按不应再发送快进键", f.codes.isEmpty())
        shadowOf(Looper.getMainLooper()).idleFor(800, TimeUnit.MILLISECONDS)
        assertEquals("倍速切换不应重复触发", listOf(true), f.host.speedHolds)

        val upTime = SystemClock.uptimeMillis()
        val up = MotionEvent.obtain(upTime, upTime, MotionEvent.ACTION_UP, 500f, 300f, 0)
        f.view.dispatchTouchEvent(up)
        assertEquals(listOf(true, false), f.host.speedHolds)
        assertTrue("松开后不应发送快进键", f.codes.isEmpty())
        down.recycle(); up.recycle()
    }
}
