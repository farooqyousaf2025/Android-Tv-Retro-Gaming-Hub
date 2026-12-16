package com.couchretro.hub.ui.search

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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.couchretro.hub.data.library.GameGrouper
import com.couchretro.hub.data.library.GameSearch
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.ui.common.GameCard
import com.couchretro.hub.ui.common.LocalAppearance
import com.couchretro.hub.ui.common.TvTextButton
import com.couchretro.hub.ui.theme.Background
import com.couchretro.hub.ui.theme.TextPrimary
import com.couchretro.hub.ui.theme.TextSecondary

/**
 * Searches the whole library at once, across every console. Multi-disc sets
 * collapse into one result so a single game is never listed twice. The same
 * screen can reveal hidden games, which is the only way back if every game in
 * a console was hidden.
 */
@Composable
fun SearchScreen(
    games: List<GameEntity>,
    hiddenGames: List<GameEntity>,
    onBack: () -> Unit,
    onGameClick: (String) -> Unit,
) {
    BackHandler(onBack = onBack)
    var query by remember { mutableStateOf("") }
    var showHidden by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val firstResultFocus = remember { FocusRequester() }
    val appearance = LocalAppearance.current
    val ring = appearance.focusRing

    val source = if (showHidden) hiddenGames else games
    val matches = remember(source, query, showHidden) {
        when {
            query.isNotBlank() -> GameSearch.search(source, query, includeHidden = showHidden)
            showHidden -> source
            else -> emptyList()
        }
    }
    val groups = remember(matches) { GameGrouper.group(matches, sortByTitle = false) }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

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
                    text = if (showHidden) "Hidden games" else "Search",
                    color = TextPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (showHidden) {
                        "Unhide a game from its details screen"
                    } else {
                        "Every console, one search"
                    },
                    color = TextSecondary,
                    fontSize = 14.sp,
                )
            }
            TvTextButton(
                text = if (showHidden) "Showing hidden" else "Show hidden",
                selected = showHidden,
                onClick = { showHidden = !showHidden },
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp)
                .background(Color(0xFF202A38))
                .border(ring.width, ring.color, RoundedCornerShape(8.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            if (query.isBlank()) {
                Text(
                    text = "Type a title, filename, or console",
                    color = TextSecondary,
                    fontSize = 15.sp,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = TextPrimary, fontSize = 15.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { event ->
                        // BasicTextField uses arrow keys for the caret, which
                        // would trap D-pad focus on the field. Send Down to the
                        // results instead so a remote can reach them.
                        if (event.type == KeyEventType.KeyDown &&
                            event.key == Key.DirectionDown &&
                            groups.isNotEmpty()
                        ) {
                            firstResultFocus.requestFocus()
                            true
                        } else {
                            false
                        }
                    },
            )
        }

        when {
            query.isBlank() && !showHidden -> CenteredHint(
                "Search your library by title, filename, or console name.",
            )
            groups.isEmpty() && showHidden && query.isBlank() -> CenteredHint(
                "No hidden games. Use Hide game in a game's details screen to move it here.",
            )
            groups.isEmpty() -> CenteredHint("No games match “${query.trim()}”.")
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 168.dp),
                contentPadding = PaddingValues(24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.weight(1f),
            ) {
                itemsIndexed(groups, key = { _, group -> group.key }) { index, group ->
                    GameCard(
                        game = group.primary,
                        onClick = { onGameClick(group.primary.uri) },
                        badgeText = if (group.isMultiDisc) {
                            "${group.games.size} discs"
                        } else {
                            null
                        },
                        modifier = if (index == 0) {
                            Modifier.focusRequester(firstResultFocus)
                        } else {
                            Modifier
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CenteredHint(message: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(message, color = TextSecondary, fontSize = 18.sp)
    }
}
