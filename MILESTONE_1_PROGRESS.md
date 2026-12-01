# Milestone 1 — Core Reliability and Library UX

## Implemented in this branch

- Added in-library search matching both the displayed game title and original ROM filename.
- Added an alphabetical (A–Z) / newest-added sort toggle.
- Preserved the existing All, Favorites, and Recently Played filters.
- Added best-effort play-session timing. A successful emulator launch records the play event; when CouchRetro resumes, elapsed time is added to the game's play-time total.

## Known limitations

- Play-time finalization depends on CouchRetro's activity resuming after the external emulator. If Android terminates CouchRetro while the emulator is running, the unfinished session duration cannot be recovered.
- Search and sorting are currently scoped to the selected console library, not a global cross-console search.
- Emulator package/activity compatibility remains device- and emulator-version-dependent and needs validation on actual Android TV hardware.
- Full Android Gradle build and instrumentation/device tests have not yet run in this environment. The Gradle wrapper could not download Gradle 8.9 because network DNS access was unavailable.
- The repository still needs the complete baseline Android Studio project tree imported before this feature branch can be built as a standalone GitHub checkout. A cleaned project archive is available separately.

## Verification performed

- Pure Kotlin smoke checks passed for ROM filename parsing and console lookup.
- All eight project XML files parsed successfully.
- The cleaned project archive excludes ROM and BIOS files, local SDK paths, build output, and Gradle caches.
