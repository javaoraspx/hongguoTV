// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.app.Activity
import android.view.GestureDetector
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

/** Callback used by the touch layer for drag-to-seek, edge-back and temporary speed boost. */
internal interface SeekDragHost {
    /** Current playback progress in 0f..1f, used as the origin of a seek drag. */
    fun currentFraction(): Float
    /** commit=false previews while dragging; commit=true applies the final position on release. */
    fun onSeekDrag(fraction: Float, commit: Boolean)
    /** Swipe from the left edge to the right goes back, like Bilibili / Tencent Video. */
    fun onBackFromEdge() {}
    /** Long press holds 2x playback; release restores the previous speed. */
    fun onSpeedHold(active: Boolean) {}
}

/**
 * Tablet/phone touch layer for the video surface. Behaviour follows common mobile players:
 * - single tap toggles the controls, double tap toggles play/pause
 * - horizontal drag seeks continuously with a live preview, released position is applied
 * - long press temporarily switches to 2x speed and restores the old speed on release
 * - swipe up goes to the previous episode, swipe down to the next one
 * - swipe from the left edge goes back
 *
 * The listener is attached to PlayerView only; HUD buttons are siblings and keep native clicks.
 * GestureDetector still handles tap/double-tap/long-press/fling, while a manual drag tracker owns
 * the horizontal seek so the two never fight over the same gesture.
 */
internal class TouchPlaybackOverlay(
    private val activity: Activity,
    private val seekHost: SeekDragHost? = null,
    private val enabled: () -> Boolean = { true },
) {
    private var surfaceWidth = 1
    private var downX = 0f
    private var downY = 0f
    private var startFraction = 0f
    private var dragging = false
    private var dragConsumed = false
    private var edgeCandidate = false
    private var edgeConsumed = false
    private var speedBoosted = false

    private val gestures = object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            if (!dragConsumed && !edgeConsumed && !speedBoosted) send(TouchGestureMap.tap())
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (!dragConsumed && !edgeConsumed && !speedBoosted) send(TouchGestureMap.doubleTap())
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            if (dragConsumed || edgeConsumed || edgeCandidate || speedBoosted) return
            speedBoosted = true
            seekHost?.onSpeedHold(true)
        }

        override fun onFling(
            e1: MotionEvent?,
            e2: MotionEvent,
            velocityX: Float,
            velocityY: Float,
        ): Boolean {
            if (dragConsumed || edgeConsumed) return true
            stopSpeedBoost()
            val dx = e2.x - (e1?.x ?: e2.x)
            val dy = e2.y - (e1?.y ?: e2.y)
            if (abs(dx) > abs(dy) && seekHost != null) {
                // Fast horizontal flick without a full drag: seek by the flick distance.
                val fraction =
                    TouchGestureMap.dragFraction(seekHost.currentFraction(), dx, surfaceWidth)
                seekHost.onSeekDrag(fraction, commit = true)
            } else {
                // Vertical flick still switches episode via the existing key path.
                TouchGestureMap.swipe(dx, dy)?.let(::send)
            }
            return true
        }
    }

    private val detector = GestureDetector(activity, gestures).apply {
        setOnDoubleTapListener(gestures)
    }

    val listener = View.OnTouchListener { view, event ->
        if (!enabled()) {
            stopSpeedBoost()
            resetGesture()
            return@OnTouchListener false
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                surfaceWidth = view.width.coerceAtLeast(1)
                downX = event.x
                downY = event.y
                dragging = false
                dragConsumed = false
                edgeConsumed = false
                edgeCandidate = seekHost != null &&
                    event.x <= (surfaceWidth * 0.12f).coerceAtMost(72f)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (edgeCandidate && !edgeConsumed && dx > surfaceWidth / 3f && abs(dx) > abs(dy)) {
                    edgeConsumed = true
                    stopSpeedBoost()
                    seekHost?.onBackFromEdge()
                    return@OnTouchListener true
                }
                if (!dragging && !dragConsumed && !edgeCandidate &&
                    abs(dx) >= TouchGestureMap.DRAG_SLOP_PX && abs(dx) > abs(dy)
                ) {
                    dragging = true
                    dragConsumed = true
                    stopSpeedBoost()
                    startFraction = seekHost?.currentFraction() ?: 0f
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (dragging && seekHost != null) {
                    val fraction =
                        TouchGestureMap.dragFraction(startFraction, dx, surfaceWidth)
                    seekHost.onSeekDrag(fraction, commit = false)
                    return@OnTouchListener true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging && seekHost != null) {
                    if (event.actionMasked == MotionEvent.ACTION_UP) {
                        val fraction =
                            TouchGestureMap.dragFraction(startFraction, event.x - downX, surfaceWidth)
                        seekHost.onSeekDrag(fraction, commit = true)
                    }
                    dragging = false
                }
                stopSpeedBoost()
            }
        }
        detector.onTouchEvent(event)
    }

    private fun resetGesture() {
        dragging = false
        dragConsumed = false
        edgeCandidate = false
        edgeConsumed = false
    }

    /** Long press no longer repeats seek keys; the host temporarily changes playback speed. */
    private fun stopSpeedBoost() {
        if (!speedBoosted) return
        speedBoosted = false
        seekHost?.onSpeedHold(false)
    }

    private fun send(code: Int) {
        // Tag synthesized events as touchscreen input so MainActivity can make a single tap
        // toggle the HUD without changing the remote-control MENU key behaviour.
        val source = InputDevice.SOURCE_TOUCHSCREEN
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code).apply { this.source = source })
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code).apply { this.source = source })
    }
}
