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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.couchretro.hub.R

private const val ROBLOX_PACKAGE = "com.roblox.client"
private const val ROBLOX_MARKET_URI = "market://details?id=com.roblox.client"
private const val ROBLOX_PLAY_STORE_URL =
    "https://play.google.com/store/apps/details?id=com.roblox.client"

/**
 * Opens the official Roblox Android app when available, otherwise opens its
 * Google Play listing. Roblox remains a separate application and owns gameplay.
 */
@Composable
fun RobloxLauncher(
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isInstalled by remember(context) {
        mutableStateOf(isRobloxInstalled(context))
    }

    DisposableEffect(context, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isInstalled = isRobloxInstalled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        isInstalled = isRobloxInstalled(context)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Button(
            onClick = {
                val launchIntent = context.packageManager
                    .getLaunchIntentForPackage(ROBLOX_PACKAGE)

                when {
                    launchIntent != null -> {
                        runCatching { context.startActivity(launchIntent) }
                            .onFailure {
                                onMessage(context.getString(R.string.roblox_launch_failed))
                            }
                    }

                    isInstalled -> {
                        onMessage(context.getString(R.string.roblox_launch_failed))
                    }

                    else -> openRobloxStore(context, onMessage)
                }
            },
        ) {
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
                        text = stringResource(
                            if (isInstalled) R.string.roblox_open else R.string.roblox_install,
                        ),
                        fontSize = 12.sp,
                    )
                }
            }
        }

        Text(
            text = stringResource(
                if (isInstalled) {
                    R.string.roblox_installed_description
                } else {
                    R.string.roblox_not_installed_description
                },
            ),
            color = Color(0xFF9AA4B2),
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

private fun isRobloxInstalled(context: Context): Boolean =
    try {
        context.packageManager.getPackageInfo(ROBLOX_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (_: RuntimeException) {
        false
    }

private fun openRobloxStore(
    context: Context,
    onMessage: (String) -> Unit,
) {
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
