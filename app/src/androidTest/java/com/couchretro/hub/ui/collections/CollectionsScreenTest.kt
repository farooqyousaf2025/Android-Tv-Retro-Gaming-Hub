package com.couchretro.hub.ui.collections

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.couchretro.hub.data.local.CollectionEntity
import com.couchretro.hub.data.local.CollectionGameEntity
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.ui.app.AppUiState
import com.couchretro.hub.ui.theme.CouchRetroTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CollectionsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun game(name: String) = GameEntity(
        uri = "content://couchretro-test/games/$name.nes",
        sourceTreeUri = "content://couchretro-test",
        relativePath = "$name.nes",
        fileName = "$name.nes",
        displayName = name,
        platform = "nes",
        fileSize = 1024L,
        lastModified = 1L,
        crc32 = null,
        coverUrl = null,
        description = null,
        releaseYear = 1985,
        lastPlayedAt = null,
        metadataUpdatedAt = null,
    )

    private val mario = game("Mario")
    private val zelda = game("Zelda")
    private val collections = listOf(
        CollectionEntity(id = 1, name = "RPG", pinned = false, sortOrder = 0),
        CollectionEntity(id = 2, name = "Backlog", pinned = false, sortOrder = 1),
    )
    private val memberships = listOf(
        CollectionGameEntity(collectionId = 1, gameUri = mario.uri, position = 0),
        CollectionGameEntity(collectionId = 1, gameUri = zelda.uri, position = 1),
    )

    private fun setScreen(
        state: AppUiState = AppUiState(
            games = listOf(mario, zelda),
            collections = collections,
            collectionGames = memberships,
        ),
        initialCollectionId: Long? = null,
        onCreateCollection: (String) -> Boolean = { true },
        onRenameCollection: (CollectionEntity, String) -> Boolean = { _, _ -> true },
        onDeleteCollection: (CollectionEntity) -> Unit = {},
        onSetCollectionPinned: (CollectionEntity, Boolean) -> Unit = { _, _ -> },
        onMoveCollection: (CollectionEntity, Int) -> Unit = { _, _ -> },
        onRemoveGameFromCollection: (CollectionEntity, GameEntity) -> Unit = { _, _ -> },
        onMoveGameInCollection: (CollectionEntity, String, Int) -> Unit = { _, _, _ -> },
        onGameClick: (String) -> Unit = {},
    ) {
        composeRule.setContent {
            CouchRetroTheme {
                CollectionsScreen(
                    uiState = state,
                    initialCollectionId = initialCollectionId,
                    onBack = {},
                    onGameClick = onGameClick,
                    onCreateCollection = onCreateCollection,
                    onRenameCollection = onRenameCollection,
                    onDeleteCollection = onDeleteCollection,
                    onSetCollectionPinned = onSetCollectionPinned,
                    onMoveCollection = onMoveCollection,
                    onRemoveGameFromCollection = onRemoveGameFromCollection,
                    onMoveGameInCollection = onMoveGameInCollection,
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun newCollectionRejectsDuplicateNamesThenCreates() {
        val created = mutableListOf<String>()
        setScreen(onCreateCollection = { name ->
            created += name
            true
        })

        composeRule.onNodeWithText("New collection").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("collection-new-name").performTextReplacement("rpg")
        composeRule.onNodeWithText("Create").performSemanticsAction(SemanticsActions.OnClick)

        composeRule.onNodeWithText("A collection with that name already exists.").assertExists()
        assertTrue(created.isEmpty())

        composeRule.onNodeWithTag("collection-new-name").performTextReplacement("Co-op nights")
        composeRule.onNodeWithText("Create").performSemanticsAction(SemanticsActions.OnClick)

        composeRule.runOnIdle { assertEquals(listOf("Co-op nights"), created) }
        composeRule.onNodeWithTag("collection-new-name").assertDoesNotExist()
    }

    @Test
    fun collectionActionsPinRenameMoveAndDelete() {
        var pinned: Pair<Long, Boolean>? = null
        var renamed: Pair<Long, String>? = null
        var moved: Pair<Long, Int>? = null
        var deleted: Long? = null
        setScreen(
            initialCollectionId = 2,
            onSetCollectionPinned = { collection, value -> pinned = collection.id to value },
            onRenameCollection = { collection, name ->
                renamed = collection.id to name
                true
            },
            onDeleteCollection = { collection -> deleted = collection.id },
            onMoveCollection = { collection, delta -> moved = collection.id to delta },
        )

        composeRule.onNodeWithText("Pin to Home").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle { assertEquals(2L to true, pinned) }

        composeRule.onNodeWithText("Rename").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("collection-rename-name").performTextReplacement("Finished")
        composeRule.onNodeWithText("Save name").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle { assertEquals(2L to "Finished", renamed) }

        composeRule.onNodeWithTag("collection-move-up").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle { assertEquals(2L to -1, moved) }

        composeRule.onNodeWithText("Delete").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("Confirm delete").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle { assertEquals(2L, deleted) }
    }

    @Test
    fun collectionGamesCanMoveBeRemovedAndOpened() {
        var moved: Triple<Long, String, Int>? = null
        var removed: Pair<Long, String>? = null
        var opened: String? = null
        setScreen(
            initialCollectionId = 1,
            onMoveGameInCollection = { collection, uri, delta ->
                moved = Triple(collection.id, uri, delta)
            },
            onRemoveGameFromCollection = { collection, game ->
                removed = collection.id to game.uri
            },
            onGameClick = { uri -> opened = uri },
        )

        composeRule.onNodeWithTag("collection-game-down-${mario.uri}")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle {
            assertEquals(Triple(1L, mario.uri, 1), moved)
        }

        composeRule.onNodeWithTag("collection-game-remove-${zelda.uri}")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle {
            assertEquals(1L to zelda.uri, removed)
        }

        composeRule.onNodeWithTag("collection-game-details-${mario.uri}")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle { assertEquals(mario.uri, opened) }
    }

    @Test
    fun emptyLibraryOfCollectionsExplainsHowToStart() {
        setScreen(state = AppUiState())

        composeRule.onNodeWithText("No collections yet").assertExists()
        composeRule.onNodeWithText("Create a collection, then add games from any game's details screen.")
            .assertExists()
        composeRule.onNodeWithText("New collection").assertExists()
    }
}
