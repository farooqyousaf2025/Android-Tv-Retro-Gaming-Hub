package com.couchretro.hub.data.library

import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.GameEntity
import com.couchretro.hub.data.metadata.effectiveTitle

/**
 * Case-insensitive, token-based search across titles, filenames, and console
 * names. Hidden games never appear in search results.
 */
object GameSearch {
    const val DEFAULT_LIMIT = 60

    fun search(
        games: List<GameEntity>,
        query: String,
        limit: Int = DEFAULT_LIMIT,
        includeHidden: Boolean = false,
    ): List<GameEntity> {
        val tokens = query.trim()
            .lowercase()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()

        return games.asSequence()
            .filter { includeHidden || !it.hidden }
            .mapNotNull { game ->
                val console = Console.fromId(game.platform)
                val title = game.effectiveTitle
                val haystack = buildString {
                    append(title.lowercase())
                    // Keep the scanned title searchable too, so a custom rename
                    // never makes the original filename easier to find than the
                    // name the user sees.
                    if (title != game.displayName) {
                        append(' ')
                        append(game.displayName.lowercase())
                    }
                    append(' ')
                    append(game.fileName.lowercase())
                    if (console != null) {
                        append(' ')
                        append(console.shortName.lowercase())
                        append(' ')
                        append(console.displayName.lowercase())
                    }
                }
                if (!tokens.all(haystack::contains)) return@mapNotNull null
                val lowerTitle = title.lowercase()
                val rank = when {
                    lowerTitle.startsWith(tokens.first()) -> 0
                    lowerTitle.contains(tokens.first()) -> 1
                    else -> 2
                }
                game to rank
            }
            .sortedWith(compareBy({ it.second }, { it.first.effectiveTitle.lowercase() }))
            .map { it.first }
            .take(limit)
            .toList()
    }
}
