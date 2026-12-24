package com.couchretro.hub.ui.home

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.ui.theme.CouchRetroTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GameNightDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun game(
        name: String,
        platform: String,
        hidden: Boolean = false,
    ) = GameEntity(
        uri = "content://couchretro-test/games/$name.rom",
        sourceTreeUri = "content://couchretro-test",
        relativePath = "$name.rom",
        fileName = "$name.rom",
        displayName = name,
        platform = platform,
        fileSize = 1024L,
        lastModified = 1L,
        crc32 = null,
        coverUrl = null,
        description = null,
        releaseYear = 1990,
        lastPlayedAt = null,
        metadataUpdatedAt = null,
        hidden = hidden,
    )

    private val mario = game("Super Mario Bros.", "nes")
    private val zelda = game("A Link to the Past", "snes")
    private val hidden = game("Secret Prototype", "nes", hidden = true)

    @Test
    fun pickerRevealsGameForSelectedPlatformAndExposesActions() {
        var played: GameEntity? = null
        var detailed: GameEntity? = null
        var dismissed = false
        composeRule.setContent {
            CouchRetroTheme {
                GameNightDialog(
                    games = listOf(mario, zelda, hidden),
                    onDismiss = { dismissed = true },
                    onPlay = { played = it },
                    onDetails = { detailed = it },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("game-night-platform-snes")
            .performSemanticsAction(SemanticsActions.OnClick)
        // Only one visible SNES game exists, so the reveal is deterministic.
        composeRule.onNodeWithTag("game-night-pick")
            .performSemanticsAction(SemanticsActions.OnClick)

        composeRule.onNodeWithTag("game-night-result-title")
            .assertTextEquals("A Link to the Past")
        composeRule.onNodeWithText("Secret Prototype").assertDoesNotExist()

        composeRule.onNodeWithTag("game-night-play")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle { assertEquals(zelda.uri, played?.uri) }

        composeRule.onNodeWithTag("game-night-details")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle { assertEquals(zelda.uri, detailed?.uri) }

        composeRule.onNodeWithTag("game-night-close")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle { assertEquals(true, dismissed) }
    }

    @Test
    fun hiddenGamesAreNeverCandidates() {
        composeRule.setContent {
            CouchRetroTheme {
                GameNightDialog(
                    games = listOf(hidden),
                    onDismiss = {},
                    onPlay = {},
                    onDetails = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("No visible games match this choice.").assertExists()
        composeRule.onNodeWithTag("game-night-pick").assertDoesNotExist()
        composeRule.onNodeWithTag("game-night-play").assertDoesNotExist()
        composeRule.onNodeWithTag("game-night-result-title").assertDoesNotExist()
    }
}
