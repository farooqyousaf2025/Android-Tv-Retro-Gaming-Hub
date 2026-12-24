package com.couchretro.hub.data.library

import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.data.metadata.effectiveTitle
import com.couchretro.hub.data.scanner.RomNameParser

/** One shelf/grid entry. Multi-disc sets keep every disc in [games]. */
data class GameGroup(
    val key: String,
    val title: String,
    val games: List<GameEntity>,
) {
    val primary: GameEntity get() = games.first()
    val isMultiDisc: Boolean get() = games.size > 1
}

/**
 * Groups discs of the same game into a single entry.
 *
 * Only files that carry an explicit disc marker ("(Disc 2)", "CD1", ...) are
 * grouped, so unrelated games that happen to share a title stay separate.
 */
object GameGrouper {
    fun group(games: List<GameEntity>, sortByTitle: Boolean = true): List<GameGroup> {
        val buckets = LinkedHashMap<String, MutableList<GameEntity>>()
        games.forEach { game ->
            val disc = discNumber(game)
            // Group by the title the user sees, so a renamed disc stays with its set.
            val key = if (disc != null) {
                "${game.platform}|${game.effectiveTitle.lowercase()}"
            } else {
                "single|${game.uri}"
            }
            buckets.getOrPut(key) { mutableListOf() } += game
        }
        val groups = buckets.map { (key, items) ->
            val sorted = items.sortedWith(
                compareBy(
                    { discNumber(it) ?: 0 },
                    { it.fileName.lowercase() },
                ),
            )
            GameGroup(key = key, title = sorted.first().effectiveTitle, games = sorted)
        }
        return if (sortByTitle) groups.sortedBy { it.title.lowercase() } else groups
    }

    fun discNumber(game: GameEntity): Int? =
        RomNameParser.parse(game.fileName).discNumber
}
