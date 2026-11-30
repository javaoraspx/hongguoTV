// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View

/**
 * Tablet touch layer. It translates touch gestures on the video surface into the KeyEvent stream
 * the project already handles in MainActivity.dispatchKeyEvent, so no playback/streaming code is
 * changed.
 *
 * The listener must be attached to the PlayerView (the video surface), not to the root container:
 * the HUD and its buttons are siblings drawn above the surface, so attaching to PlayerView leaves
 * their native single-tap clicks untouched. A held long press repeats fast-forward until the
 * finger lifts, matching the "hold to seek" habit on phones.
 */
internal class TouchPlaybackOverlay(
    private val activity: Activity,
    private val enabled: () -> Boolean = { true },
) {
    private val main = Handler(Looper.getMainLooper())
    private var fastForward: Runnable? = null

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
            startFastForward()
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
        if (!enabled()) {
            stopFastForward()
            return@OnTouchListener false
        }
        if (event.actionMasked == MotionEvent.ACTION_UP ||
            event.actionMasked == MotionEvent.ACTION_CANCEL
        ) stopFastForward()
        detector.onTouchEvent(event)
    }

    /** Repeat fast-forward while the finger stays down after a long press. */
    private fun startFastForward() {
        stopFastForward()
        val repeat = object : Runnable {
            override fun run() {
                send(TouchGestureMap.longPress())
                main.postDelayed(this, TouchGestureMap.FAST_FORWARD_INTERVAL_MS)
            }
        }
        fastForward = repeat
        repeat.run() // Seek immediately, then keep repeating until ACTION_UP/CANCEL.
    }

    private fun stopFastForward() {
        fastForward?.let { main.removeCallbacks(it) }
        fastForward = null
    }

    private fun send(code: Int) {
        // Tag synthesized events as touchscreen input so MainActivity can make a single tap
        // toggle the HUD without changing the remote-control MENU key behaviour.
        val source = android.view.InputDevice.SOURCE_TOUCHSCREEN
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code).apply { this.source = source })
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code).apply { this.source = source })
    }
}
