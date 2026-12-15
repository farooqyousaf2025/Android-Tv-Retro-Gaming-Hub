package com.couchretro.hub.data.scanner

import java.util.Locale

/** Human-readable container/format details derived from a ROM file name. */
object RomFormat {
    fun label(fileName: String): String {
        val lower = fileName.lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".nkit.iso") -> "NKit ISO"
            lower.endsWith(".zip") -> "ZIP archive"
            lower.endsWith(".7z") -> "7z archive"
            lower.endsWith(".chd") -> "CHD image"
            lower.endsWith(".cue") -> "CUE sheet"
            lower.endsWith(".iso") -> "ISO image"
            lower.endsWith(".gdi") -> "GDI image"
            lower.endsWith(".pbp") -> "PBP image"
            lower.endsWith(".cso") -> "CSO image"
            else -> {
                val extension = fileName.substringAfterLast('.', "")
                if (extension.isBlank()) "ROM" else "${extension.uppercase(Locale.ROOT)} file"
            }
        }
    }

    /** True when the container can hold more than one game (archives). */
    fun isArchive(fileName: String): Boolean {
        val lower = fileName.lowercase(Locale.ROOT)
        return lower.endsWith(".zip") || lower.endsWith(".7z")
    }
}
