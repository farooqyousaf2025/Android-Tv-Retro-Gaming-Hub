package com.couchretro.hub.data.input

import android.view.InputDevice

/** Read-only description of an input device, independent of Android views. */
data class InputDeviceSummary(
    val id: Int,
    val name: String,
    val sources: Int,
) {
    val isGamepad: Boolean
        get() = sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD

    val isJoystick: Boolean
        get() = sources and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK

    val isDpad: Boolean
        get() = sources and InputDevice.SOURCE_DPAD == InputDevice.SOURCE_DPAD

    val isKeyboard: Boolean
        get() = sources and InputDevice.SOURCE_KEYBOARD == InputDevice.SOURCE_KEYBOARD

    /** Stable label order: the most specific role first. */
    fun kindKeys(): List<String> = buildList {
        if (isGamepad) add(KIND_GAMEPAD)
        if (isJoystick) add(KIND_JOYSTICK)
        if (isDpad) add(KIND_DPAD)
        if (isKeyboard) add(KIND_KEYBOARD)
        if (isEmpty()) add(KIND_OTHER)
    }

    companion object {
        const val KIND_GAMEPAD = "gamepad"
        const val KIND_JOYSTICK = "joystick"
        const val KIND_DPAD = "dpad"
        const val KIND_KEYBOARD = "keyboard"
        const val KIND_OTHER = "other"

        fun from(id: Int, name: String, sources: Int): InputDeviceSummary =
            InputDeviceSummary(
                id = id,
                name = name.ifBlank { "Input device $id" },
                sources = sources,
            )

        fun isInteresting(sources: Int): Boolean =
            sources and (
                InputDevice.SOURCE_GAMEPAD or
                    InputDevice.SOURCE_JOYSTICK or
                    InputDevice.SOURCE_DPAD or
                    InputDevice.SOURCE_KEYBOARD
                ) != 0
    }
}
