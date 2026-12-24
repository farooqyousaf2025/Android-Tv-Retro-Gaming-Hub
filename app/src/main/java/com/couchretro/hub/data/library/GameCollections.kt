package com.couchretro.hub.data.library

import com.couchretro.hub.data.local.CollectionEntity
import com.couchretro.hub.data.local.CollectionGameEntity
import com.couchretro.hub.data.local.GameEntity

/**
 * Pure rules for user-made collections. Names are single-line, trimmed, and
 * unique without regard to case so they stay easy to type on a TV remote.
 */
object CollectionRules {
    const val MAX_NAME_LENGTH = 48

    /** Validation result for a new or renamed collection. */
    sealed interface NameResult {
        data class Valid(val name: String) : NameResult
        data object Blank : NameResult
        data object TooLong : NameResult
        data object Duplicate : NameResult
    }

    fun normalizeName(raw: String): String =
        raw.replace(Regex("\\s+"), " ").trim()

    fun validateName(
        raw: String,
        existingNames: Collection<String>,
        currentName: String? = null,
    ): NameResult {
        val name = normalizeName(raw)
        if (name.isEmpty()) return NameResult.Blank
        if (name.length > MAX_NAME_LENGTH) return NameResult.TooLong
        val current = currentName?.let(::normalizeName)
        val duplicate = existingNames.any { existing ->
            existing.equals(name, ignoreCase = true) &&
                (current == null || !existing.equals(current, ignoreCase = true))
        }
        return if (duplicate) NameResult.Duplicate else NameResult.Valid(name)
    }
}

/** Index moves that do not need drag-and-drop, shared by collections and their games. */
object CollectionOrdering {
    fun <T> move(items: List<T>, fromIndex: Int, delta: Int): List<T> {
        val target = fromIndex + delta
        if (fromIndex !in items.indices || target !in items.indices) return items
        return items.toMutableList().apply {
            val item = removeAt(fromIndex)
            add(target, item)
        }
    }
}

/** One collection shelf with its visible games already in the user's order. */
data class CollectionShelf(
    val collection: CollectionEntity,
    val games: List<GameEntity>,
)

object CollectionOrganizer {
    /**
     * Groups memberships by collection and resolves them to games. Memberships
     * pointing at deleted games are dropped, and multi-disc duplicates are kept
     * here so callers can decide how to collapse them.
     */
    fun gamesByCollection(
        memberships: List<CollectionGameEntity>,
        games: List<GameEntity>,
        visibleOnly: Boolean = true,
    ): Map<Long, List<GameEntity>> {
        val gamesByUri = games
            .filter { !visibleOnly || !it.hidden }
            .associateBy { it.uri }
        return memberships
            .groupBy { it.collectionId }
            .mapValues { (_, members) ->
                members
                    .sortedWith(compareBy<CollectionGameEntity> { it.position }.thenBy { it.addedAt })
                    .mapNotNull { member -> gamesByUri[member.gameUri] }
                    .distinctBy { it.uri }
            }
    }

    /** Pinned collections in shelf order, skipping shelves with no visible games. */
    fun pinnedShelves(
        collections: List<CollectionEntity>,
        memberships: List<CollectionGameEntity>,
        games: List<GameEntity>,
    ): List<CollectionShelf> {
        val visible = gamesByCollection(memberships, games, visibleOnly = true)
        return collections
            .filter { it.pinned }
            .sortedWith(compareBy<CollectionEntity> { it.sortOrder }.thenBy { it.id })
            .mapNotNull { collection ->
                val shelfGames = visible[collection.id].orEmpty()
                if (shelfGames.isEmpty()) null else CollectionShelf(collection, shelfGames)
            }
    }

    /** Ordered games shown in the collection editor, including hidden games. */
    fun orderedGames(
        collectionId: Long,
        memberships: List<CollectionGameEntity>,
        games: List<GameEntity>,
    ): List<GameEntity> = gamesByCollection(memberships, games, visibleOnly = false)[collectionId].orEmpty()
}
