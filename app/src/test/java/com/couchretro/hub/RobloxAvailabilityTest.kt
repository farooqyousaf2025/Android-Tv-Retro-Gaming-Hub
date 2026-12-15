package com.couchretro.hub

import com.couchretro.hub.data.apps.RobloxAvailability
import com.couchretro.hub.data.apps.RobloxAvailabilityResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RobloxAvailabilityTest {
    @Test
    fun `missing package is reported as not installed`() {
        val state = RobloxAvailabilityResolver.resolve(
            hasPackage = false,
            hasLaunchIntent = false,
        )
        assertEquals(RobloxAvailability.NotInstalled, state)
        assertFalse(state.isInstalled)
    }

    @Test
    fun `installed package without launcher entry is reported separately`() {
        val state = RobloxAvailabilityResolver.resolve(
            hasPackage = true,
            hasLaunchIntent = false,
        )
        assertEquals(RobloxAvailability.InstalledNotLaunchable, state)
        assertTrue(state.isInstalled)
    }

    @Test
    fun `installed package with launcher entry is launchable`() {
        val state = RobloxAvailabilityResolver.resolve(
            hasPackage = true,
            hasLaunchIntent = true,
        )
        assertEquals(RobloxAvailability.Launchable, state)
        assertTrue(state.isInstalled)
    }

    @Test
    fun `a launcher intent without the package still means not installed`() {
        val state = RobloxAvailabilityResolver.resolve(
            hasPackage = false,
            hasLaunchIntent = true,
        )
        assertEquals(RobloxAvailability.NotInstalled, state)
    }
}
