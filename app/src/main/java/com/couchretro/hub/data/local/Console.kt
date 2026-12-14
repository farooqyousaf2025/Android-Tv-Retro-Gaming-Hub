package com.couchretro.hub.data.local

enum class Console(
    val id: String,
    val displayName: String,
    val shortName: String,
    val libretroFolder: String,
    val extensions: Set<String>,
    val accentColor: Long,
    private val aliases: Set<String>,
) {
    NES(
        id = "nes",
        displayName = "Nintendo Entertainment System",
        shortName = "NES",
        libretroFolder = "Nintendo Entertainment System",
        extensions = setOf("nes"),
        accentColor = 0xFFE4572E,
        aliases = setOf("nes", "nintendo entertainment system", "famicom"),
    ),
    SNES(
        id = "snes",
        displayName = "Super Nintendo",
        shortName = "SNES",
        libretroFolder = "Super Nintendo Entertainment System",
        extensions = setOf("sfc", "smc"),
        accentColor = 0xFF9B5DE5,
        aliases = setOf("snes", "super nintendo", "super famicom"),
    ),
    GB(
        id = "gb",
        displayName = "Game Boy",
        shortName = "GB",
        libretroFolder = "Game Boy",
        extensions = setOf("gb"),
        accentColor = 0xFF8AC926,
        aliases = setOf("game boy", "gameboy", "gb"),
    ),
    GBC(
        id = "gbc",
        displayName = "Game Boy Color",
        shortName = "GBC",
        libretroFolder = "Game Boy Color",
        extensions = setOf("gbc"),
        accentColor = 0xFFF9C74F,
        aliases = setOf("game boy color", "gameboy color", "gbc"),
    ),
    GBA(
        id = "gba",
        displayName = "Game Boy Advance",
        shortName = "GBA",
        libretroFolder = "Game Boy Advance",
        extensions = setOf("gba"),
        accentColor = 0xFF43AA8B,
        aliases = setOf("game boy advance", "gameboy advance", "gba"),
    ),
    NDS(
        id = "nds",
        displayName = "Nintendo DS",
        shortName = "DS",
        libretroFolder = "Nintendo DS",
        extensions = setOf("nds"),
        accentColor = 0xFF577590,
        aliases = setOf("nintendo ds", "nds"),
    ),
    N64(
        id = "n64",
        displayName = "Nintendo 64",
        shortName = "N64",
        libretroFolder = "Nintendo 64",
        extensions = setOf("n64", "v64", "z64"),
        accentColor = 0xFFF8961E,
        aliases = setOf("nintendo 64", "n64"),
    ),
    GENESIS(
        id = "genesis",
        displayName = "Sega Genesis",
        shortName = "GEN",
        libretroFolder = "Sega Genesis",
        extensions = setOf("md", "gen", "smd"),
        accentColor = 0xFF277DA1,
        aliases = setOf("sega genesis", "genesis", "mega drive", "megadrive"),
    ),
    GAME_GEAR(
        id = "game_gear",
        displayName = "Sega Game Gear",
        shortName = "GG",
        libretroFolder = "Sega Game Gear",
        extensions = setOf("gg"),
        accentColor = 0xFFF94144,
        aliases = setOf("game gear", "gamegear", "gg"),
    ),
    MASTER_SYSTEM(
        id = "master_system",
        displayName = "Sega Master System",
        shortName = "SMS",
        libretroFolder = "Sega Master System",
        extensions = setOf("sms"),
        accentColor = 0xFFF3722C,
        aliases = setOf("master system", "sega master system", "sms"),
    ),
    PS1(
        id = "ps1",
        displayName = "PlayStation",
        shortName = "PS1",
        libretroFolder = "Sony Playstation",
        extensions = setOf("cue", "chd", "pbp", "m3u", "iso"),
        accentColor = 0xFF4D908E,
        aliases = setOf("playstation", "psx", "ps1", "sony playstation"),
    ),
    PSP(
        id = "psp",
        displayName = "PlayStation Portable",
        shortName = "PSP",
        libretroFolder = "Sony Playstation Portable",
        extensions = setOf("iso", "cso", "pbp"),
        accentColor = 0xFF90BE6D,
        aliases = setOf("playstation portable", "psp"),
    ),
    SATURN(
        id = "saturn",
        displayName = "Sega Saturn",
        shortName = "SAT",
        libretroFolder = "Sega Saturn",
        extensions = setOf("iso", "chd", "cue"),
        accentColor = 0xFFB56576,
        aliases = setOf("sega saturn", "saturn"),
    ),
    DREAMCAST(
        id = "dreamcast",
        displayName = "Dreamcast",
        shortName = "DC",
        libretroFolder = "Sega Dreamcast",
        extensions = setOf("iso", "chd", "gdi", "cdi"),
        accentColor = 0xFFF15BB5,
        aliases = setOf("dreamcast", "sega dreamcast", "dc"),
    ),
    ARCADE(
        id = "arcade",
        displayName = "Arcade",
        shortName = "ARC",
        libretroFolder = "MAME",
        extensions = setOf("zip"),
        accentColor = 0xFFFFD166,
        aliases = setOf("arcade", "mame", "final burn", "fba"),
    ),
    GAMECUBE(
        id = "gamecube",
        displayName = "GameCube",
        shortName = "GC",
        libretroFolder = "Nintendo GameCube",
        extensions = setOf("iso", "gcm", "gcz", "nkit.iso"),
        accentColor = 0xFF6A4C93,
        aliases = setOf("gamecube", "game cube", "gc"),
    ),
    ;

    val allExtensions: Set<String>
        get() = extensions.map { it.lowercase() }.toSet()

    companion object {
        private val extensionMap: Map<String, List<Console>> = entries
            .flatMap { console -> console.extensions.map { it.lowercase() to console } }
            .groupBy({ it.first }, { it.second })

        fun fromId(id: String): Console? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }

        fun detect(fileName: String, relativePath: String = ""): Console? {
            val normalizedPath = relativePath.lowercase().replace('\\', '/')
            val pathMatch = entries.firstOrNull { console ->
                console.aliases.any { alias ->
                    normalizedPath.split('/', ' ', '_', '-').contains(alias) ||
                        normalizedPath.contains("$alias/") ||
                        normalizedPath.contains("/$alias")
                }
            }
            if (pathMatch != null) return pathMatch

            val normalizedName = fileName.lowercase()
            val extension = when {
                normalizedName.endsWith(".nkit.iso") -> "nkit.iso"
                else -> normalizedName.substringAfterLast('.', "")
            }
            val candidates = extensionMap[extension] ?: return null
            if (candidates.size == 1) return candidates.first()

            return candidates.firstOrNull { console ->
                console.aliases.any { normalizedPath.contains(it) }
            } ?: candidates.singleOrNull()
        }

        fun isRom(fileName: String): Boolean {
            val normalizedName = fileName.lowercase()
            val extension = when {
                normalizedName.endsWith(".nkit.iso") -> "nkit.iso"
                else -> normalizedName.substringAfterLast('.', "")
            }
            return extensionMap.containsKey(extension)
        }
    }
}
