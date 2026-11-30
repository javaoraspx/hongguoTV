// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.os.SystemClock
import android.view.MotionEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phone-specific back/exit behaviour. A real touch marks the session as touch-driven; only then
 * does the home page use double-press-to-exit. TV remote sessions keep the focus-based behaviour.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26])
class PhoneBackNavigationTest {

    private fun field(target: Any, name: String) =
        target.javaClass.getDeclaredField(name).apply { isAccessible = true }

    @Test
    fun touchDownMarksSessionAsTouchDriven() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        assertFalse(field(activity, "touchActive").getBoolean(activity))
        val down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 10f, 10f, 0)
        activity.dispatchTouchEvent(down)
        assertTrue(field(activity, "touchActive").getBoolean(activity))
        down.recycle()
    }

    @Test
    fun tvSessionBackIsNotHandledAsDoubleExit() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        // touchActive stays false: catalogBack must not consume the back press.
        val handled = MainActivity::class.java
            .getDeclaredMethod("catalogBack")
            .apply { isAccessible = true }
            .invoke(activity) as Boolean
        assertFalse(handled)
    }

    @Test
    fun touchSessionFirstBackShowsHintSecondBackFinishes() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        field(activity, "touchActive").setBoolean(activity, true)
        val catalogBack = MainActivity::class.java
            .getDeclaredMethod("catalogBack")
            .apply { isAccessible = true }

        val first = catalogBack.invoke(activity) as Boolean
        assertTrue(first) // consumed with a "press again" hint
        assertFalse(activity.isFinishing)

        // Ensure the two presses are within the 2s window.
        field(activity, "catalogBackAt").setLong(activity, SystemClock.elapsedRealtime())
        val second = catalogBack.invoke(activity) as Boolean
        assertTrue(second)
        assertTrue(activity.isFinishing)
    }
}
