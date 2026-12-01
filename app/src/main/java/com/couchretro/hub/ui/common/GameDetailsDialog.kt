package com.couchretro.hub.ui.common

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.couchretro.hub.R
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.emulator.Emulators
import com.couchretro.hub.emulator.InstalledEmulator
import com.couchretro.hub.ui.theme.Surface
import com.couchretro.hub.ui.theme.TextPrimary
import com.couchretro.hub.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun GameDetailsDialog(
    game: GameEntity,
    installedEmulators: List<InstalledEmulator>,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val context = LocalContext.current
    val console = Console.fromId(game.platform)
    val preferredEmulator = console?.let { Emulators.preferredFor(it) }
    val emulatorInstalled = installedEmulators.any { it.definition.id == preferredEmulator?.id }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(660.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Surface)
                .padding(24.dp),
        ) {
            Row {
                GameCover(
                    game = game,
                    modifier = Modifier
                        .width(190.dp)
                        .height(270.dp),
                )
                Spacer(Modifier.width(24.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Top,
                ) {
                    Text(
                        text = game.displayName,
                        color = TextPrimary,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = console?.displayName ?: game.platform.uppercase(Locale.ROOT),
                        color = TextSecondary,
                        fontSize = 15.sp,
                    )
                    Spacer(Modifier.height(16.dp))
                    DialogDivider()
                    InfoRow(
                        label = stringResource(R.string.game_year_label),
                        value = game.releaseYear?.toString() ?: "—",
                    )
                    InfoRow(
                        label = stringResource(R.string.game_size_label),
                        value = formatFileSize(game.fileSize),
                    )
                    InfoRow(
                        label = stringResource(R.string.emulator_label),
                        value = preferredEmulator?.displayName ?: "—",
                    )
                    if (!game.crc32.isNullOrBlank()) {
                        InfoRow(
                            label = stringResource(R.string.crc32_label),
                            value = game.crc32,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = game.description ?: stringResource(R.string.no_description),
                        color = TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TvTextButton(
                    text = stringResource(
                        if (game.favorite) R.string.remove_favorite else R.string.favorite,
                    ),
                    onClick = onToggleFavorite,
                )
                Spacer(Modifier.width(8.dp))
                TvTextButton(
                    text = stringResource(R.string.close),
                    onClick = onDismiss,
                )
                Spacer(Modifier.width(8.dp))
                if (emulatorInstalled || preferredEmulator == null) {
                    Button(onClick = onPlay) {
                        Text(stringResource(R.string.play))
                    }
                } else {
                    Button(
                        onClick = {
                            val packageName = preferredEmulator.packageNames.first()
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("market://details?id=$packageName"),
                                    ),
                                )
                            }.onFailure { error ->
                                if (error !is ActivityNotFoundException) throw error
                            }
                        },
                    ) {
                        Text(stringResource(R.string.install_emulator, preferredEmulator.displayName))
                    }
                }
            }
        }
    }
}

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1_048_576 -> String.format(Locale.ROOT, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024 -> String.format(Locale.ROOT, "%.1f KB", bytes / 1_024.0)
    else -> "$bytes B"
}
