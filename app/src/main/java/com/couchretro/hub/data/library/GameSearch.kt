package com.couchretro.hub.data.library

import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.GameEntity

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
                val haystack = buildString {
                    append(game.displayName.lowercase())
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
                val title = game.displayName.lowercase()
                val rank = when {
                    title.startsWith(tokens.first()) -> 0
                    title.contains(tokens.first()) -> 1
                    else -> 2
                }
                game to rank
            }
            .sortedWith(compareBy({ it.second }, { it.first.displayName.lowercase() }))
            .map { it.first }
            .take(limit)
            .toList()
    }
}
