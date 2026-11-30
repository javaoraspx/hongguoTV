// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.app.Activity
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View

/**
 * Tablet touch layer. It translates touch gestures into the KeyEvent stream the project already
 * handles in MainActivity.dispatchKeyEvent, so no playback/streaming code is changed.
 *
 * Installed on the player root FrameLayout. Because the listener returns false when disabled and
 * ViewGroup only falls back to itself when no child consumes the event, taps on HUD buttons still
 * reach their own OnClickListeners normally.
 */
internal class TouchPlaybackOverlay(
    private val activity: Activity,
    private val enabled: () -> Boolean = { true },
) {
    private val gestures = object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            send(TouchGestureMap.tap())
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            send(TouchGestureMap.doubleTap())
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            send(TouchGestureMap.longPress())
        }

        override fun onFling(
            e1: MotionEvent?,
            e2: MotionEvent,
            velocityX: Float,
            velocityY: Float,
        ): Boolean {
            val dx = e2.x - (e1?.x ?: e2.x)
            val dy = e2.y - (e1?.y ?: e2.y)
            TouchGestureMap.swipe(dx, dy)?.let(::send)
            return true
        }
    }

    private val detector = GestureDetector(activity, gestures).apply {
        setOnDoubleTapListener(gestures)
    }

    val listener = View.OnTouchListener { _, event ->
        if (enabled()) detector.onTouchEvent(event) else false
    }

    private fun send(code: Int) {
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
}
