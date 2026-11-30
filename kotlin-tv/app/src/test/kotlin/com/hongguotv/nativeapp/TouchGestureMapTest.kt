// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TouchGestureMapTest {
    @Test
    fun tapShowsControlPanel() {
        assertEquals(KeyEvent.KEYCODE_MENU, TouchGestureMap.tap())
    }

    @Test
    fun doubleTapTogglesPlayback() {
        assertEquals(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, TouchGestureMap.doubleTap())
    }

    @Test
    fun longPressTogglesPlaybackAndOpensPanel() {
        assertEquals(KeyEvent.KEYCODE_DPAD_CENTER, TouchGestureMap.longPress())
    }

    @Test
    fun horizontalSwipeSeeks() {
        assertEquals(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, TouchGestureMap.swipe(120f, 10f))
        assertEquals(KeyEvent.KEYCODE_MEDIA_REWIND, TouchGestureMap.swipe(-120f, 10f))
    }

    @Test
    fun verticalSwipeChangesEpisode() {
        assertEquals(KeyEvent.KEYCODE_MEDIA_PREVIOUS, TouchGestureMap.swipe(10f, 120f))
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, TouchGestureMap.swipe(10f, -120f))
    }

    @Test
    fun smallMovementIsIgnored() {
        assertNull(TouchGestureMap.swipe(10f, 10f))
        assertNull(TouchGestureMap.swipe(60f, 55f))
    }
}
