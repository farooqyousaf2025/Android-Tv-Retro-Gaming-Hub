package com.couchretro.hub.ui.collections

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.couchretro.hub.R
import com.couchretro.hub.data.library.CollectionOrganizer
import com.couchretro.hub.data.library.CollectionRules
import com.couchretro.hub.data.local.CollectionEntity
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.data.metadata.effectiveTitle
import com.couchretro.hub.ui.app.AppUiState
import com.couchretro.hub.ui.common.GameCover
import com.couchretro.hub.ui.common.LocalAppearance
import com.couchretro.hub.ui.common.TvTextButton
import com.couchretro.hub.ui.common.TvTextField
import com.couchretro.hub.ui.theme.Background
import com.couchretro.hub.ui.theme.Primary
import com.couchretro.hub.ui.theme.Surface
import com.couchretro.hub.ui.theme.TextPrimary
import com.couchretro.hub.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun CollectionsScreen(
    uiState: AppUiState,
    initialCollectionId: Long? = null,
    onBack: () -> Unit,
    onGameClick: (String) -> Unit,
    onCreateCollection: (String) -> Boolean,
    onRenameCollection: (CollectionEntity, String) -> Boolean,
    onDeleteCollection: (CollectionEntity) -> Unit,
    onSetCollectionPinned: (CollectionEntity, Boolean) -> Unit,
    onMoveCollection: (CollectionEntity, Int) -> Unit,
    onRemoveGameFromCollection: (CollectionEntity, GameEntity) -> Unit,
    onMoveGameInCollection: (CollectionEntity, String, Int) -> Unit,
) {
    BackHandler(onBack = onBack)
    val entryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(6) {
            withFrameNanos { }
            if (runCatching { entryFocus.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }

    var selectedId by rememberSaveable { mutableStateOf(initialCollectionId ?: -1L) }
    val selected = uiState.collections.firstOrNull { it.id == selectedId }
        ?: uiState.collections.firstOrNull()
    LaunchedEffect(uiState.collections.map { it.id }) {
        if (selectedId != -1L && uiState.collections.none { it.id == selectedId }) {
            selectedId = uiState.collections.firstOrNull()?.id ?: -1L
        } else if (selectedId == -1L && selected != null) {
            selectedId = selected.id
        }
    }

    var showNewCollection by remember { mutableStateOf(false) }
    var newCollectionName by remember { mutableStateOf("") }
    var newCollectionError by remember { mutableStateOf<String?>(null) }
    var renamingId by remember { mutableStateOf<Long?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var renameError by remember { mutableStateOf<String?>(null) }
    var confirmDeleteId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(selected?.id) {
        renamingId = null
        renameError = null
        confirmDeleteId = null
    }

    val blankError = stringResource(R.string.collections_error_blank)
    val tooLongError = stringResource(
        R.string.collections_error_too_long,
        CollectionRules.MAX_NAME_LENGTH,
    )
    val duplicateError = stringResource(R.string.collections_error_duplicate)
    fun errorFor(result: CollectionRules.NameResult): String? = when (result) {
        CollectionRules.NameResult.Blank -> blankError
        CollectionRules.NameResult.TooLong -> tooLongError
        CollectionRules.NameResult.Duplicate -> duplicateError
        is CollectionRules.NameResult.Valid -> null
    }

    val allGames = remember(uiState.games, uiState.hiddenGames) {
        uiState.games + uiState.hiddenGames
    }
    val gamesByCollection = remember(uiState.collectionGames, allGames) {
        CollectionOrganizer.gamesByCollection(
            memberships = uiState.collectionGames,
            games = allGames,
            visibleOnly = false,
        )
    }
    val selectedGames = remember(selected?.id, uiState.collectionGames, allGames) {
        selected?.let { collection ->
            CollectionOrganizer.orderedGames(
                collectionId = collection.id,
                memberships = uiState.collectionGames,
                games = allGames,
            )
        }.orEmpty()
    }
    val selectedIndex = uiState.collections.indexOfFirst { it.id == selected?.id }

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
            Button(onClick = onBack, modifier = Modifier.focusRequester(entryFocus)) {
                Text(stringResource(R.string.back))
            }
            Spacer(Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.collections_title),
                    color = TextPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.collections_manage_hint),
                    color = TextSecondary,
                    fontSize = 14.sp,
                )
            }
            Button(
                onClick = {
                    showNewCollection = !showNewCollection
                    newCollectionError = null
                },
            ) {
                Text(stringResource(R.string.collections_new))
            }
        }

        if (showNewCollection) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Surface)
                    .padding(16.dp),
            ) {
                Box(Modifier.width(460.dp)) {
                    TvTextField(
                        value = newCollectionName,
                        onValueChange = {
                            newCollectionName = it
                            newCollectionError = null
                        },
                        placeholder = stringResource(R.string.collections_name_placeholder),
                        fieldModifier = Modifier.testTag("collection-new-name"),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            when (
                                val result = CollectionRules.validateName(
                                    newCollectionName,
                                    uiState.collections.map { it.name },
                                )
                            ) {
                                is CollectionRules.NameResult.Valid -> {
                                    newCollectionError = null
                                    if (onCreateCollection(result.name)) {
                                        newCollectionName = ""
                                        showNewCollection = false
                                    }
                                }

                                else -> newCollectionError = errorFor(result)
                            }
                        },
                    ) {
                        Text(stringResource(R.string.collections_create))
                    }
                    TvTextButton(
                        text = stringResource(R.string.cancel),
                        onClick = {
                            newCollectionName = ""
                            newCollectionError = null
                            showNewCollection = false
                        },
                    )
                }
                newCollectionError?.let { error ->
                    Spacer(Modifier.height(8.dp))
                    Text(text = error, color = Color(0xFFFFB86B), fontSize = 13.sp)
                }
            }
        }

        if (uiState.collections.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(560.dp),
                ) {
                    Text(
                        text = stringResource(R.string.collections_empty_title),
                        color = TextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.collections_empty_body),
                        color = TextSecondary,
                        fontSize = 15.sp,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 12.dp),
            ) {
                LazyColumn(
                    modifier = Modifier.width(300.dp).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(uiState.collections, key = { it.id }) { collection ->
                        CollectionListItem(
                            collection = collection,
                            gameCount = gamesByCollection[collection.id]?.size ?: 0,
                            selected = collection.id == selected?.id,
                            onClick = { selectedId = collection.id },
                            modifier = Modifier.testTag("collection-item-${collection.id}"),
                        )
                    }
                }
                Spacer(Modifier.width(20.dp))
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (selected == null) {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(R.string.collections_select_title),
                                color = TextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.collections_select_body),
                                color = TextSecondary,
                                fontSize = 14.sp,
                            )
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = selected.name,
                                color = TextPrimary,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(
                                    if (selectedGames.size == 1) {
                                        R.string.collections_game_count_one
                                    } else {
                                        R.string.collections_game_count
                                    },
                                    selectedGames.size,
                                ) + if (selected.pinned) {
                                    " • " + stringResource(R.string.collections_pinned)
                                } else {
                                    ""
                                },
                                color = TextSecondary,
                                fontSize = 13.sp,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TvTextButton(
                                    text = stringResource(
                                        if (selected.pinned) {
                                            R.string.collections_unpin
                                        } else {
                                            R.string.collections_pin
                                        },
                                    ),
                                    selected = selected.pinned,
                                    onClick = {
                                        onSetCollectionPinned(selected, !selected.pinned)
                                    },
                                )
                                TvTextButton(
                                    text = stringResource(R.string.collections_rename),
                                    onClick = {
                                        renamingId = selected.id
                                        renameInput = selected.name
                                        renameError = null
                                        confirmDeleteId = null
                                    },
                                )
                                if (selectedIndex > 0) {
                                    TvTextButton(
                                        text = stringResource(R.string.collections_move_up),
                                        modifier = Modifier.testTag("collection-move-up"),
                                        onClick = { onMoveCollection(selected, -1) },
                                    )
                                }
                                if (selectedIndex in 0 until uiState.collections.lastIndex) {
                                    TvTextButton(
                                        text = stringResource(R.string.collections_move_down),
                                        modifier = Modifier.testTag("collection-move-down"),
                                        onClick = { onMoveCollection(selected, 1) },
                                    )
                                }
                                TvTextButton(
                                    text = stringResource(R.string.collections_delete),
                                    onClick = {
                                        confirmDeleteId = selected.id
                                        renamingId = null
                                        renameError = null
                                    },
                                )
                            }

                            if (renamingId == selected.id) {
                                Spacer(Modifier.height(8.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Surface)
                                        .padding(14.dp),
                                ) {
                                    Box(Modifier.width(460.dp)) {
                                        TvTextField(
                                            value = renameInput,
                                            onValueChange = {
                                                renameInput = it
                                                renameError = null
                                            },
                                            placeholder = selected.name,
                                            fieldModifier = Modifier.testTag("collection-rename-name"),
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Button(
                                            onClick = {
                                                when (
                                                    val result = CollectionRules.validateName(
                                                        renameInput,
                                                        uiState.collections.map { it.name },
                                                        currentName = selected.name,
                                                    )
                                                ) {
                                                    is CollectionRules.NameResult.Valid -> {
                                                        renameError = null
                                                        if (onRenameCollection(selected, result.name)) {
                                                            renamingId = null
                                                        }
                                                    }

                                                    else -> renameError = errorFor(result)
                                                }
                                            },
                                        ) {
                                            Text(stringResource(R.string.collections_save_name))
                                        }
                                        TvTextButton(
                                            text = stringResource(R.string.cancel),
                                            onClick = {
                                                renamingId = null
                                                renameError = null
                                            },
                                        )
                                    }
                                    renameError?.let { error ->
                                        Spacer(Modifier.height(8.dp))
                                        Text(text = error, color = Color(0xFFFFB86B), fontSize = 13.sp)
                                    }
                                }
                            }

                            if (confirmDeleteId == selected.id) {
                                Spacer(Modifier.height(8.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Surface)
                                        .padding(14.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.collections_delete_confirm_help),
                                        color = TextSecondary,
                                        fontSize = 13.sp,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Button(
                                            onClick = {
                                                confirmDeleteId = null
                                                onDeleteCollection(selected)
                                            },
                                        ) {
                                            Text(stringResource(R.string.collections_confirm_delete))
                                        }
                                        TvTextButton(
                                            text = stringResource(R.string.cancel),
                                            onClick = { confirmDeleteId = null },
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            if (selectedGames.isEmpty()) {
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.collections_no_games),
                                        color = TextSecondary,
                                        fontSize = 15.sp,
                                        modifier = Modifier.width(440.dp),
                                    )
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
                                ) {
                                    itemsIndexed(
                                        selectedGames,
                                        key = { _, game -> game.uri },
                                    ) { index, game ->
                                        CollectionGameRow(
                                            game = game,
                                            canMoveUp = index > 0,
                                            canMoveDown = index < selectedGames.lastIndex,
                                            onMoveUp = {
                                                onMoveGameInCollection(selected, game.uri, -1)
                                            },
                                            onMoveDown = {
                                                onMoveGameInCollection(selected, game.uri, 1)
                                            },
                                            onDetails = { onGameClick(game.uri) },
                                            onRemove = {
                                                onRemoveGameFromCollection(selected, game)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionListItem(
    collection: CollectionEntity,
    gameCount: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val appearance = LocalAppearance.current
    val ring = appearance.focusRing
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) Primary.copy(alpha = 0.14f) else Color(0xFF1A2030))
            .then(
                when {
                    focused -> Modifier.border(ring.width, ring.color, shape)
                    selected -> Modifier.border(1.dp, Primary.copy(alpha = 0.7f), shape)
                    else -> Modifier
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = collection.name,
                color = if (selected) Primary else TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    if (gameCount == 1) R.string.collections_game_count_one else R.string.collections_game_count,
                    gameCount,
                ),
                color = TextSecondary,
                fontSize = 12.sp,
            )
        }
        if (collection.pinned) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.collections_pinned),
                color = Primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun CollectionGameRow(
    game: GameEntity,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDetails: () -> Unit,
    onRemove: () -> Unit,
) {
    val console = Console.fromId(game.platform)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1A2030))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GameCover(
            game = game,
            modifier = Modifier.width(58.dp).height(82.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = game.effectiveTitle,
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = console?.displayName ?: game.platform.uppercase(Locale.ROOT),
                color = TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (canMoveUp) {
            TvTextButton(
                text = stringResource(R.string.collections_move_up),
                modifier = Modifier.testTag("collection-game-up-${game.uri}"),
                onClick = onMoveUp,
            )
        }
        if (canMoveDown) {
            TvTextButton(
                text = stringResource(R.string.collections_move_down),
                modifier = Modifier.testTag("collection-game-down-${game.uri}"),
                onClick = onMoveDown,
            )
        }
        TvTextButton(
            text = stringResource(R.string.collections_details),
            modifier = Modifier.testTag("collection-game-details-${game.uri}"),
            onClick = onDetails,
        )
        TvTextButton(
            text = stringResource(R.string.collections_remove_game),
            modifier = Modifier.testTag("collection-game-remove-${game.uri}"),
            onClick = onRemove,
        )
    }
}
