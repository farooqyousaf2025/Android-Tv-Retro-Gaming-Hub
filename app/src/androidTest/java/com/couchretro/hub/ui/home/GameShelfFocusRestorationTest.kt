package com.couchretro.hub.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.emulator.Emulators
import com.couchretro.hub.emulator.EmulatorPreferences
import com.couchretro.hub.emulator.InstalledEmulator
import com.couchretro.hub.ui.common.GameDetailsDialog
import com.couchretro.hub.ui.theme.CouchRetroTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GameShelfFocusRestorationTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dismissingActualGameDetailsDialogRestoresFocusToTheGameCardThatOpenedIt() {
        val game = GameEntity(
            uri = "content://couchretro-test/games/sample.nes",
            sourceTreeUri = "content://couchretro-test",
            relativePath = "sample.nes",
            fileName = "sample.nes",
            displayName = "Focus Test Game",
            platform = "nes",
            fileSize = 1024L,
            lastModified = 1L,
            crc32 = null,
            coverUrl = null,
            description = null,
            releaseYear = null,
            lastPlayedAt = null,
            metadataUpdatedAt = null,
        )
        val initialFocus = FocusRequester()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val emulatorPreferences = EmulatorPreferences(context).apply {
            setPreferredEmulatorId(com.couchretro.hub.data.local.Console.NES, null)
            setGameEmulatorOverride(game.uri, null)
        }
        val installedEmulators = listOf(
            InstalledEmulator(Emulators.retroArch, Emulators.retroArch.packageNames.first()),
        )

        composeRule.setContent {
            CouchRetroTheme {
                var detailsOpen by remember { mutableStateOf(false) }

                GameShelf(
                    title = "Test shelf",
                    games = listOf(game),
                    onGameClick = { detailsOpen = true },
                    initialFocusRequester = initialFocus,
                )

                if (detailsOpen) {
                    GameDetailsDialog(
                        game = game,
                        installedEmulators = installedEmulators,
                        emulatorPreferences = emulatorPreferences,
                        emulatorPrefsVersion = 0,
                        onDismiss = { detailsOpen = false },
                        onPlay = {},
                        onToggleFavorite = {},
                        onToggleHidden = {},
                        onSetConsoleEmulator = { _, _ -> },
                        onSetGameEmulator = { _, _ -> },
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.runOnIdle { initialFocus.requestFocus() }

        val gameCard = composeRule.onNodeWithTag("game-card-${game.uri}")
        gameCard.assertIsFocused()
        gameCard.performClick()

        // The production dialog moves initial focus to its primary Play action.
        composeRule.onNodeWithText("Play").assertIsFocused()
        composeRule.onNodeWithText("Close").performClick()

        // focusRestorer() on the production shelf should return focus to this card.
        gameCard.assertIsFocused()
    }
}
