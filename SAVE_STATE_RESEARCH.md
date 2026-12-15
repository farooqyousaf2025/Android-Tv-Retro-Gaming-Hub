# Save-state integration research

Status: research note only. CouchRetro does not read, move, or manage save
states today, and this document does not describe a feature that shipped.

## Goal

Let people see which games have save states and jump back into them, without
reading another application's private storage, patching emulators, or shipping
BIOS or firmware.

## What CouchRetro does today

- Hands a game to an installed emulator through a public `ACTION_VIEW` intent
  with a content URI (plus an optional core path for RetroArch).
- Records launch history and play time from the launch hand-off.
- Leaves save states entirely to the emulator. Every emulator already provides
  its own save/load UI and slot management.

## Options considered

1. **Emulator-managed states (current behaviour).** The emulator owns its state
   files, slots, and menus. CouchRetro stays a frontend. No compatibility risk
   and no access to another app's private data.
2. **Documented launch intent extras.** RetroArch's TV entry point accepts
   content and core extras for starting a game; its upstream project does not
   document stable extras for enumerating, saving, or loading state slots.
   Undocumented extras are not a public contract and change between releases,
   so relying on them would break without warning.
3. **Emulator companion APIs or content providers.** None of the emulators
   CouchRetro can launch publish a public, documented provider for save-state
   listing or export. Their state files live in app-private storage, which is
   not readable without root and should not be treated as an integration path.
4. **Embedding a libretro core.** Running a core inside CouchRetro would remove
   the dependency on an external app, but it also means shipping core binaries,
   handling BIOS and firmware, and building an audio/video/input stack. That is
   a different product with different licensing obligations, and it moves ROM
   and BIOS handling into this app. Out of scope for the current roadmap.
5. **Accessibility or screen-capture automation.** Driving the emulator's UI by
   simulating taps or reading its screen is fragile across versions and themes,
   and it is privacy-invasive. Rejected.

## Decision

No save-state integration for now. The roadmap item is closed as research: the
honest answer is that there is no stable, documented, permission-safe interface
to build on, and fake integration would be worse than none.

## What would make integration possible later

- A target emulator publishes and versions a documented interface for slot
  selection, save, load, and state export, with an explicit permission model.
- Or a documented, user-granted shared storage location for states that does not
  require reading app-private directories or root access.

If that happens, the implementation should:

- Detect support per emulator and per version instead of assuming it.
- Show an explicit "not supported by this emulator" state rather than failing
  silently.
- Ask for user consent before touching any file outside CouchRetro's own storage.
- Never read ROM, BIOS, firmware, or save data for analytics or diagnostics.

## Verification requirements for any future work

- Round-trip test on a real installed emulator version, not just the emulator's
  documentation.
- Behaviour when the emulator is updated, downgraded, or replaced by another
  package.
- Behaviour when a state file is missing, corrupt, or from a different core.
- No private paths, titles, or save files in diagnostics exports.
