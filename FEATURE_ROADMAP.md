# CouchRetro — Feature & Improvement Roadmap

This roadmap is based on the current Kotlin/Jetpack Compose for TV source baseline supplied for review. It is a proposed plan, not a claim that these features are already implemented.

## Product direction
Make CouchRetro a polished, remote-first Android TV frontend for a user's own legally obtained retro game collection. The app should make browsing, identifying, organizing, and launching games easier while leaving emulation to installed emulator applications.

## Priority 0 — Reliability before feature expansion

### 1. Emulator profiles and launch compatibility
- Replace the single hard-coded preferred emulator per console with configurable per-console emulator profiles.
- Support multiple installed emulator variants and let users choose a default or choose at launch.
- Keep package/activity/intent handling isolated behind emulator adapters.
- Validate actual ROM URI access and read-grant behavior for each supported emulator/version.
- Show actionable errors when an emulator is missing, rejects a format, or cannot read a selected file.
Acceptance: A user can select a console, choose a compatible installed emulator, set it as default, and launch a legally obtained ROM with a useful error if launch fails.

### 2. Accurate play history
- Distinguish a launch event from a completed play session.
- Record lastPlayedAt on successful launch, but do not add a zero-duration session as if it were measured play time.
- Add a robust session strategy where feasible (for example, user-return detection with a conservative timeout); label estimated durations clearly.
- Add a manual “mark as played” action if reliable duration tracking cannot be guaranteed across external emulator apps.
Acceptance: Recently played is accurate; play time is never presented as measured when it is only estimated.

### 3. Storage and scan resilience
- Detect revoked SAF folder permissions and show a re-authorize action.
- Report unreadable folders/files without silently presenting a successful complete scan.
- Preserve existing metadata and favorites during rescans.
- Add a missing-file reconciliation step and a clear way to remove unavailable entries.
- Make cancellation and partial scan outcomes explicit.
Acceptance: A scan can be interrupted or encounter inaccessible files without corrupting the existing library or misleading the user.

## Priority 1 — Essential library experience

### 4. Global search
- Search game title, filename, and platform.
- Provide a TV-friendly search field with remote keyboard support.
- Keep search responsive for large libraries (debounce and move filtering to the data layer when needed).

### 5. Sorting and richer filters
- Sort alphabetically, recently added, recently played, and file size.
- Filter by favorites, platform, and games with/without artwork.
- Add an explicit empty-state message for each filter.

### 6. Game artwork and metadata
- Cache artwork locally so shelves remain attractive offline.
- Add a metadata refresh action and a per-game edit/override option.
- Use CRC/hash matching where available to improve identification beyond filename matching.
- Provide a fallback image and a way to report or correct a wrong match.
- Respect remote service rate limits and avoid blocking the scan pipeline on slow metadata requests.

### 7. Console and game details
- Show file format, region (when confidently detected), file size, CRC32, metadata source, and selected emulator.
- Allow users to correct a misidentified console/game.
- Add multi-disc grouping for systems that use multiple discs.

## Priority 2 — Android TV polish

### 8. Remote-first navigation and accessibility
- Audit every screen for D-pad focus order, visible focus indication, and predictable Back behavior.
- Ensure dialogs return focus to the invoking control.
- Add larger text options, high-contrast mode, and reduced animation setting.
- Test on different TV resolutions and overscan conditions.

### 9. Home screen customization
- Reorder or hide shelves (Continue Playing, Favorites, Consoles, Recently Added).
- Add a Recently Added shelf and “Play next”/pinned shelf.
- Let users choose a compact grid or poster-focused layout.

### 10. Settings and diagnostics
- Add a settings screen for emulator defaults, scan behavior, artwork, appearance, and library maintenance.
- Add a diagnostics page showing app version, Android version, detected emulators, folder permission status, and recent scan errors.
- Provide an exportable text diagnostic report that excludes ROM contents and personal file data by default.

## Priority 3 — Advanced features

### 11. Save-state and emulator integration
- Investigate save-state/resume integration only where an emulator exposes a stable, documented interface.
- Do not promise cross-emulator save-state support; keep save states owned by the emulator.
- Consider per-game emulator launch arguments only after compatibility and security review.

### 12. Library backup and migration
- Export/import library metadata, favorites, folder references, and user settings.
- Do not package or upload ROM/BIOS files.
- Explain that folder permissions may need to be granted again after migration.

### 13. Controller and gamepad support
- Add optional gamepad navigation and shortcut support.
- Avoid intercepting controller input while an external emulator is running.
- Provide a controller test screen.

## Recommended implementation sequence
1. Build and test the existing baseline on an Android TV emulator/device.
2. Fix emulator launch compatibility and scan/permission edge cases.
3. Correct play-history semantics.
4. Add global search and sorting.
5. Improve artwork caching and metadata correction.
6. Complete remote-navigation, accessibility, and settings QA.
7. Add backup/export and optional advanced integrations.

## Quality gates for every release
- Gradle build and unit tests pass.
- Test on at least one Android TV emulator and one physical TV/box where available.
- D-pad navigation, Back handling, focus restoration, and dialogs are tested.
- SAF permissions, rescans, cancellation, inaccessible folders, and large libraries are tested.
- Each supported emulator/ROM format combination is verified on real installed versions; unsupported combinations are documented.
- No copyrighted ROMs, BIOS files, firmware, or scraped copyrighted game assets are committed to this repository.
- Privacy, offline behavior, and failure states are documented.

## Current baseline observations
- The project already has Android TV launcher support, Compose TV screens, Room persistence, SAF folder selection, ROM scanning/name parsing, favorites, recent-game shelves, and metadata artwork lookup.
- The library screen now includes title/filename search, All/Favorites/Recently Played filters, and sorting by name, recently added, recently played, and file size.
- Emulator selection is currently based on a fixed preferred emulator for each console, with hard-coded package/activity candidates.
- Successful emulator launches now update the last-played timestamp without creating a false zero-duration play session. Measured play-time tracking remains deferred until a reliable external-emulator return/session mechanism is implemented.
- The metadata scraper currently looks up Libretro thumbnail artwork; game descriptions are not populated by that scraper.
- The Android application source from `Games.zip` is now extracted at the repository root; the original archive is retained in the repository alongside this roadmap and README.