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
    NES("nes", "Nintendo Entertainment System", "NES", "Nintendo Entertainment System", setOf("nes"), 0xFFE4572E, setOf("nes", "nintendo entertainment system", "famicom")),
    SNES("snes", "Super Nintendo", "SNES", "Super Nintendo Entertainment System", setOf("sfc", "smc"), 0xFF9B5DE5, setOf("snes", "super nintendo", "super famicom")),
    GB("gb", "Game Boy", "GB", "Game Boy", setOf("gb"), 0xFF8AC926, setOf("game boy", "gameboy", "gb")),
    GBC("gbc", "Game Boy Color", "GBC", "Game Boy Color", setOf("gbc"), 0xFFF9C74F, setOf("game boy color", "gameboy color", "gbc")),
    GBA("gba", "Game Boy Advance", "GBA", "Game Boy Advance", setOf("gba"), 0xFF43AA8B, setOf("game boy advance", "gameboy advance", "gba")),
    NDS("nds", "Nintendo DS", "DS", "Nintendo DS", setOf("nds"), 0xFF577590, setOf("nintendo ds", "nds")),
    N64("n64", "Nintendo 64", "N64", "Nintendo 64", setOf("n64", "v64", "z64"), 0xFFF8961E, setOf("nintendo 64", "n64")),
    GENESIS("genesis", "Sega Genesis", "GEN", "Sega Genesis", setOf("md", "gen", "smd"), 0xFF277DA1, setOf("sega genesis", "genesis", "mega drive", "megadrive")),
    GAME_GEAR("game_gear", "Sega Game Gear", "GG", "Sega Game Gear", setOf("gg"), 0xFFF94144, setOf("game gear", "gamegear", "gg")),
    MASTER_SYSTEM("master_system", "Sega Master System", "SMS", "Sega Master System", setOf("sms"), 0xFFF3722C, setOf("master system", "sega master system", "sms")),
    PS1("ps1", "PlayStation", "PS1", "Sony Playstation", setOf("cue", "chd", "pbp", "m3u", "iso"), 0xFF4D908E, setOf("playstation", "psx", "ps1", "sony playstation")),
    PSP("psp", "PlayStation Portable", "PSP", "Sony Playstation Portable", setOf("iso", "cso", "pbp"), 0xFF90BE6D, setOf("playstation portable", "psp")),
    SATURN("saturn", "Sega Saturn", "SAT", "Sega Saturn", setOf("iso", "chd", "cue"), 0xFFB56576, setOf("sega saturn", "saturn")),
    DREAMCAST("dreamcast", "Dreamcast", "DC", "Sega Dreamcast", setOf("iso", "chd", "gdi", "cdi"), 0xFFF15BB5, setOf("dreamcast", "sega dreamcast", "dc")),
    ARCADE("arcade", "Arcade", "ARC", "MAME", setOf("zip"), 0xFFFFD166, setOf("arcade", "mame", "final burn", "fba")),
    GAMECUBE("gamecube", "GameCube", "GC", "Nintendo GameCube", setOf("iso", "gcm", "gcz", "nkit.iso"), 0xFF6A4C93, setOf("gamecube", "game cube", "gc"));

    val allExtensions: Set<String> get() = extensions.map { it.lowercase() }.toSet()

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
                        normalizedPath.contains("$alias/") || normalizedPath.contains("/$alias")
                }
            }
            if (pathMatch != null) return pathMatch
            val normalizedName = fileName.lowercase()
            val extension = if (normalizedName.endsWith(".nkit.iso")) "nkit.iso" else normalizedName.substringAfterLast('.', "")
            val candidates = extensionMap[extension] ?: return null
            if (candidates.size == 1) return candidates.first()
            return candidates.firstOrNull { console -> console.aliases.any { normalizedPath.contains(it) } } ?: candidates.first()
        }

        fun isRom(fileName: String): Boolean {
            val normalizedName = fileName.lowercase()
            val extension = if (normalizedName.endsWith(".nkit.iso")) "nkit.iso" else normalizedName.substringAfterLast('.', "")
            return extensionMap.containsKey(extension)
        }
    }
}
