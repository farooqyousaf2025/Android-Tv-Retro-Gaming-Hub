package com.couchretro.hub.ui.library

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.ui.app.AppUiState
import com.couchretro.hub.ui.common.GameCard
import com.couchretro.hub.ui.common.TvTextButton
import com.couchretro.hub.ui.theme.Background
import com.couchretro.hub.ui.theme.TextPrimary
import com.couchretro.hub.ui.theme.TextSecondary

private enum class GameFilter { ALL, FAVORITES, RECENT }
private enum class GameSort(val label: String) {
    NAME("A–Z"),
    RECENTLY_ADDED("Recently added"),
    RECENTLY_PLAYED("Recently played"),
    LARGEST("Largest file"),
}

@Composable
fun LibraryScreen(
    console: Console,
    uiState: AppUiState,
    onBack: () -> Unit,
    onGameClick: (String) -> Unit,
) {
    var filter by remember(console.id) { mutableStateOf(GameFilter.ALL) }
    var sort by remember(console.id) { mutableStateOf(GameSort.NAME) }
    var searchQuery by remember(console.id) { mutableStateOf("") }

    val consoleGames = uiState.games.filter { it.platform == console.id }
    val query = searchQuery.trim()
    val filteredGames = consoleGames.filter { game ->
        (filter != GameFilter.FAVORITES || game.favorite) &&
            (filter != GameFilter.RECENT || game.lastPlayedAt != null) &&
            (query.isBlank() ||
                game.displayName.contains(query, ignoreCase = true) ||
                game.fileName.contains(query, ignoreCase = true) ||
                game.platform.contains(query, ignoreCase = true))
    }
    val visibleGames = when (sort) {
        GameSort.NAME -> filteredGames.sortedBy { it.displayName.lowercase() }
        GameSort.RECENTLY_ADDED -> filteredGames.sortedByDescending { it.addedAt }
        GameSort.RECENTLY_PLAYED -> filteredGames.sortedByDescending { it.lastPlayedAt ?: 0L }
        GameSort.LARGEST -> filteredGames.sortedByDescending { it.fileSize }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .padding(top = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(onClick = onBack) { Text("Back") }
            Spacer(Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = console.displayName,
                    color = TextPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text("${consoleGames.size} games", color = TextSecondary, fontSize = 14.sp)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(Color(0xFF202A38))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (searchQuery.isBlank()) {
                    Text("Search games by title or filename", color = TextSecondary, fontSize = 15.sp)
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = TextPrimary, fontSize = 15.sp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            TvTextButton(
                text = "Sort: ${sort.label}",
                selected = false,
                onClick = {
                    sort = when (sort) {
                        GameSort.NAME -> GameSort.RECENTLY_ADDED
                        GameSort.RECENTLY_ADDED -> GameSort.RECENTLY_PLAYED
                        GameSort.RECENTLY_PLAYED -> GameSort.LARGEST
                        GameSort.LARGEST -> GameSort.NAME
                    }
                },
            )
        }

        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterButton("All", filter == GameFilter.ALL) { filter = GameFilter.ALL }
            FilterButton("Favorites", filter == GameFilter.FAVORITES) { filter = GameFilter.FAVORITES }
            FilterButton("Recently played", filter == GameFilter.RECENT) { filter = GameFilter.RECENT }
        }

        if (visibleGames.isEmpty()) {
            val emptyMessage = when {
                query.isNotBlank() -> "No games match “$query”."
                filter == GameFilter.FAVORITES -> "No favorite games yet."
                filter == GameFilter.RECENT -> "No recently played games yet."
                else -> "No games found for this console. Scan a ROM folder to get started."
            }
            Box(
                modifier = Modifier.weight(1f).fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(emptyMessage, color = TextSecondary, fontSize = 18.sp)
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
                    GameCard(game = game, onClick = { onGameClick(game.uri) })
                }
            }
        }
    }
}

@Composable
private fun FilterButton(label: String, selected: Boolean, onClick: () -> Unit) {
    TvTextButton(text = label, selected = selected, onClick = onClick)
}
