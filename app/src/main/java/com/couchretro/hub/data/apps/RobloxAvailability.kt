package com.couchretro.hub.data.apps

/**
 * How the Roblox tile should present itself on the home screen.
 *
 * Roblox always runs as a separate application; CouchRetro only detects it,
 * starts its launcher activity, or points at its store listing.
 */
enum class RobloxAvailability {
    /** The official package is not on this device. */
    NotInstalled,

    /** Installed and exposing a launcher activity that CouchRetro can start. */
    Launchable,

    /**
     * Installed but exposing no launcher entry. This happens with phone-only
     * builds, disabled packages, or packages restricted by the TV firmware.
     */
    InstalledNotLaunchable,
    ;

    val isInstalled: Boolean
        get() = this != NotInstalled
}

/** Pure state resolution so all three Roblox states stay testable. */
object RobloxAvailabilityResolver {
    fun resolve(hasPackage: Boolean, hasLaunchIntent: Boolean): RobloxAvailability = when {
        !hasPackage -> RobloxAvailability.NotInstalled
        hasLaunchIntent -> RobloxAvailability.Launchable
        else -> RobloxAvailability.InstalledNotLaunchable
    }
}
