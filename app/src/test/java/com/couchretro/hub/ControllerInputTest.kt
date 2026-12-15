package com.couchretro.hub

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.couchretro.hub.data.input.GamepadEventFormatter
import com.couchretro.hub.data.input.InputDeviceSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerInputTest {
    @Test
    fun `common gamepad buttons get friendly names`() {
        assertEquals("A", GamepadEventFormatter.keyName(KeyEvent.KEYCODE_BUTTON_A))
        assertEquals("Start", GamepadEventFormatter.keyName(KeyEvent.KEYCODE_BUTTON_START))
        assertEquals("D-pad up", GamepadEventFormatter.keyName(KeyEvent.KEYCODE_DPAD_UP))
    }

    @Test
    fun `unknown keys keep their numeric code`() {
        assertEquals("Key 12345", GamepadEventFormatter.keyName(12345))
    }

    @Test
    fun `stick and trigger axes get friendly names`() {
        assertEquals("Left stick X", GamepadEventFormatter.axisName(MotionEvent.AXIS_X))
        assertEquals("Left trigger", GamepadEventFormatter.axisName(MotionEvent.AXIS_LTRIGGER))
        assertEquals("Axis 999", GamepadEventFormatter.axisName(999))
    }

    @Test
    fun `axis values are shown with two decimals`() {
        assertEquals("0.50", GamepadEventFormatter.formatValue(0.5f))
        assertEquals("-0.50", GamepadEventFormatter.formatValue(-0.5f))
        assertEquals("0.00", GamepadEventFormatter.formatValue(0f))
    }

    @Test
    fun `axis tracker ignores rest and jitter but reports movement and release`() {
        val tracker = GamepadEventFormatter.AxisActivityTracker()
        assertFalse(tracker.shouldReport(MotionEvent.AXIS_X, 0f))
        assertFalse(tracker.shouldReport(MotionEvent.AXIS_X, 0.1f))
        assertTrue(tracker.shouldReport(MotionEvent.AXIS_X, 0.5f))
        assertFalse(tracker.shouldReport(MotionEvent.AXIS_X, 0.52f))
        assertTrue(tracker.shouldReport(MotionEvent.AXIS_X, 0.05f))
        assertFalse(tracker.shouldReport(MotionEvent.AXIS_X, 0f))
    }

    @Test
    fun `axis tracker treats each axis separately and can be reset`() {
        val tracker = GamepadEventFormatter.AxisActivityTracker()
        assertTrue(tracker.shouldReport(MotionEvent.AXIS_X, 0.9f))
        assertTrue(tracker.shouldReport(MotionEvent.AXIS_Y, 0.9f))
        assertFalse(tracker.shouldReport(MotionEvent.AXIS_Y, 0.91f))
        tracker.reset()
        assertTrue(tracker.shouldReport(MotionEvent.AXIS_Y, 0.5f))
    }

    @Test
    fun `device kinds are derived from sources in a stable order`() {
        val gamepad = InputDeviceSummary.from(
            id = 1,
            name = "Xbox Wireless Controller",
            sources = InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK,
        )
        assertEquals(listOf(InputDeviceSummary.KIND_GAMEPAD, InputDeviceSummary.KIND_JOYSTICK), gamepad.kindKeys())

        val keyboard = InputDeviceSummary.from(2, "Remote", InputDevice.SOURCE_KEYBOARD or InputDevice.SOURCE_DPAD)
        assertEquals(listOf(InputDeviceSummary.KIND_DPAD, InputDeviceSummary.KIND_KEYBOARD), keyboard.kindKeys())
    }

    @Test
    fun `touch-only and empty devices are not interesting`() {
        assertFalse(InputDeviceSummary.isInteresting(0))
        assertFalse(InputDeviceSummary.isInteresting(InputDevice.SOURCE_TOUCHSCREEN))
        assertTrue(InputDeviceSummary.isInteresting(InputDevice.SOURCE_GAMEPAD))
        assertTrue(InputDeviceSummary.isInteresting(InputDevice.SOURCE_KEYBOARD))
    }

    @Test
    fun `nameless devices get a readable fallback`() {
        val device = InputDeviceSummary.from(7, "   ", 0)
        assertEquals("Input device 7", device.name)
        assertEquals(listOf(InputDeviceSummary.KIND_OTHER), device.kindKeys())
    }
}
