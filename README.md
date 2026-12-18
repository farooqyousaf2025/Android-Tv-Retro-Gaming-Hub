# CouchRetro - Android TV Gaming Hub

CouchRetro is an Android TV-focused frontend for organizing a user's legally obtained retro game library and launching compatible installed emulators. It also provides a launcher entry for the official Roblox Android application when available.

## Technology
- Kotlin and Jetpack Compose for TV
- Android TV launcher support
- Room database for game and folder library data
- Storage Access Framework folder selection and ROM scanning
- Console detection and ROM filename parsing
- Emulator launch integration targeting supported installed emulator applications
- Official Roblox app detection and external launch shortcut

## Requirements
- Android Studio with Android SDK Platform 35
- JDK 17
- Android TV device or emulator, API 26 or newer

## Build
Open this project in Android Studio, allow Gradle sync, then run the app configuration. From a terminal with the Android SDK configured, run ./gradlew assembleDebug (Windows: gradlew.bat assembleDebug).

## Roblox compatibility
CouchRetro does not embed Roblox or bypass Roblox/Google Play device restrictions. If the official app is installed and exposes a launch activity, CouchRetro can open it. If it is not detected, CouchRetro offers its Google Play listing and compatibility guidance. A TV may still be unsupported even if an APK can be sideloaded. Phone/tablet casting or connecting a compatible PC over HDMI are external alternatives, not CouchRetro-native streaming features.

## ROMs and BIOS files
This repository contains application source code only. It does not distribute commercial game ROMs, BIOS files, firmware, or copyrighted artwork. Add only files you have the legal right to use through the app's folder picker.

## Build verification
GitHub Actions runs unit tests, assembles the debug APK, and uploads the APK as a 14-day artifact after a successful build. Physical Android TV, D-pad, emulator compatibility, and Roblox device testing are still required before production release.


## Free Games Library

The TV interface includes a Free Games Library source directory for PDROMS, Libretro, Nostalgia Lab, and itch.io. It provides source links and source-specific licensing notes. It does not scrape provider feeds or mirror provider files.

**Direct-download status:** the TV screen now includes SAF destination-folder selection, verified-release cards, download progress/error states, SHA-256-gated file finalization, and automatic folder registration/rescan after a completed download. The curated catalogue is intentionally empty until an individual game's code and assets have explicit, verifiable redistribution permission, the publisher/source permits direct downloading, and the download URL and SHA-256 checksum have been reviewed. "Free" or "freeware" alone is not proof of redistribution permission. Downloads are HTTPS-only, restricted to each release's reviewed host allowlist, limited to 512 MB, and staged as `.part` files until checksum verification succeeds.

Provider limitations:
- PDROMS warns that some fan games may lack explicit rights-holder permission and prohibits automated RSS/news republishing without prior written consent.
- Libretro provides emulator/core documentation and content references; individual core/content licenses vary, and some are non-commercial.
- Nostalgia Lab provides metadata and explicitly says it does not host or distribute ROM/BIOS files; API access requires a user-generated API key.
- itch.io is a developer marketplace; each game's license and download permissions must be reviewed individually.

No commercial ROMs, BIOS files, firmware, or unverified game assets are bundled or redistributed.


Metadata artwork lookup attempts are cached for 30 days, including unsuccessful lookups, so rescanning a large library does not repeatedly issue the same missing-artwork requests. Existing metadata remains available during the cooldown. When a scan ran offline or matched nothing, **Refresh metadata** in a game's details screen retries that one game immediately and reports what happened; a lookup that finds nothing keeps the existing artwork and details. Settings → Artwork also offers **Refresh missing artwork**, which looks up every game that still has no cover one at a time, shows live progress and the current title, and can be stopped with **Cancel** without losing updates already made.

## Library metadata, controller test, and save states

Settings & diagnostics exports and imports library metadata as a small versioned text file: favorites, hidden state, play time, folder registrations, and scraped details. ROMs, BIOS files, firmware, and save data are never included, and imports match games by their current location so nothing is created from a backup alone. Game details shows stored play time and last-played date when present; CouchRetro does not invent a session length when an emulator exits.

Each registered folder in Settings → Library has its own **Rescan** button. It scans only that folder, shows the same progress dialog with Cancel, and reconciles missing files just for that location, leaving games from other folders untouched.

Search on Home covers every console at once and collapses multi-disc sets into one result. Hide game in a game's details screen removes it from shelves, counts, and search; use the per-console Hidden filter, or Search → Show hidden, to bring it back.

The same screen opens a controller test that lists the input devices Android reports and shows live button and stick activity. It only mirrors the events Android already delivers to games; nothing is remapped or stored.

Save-state support is not implemented. `SAVE_STATE_RESEARCH.md` records why: the launch-target emulators do not expose a documented, permission-safe interface for state management, and CouchRetro will not read app-private files or automate emulator UIs.


## Accessibility and TV input

Settings & diagnostics includes two display options that apply immediately and are stored on the device:

- **High-contrast focus** widens card and button focus outlines and switches them to a warm colour.
- **Reduce motion** skips card scaling and background transitions. CouchRetro also honours Android's system "remove animations" setting, so the OS toggle is enough on its own.

Navigation is designed for a D-pad remote: Back returns to the previous screen, Home starts focus on the first game shelf or the empty-state action, closing game details returns focus to the card that opened it, and the controller test screen shows exactly which buttons and axes Android reports to games.

Some Android TV devices ship without a system file picker. Folder, diagnostics, and metadata actions degrade gracefully: CouchRetro shows "No system file picker is available on this device" instead of crashing. On those devices, use **Scan this device** to add games from shared storage, or install a file manager that provides the document picker before exporting or importing metadata files. CouchRetro never asks for broad storage permissions as a workaround.


## Automated Android TV emulator smoke test

GitHub Actions runs a dedicated Android 14 (API 34) Android TV x86 emulator smoke test on pushes to `main` and via manual workflow dispatch. The workflow enables KVM permissions, verifies hardware-acceleration availability, builds the debug APK and runs JVM unit tests, then starts a 1080p TV-profile emulator with a 15-minute boot timeout. It runs the Compose instrumentation suite (including game-shelf focus restoration after game details closes), installs CouchRetro, launches the package, exercises the D-pad directions, checks that the app process stays alive and resumed, captures a screenshot, and uploads instrumentation reports as artifacts. Failure diagnostics collect ADB and logcat output. This is CI emulator coverage, not a substitute for testing on a physical Android TV or validating every remote-control focus path, emulator integration, and TV-specific rendering behavior.
