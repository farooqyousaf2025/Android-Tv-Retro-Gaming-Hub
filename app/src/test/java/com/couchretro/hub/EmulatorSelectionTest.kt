package com.couchretro.hub

import com.couchretro.hub.data.local.Console
import com.couchretro.hub.emulator.EmulatorDefinition
import com.couchretro.hub.emulator.EmulatorId
import com.couchretro.hub.emulator.Emulators
import com.couchretro.hub.emulator.InstalledEmulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmulatorSelectionTest {
    private fun installed(vararg definitions: EmulatorDefinition): List<InstalledEmulator> =
        definitions.map { InstalledEmulator(it, it.packageNames.first()) }

    @Test
    fun `preferred emulator supports every detected console`() {
        Console.entries.forEach { console ->
            assertTrue(
                "Preferred emulator for ${console.shortName} must declare support",
                console in Emulators.preferredFor(console).supportedConsoles,
            )
        }
    }

    @Test
    fun `Dreamcast defaults to RetroArch and is never assigned to Dolphin`() {
        assertEquals(EmulatorId.RETROARCH, Emulators.preferredFor(Console.DREAMCAST).id)
        assertTrue(Console.DREAMCAST !in Emulators.dolphin.supportedConsoles)
        assertTrue(Console.DREAMCAST in Emulators.retroArch.supportedConsoles)
    }

    @Test
    fun `GameCube defaults to Dolphin`() {
        assertEquals(EmulatorId.DOLPHIN, Emulators.preferredFor(Console.GAMECUBE).id)
    }

    @Test
    fun `installed emulators are filtered by console and ordered by preference`() {
        val all = installed(Emulators.retroArch, Emulators.duckStation, Emulators.ppsspp)

        val ps1 = Emulators.installedForConsole(Console.PS1, all)
        assertEquals(listOf(EmulatorId.DUCKSTATION, EmulatorId.RETROARCH), ps1.map { it.definition.id })

        val snes = Emulators.installedForConsole(Console.SNES, all)
        assertEquals(listOf(EmulatorId.RETROARCH), snes.map { it.definition.id })
    }

    @Test
    fun `consoles without a supporting installed emulator return none`() {
        val onlyPpsspp = installed(Emulators.ppsspp)
        assertTrue(Emulators.installedForConsole(Console.PS1, onlyPpsspp).isEmpty())
    }

    @Test
    fun `emulator lookup by id is stable`() {
        Emulators.all.forEach { definition ->
            assertEquals(definition, Emulators.byId(definition.id))
        }
    }

    @Test
    fun `retroarch official build variants are recognized`() {
        listOf(
            "com.retroarch",
            "com.retroarch.ra32",
            "com.retroarch.aarch64",
        ).forEach { packageName ->
            assertTrue(packageName, packageName in Emulators.retroArch.packageNames)
        }
        assertTrue(
            "com.retroarch.browser.mainmenu.MainMenuActivity" in
                Emulators.retroArch.activityNames,
        )
    }

    @Test
    fun `retroarch receives the rom through its ROM intent extra`() {
        assertEquals("ROM", Emulators.retroArch.contentUriExtra)
        assertEquals(null, Emulators.dolphin.contentUriExtra)
    }
}
