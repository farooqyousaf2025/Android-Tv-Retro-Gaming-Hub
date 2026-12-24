package com.couchretro.hub.data.library

import com.couchretro.hub.data.local.Console
import com.couchretro.hub.data.local.GameEntity
import java.util.Locale
import kotlin.random.Random

/**
 * Pure selection rules for the Game Night picker: only visible games count,
 * multi-disc sets collapse to a single choice, and a repeat pick avoids the
 * game that was just shown whenever another choice exists.
 */
object GameNight {
    fun candidates(games: List<GameEntity>, platform: String? = null): List<GameEntity> {
        val filtered = games.filter { !it.hidden && (platform == null || it.platform == platform) }
        return GameGrouper.group(filtered)
            .map { group -> group.games.first() }
            .sortedWith(
                compareBy<GameEntity> { it.platform }
                    .thenBy { it.displayName.lowercase(Locale.ROOT) }
                    .thenBy { it.uri },
            )
    }

    /** Platforms with at least one visible game, known consoles first in console order. */
    fun platforms(games: List<GameEntity>): List<String> {
        val present = games.filter { !it.hidden }.map { it.platform }.toSet()
        val known = Console.entries.map { it.id }.filter { it in present }
        val unknown = present.filter { Console.fromId(it) == null }.sorted()
        return known + unknown
    }

    fun pick(
        candidates: List<GameEntity>,
        random: Random = Random.Default,
        avoidUri: String? = null,
    ): GameEntity? {
        if (candidates.isEmpty()) return null
        val fresh = if (candidates.size > 1 && avoidUri != null) {
            candidates.filter { it.uri != avoidUri }
        } else {
            emptyList()
        }
        val pool = fresh.ifEmpty { candidates }
        return pool[random.nextInt(pool.size)]
    }
}
