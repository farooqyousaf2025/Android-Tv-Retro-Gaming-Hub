package com.couchretro.hub.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.couchretro.hub.R
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.ui.app.AppUiState
import com.couchretro.hub.ui.common.GameCard
import com.couchretro.hub.ui.common.TvTextButton
import com.couchretro.hub.ui.theme.Background
import com.couchretro.hub.ui.theme.Primary
import com.couchretro.hub.ui.theme.TextPrimary
import com.couchretro.hub.ui.theme.TextSecondary

private enum class GameFilter {
    ALL,
    FAVORITES,
    RECENT,
}

@Composable
fun LibraryScreen(
    console: Console,
    uiState: AppUiState,
    onBack: () -> Unit,
    onGameClick: (String) -> Unit,
) {
    var filter by remember(console.id) { mutableStateOf(GameFilter.ALL) }
    val consoleGames = uiState.games.filter { it.platform == console.id }
    val visibleGames = when (filter) {
        GameFilter.ALL -> consoleGames
        GameFilter.FAVORITES -> consoleGames.filter { it.favorite }
        GameFilter.RECENT -> consoleGames.sortedByDescending { it.lastPlayedAt ?: 0 }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .padding(top = 20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(onClick = onBack) {
                Text(stringResource(R.string.back))
            }
            Spacer(Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = console.displayName,
                    color = TextPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${consoleGames.size} games",
                    color = TextSecondary,
                    fontSize = 14.sp,
                )
            }
        }

        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterButton(
                label = stringResource(R.string.all_games),
                selected = filter == GameFilter.ALL,
                onClick = { filter = GameFilter.ALL },
            )
            FilterButton(
                label = stringResource(R.string.favorites),
                selected = filter == GameFilter.FAVORITES,
                onClick = { filter = GameFilter.FAVORITES },
            )
            FilterButton(
                label = stringResource(R.string.recently_played),
                selected = filter == GameFilter.RECENT,
                onClick = { filter = GameFilter.RECENT },
            )
        }

        if (visibleGames.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.no_games_console),
                    color = TextSecondary,
                    fontSize = 18.sp,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 168.dp),
                contentPadding = PaddingValues(24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(visibleGames, key = { it.uri }) { game: GameEntity ->
                    GameCard(
                        game = game,
                        onClick = { onGameClick(game.uri) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    TvTextButton(
        text = label,
        selected = selected,
        onClick = onClick,
    )
}
