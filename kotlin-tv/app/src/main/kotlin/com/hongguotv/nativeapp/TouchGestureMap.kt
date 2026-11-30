// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.view.KeyEvent
import kotlin.math.abs

/**
 * Tablet touch layer: gesture -> KeyEvent mapping.
 *
 * The mapping is kept pure so it can be unit-tested without a device. Playback behaviour itself
 * stays in MainActivity's existing dispatchKeyEvent path, which already understands these keys.
 */
internal object TouchGestureMap {
    /** Minimum movement (in pixels) before a drag counts as a swipe. */
    const val SWIPE_THRESHOLD_PX = 80f

    /** Tap shows the playback control panel. */
    fun tap(): Int = KeyEvent.KEYCODE_MENU

    /** Double tap toggles play/pause without opening the panel. */
    fun doubleTap(): Int = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE

    /** Long press toggles playback and opens the panel. */
    fun longPress(): Int = KeyEvent.KEYCODE_DPAD_CENTER

    /** Swipe: horizontal seeks, vertical switches episode. Returns null for small moves. */
    fun swipe(dx: Float, dy: Float): Int? = when {
        abs(dx) > abs(dy) && abs(dx) >= SWIPE_THRESHOLD_PX ->
            if (dx > 0) KeyEvent.KEYCODE_MEDIA_FAST_FORWARD else KeyEvent.KEYCODE_MEDIA_REWIND
        abs(dy) > abs(dx) && abs(dy) >= SWIPE_THRESHOLD_PX ->
            if (dy > 0) KeyEvent.KEYCODE_MEDIA_PREVIOUS else KeyEvent.KEYCODE_MEDIA_NEXT
        else -> null
    }
}
