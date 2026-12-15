package com.couchretro.hub.data.input

import android.view.KeyEvent
import android.view.MotionEvent
import java.util.Locale
import kotlin.math.abs

enum class ControllerEventKind { KEY, AXIS }

/**
 * One reported input. Labels are stable English tokens so the screen can be
 * unit tested without an Android runtime; the UI adds its own wording.
 */
data class ControllerEvent(
    val kind: ControllerEventKind,
    val deviceId: Int,
    val deviceName: String,
    val code: Int,
    val label: String,
    val valueText: String = "",
    val pressed: Boolean = true,
)

object GamepadEventFormatter {
    private val keyNames = mapOf(
        KeyEvent.KEYCODE_BUTTON_A to "A",
        KeyEvent.KEYCODE_BUTTON_B to "B",
        KeyEvent.KEYCODE_BUTTON_C to "C",
        KeyEvent.KEYCODE_BUTTON_X to "X",
        KeyEvent.KEYCODE_BUTTON_Y to "Y",
        KeyEvent.KEYCODE_BUTTON_Z to "Z",
        KeyEvent.KEYCODE_BUTTON_L1 to "L1",
        KeyEvent.KEYCODE_BUTTON_R1 to "R1",
        KeyEvent.KEYCODE_BUTTON_L2 to "L2",
        KeyEvent.KEYCODE_BUTTON_R2 to "R2",
        KeyEvent.KEYCODE_BUTTON_THUMBL to "Left stick click",
        KeyEvent.KEYCODE_BUTTON_THUMBR to "Right stick click",
        KeyEvent.KEYCODE_BUTTON_START to "Start",
        KeyEvent.KEYCODE_BUTTON_SELECT to "Select",
        KeyEvent.KEYCODE_BUTTON_MODE to "Guide",
        KeyEvent.KEYCODE_DPAD_UP to "D-pad up",
        KeyEvent.KEYCODE_DPAD_DOWN to "D-pad down",
        KeyEvent.KEYCODE_DPAD_LEFT to "D-pad left",
        KeyEvent.KEYCODE_DPAD_RIGHT to "D-pad right",
        KeyEvent.KEYCODE_DPAD_CENTER to "D-pad center",
        KeyEvent.KEYCODE_ENTER to "Enter",
        KeyEvent.KEYCODE_SPACE to "Space",
        KeyEvent.KEYCODE_ESCAPE to "Escape",
        KeyEvent.KEYCODE_TAB to "Tab",
        KeyEvent.KEYCODE_DEL to "Backspace",
        KeyEvent.KEYCODE_BACK to "Back",
        KeyEvent.KEYCODE_VOLUME_UP to "Volume up",
        KeyEvent.KEYCODE_VOLUME_DOWN to "Volume down",
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE to "Media play/pause",
        KeyEvent.KEYCODE_PLUS to "Plus",
        KeyEvent.KEYCODE_MINUS to "Minus",
    )

    private val axisNames = mapOf(
        MotionEvent.AXIS_X to "Left stick X",
        MotionEvent.AXIS_Y to "Left stick Y",
        MotionEvent.AXIS_Z to "Right stick X",
        MotionEvent.AXIS_RZ to "Right stick Y",
        MotionEvent.AXIS_RX to "Right stick X",
        MotionEvent.AXIS_RY to "Right stick Y",
        MotionEvent.AXIS_HAT_X to "D-pad X",
        MotionEvent.AXIS_HAT_Y to "D-pad Y",
        MotionEvent.AXIS_LTRIGGER to "Left trigger",
        MotionEvent.AXIS_RTRIGGER to "Right trigger",
        MotionEvent.AXIS_THROTTLE to "Throttle",
        MotionEvent.AXIS_RUDDER to "Rudder",
        MotionEvent.AXIS_WHEEL to "Wheel",
        MotionEvent.AXIS_GAS to "Gas",
        MotionEvent.AXIS_BRAKE to "Brake",
        MotionEvent.AXIS_ORIENTATION to "Orientation",
    )

    fun keyName(keyCode: Int): String = keyNames[keyCode] ?: "Key $keyCode"

    fun axisName(axis: Int): String = axisNames[axis] ?: "Axis $axis"

    fun formatValue(value: Float): String = String.format(Locale.US, "%.2f", value)

    fun keyEvent(
        deviceId: Int,
        deviceName: String,
        keyCode: Int,
        pressed: Boolean,
    ): ControllerEvent = ControllerEvent(
        kind = ControllerEventKind.KEY,
        deviceId = deviceId,
        deviceName = deviceName,
        code = keyCode,
        label = keyName(keyCode),
        pressed = pressed,
    )

    fun axisEvent(
        deviceId: Int,
        deviceName: String,
        axis: Int,
        value: Float,
    ): ControllerEvent = ControllerEvent(
        kind = ControllerEventKind.AXIS,
        deviceId = deviceId,
        deviceName = deviceName,
        code = axis,
        label = axisName(axis),
        valueText = formatValue(value),
    )

    /**
     * Reports a stick once it leaves the dead zone, again when it moves far
     * enough, and once when it returns to rest. Without this every motion
     * frame would flood the event list.
     */
    class AxisActivityTracker(
        private val deadZone: Float = 0.18f,
        private val minimumDelta: Float = 0.08f,
    ) {
        private val previous = mutableMapOf<Int, Float>()

        fun shouldReport(axis: Int, value: Float): Boolean {
            val last = previous[axis]
            previous[axis] = value
            val current = if (abs(value) < deadZone) 0f else value
            val lastClamped = if (last == null || abs(last) < deadZone) 0f else last
            if (current == 0f && lastClamped == 0f) return false
            if (last != null && abs(last - value) < minimumDelta) {
                // Still allow the exact return to rest to be shown once.
                return lastClamped != 0f && current == 0f && abs(last) >= deadZone
            }
            return true
        }

        fun reset() {
            previous.clear()
        }
    }

    /** Axes worth sampling on every motion event, in a readable order. */
    val probeAxes = intArrayOf(
        MotionEvent.AXIS_X,
        MotionEvent.AXIS_Y,
        MotionEvent.AXIS_Z,
        MotionEvent.AXIS_RZ,
        MotionEvent.AXIS_RX,
        MotionEvent.AXIS_RY,
        MotionEvent.AXIS_HAT_X,
        MotionEvent.AXIS_HAT_Y,
        MotionEvent.AXIS_LTRIGGER,
        MotionEvent.AXIS_RTRIGGER,
        MotionEvent.AXIS_GAS,
        MotionEvent.AXIS_BRAKE,
        MotionEvent.AXIS_THROTTLE,
        MotionEvent.AXIS_RUDDER,
        MotionEvent.AXIS_WHEEL,
        MotionEvent.AXIS_ORIENTATION,
    )
}
