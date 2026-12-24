package com.couchretro.hub.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.couchretro.hub.R
import com.couchretro.hub.data.covers.CustomCoverFiles
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.data.metadata.effectiveTitle
import com.couchretro.hub.ui.theme.TextPrimary
import com.couchretro.hub.ui.theme.TextSecondary
import java.io.File

@Composable
fun GameCover(
    game: GameEntity,
    modifier: Modifier = Modifier,
    showTitle: Boolean = false,
) {
    val console = Console.fromId(game.platform)
    val accent = console?.let { Color(it.accentColor) } ?: Color(0xFF6C7A89)
    val shape = RoundedCornerShape(12.dp)
    val context = LocalContext.current
    val title = game.effectiveTitle
    // A user-chosen cover lives in private storage and wins over scraped artwork.
    val customCover = remember(game.customCoverFile) {
        game.customCoverFile
            ?.takeIf(CustomCoverFiles::isSafeName)
            ?.let { File(File(context.filesDir, CustomCoverFiles.DIRECTORY), it) }
            ?.takeIf { it.isFile }
    }
    val scrapedCoverUrl = game.coverUrl?.takeIf { it.isNotBlank() }
    var customCoverFailed by remember(customCover) { mutableStateOf(false) }
    var scrapedCoverFailed by remember(scrapedCoverUrl) { mutableStateOf(false) }
    val coverModel: Any? = when {
        customCover != null && !customCoverFailed -> customCover
        scrapedCoverUrl != null && !scrapedCoverFailed -> scrapedCoverUrl
        else -> null
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.75f), Color(0xFF171B24)),
                ),
            ),
    ) {
        if (coverModel != null) {
            AsyncImage(
                model = coverModel,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onError = {
                    // Fall back to scraped art, then to the console tile.
                    if (coverModel is File) customCoverFailed = true else scrapedCoverFailed = true
                },
            )
        }
        if (coverModel == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = console?.shortName ?: "ROM",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = title,
                    color = Color.White.copy(alpha = 0.82f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (showTitle) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)),
                        ),
                    ),
            )
            Text(
                text = title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
            )
        }
    }
}

@Composable
fun GameCard(
    game: GameEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val appearance = LocalAppearance.current
    val ring = appearance.focusRing
    val scale by animateFloatAsState(
        targetValue = if (focused && !appearance.reduceMotion) 1.06f else 1f,
        animationSpec = if (appearance.reduceMotion) snap() else tween(durationMillis = 150),
        label = "gameCardScale",
    )

    Box(
        modifier = modifier
            .width(168.dp)
            .height(238.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .then(
                if (focused) {
                    Modifier.border(ring.width, ring.color, RoundedCornerShape(12.dp))
                } else {
                    Modifier
                },
            ),
    ) {
        GameCover(
            game = game,
            showTitle = true,
            modifier = Modifier.fillMaxSize(),
        )
        if (badgeText != null) {
            Text(
                text = badgeText,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
fun ConsoleCard(
    console: Console,
    gameCount: Int,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val appearance = LocalAppearance.current
    val ring = appearance.focusRing
    val scale by animateFloatAsState(
        targetValue = if (focused && !appearance.reduceMotion) 1.05f else 1f,
        animationSpec = if (appearance.reduceMotion) snap() else tween(durationMillis = 150),
        label = "consoleCardScale",
    )
    val accent = Color(console.accentColor)

    Box(
        modifier = modifier
            .width(250.dp)
            .height(142.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.85f), Color(0xFF171B24)),
                ),
            )
            .then(
                if (focused) {
                    Modifier.border(ring.width, ring.color, RoundedCornerShape(16.dp))
                } else {
                    Modifier
                },
            )
            .onFocusChanged { focusState ->
                if (focusState.isFocused) onFocused()
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(18.dp),
    ) {
        Text(
            text = console.shortName,
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = console.displayName,
            color = Color.White.copy(alpha = 0.82f),
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart),
        )
        Text(
            text = stringResource(
                if (gameCount == 1) R.string.game_count_one else R.string.game_count,
                gameCount,
            ),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.TopEnd),
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        color = TextPrimary,
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(start = 24.dp, top = 18.dp, bottom = 10.dp),
    )
}

@Composable
fun MessageBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF26304A))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.close),
            color = TextSecondary,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onDismiss)
                .padding(8.dp),
        )
    }
}

@Composable
fun EmptyLibrary(
    onAddGames: () -> Unit,
    onScanDevice: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(48.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.no_games_title),
            color = TextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.no_games_body),
            color = TextSecondary,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(620.dp),
        )
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val addGamesModifier = focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier
            Button(onClick = onAddGames, modifier = addGamesModifier) {
                Text(stringResource(R.string.add_games))
            }
            Button(onClick = onScanDevice) {
                Text(stringResource(R.string.scan_device))
            }
        }
    }
}
