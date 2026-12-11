package com.couchretro.hub.ui.common

import android.content.ActivityNotFoundException
import androidx.activity.compose.ManagedActivityResultLauncher

/**
 * Launches a Storage Access Framework contract without crashing on TV devices
 * that ship without a system file picker.
 */
fun <I> ManagedActivityResultLauncher<I, *>.launchSaf(
    input: I,
    onUnavailable: () -> Unit,
) {
    try {
        launch(input)
    } catch (_: ActivityNotFoundException) {
        onUnavailable()
    }
}
