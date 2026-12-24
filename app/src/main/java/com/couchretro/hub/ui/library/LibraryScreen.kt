package com.couchretro.hub.ui.library
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.couchretro.hub.R
import com.couchretro.hub.data.library.GameGroup
import com.couchretro.hub.data.library.GameGrouper
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.data.metadata.effectiveTitle
import com.couchretro.hub.data.metadata.hasArtwork
import com.couchretro.hub.ui.app.AppUiState
import com.couchretro.hub.ui.common.GameCard
import com.couchretro.hub.ui.common.LocalAppearance
import com.couchretro.hub.ui.common.TvTextButton
import com.couchretro.hub.ui.theme.Background
import com.couchretro.hub.ui.theme.TextPrimary
import com.couchretro.hub.ui.theme.TextSecondary

private enum class GameFilter { ALL, FAVORITES, RECENT, ARTWORK, HIDDEN }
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
    BackHandler(onBack = onBack)
    val entryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(6) {
            withFrameNanos { }
            if (runCatching { entryFocus.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }

    val consoleGames = uiState.games.filter { it.platform == console.id }
    val hiddenConsoleGames = uiState.hiddenGames.filter { it.platform == console.id }
    // The header follows the current filter so a Hidden view never claims 0 games.
    val headerGames = if (filter == GameFilter.HIDDEN) hiddenConsoleGames else consoleGames
    val query = searchQuery.trim()
    val candidates = if (filter == GameFilter.HIDDEN) hiddenConsoleGames else consoleGames
    val filteredGames = candidates.filter { game ->
        (filter != GameFilter.FAVORITES || game.favorite) &&
            (filter != GameFilter.RECENT || game.lastPlayedAt != null) &&
            (filter != GameFilter.ARTWORK || game.hasArtwork) &&
            (query.isBlank() ||
                game.effectiveTitle.contains(query, ignoreCase = true) ||
                game.displayName.contains(query, ignoreCase = true) ||
                game.fileName.contains(query, ignoreCase = true) ||
                game.platform.contains(query, ignoreCase = true))
    }
    val visibleGroups: List<GameGroup> = GameGrouper.group(filteredGames).let { groups ->
        when (sort) {
            GameSort.NAME -> groups
            GameSort.RECENTLY_ADDED -> groups.sortedByDescending { group ->
                group.games.maxOf { it.addedAt }
            }
            GameSort.RECENTLY_PLAYED -> groups.sortedByDescending { group ->
                group.games.maxOf { it.lastPlayedAt ?: 0L }
            }
            GameSort.LARGEST -> groups.sortedByDescending { group ->
                group.games.maxOf { it.fileSize }
            }
        }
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
            Button(onClick = onBack, modifier = Modifier.focusRequester(entryFocus)) { Text("Back") }
            Spacer(Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = console.displayName,
                    color = TextPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(
                        if (headerGames.size == 1) {
                            R.string.game_count_one
                        } else {
                            R.string.game_count
                        },
                        headerGames.size,
                    ),
                    color = TextSecondary,
                    fontSize = 14.sp,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            var searchFocused by remember(console.id) { mutableStateOf(false) }
            val appearance = LocalAppearance.current
            val ring = appearance.focusRing
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(Color(0xFF202A38))
                    .then(
                        when {
                            searchFocused -> Modifier.border(ring.width, ring.color)
                            appearance.highContrastFocus ->
                                Modifier.border(2.dp, ring.color.copy(alpha = 0.55f))
                            else -> Modifier
                        },
                    )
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { searchFocused = it.isFocused },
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
            FilterButton("With artwork", filter == GameFilter.ARTWORK) { filter = GameFilter.ARTWORK }
            if (hiddenConsoleGames.isNotEmpty() || filter == GameFilter.HIDDEN) {
                FilterButton("Hidden", filter == GameFilter.HIDDEN) { filter = GameFilter.HIDDEN }
            }
        }

        if (visibleGroups.isEmpty()) {
            val emptyMessage = when {
                query.isNotBlank() -> "No games match “$query”."
                filter == GameFilter.FAVORITES -> "No favorite games yet."
                filter == GameFilter.RECENT -> "No recently played games yet."
                filter == GameFilter.ARTWORK -> "No games with artwork yet."
                filter == GameFilter.HIDDEN -> "No hidden games for this console."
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
                items(visibleGroups, key = { it.key }) { group: GameGroup ->
                    GameCard(
                        game = group.primary,
                        onClick = { onGameClick(group.primary.uri) },
                        badgeText = if (group.isMultiDisc) {
                            "${group.games.size} discs"
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterButton(label: String, selected: Boolean, onClick: () -> Unit) {
    TvTextButton(text = label, selected = selected, onClick = onClick)
}
