package com.couchretro.hub.ui.common

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.couchretro.hub.data.library.CollectionRules
import com.couchretro.hub.data.local.CollectionEntity
import com.couchretro.hub.data.local.CollectionGameEntity
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.data.metadata.GameMetadataOverrides
import com.couchretro.hub.data.metadata.effectiveDescription
import com.couchretro.hub.data.metadata.effectiveReleaseYear
import com.couchretro.hub.data.metadata.effectiveTitle
import com.couchretro.hub.data.metadata.hasMetadataOverrides
import com.couchretro.hub.data.scanner.RomFormat
import com.couchretro.hub.data.scanner.RomNameParser
import com.couchretro.hub.emulator.EmulatorId
import com.couchretro.hub.emulator.EmulatorPreferences
import com.couchretro.hub.emulator.Emulators
import com.couchretro.hub.emulator.InstalledEmulator
import com.couchretro.hub.ui.theme.Primary
import com.couchretro.hub.ui.theme.Surface
import com.couchretro.hub.ui.theme.TextPrimary
import com.couchretro.hub.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun GameDetailsDialog(
    game: GameEntity,
    installedEmulators: List<InstalledEmulator>,
    emulatorPreferences: EmulatorPreferences,
    emulatorPrefsVersion: Int,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleHidden: () -> Unit,
    onSetConsoleEmulator: (Console, EmulatorId?) -> Unit,
    onSetGameEmulator: (GameEntity, EmulatorId?) -> Unit,
    allGames: List<GameEntity> = emptyList(),
    onSelectGame: (GameEntity) -> Unit = {},
    metadataRefreshing: Boolean = false,
    onRefreshMetadata: () -> Unit = {},
    onSaveGameMetadata: (GameEntity, String, String, String) -> Boolean = { _, _, _, _ -> false },
    onSetCustomCover: (GameEntity, Uri) -> Unit = { _, _ -> },
    onRemoveCustomCover: (GameEntity) -> Unit = {},
    onResetGameMetadata: (GameEntity) -> Unit = {},
    collections: List<CollectionEntity> = emptyList(),
    collectionGames: List<CollectionGameEntity> = emptyList(),
    onToggleCollection: (CollectionEntity, GameEntity) -> Unit = { _, _ -> },
    onCreateCollection: (String, String) -> Boolean = { _, _ -> false },
    onMessage: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val console = Console.fromId(game.platform)
    val title = game.effectiveTitle
    val description = game.effectiveDescription
    val releaseYear = game.effectiveReleaseYear
    val parsedName = remember(game.fileName) { RomNameParser.parse(game.fileName) }
    val discGames = remember(game.platform, title, allGames) {
        val sameTitle = allGames.filter {
            it.platform == game.platform &&
                it.effectiveTitle.equals(title, ignoreCase = true)
        }
        if (sameTitle.size > 1 &&
            sameTitle.any { RomNameParser.parse(it.fileName).discNumber != null }
        ) {
            sameTitle.sortedBy { RomNameParser.parse(it.fileName).discNumber ?: Int.MAX_VALUE }
        } else {
            emptyList()
        }
    }
    val preferredEmulator = console?.let { Emulators.preferredFor(it) }
    val supportedInstalled = remember(console, installedEmulators, emulatorPrefsVersion) {
        console?.let { Emulators.installedForConsole(it, installedEmulators) } ?: emptyList()
    }
    val consolePreference = remember(console, emulatorPrefsVersion) {
        console?.let { emulatorPreferences.getPreferredEmulatorId(it) }
    }
    val gameOverride = remember(game.uri, emulatorPrefsVersion) {
        emulatorPreferences.getGameEmulatorOverride(game.uri)
    }
    val effectiveConsolePreference = remember(consolePreference, preferredEmulator, supportedInstalled) {
        consolePreference?.takeIf { id -> supportedInstalled.any { it.definition.id == id } }
            ?: preferredEmulator
                ?.takeIf { preferred -> supportedInstalled.any { it.definition.id == preferred.id } }
                ?.id
    }
    val resolvedDefinition = remember(gameOverride, effectiveConsolePreference, supportedInstalled) {
        gameOverride
            ?.takeIf { id -> supportedInstalled.any { it.definition.id == id } }
            ?.let { id -> supportedInstalled.first { it.definition.id == id }.definition }
            ?: effectiveConsolePreference
                ?.let { id -> supportedInstalled.firstOrNull { it.definition.id == id }?.definition }
            ?: supportedInstalled.firstOrNull()?.definition
            ?: preferredEmulator
    }
    val emulatorInstalled = resolvedDefinition != null && supportedInstalled.any { it.definition.id == resolvedDefinition.id }
    var showEmulatorPicker by remember(game.uri) { mutableStateOf(false) }
    val primaryActionFocus = remember { FocusRequester() }
    var showInfoEditor by remember(game.uri) { mutableStateOf(false) }
    var editorWasOpen by remember(game.uri) { mutableStateOf(false) }
    var titleInput by remember(game.uri) { mutableStateOf("") }
    var yearInput by remember(game.uri) { mutableStateOf("") }
    var descriptionInput by remember(game.uri) { mutableStateOf("") }
    var editError by remember(game.uri) { mutableStateOf<String?>(null) }
    var showCollections by remember(game.uri) { mutableStateOf(false) }
    var newCollectionInput by remember(game.uri) { mutableStateOf("") }
    var collectionError by remember(game.uri) { mutableStateOf<String?>(null) }
    val memberCollectionIds = remember(collectionGames, game.uri) {
        collectionGames.filter { it.gameUri == game.uri }.map { it.collectionId }.toSet()
    }
    val editInfoFocus = remember { FocusRequester() }
    val pickerUnavailable = stringResource(R.string.file_picker_unavailable)
    val invalidYearMessage = stringResource(R.string.edit_year_invalid)
    val collectionBlankError = stringResource(R.string.collections_error_blank)
    val collectionTooLongError = stringResource(
        R.string.collections_error_too_long,
        CollectionRules.MAX_NAME_LENGTH,
    )
    val collectionDuplicateError = stringResource(R.string.collections_error_duplicate)
    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onSetCustomCover(game, uri)
    }
    LaunchedEffect(showInfoEditor) {
        // Save, Done, and Reset remove the editor's buttons; bring focus back to
        // the toggle instead of letting it fall to an unrelated control.
        if (!showInfoEditor && editorWasOpen) {
            editorWasOpen = false
            withFrameNanos { }
            runCatching { editInfoFocus.requestFocus() }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        // Runs inside the dialog's own window so Play is already attached when
        // focus is requested, instead of landing on the first text button.
        LaunchedEffect(game.uri, emulatorInstalled, preferredEmulator?.id) {
            if (emulatorInstalled || preferredEmulator != null) {
                repeat(6) {
                    withFrameNanos { }
                    if (runCatching { primaryActionFocus.requestFocus() }.isSuccess) {
                        return@LaunchedEffect
                    }
                }
            }
        }
        Column(
            modifier = Modifier
                .width(720.dp)
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Surface)
                .verticalScroll(rememberScrollState())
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
                        text = title,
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
                        value = releaseYear?.toString() ?: "—",
                    )
                    InfoRow(
                        label = stringResource(R.string.game_size_label),
                        value = formatFileSize(game.fileSize),
                    )
                    InfoRow(
                        label = stringResource(R.string.game_format_label),
                        value = RomFormat.label(game.fileName),
                    )
                    InfoRow(
                        label = stringResource(R.string.game_region_label),
                        value = parsedName.region ?: "—",
                    )
                    if (parsedName.discNumber != null) {
                        InfoRow(
                            label = stringResource(R.string.game_disc_label),
                            value = if (discGames.size > 1) {
                                stringResource(
                                    R.string.game_disc_of,
                                    parsedName.discNumber,
                                    discGames.size,
                                )
                            } else {
                                stringResource(
                                    R.string.game_disc_value,
                                    parsedName.discNumber,
                                )
                            },
                        )
                    }
                    InfoRow(
                        label = stringResource(R.string.emulator_label),
                        value = resolvedDefinition?.let { definition ->
                            if (emulatorInstalled) {
                                definition.displayName
                            } else {
                                stringResource(R.string.emulator_not_installed, definition.displayName)
                            }
                        } ?: "—",
                    )
                    if (game.crc32.isNullOrBlank().not()) {
                        InfoRow(
                            label = stringResource(R.string.crc32_label),
                            value = game.crc32.orEmpty(),
                        )
                    }
                    if (game.metadataSource != null) {
                        InfoRow(
                            label = stringResource(R.string.game_metadata_label),
                            value = game.metadataSource ?: stringResource(R.string.metadata_unknown),
                        )
                    }
                    if (game.playTimeMillis > 0) {
                        InfoRow(
                            label = stringResource(R.string.play_time_label),
                            value = formatPlayTime(game.playTimeMillis),
                        )
                    }
                    game.lastPlayedAt?.let { playedAt ->
                        InfoRow(
                            label = stringResource(R.string.last_played_label),
                            value = formatLastPlayed(playedAt),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = description ?: stringResource(R.string.no_description),
                        color = TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TvTextButton(
                            text = stringResource(
                                if (metadataRefreshing) R.string.refreshing_metadata else R.string.refresh_metadata,
                            ),
                            onClick = { if (!metadataRefreshing) onRefreshMetadata() },
                        )
                        TvTextButton(
                            text = stringResource(R.string.edit_info),
                            selected = showInfoEditor,
                            modifier = Modifier.focusRequester(editInfoFocus),
                            onClick = {
                                if (!showInfoEditor) {
                                    titleInput = game.customTitle.orEmpty()
                                    yearInput = game.customReleaseYear?.toString().orEmpty()
                                    descriptionInput = game.customDescription.orEmpty()
                                    editError = null
                                    editorWasOpen = true
                                }
                                showInfoEditor = !showInfoEditor
                            },
                        )
                        TvTextButton(
                            text = if (memberCollectionIds.isNotEmpty()) {
                                stringResource(
                                    R.string.game_collections_with_count,
                                    memberCollectionIds.size,
                                )
                            } else {
                                stringResource(R.string.game_collections)
                            },
                            selected = showCollections,
                            modifier = Modifier.testTag("game-collections-toggle"),
                            onClick = {
                                showCollections = !showCollections
                                collectionError = null
                            },
                        )
                    }
                    if (discGames.size > 1) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            discGames.forEach { disc ->
                                val number = RomNameParser.parse(disc.fileName).discNumber ?: 0
                                TvTextButton(
                                    text = stringResource(R.string.game_disc_value, number),
                                    selected = disc.uri == game.uri,
                                    onClick = { onSelectGame(disc) },
                                )
                            }
                        }
                    }
                    if (console != null) {
                        Spacer(Modifier.height(12.dp))
                        TvTextButton(
                            text = if (showEmulatorPicker) "Hide emulator options" else "Emulator options",
                            onClick = { showEmulatorPicker = !showEmulatorPicker },
                        )
                    }
                }
            }

            if (showInfoEditor) {
                Spacer(Modifier.height(16.dp))
                DialogDivider()
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.edit_info_title),
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.edit_info_help),
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(10.dp))
                EditorLabel(stringResource(R.string.edit_title_label))
                TvTextField(
                    value = titleInput,
                    onValueChange = {
                        titleInput = it
                        editError = null
                    },
                    placeholder = game.displayName,
                    fieldModifier = Modifier.testTag("game-edit-title"),
                )
                Spacer(Modifier.height(10.dp))
                EditorLabel(stringResource(R.string.edit_year_label))
                TvTextField(
                    value = yearInput,
                    onValueChange = { input ->
                        yearInput = input.filter(Char::isDigit).take(4)
                        editError = null
                    },
                    placeholder = game.releaseYear?.toString()
                        ?: stringResource(R.string.edit_year_not_set),
                    fieldModifier = Modifier.testTag("game-edit-year"),
                    keyboardOptions = YearKeyboardOptions,
                )
                Spacer(Modifier.height(10.dp))
                EditorLabel(stringResource(R.string.edit_description_label))
                TvTextField(
                    value = descriptionInput,
                    onValueChange = {
                        descriptionInput = it
                        editError = null
                    },
                    placeholder = game.description ?: stringResource(R.string.no_description),
                    fieldModifier = Modifier.testTag("game-edit-description"),
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TvTextButton(
                        text = stringResource(R.string.edit_choose_cover),
                        onClick = {
                            coverPicker.launchSaf(arrayOf("image/*")) {
                                onMessage(pickerUnavailable)
                            }
                        },
                    )
                    if (!game.customCoverFile.isNullOrBlank()) {
                        TvTextButton(
                            text = stringResource(R.string.edit_remove_cover),
                            onClick = { onRemoveCustomCover(game) },
                        )
                    }
                }
                if (!game.customCoverFile.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.edit_custom_cover_in_use),
                        color = Primary,
                        fontSize = 12.sp,
                    )
                }
                Text(
                    text = stringResource(R.string.edit_cover_help),
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
                editError?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(text = message, color = Color(0xFFFFB86B), fontSize = 13.sp)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            when (
                                val result = GameMetadataOverrides.editsFromRaw(
                                    titleInput,
                                    descriptionInput,
                                    yearInput,
                                )
                            ) {
                                GameMetadataOverrides.EditResult.InvalidYear -> {
                                    editError = invalidYearMessage
                                }

                                is GameMetadataOverrides.EditResult.Valid -> {
                                    editError = null
                                    if (onSaveGameMetadata(game, titleInput, descriptionInput, yearInput)) {
                                        showInfoEditor = false
                                    }
                                }
                            }
                        },
                    ) {
                        Text(stringResource(R.string.edit_save))
                    }
                    if (game.hasMetadataOverrides) {
                        TvTextButton(
                            text = stringResource(R.string.edit_reset),
                            onClick = {
                                titleInput = ""
                                yearInput = ""
                                descriptionInput = ""
                                editError = null
                                onResetGameMetadata(game)
                            },
                        )
                    }
                    TvTextButton(
                        text = stringResource(R.string.edit_done),
                        onClick = {
                            editError = null
                            showInfoEditor = false
                        },
                    )
                }
            }

            if (showCollections) {
                Spacer(Modifier.height(16.dp))
                DialogDivider()
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.collections_title),
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.game_collections_help),
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(8.dp))
                if (collections.isEmpty()) {
                    Text(
                        text = stringResource(R.string.game_collections_none),
                        color = TextSecondary,
                        fontSize = 13.sp,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        collections.forEach { collection ->
                            val isMember = collection.id in memberCollectionIds
                            TvTextButton(
                                text = collection.name + if (isMember) " ✓" else "",
                                selected = isMember,
                                modifier = Modifier.testTag("game-collection-${collection.id}"),
                                onClick = { onToggleCollection(collection, game) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                TvTextField(
                    value = newCollectionInput,
                    onValueChange = {
                        newCollectionInput = it
                        collectionError = null
                    },
                    placeholder = stringResource(R.string.game_collections_new_placeholder),
                    fieldModifier = Modifier.testTag("game-collection-new-name"),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            when (
                                val result = CollectionRules.validateName(
                                    newCollectionInput,
                                    collections.map { it.name },
                                )
                            ) {
                                CollectionRules.NameResult.Blank -> {
                                    collectionError = collectionBlankError
                                }

                                CollectionRules.NameResult.TooLong -> {
                                    collectionError = collectionTooLongError
                                }

                                CollectionRules.NameResult.Duplicate -> {
                                    collectionError = collectionDuplicateError
                                }

                                is CollectionRules.NameResult.Valid -> {
                                    collectionError = null
                                    if (onCreateCollection(result.name, game.uri)) {
                                        newCollectionInput = ""
                                    }
                                }
                            }
                        },
                    ) {
                        Text(stringResource(R.string.game_collections_create_add))
                    }
                    TvTextButton(
                        text = stringResource(R.string.edit_done),
                        onClick = {
                            newCollectionInput = ""
                            collectionError = null
                            showCollections = false
                        },
                    )
                }
                collectionError?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(text = message, color = Color(0xFFFFB86B), fontSize = 13.sp)
                }
            }

            if (showEmulatorPicker && console != null) {
                Spacer(Modifier.height(16.dp))
                DialogDivider()
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.emulator_for_console, console.shortName),
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                if (supportedInstalled.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_emulator_for_console),
                        color = TextSecondary,
                        fontSize = 13.sp,
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        supportedInstalled.forEach { installed ->
                            TvTextButton(
                                text = installed.definition.displayName +
                                    if (installed.definition.id == preferredEmulator?.id) " (default)" else "",
                                selected = effectiveConsolePreference == installed.definition.id,
                                onClick = { onSetConsoleEmulator(console, installed.definition.id) },
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.emulator_for_game, title.take(28)),
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TvTextButton(
                            text = stringResource(R.string.use_console_setting),
                            selected = gameOverride == null,
                            onClick = { onSetGameEmulator(game, null) },
                        )
                        supportedInstalled.forEach { installed ->
                            TvTextButton(
                                text = installed.definition.displayName,
                                selected = gameOverride == installed.definition.id,
                                onClick = { onSetGameEmulator(game, installed.definition.id) },
                            )
                        }
                    }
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
                    text = stringResource(
                        if (game.hidden) R.string.unhide_game else R.string.hide_game,
                    ),
                    onClick = onToggleHidden,
                )
                Spacer(Modifier.width(8.dp))
                TvTextButton(
                    text = stringResource(R.string.close),
                    onClick = onDismiss,
                )
                Spacer(Modifier.width(8.dp))
                if (emulatorInstalled) {
                    Button(
                        onClick = onPlay,
                        modifier = Modifier.focusRequester(primaryActionFocus),
                    ) {
                        Text(stringResource(R.string.play))
                    }
                } else if (preferredEmulator != null) {
                    Button(
                        onClick = {
                            val packageName = preferredEmulator.packageNames.first()
                            val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
                            val web = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://play.google.com/store/apps/details?id=$packageName"),
                            )
                            try {
                                context.startActivity(market)
                            } catch (_: ActivityNotFoundException) {
                                runCatching { context.startActivity(web) }
                            }
                        },
                        modifier = Modifier.focusRequester(primaryActionFocus),
                    ) {
                        Text(stringResource(R.string.install_emulator, preferredEmulator.displayName))
                    }
                }
            }
        }
    }

}

@Composable
private fun EditorLabel(text: String) {
    Text(
        text = text,
        color = TextPrimary,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1_048_576 -> String.format(Locale.ROOT, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024 -> String.format(Locale.ROOT, "%.1f KB", bytes / 1_024.0)
    else -> "$bytes B"
}
