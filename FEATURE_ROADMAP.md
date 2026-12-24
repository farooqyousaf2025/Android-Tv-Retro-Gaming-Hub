# CouchRetro - Feature and Improvement Roadmap

## Product direction
A remote-first Android TV gaming frontend for a user's own legally obtained retro game collection, installed Android games, and official third-party game launchers. Emulation and online gameplay remain owned by their respective applications.

## Implemented baseline
- Kotlin and Jetpack Compose for TV.
- Android TV launcher support and Room-backed game library.
- SAF folder selection, ROM scanning, console detection, favorites, and recent-game shelves.
- Library search by title/filename/platform and sorting by name, recently added, recently played, and file size.
- Global search from Home across every console, collapsing multi-disc sets, with a Show hidden mode.
- Hide/unhide from game details: hidden games leave shelves, search, counts, and normal filters, with a per-console Hidden filter and a global Show hidden list.
- Accurate launch history updates without recording a fake zero-duration play session.
- Per-console and per-game emulator selection, filtered to installed emulators that support the console, with URI readability validation and actionable launch errors.
- Scan resilience: detects revoked SAF access and offers in-place restore, keeps missing games when a folder is only partially readable, reports unreadable-file warnings, reconciles deleted files after complete scans, and summarizes multi-folder rescans.
- Settings & diagnostics screen: app/Android/device versions, detected emulators, per-folder access status, recent scan issues, and a privacy-safe text export. SAF pickers degrade gracefully on TVs without a system file picker.
- Roblox launcher tile: detects the official Android package, launches it separately when installed, and opens its Google Play listing when not detected.
- Roblox TV compatibility help explains phone/tablet casting, PC via HDMI, and supported Android TV alternatives. It does not claim to bypass Roblox device restrictions.
- Artwork caching: memory plus 64 MB disk cache, console-tile fallback when no cover exists, and "With artwork" filtering.
- Rich game details: format, confident region, disc number, metadata source, file size, CRC32, and the selected emulator with a "(not installed)" warning. Shows stored play time and last-played date when present.
- Per-game metadata refresh from game details: retries artwork lookup on demand, bypassing the rescan cooldown, and never replaces existing artwork with an empty result.
- Bulk artwork refresh in Settings: looks up every game without cover art one at a time, with live progress, the current title, D-pad-focusable Cancel, and a summary; partial results are kept.
- Per-game manual info from game details: custom title, release year, description, and a custom cover image copied into app-private storage (image-validated, 8 MB cap, original untouched). Overrides survive rescans and metadata refresh, drive shelves, search, and multi-disc grouping, count as artwork, can be reset to scanned details, and delete their stored image when the folder is removed or the file disappears. Metadata backups carry the text overrides and custom collections (version 4); the cover image stays on-device.
- Custom collections and pinned shelves: user-made collections with inline create and membership toggles from game details, dedicated Collections screen with rename, delete, pin/unpin, and D-pad Move up/Move down ordering for both collections and their games. Pinned collections appear as Home shelves, hidden games stay out of Home shelves, removed files/folders are cleaned from memberships, and names are trimmed, length-limited, and unique ignoring case. Metadata backups (version 4) include collections and ordered memberships for games on the device; version 1-3 backups still import.
- Game Night picker: a "Surprise me" card on Home opens a platform-filtered random picker over visible games, collapses multi-disc sets, avoids repeating the previous pick when possible, and offers Play and Details from the reveal. Hidden games are never candidates.
- Per-folder rescan from Settings: each registered folder has a Rescan button that scans just that folder with the standard progress dialog, Cancel, and issue reporting; other folders' games are left untouched.
- Multi-disc grouping: one card per game with a disc badge and an in-dialog disc switcher. Home shelves collapse discs to a single entry.
- Recently Added and Play Next shelves (favorites plus recent launches), with Play Next as the initial focus.
- D-pad/Back audit: Back returns to the previous screen from Library, Free Games, Settings, Apps, and the controller test; Home initial focus always lands on the first shelf or the empty-state action, never on the Roblox tile; closing game details restores focus to the card that opened it.
- Installed Android game launcher: queries `CATEGORY_LAUNCHER` and `CATEGORY_LEANBACK_LAUNCHER` and launches games as separate apps. No packages are downloaded or modified.
- Roblox resilience: installed, not installed, and installed-without-a-TV-launcher-entry states, each with honest guidance.
- Library metadata backup: versioned plain-text export and import of favorites, play time, folders, scraped metadata, manual info overrides, and custom collections (version 4). ROM, BIOS, firmware, save data, and custom cover images are never included.
- Controller test screen: lists input devices reported by Android and shows live key/axis activity, so users can confirm a controller is visible to games.
- Appearance options: high-contrast focus rings and reduced motion, stored on the device. Reduced motion also honours Android's system remove-animations setting.
- Emulator hand-off contract: RetroArch receives the content URI as the `ROM` intent extra plus an optional `LIBRETRO` core path through `RetroActivityFuture`. Verified end to end on an Android TV emulator with FBNeo and mGBA cores.
- GitHub Actions runs unit tests, assembles the debug APK, runs Compose instrumentation tests on an Android TV emulator, and uploads the APK and test reports as artifacts for 14 days after a successful build.
- Focus restoration: closing game details returns D-pad focus to the originating game card, covered by an emulator instrumentation test.

## Priority 0 - Reliability
1. Emulator profiles per console, installed emulator selection, URI grant validation, and actionable launch errors. **(Implemented)**
2. Storage scan resilience: revoked SAF permission recovery, partial scan reporting, cancellation, unreadable-file reporting, and missing-file reconciliation. **(Implemented)**
3. Verify Roblox package visibility, launch behavior, and store availability on physical Android TV devices. Sideloading is user-managed and is not guaranteed or promoted as a compatibility bypass. **(Blocked: needs physical TV hardware; only an emulator is available here.)**

## Priority 1 - Library experience
4. Artwork caching, metadata refresh, per-game metadata overrides, and robust fallback artwork. **(Implemented: on-demand refresh per game, manual title/release year/description overrides, custom cover image from private storage, reset to scanned info, and custom covers treated as artwork by filters and bulk refresh.)**
5. Rich game details: format, region when confidently detected, file size, CRC32, metadata source, and selected emulator. **(Implemented)**
6. Multi-disc grouping and platform/artwork filters. **(Implemented)**
7. Recently Added and Play Next shelves. **(Implemented)**
8. Custom collections and pinned shelves: create, rename, delete, pin/unpin, add/remove games from details, D-pad ordering for collections and games, pinned Home shelves, cleanup on file removal, and backup support. **(Implemented)**
9. Game Night picker: platform filter over visible games, random reveal, no immediate repeats, and Play/Details actions. **(Implemented)**

## Priority 2 - Android TV experience
10. D-pad focus and Back behavior audit, focus restoration, accessibility sizing, high contrast, and reduced motion. **(Implemented)**
11. Settings and diagnostics: app/Android versions, detected emulators, folder permission status, scan errors, and privacy-safe export. **(Implemented)**
12. Installed Android game launcher: enumerate launchable games visible to the app and launch without downloading or modifying game packages. **(Implemented)**
13. Roblox launcher resilience: distinguish installed, not installed, and installed-but-not-launchable states; add compatibility help and device-side testing. **(Implemented; physical-device verification is still blocked by hardware.)**

## Priority 3 - Advanced features
14. Library metadata backup and migration without ROM or BIOS contents. **(Implemented)**
15. Optional gamepad/controller test screen **(Implemented)** and shortcut support (deferred; no documented cross-emulator shortcut API).
16. Investigate save-state integration only through stable documented emulator interfaces. **(Researched; no integration. See `SAVE_STATE_RESEARCH.md`.)**

## Quality gates
- Gradle unit tests and debug APK build pass.
- APK artifact upload succeeds.
- Test on an Android TV emulator and a physical TV/box where available.
- Verify D-pad navigation, focus restoration, Back handling, SAF permissions, rescans, cancellation, custom collections, and large libraries.
- Verify each emulator/ROM format pairing on actual installed versions.
- Test Roblox detection and launch on supported hardware; unsupported TVs receive honest fallback guidance.
- Do not commit ROMs, BIOS files, firmware, or copyrighted game assets.
- Document privacy, offline behavior, and failure states.

## Known limitations
- Roblox is not embedded in CouchRetro. The official Roblox app runs separately.
- Package detection does not establish TV compatibility. Google Play or Roblox may reject unsupported TV models.
- Sideloading may fail because of CPU architecture, Android version, graphics capabilities, input support, or Roblox compatibility checks.
- Phone casting and PC HDMI are external-device workarounds, not native CouchRetro streaming features.
- Physical TV testing is required before claiming Roblox compatibility.


## Free Games Library - current implementation
- Added a remote-first Free Games Library screen reachable from the home screen.
- Added source directory cards for PDROMS, Libretro, Nostalgia Lab, and itch.io.
- Added per-provider licensing and integration notes, including explicit warnings about content that is metadata-only or has non-commercial/unclear licensing.
- The current screen opens original provider pages; it does not scrape feeds, mirror downloads, or claim to offer in-app game downloads.
- Added SAF destination-folder selection, release-card download controls, progress/error reporting, HTTPS host allowlisting, redirect validation, 512 MB size cap, SHA-256 verification, temporary-file cleanup, and automatic folder registration/rescan after a completed download.
- **Direct-download catalogue remains gated:** the catalogue is intentionally empty until a game has verified redistribution rights, a permitted download endpoint, and a reviewed binary checksum. The UI and download pipeline are connected, but there are no approved titles yet.
- No ROMs, BIOS files, firmware, or commercial game assets were added to the repository.
