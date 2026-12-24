package com.couchretro.hub.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.couchretro.hub.R
import com.couchretro.hub.data.library.GameNight
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.data.metadata.effectiveDescription
import com.couchretro.hub.data.metadata.effectiveReleaseYear
import com.couchretro.hub.data.metadata.effectiveTitle
import com.couchretro.hub.ui.common.GameCover
import com.couchretro.hub.ui.common.TvTextButton
import com.couchretro.hub.ui.theme.Surface
import com.couchretro.hub.ui.theme.TextPrimary
import com.couchretro.hub.ui.theme.TextSecondary
import java.util.Locale
import kotlin.random.Random

/**
 * "Surprise me" picker for indecisive evenings. Platform chips narrow the pool,
 * one tap reveals a random visible game, and the reveal offers Play/Details.
 */
@Composable
fun GameNightDialog(
    games: List<GameEntity>,
    onDismiss: () -> Unit,
    onPlay: (GameEntity) -> Unit,
    onDetails: (GameEntity) -> Unit,
) {
    val platforms = remember(games) { GameNight.platforms(games) }
    var selectedPlatform by remember { mutableStateOf<String?>(null) }
    val effectivePlatform = selectedPlatform?.takeIf { it in platforms }
    var pickedUri by remember { mutableStateOf<String?>(null) }
    val candidates = remember(games, effectivePlatform) {
        GameNight.candidates(games, effectivePlatform)
    }
    val picked = remember(candidates, pickedUri) {
        candidates.firstOrNull { it.uri == pickedUri }
    }
    val random = remember { Random.Default }
    val pickFocus = remember { FocusRequester() }

    Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) {
            repeat(6) {
                withFrameNanos { }
                if (runCatching { pickFocus.requestFocus() }.isSuccess) return@LaunchedEffect
            }
        }
        Column(
            modifier = Modifier
                .width(560.dp)
                .heightIn(max = 500.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Surface)
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
                .testTag("game-night-dialog"),
        ) {
            Text(
                text = stringResource(R.string.game_night_title),
                color = TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.game_night_subtitle),
                color = TextSecondary,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(14.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TvTextButton(
                    text = stringResource(R.string.game_night_any_platform),
                    selected = effectivePlatform == null,
                    modifier = Modifier.testTag("game-night-platform-any"),
                    onClick = {
                        selectedPlatform = null
                        pickedUri = null
                    },
                )
                platforms.forEach { platform ->
                    TvTextButton(
                        text = Console.fromId(platform)?.displayName
                            ?: platform.uppercase(Locale.ROOT),
                        selected = effectivePlatform == platform,
                        modifier = Modifier.testTag("game-night-platform-$platform"),
                        onClick = {
                            selectedPlatform = platform
                            pickedUri = null
                        },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            if (candidates.isEmpty()) {
                Text(
                    text = stringResource(R.string.game_night_no_games),
                    color = TextSecondary,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(12.dp))
                TvTextButton(
                    text = stringResource(R.string.game_night_close),
                    modifier = Modifier.testTag("game-night-close"),
                    onClick = onDismiss,
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            pickedUri = GameNight.pick(
                                candidates = candidates,
                                random = random,
                                avoidUri = picked?.uri,
                            )?.uri
                        },
                        modifier = Modifier
                            .testTag("game-night-pick")
                            .focusRequester(pickFocus),
                    ) {
                        Text(
                            stringResource(
                                if (picked == null) {
                                    R.string.game_night_pick
                                } else {
                                    R.string.game_night_pick_another
                                },
                            ),
                        )
                    }
                    TvTextButton(
                        text = stringResource(R.string.game_night_close),
                        modifier = Modifier.testTag("game-night-close"),
                        onClick = onDismiss,
                    )
                }

                if (picked != null) {
                    Spacer(Modifier.height(16.dp))
                    Row(
                        verticalAlignment = Alignment.Top,
                    ) {
                        GameCover(
                            game = picked,
                            modifier = Modifier
                                .width(120.dp)
                                .height(170.dp),
                        )
                        Spacer(Modifier.width(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = picked.effectiveTitle,
                                color = TextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("game-night-result-title"),
                            )
                            Spacer(Modifier.height(4.dp))
                            val consoleName = Console.fromId(picked.platform)?.displayName
                                ?: picked.platform.uppercase(Locale.ROOT)
                            val year = picked.effectiveReleaseYear
                            Text(
                                text = if (year != null) "$consoleName • $year" else consoleName,
                                color = TextSecondary,
                                fontSize = 13.sp,
                            )
                            picked.effectiveDescription?.let { description ->
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = description,
                                    color = TextSecondary,
                                    fontSize = 13.sp,
                                    maxLines = 5,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = { onPlay(picked) },
                                    modifier = Modifier.testTag("game-night-play"),
                                ) {
                                    Text(stringResource(R.string.game_night_play))
                                }
                                TvTextButton(
                                    text = stringResource(R.string.game_night_details),
                                    modifier = Modifier.testTag("game-night-details"),
                                    onClick = { onDetails(picked) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
