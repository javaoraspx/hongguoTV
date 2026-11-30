// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.app.Activity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Capturing host so we can observe the KeyEvents the overlay synthesizes. */
class KeyCaptureActivity : Activity() {
    val codes = mutableListOf<Int>()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        codes.add(event.keyCode)
        return true
    }
}

/**
 * Runtime verification of the tablet touch layer without a device: touch gestures are converted
 * into the exact KeyEvents MainActivity already understands, and the enable switch is honoured.
 * Single/double tap and long press key mapping are covered by TouchGestureMapTest (pure logic).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [23])
class TouchPlaybackOverlayTest {

    private fun fixture(enabled: Boolean = true): Pair<View, MutableList<Int>> {
        val activity = Robolectric.buildActivity(KeyCaptureActivity::class.java).setup().get()
        val view = View(activity)
        val overlay = TouchPlaybackOverlay(activity) { enabled }
        view.setOnTouchListener(overlay.listener)
        return view to activity.codes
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
        val (view, codes) = fixture()
        swipe(view, 100f, 100f, 400f, 100f) // right -> fast forward
        assertTrue(codes.contains(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD))
    }

    @Test
    fun verticalSwipeSendsEpisodeKeys() {
        val (view, codes) = fixture()
        swipe(view, 100f, 400f, 100f, 100f) // up -> next episode
        assertTrue(codes.contains(KeyEvent.KEYCODE_MEDIA_NEXT))
    }

    @Test
    fun disabledOverlayDoesNotConsumeOrSendKeys() {
        val (view, codes) = fixture(enabled = false)
        val handled = view.dispatchTouchEvent(
            MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 100f, 100f, 0)
        )
        assertFalse(handled)
        assertTrue(codes.isEmpty())
    }
}
