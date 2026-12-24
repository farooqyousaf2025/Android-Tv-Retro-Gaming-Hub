package com.couchretro.hub.ui.home

import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.couchretro.hub.data.local.CollectionEntity
import com.couchretro.hub.data.local.CollectionGameEntity
import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.emulator.EmulatorPreferences
import com.couchretro.hub.emulator.Emulators
import com.couchretro.hub.emulator.InstalledEmulator
import com.couchretro.hub.ui.common.GameDetailsDialog
import com.couchretro.hub.ui.theme.CouchRetroTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GameInfoEditorTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val baseGame = GameEntity(
        uri = "content://couchretro-test/games/sample.nes",
        sourceTreeUri = "content://couchretro-test",
        relativePath = "sample.nes",
        fileName = "sample.nes",
        displayName = "Scanned Title",
        platform = "nes",
        fileSize = 1024L,
        lastModified = 1L,
        crc32 = null,
        coverUrl = null,
        description = "Scanned description",
        releaseYear = 1985,
        lastPlayedAt = null,
        metadataUpdatedAt = null,
    )

    private fun setDialog(
        game: GameEntity,
        onSave: (GameEntity, String, String, String) -> Boolean = { _, _, _, _ -> false },
        onSetCover: (GameEntity, Uri) -> Unit = { _, _ -> },
        onRemoveCover: (GameEntity) -> Unit = {},
        onReset: (GameEntity) -> Unit = {},
        collections: List<CollectionEntity> = emptyList(),
        collectionGames: List<CollectionGameEntity> = emptyList(),
        onToggleCollection: (CollectionEntity, GameEntity) -> Unit = { _, _ -> },
        onCreateCollection: (String, String) -> Boolean = { _, _ -> false },
    ) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = EmulatorPreferences(context).apply {
            setPreferredEmulatorId(Console.NES, null)
            setGameEmulatorOverride(game.uri, null)
        }
        composeRule.setContent {
            CouchRetroTheme {
                GameDetailsDialog(
                    game = game,
                    installedEmulators = listOf(
                        InstalledEmulator(Emulators.retroArch, Emulators.retroArch.packageNames.first()),
                    ),
                    emulatorPreferences = preferences,
                    emulatorPrefsVersion = 0,
                    onDismiss = {},
                    onPlay = {},
                    onToggleFavorite = {},
                    onToggleHidden = {},
                    onSetConsoleEmulator = { _, _ -> },
                    onSetGameEmulator = { _, _ -> },
                    onSaveGameMetadata = onSave,
                    onSetCustomCover = onSetCover,
                    onRemoveCustomCover = onRemoveCover,
                    onResetGameMetadata = onReset,
                    collections = collections,
                    collectionGames = collectionGames,
                    onToggleCollection = onToggleCollection,
                    onCreateCollection = onCreateCollection,
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun outOfRangeYearShowsInlineErrorAndKeepsEditorOpen() {
        val saves = mutableListOf<String>()
        setDialog(
            game = baseGame,
            onSave = { _, _, _, year ->
                saves += year
                true
            },
        )

        composeRule.onNodeWithText("Edit info").performClick()
        composeRule.onNodeWithText("Edit game info").assertExists()
        composeRule.onNodeWithTag("game-edit-year").performTextReplacement("1800")
        composeRule.onNodeWithText("Save changes").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)

        composeRule.onNodeWithText("Enter a year from 1970 to 2100, or leave it blank.")
            .assertExists()
        composeRule.onNodeWithText("Edit game info").assertExists()
        assertTrue(saves.isEmpty())
    }

    @Test
    fun savingEditedFieldsPassesThemOnAndCollapsesTheEditor() {
        var saved: Triple<String, String, String>? = null
        setDialog(
            game = baseGame,
            onSave = { _, title, description, year ->
                saved = Triple(title, description, year)
                true
            },
        )

        composeRule.onNodeWithText("Edit info").performClick()
        composeRule.onNodeWithTag("game-edit-title").performTextReplacement("My Custom Title")
        composeRule.onNodeWithTag("game-edit-year").performTextReplacement("1994")
        composeRule.onNodeWithTag("game-edit-description").performTextReplacement("My notes")
        composeRule.onNodeWithText("Save changes").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)

        composeRule.runOnIdle {
            assertEquals(Triple("My Custom Title", "My notes", "1994"), saved)
        }
        composeRule.onNodeWithText("Edit game info").assertDoesNotExist()
    }

    @Test
    fun existingOverridesArePrefilledAndCanBeResetOrHaveCoverRemoved() {
        val edited = baseGame.copy(
            customTitle = "Edited Title",
            customDescription = "Edited description",
            customReleaseYear = 1994,
            customCoverFile = "0123456789abcdef-1.cover",
        )
        var resetCalled = false
        var coverRemoved = false
        setDialog(
            game = edited,
            onRemoveCover = { coverRemoved = true },
            onReset = { resetCalled = true },
        )

        composeRule.onNodeWithText("Edit info").performClick()
        composeRule.onNodeWithTag("game-edit-title").assertTextEquals("Edited Title")
        composeRule.onNodeWithTag("game-edit-year").assertTextEquals("1994")
        composeRule.onNodeWithTag("game-edit-description").assertTextEquals("Edited description")
        composeRule.onNodeWithText("Custom cover in use").assertExists()

        composeRule.onNodeWithText("Remove custom cover").performScrollTo().performClick()
        composeRule.runOnIdle { assertTrue(coverRemoved) }

        composeRule.onNodeWithText("Reset to scanned info").performScrollTo().performClick()
        composeRule.runOnIdle { assertTrue(resetCalled) }
        composeRule.onNodeWithTag("game-edit-title").assertTextEquals("")
        composeRule.onNodeWithTag("game-edit-year").assertTextEquals("")
        composeRule.onNodeWithTag("game-edit-description").assertTextEquals("")
    }

    @Test
    fun gamesWithoutOverridesDoNotOfferResetOrRemoveCover() {
        setDialog(game = baseGame)

        composeRule.onNodeWithText("Edit info").performClick()
        composeRule.onNodeWithText("Reset to scanned info").assertDoesNotExist()
        composeRule.onNodeWithText("Remove custom cover").assertDoesNotExist()
        composeRule.onNodeWithTag("game-edit-title").assertTextEquals("")
        composeRule.onNodeWithText("Done").performScrollTo().performClick()
        composeRule.onNodeWithText("Edit game info").assertDoesNotExist()
        composeRule.onNodeWithText("Edit info").assertExists()
    }

    @Test
    fun collectionsEditorTogglesMembershipAndCreatesACollection() {
        val rpg = CollectionEntity(id = 1, name = "RPG", sortOrder = 0)
        val backlog = CollectionEntity(id = 2, name = "Backlog", sortOrder = 1)
        val toggled = mutableListOf<String>()
        val created = mutableListOf<Pair<String, String>>()
        setDialog(
            game = baseGame,
            collections = listOf(rpg, backlog),
            collectionGames = listOf(
                CollectionGameEntity(collectionId = 1, gameUri = baseGame.uri, position = 0),
            ),
            onToggleCollection = { collection, _ -> toggled += collection.name },
            onCreateCollection = { name, gameUri ->
                created += name to gameUri
                true
            },
        )

        composeRule.onNodeWithTag("game-collections-toggle")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("Choose collections for this game, or create a new one.")
            .assertExists()
        composeRule.onNodeWithText("RPG ✓").assertExists()

        composeRule.onNodeWithTag("game-collection-2")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("game-collection-1")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle { assertEquals(listOf("Backlog", "RPG"), toggled) }

        composeRule.onNodeWithTag("game-collection-new-name")
            .performScrollTo()
            .performTextReplacement("Co-op")
        composeRule.onNodeWithText("Create & add")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle {
            assertEquals(listOf("Co-op" to baseGame.uri), created)
        }
        composeRule.onNodeWithTag("game-collection-new-name").assertTextEquals("")
    }

    @Test
    fun duplicateCollectionNameShowsInlineErrorInDetails() {
        val rpg = CollectionEntity(id = 1, name = "RPG", sortOrder = 0)
        var createCalled = false
        setDialog(
            game = baseGame,
            collections = listOf(rpg),
            onCreateCollection = { _, _ ->
                createCalled = true
                true
            },
        )

        composeRule.onNodeWithTag("game-collections-toggle")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("game-collection-new-name")
            .performScrollTo()
            .performTextReplacement("rpg")
        composeRule.onNodeWithText("Create & add")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)

        composeRule.onNodeWithText("A collection with that name already exists.").assertExists()
        assertTrue(!createCalled)
    }
}
