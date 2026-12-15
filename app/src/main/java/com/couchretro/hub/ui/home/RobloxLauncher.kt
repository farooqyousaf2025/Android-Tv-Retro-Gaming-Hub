package com.couchretro.hub.ui.home

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.couchretro.hub.R
import com.couchretro.hub.data.apps.RobloxAvailability
import com.couchretro.hub.data.apps.RobloxAvailabilityResolver
import com.couchretro.hub.ui.theme.Surface
import com.couchretro.hub.ui.theme.TextPrimary
import com.couchretro.hub.ui.theme.TextSecondary

private const val ROBLOX_PACKAGE = "com.roblox.client"
private const val ROBLOX_MARKET_URI = "market://details?id=com.roblox.client"
private const val ROBLOX_PLAY_STORE_URL =
    "https://play.google.com/store/apps/details?id=com.roblox.client"

/** Opens the official Roblox app separately; gameplay remains owned by Roblox. */
@Composable
fun RobloxLauncher(onMessage: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var availability by remember(context) {
        mutableStateOf(readRobloxAvailability(context))
    }
    var showHelp by remember { mutableStateOf(false) }

    DisposableEffect(context, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                availability = readRobloxAvailability(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        availability = readRobloxAvailability(context)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Button(onClick = {
            when (availability) {
                RobloxAvailability.Launchable ->
                    launchRoblox(context) {
                        onMessage(context.getString(R.string.roblox_launch_failed))
                    }

                RobloxAvailability.InstalledNotLaunchable -> {
                    onMessage(context.getString(R.string.roblox_not_launchable_message))
                }

                RobloxAvailability.NotInstalled -> openRobloxStore(context, onMessage)
            }
        }) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .background(Color(0xFF20242D), RoundedCornerShape(8.dp))
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = "R",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.roblox_title),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(robloxActionLabel(availability)),
                        fontSize = 12.sp,
                    )
                }
            }
        }
        Text(
            text = stringResource(robloxDescription(availability)),
            color = Color(0xFF9AA4B2),
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 4.dp),
        )
        Button(onClick = { showHelp = true }) {
            Text(stringResource(R.string.roblox_help))
        }
    }

    if (showHelp) {
        RobloxHelpDialog(onDismiss = { showHelp = false })
    }
}

private fun robloxActionLabel(availability: RobloxAvailability): Int = when (availability) {
    RobloxAvailability.Launchable -> R.string.roblox_open
    RobloxAvailability.InstalledNotLaunchable -> R.string.roblox_no_launcher_entry
    RobloxAvailability.NotInstalled -> R.string.roblox_install
}

private fun robloxDescription(availability: RobloxAvailability): Int = when (availability) {
    RobloxAvailability.Launchable -> R.string.roblox_installed_description
    RobloxAvailability.InstalledNotLaunchable ->
        R.string.roblox_no_launcher_entry_description

    RobloxAvailability.NotInstalled -> R.string.roblox_not_installed_description
}

@Composable
private fun RobloxHelpDialog(onDismiss: () -> Unit) {
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(6) {
            withFrameNanos { }
            if (runCatching { closeFocus.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(680.dp)
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Surface)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
        ) {
            Text(
                text = stringResource(R.string.roblox_help),
                color = TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.roblox_help_message),
                color = TextSecondary,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = onDismiss, modifier = Modifier.focusRequester(closeFocus)) {
                Text(stringResource(R.string.close))
            }
        }
    }
}

private fun readRobloxAvailability(context: Context): RobloxAvailability {
    val packageManager = context.packageManager
    val hasPackage = try {
        packageManager.getPackageInfo(ROBLOX_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (_: RuntimeException) {
        false
    }
    val hasLaunchIntent = if (!hasPackage) {
        false
    } else {
        runCatching { packageManager.getLaunchIntentForPackage(ROBLOX_PACKAGE) }
            .getOrNull() != null
    }
    return RobloxAvailabilityResolver.resolve(hasPackage, hasLaunchIntent)
}

private fun launchRoblox(context: Context, onFailure: () -> Unit) {
    val launchIntent = runCatching {
        context.packageManager.getLaunchIntentForPackage(ROBLOX_PACKAGE)
    }.getOrNull() ?: return onFailure()
    runCatching { context.startActivity(launchIntent) }.onFailure { onFailure() }
}

private fun openRobloxStore(context: Context, onMessage: (String) -> Unit) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ROBLOX_MARKET_URI)))
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ROBLOX_PLAY_STORE_URL)))
        } catch (_: Exception) {
            onMessage(context.getString(R.string.roblox_store_unavailable))
        }
    }
}
