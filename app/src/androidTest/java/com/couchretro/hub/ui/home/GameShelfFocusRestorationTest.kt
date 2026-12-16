package com.couchretro.hub.ui.home

import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.window.Dialog
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.ui.theme.CouchRetroTheme
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GameShelfFocusRestorationTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dismissingDetailsRestoresFocusToTheGameCardThatOpenedIt() {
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

        composeRule.setContent {
            CouchRetroTheme {
                var detailsOpen by remember { mutableStateOf(false) }
                val initialFocus = remember { FocusRequester() }

                LaunchedEffect(Unit) {
                    initialFocus.requestFocus()
                }

                GameShelf(
                    title = "Test shelf",
                    games = listOf(game),
                    onGameClick = { detailsOpen = true },
                    initialFocusRequester = initialFocus,
                )

                if (detailsOpen) {
                    Dialog(onDismissRequest = { detailsOpen = false }) {
                        Button(onClick = { detailsOpen = false }) {
                            Text("Dismiss details")
                        }
                    }
                }
            }
        }

        val gameCard = composeRule.onNodeWithTag("game-card-${game.uri}")
        gameCard.assertIsFocused()
        gameCard.performClick()

        composeRule.onNodeWithText("Dismiss details").assertExists()
        composeRule.onNodeWithText("Dismiss details").performClick()

        gameCard.assertIsFocused()
    }
}
