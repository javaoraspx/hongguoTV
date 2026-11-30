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

/**
 * Runtime verification of the tablet touch layer without a device: touch gestures are converted
 * into the exact KeyEvents MainActivity already understands, the enable switch is honoured, and a
 * held long press repeats fast-forward until the finger lifts.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [23])
class TouchPlaybackOverlayTest {

    private data class Fixture(val view: View, val activity: KeyCaptureActivity) {
        val codes get() = activity.events.map { it.keyCode }
    }

    private fun fixture(enabled: Boolean = true): Fixture {
        val activity = Robolectric.buildActivity(KeyCaptureActivity::class.java).setup().get()
        val view = View(activity)
        val overlay = TouchPlaybackOverlay(activity) { enabled }
        view.setOnTouchListener(overlay.listener)
        return Fixture(view, activity)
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
    fun horizontalSwipeSendsSeekKeys() {
        val f = fixture()
        swipe(f.view, 100f, 100f, 400f, 100f) // right -> fast forward
        assertTrue(f.codes.contains(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD))
    }

    @Test
    fun verticalSwipeSendsEpisodeKeys() {
        val f = fixture()
        swipe(f.view, 100f, 400f, 100f, 100f) // up -> next episode
        assertTrue(f.codes.contains(KeyEvent.KEYCODE_MEDIA_NEXT))
    }

    @Test
    fun disabledOverlayDoesNotConsumeOrSendKeys() {
        val f = fixture(enabled = false)
        val handled = f.view.dispatchTouchEvent(
            MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 100f, 100f, 0)
        )
        assertFalse(handled)
        assertTrue(f.codes.isEmpty())
    }

    @Test
    fun synthesizedKeysAreMarkedAsTouchscreenInput() {
        val f = fixture()
        swipe(f.view, 100f, 100f, 400f, 100f)
        assertTrue(f.activity.events.isNotEmpty())
        assertTrue(
            f.activity.events.all {
                it.source and InputDevice.SOURCE_TOUCHSCREEN != 0
            }
        )
    }

    @Test
    fun longPressRepeatsFastForwardUntilFingerLifts() {
        val f = fixture()
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 100f, 100f, 0)
        f.view.dispatchTouchEvent(down)

        // Cross the long-press timeout so GestureDetector emits onLongPress.
        shadowOf(Looper.getMainLooper()).idleFor(700, TimeUnit.MILLISECONDS)
        val afterFirst = f.codes.count { it == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD }
        assertTrue("长按应立即触发一次快进, count=$afterFirst", afterFirst >= 1)

        // Keep holding: the repeat runnable must keep sending fast-forward.
        shadowOf(Looper.getMainLooper()).idleFor(800, TimeUnit.MILLISECONDS)
        val afterRepeat = f.codes.count { it == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD }
        assertTrue("持续按住应重复快进, first=$afterFirst repeated=$afterRepeat", afterRepeat > afterFirst)

        val upTime = SystemClock.uptimeMillis()
        val up = MotionEvent.obtain(upTime, upTime, MotionEvent.ACTION_UP, 100f, 100f, 0)
        f.view.dispatchTouchEvent(up)
        val afterUp = f.codes.count { it == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD }
        shadowOf(Looper.getMainLooper()).idleFor(1200, TimeUnit.MILLISECONDS)
        assertEquals(
            "松手后应停止快进",
            afterUp,
            f.codes.count { it == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD },
        )
        down.recycle(); up.recycle()
    }
}
