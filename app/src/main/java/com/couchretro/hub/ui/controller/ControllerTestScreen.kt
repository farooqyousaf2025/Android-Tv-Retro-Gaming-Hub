package com.couchretro.hub.ui.controller

import android.content.Context
import android.view.InputDevice
import android.hardware.input.InputManager
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.couchretro.hub.R
import com.couchretro.hub.data.input.ControllerEvent
import com.couchretro.hub.data.input.ControllerEventKind
import com.couchretro.hub.data.input.GamepadEventFormatter
import com.couchretro.hub.data.input.InputDeviceSummary
import com.couchretro.hub.ui.theme.Background
import com.couchretro.hub.ui.theme.TextPrimary
import com.couchretro.hub.ui.theme.TextSecondary
import kotlinx.coroutines.delay

private const val MAX_EVENTS = 16

@Composable
fun ControllerTestScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val inputManager = remember {
        context.getSystemService(Context.INPUT_SERVICE) as InputManager
    }
    var devices by remember { mutableStateOf(loadDevices(inputManager)) }
    val events = remember { mutableStateListOf<ControllerEvent>() }
    val tracker = remember { GamepadEventFormatter.AxisActivityTracker() }
    var probe by remember { mutableStateOf<InputProbeView?>(null) }
    val currentOnBack by rememberUpdatedState(onBack)

    // Compose and raw View focus are separate systems; retry briefly so the
    // probe wins the initial focus race against the header button.
    LaunchedEffect(probe) {
        val view = probe ?: return@LaunchedEffect
        repeat(10) {
            if (view.requestFocus()) return@LaunchedEffect
            delay(100)
        }
    }

    DisposableEffect(inputManager) {
        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) {
                devices = loadDevices(inputManager)
            }

            override fun onInputDeviceRemoved(deviceId: Int) {
                tracker.reset()
                devices = loadDevices(inputManager)
            }

            override fun onInputDeviceChanged(deviceId: Int) {
                devices = loadDevices(inputManager)
            }
        }
        inputManager.registerInputDeviceListener(listener, null)
        onDispose { inputManager.unregisterInputDeviceListener(listener) }
    }

    fun record(event: ControllerEvent) {
        events.add(0, event)
        while (events.size > MAX_EVENTS) {
            events.removeAt(events.lastIndex)
        }
    }

    val handleKeyEvent: (KeyEvent) -> Boolean = { event ->
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    currentOnBack()
                    true
                } else {
                    if (event.repeatCount == 0) {
                        record(
                            GamepadEventFormatter.keyEvent(
                                deviceId = event.deviceId,
                                deviceName = event.device?.name ?: "Input device ${event.deviceId}",
                                keyCode = event.keyCode,
                                pressed = true,
                            ),
                        )
                    }
                    true
                }
            }

            KeyEvent.ACTION_UP -> {
                if (event.keyCode != KeyEvent.KEYCODE_BACK) {
                    record(
                        GamepadEventFormatter.keyEvent(
                            deviceId = event.deviceId,
                            deviceName = event.device?.name ?: "Input device ${event.deviceId}",
                            keyCode = event.keyCode,
                            pressed = false,
                        ),
                    )
                }
                true
            }

            else -> true
        }
    }

    val handleMotionEvent: (MotionEvent) -> Boolean = { event ->
        val deviceName = event.device?.name ?: "Input device ${event.deviceId}"
        GamepadEventFormatter.probeAxes.forEach { axis ->
            val value = event.getAxisValue(axis)
            if (tracker.shouldReport(axis, value)) {
                record(
                    GamepadEventFormatter.axisEvent(
                        deviceId = event.deviceId,
                        deviceName = deviceName,
                        axis = axis,
                        value = value,
                    ),
                )
            }
        }
        true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(onClick = onBack) { Text(stringResource(R.string.back)) }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.controller_test_title),
                    color = TextPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.controller_test_subtitle),
                    color = TextSecondary,
                    fontSize = 13.sp,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(modifier = Modifier.weight(1f)) {
            Column(modifier = Modifier.weight(0.38f)) {
                SectionTitle(stringResource(R.string.controller_devices))
                if (devices.isEmpty()) {
                    Text(
                        text = stringResource(R.string.controller_no_devices),
                        color = TextSecondary,
                        fontSize = 14.sp,
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 12.dp),
                    ) {
                        items(devices, key = { it.id }) { device ->
                            DeviceCard(device)
                        }
                    }
                }
            }

            Spacer(Modifier.width(20.dp))

            Column(modifier = Modifier.weight(0.62f)) {
                SectionTitle(stringResource(R.string.controller_input))
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(
                            width = 2.dp,
                            color = Color(0xFF2F3D52),
                            shape = RoundedCornerShape(14.dp),
                        )
                        .background(Color(0xFF11161F), RoundedCornerShape(14.dp)),
                ) {
                    Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                        Text(
                            text = stringResource(R.string.controller_press_hint),
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(Modifier.height(10.dp))
                        if (events.isEmpty()) {
                            Text(
                                text = stringResource(R.string.controller_waiting),
                                color = TextSecondary,
                                fontSize = 14.sp,
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(bottom = 6.dp),
                            ) {
                                items(events) { event ->
                                    EventRow(event)
                                }
                            }
                        }
                    }

                    // Transparent probe on top of the panel: it only exists to
                    // hold focus and collect raw key/motion events.
                    AndroidView(
                        factory = { ctx ->
                            InputProbeView(ctx).also { probe = it }.apply {
                                this.onKeyEvent = handleKeyEvent
                                this.onMotionEvent = handleMotionEvent
                            }
                        },
                        update = { view ->
                            view.onKeyEvent = handleKeyEvent
                            view.onMotionEvent = handleMotionEvent
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.controller_test_help),
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun DeviceCard(device: InputDeviceSummary) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF161C26), RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = device.name,
            color = TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.controller_device_id, device.id),
            color = TextSecondary,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = device.kindKeys()
                .map { key -> stringResource(kindLabel(key)) }
                .joinToString(", "),
            color = Color(0xFF8FB4E0),
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun EventRow(event: ControllerEvent) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.label,
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = event.deviceName,
                color = TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = when {
                event.kind == ControllerEventKind.AXIS -> event.valueText
                event.pressed -> stringResource(R.string.controller_pressed)
                else -> stringResource(R.string.controller_released)
            },
            color = if (event.kind == ControllerEventKind.AXIS) {
                Color(0xFF8FB4E0)
            } else {
                TextPrimary
            },
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        color = TextPrimary,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

private fun kindLabel(key: String): Int = when (key) {
    InputDeviceSummary.KIND_GAMEPAD -> R.string.controller_kind_gamepad
    InputDeviceSummary.KIND_JOYSTICK -> R.string.controller_kind_joystick
    InputDeviceSummary.KIND_DPAD -> R.string.controller_kind_dpad
    InputDeviceSummary.KIND_KEYBOARD -> R.string.controller_kind_keyboard
    else -> R.string.controller_kind_other
}

private fun loadDevices(inputManager: InputManager): List<InputDeviceSummary> {
    val summaries = mutableListOf<InputDeviceSummary>()
    for (id in inputManager.getInputDeviceIds()) {
        val device: InputDevice = inputManager.getInputDevice(id) ?: continue
        if (device.isVirtual) continue
        if (!InputDeviceSummary.isInteresting(device.sources)) continue
        summaries += InputDeviceSummary.from(device.id, device.name, device.sources)
    }
    return summaries.sortedBy { it.id }
}

private class InputProbeView(context: Context) : View(context) {
    var onKeyEvent: ((KeyEvent) -> Boolean)? = null
    var onMotionEvent: ((MotionEvent) -> Boolean)? = null

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        onKeyEvent?.invoke(event) ?: super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        onKeyEvent?.invoke(event) ?: super.onKeyUp(keyCode, event)

    override fun onGenericMotionEvent(event: MotionEvent): Boolean =
        onMotionEvent?.invoke(event) ?: super.onGenericMotionEvent(event)

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus && !hasFocus()) requestFocus()
    }
}
