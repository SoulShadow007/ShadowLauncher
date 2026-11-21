# SlimBox Pulse — rebuild plan

Target branch: `launcher-rebuild`
Base: `reelo-cinema-native` at `ab618b0e92accf636188f8c59aad5cb186a8fcc8`

## Non-negotiable compatibility

- Keep `applicationId = com.slimbox.pulselauncher`, the production signing certificate, and existing SharedPreferences keys so the rebuilt APK updates the installed launcher in place and keeps user settings.
- Preserve the current visual identities: Graphite, Art Deco, Cinema, Reelo Cinema, Ocean, PlayStation, and Apple TV.
- Preserve pinned apps, installed-app catalog, recent apps, app actions, Reelo Native / Android TV recommendations, preview shelves, weather, network and device status, custom image/GIF/video backgrounds, slideshow, screensaver, settings, and updater.
- Keep Android TV / D-pad as the primary input. Target device: X88 Pro X5M, Android 14.
- Keep the work isolated on this branch. Do not merge PR #5.

## New architecture

1. **App shell** — one root Compose host owns lifecycle, settings, data repositories, dialogs, and navigation. Feature services remain independent of screen rendering.
2. **Single-screen navigation** — only one destination is composed at a time. No overlapping outgoing/incoming screen trees during a transition. Screen changes are explicit state transitions.
3. **Focus coordinator** — each destination registers a stable initial focus target and a stable restoration target. Focus is requested only after that destination is composed; no arbitrary 500 ms timers and no cross-screen FocusRequester reuse.
4. **D-pad graph** — explicit navigation between major zones (header, hero/actions, shelves, app grid). Within lazy lists/grids, Compose spatial navigation and stable item keys are used; no stale requester references to virtualized items.
5. **Back handling** — one back dispatcher with a defined priority: modal/dialog → settings overlay → current destination → home. No competing handlers that can process one physical press twice.
6. **Theme presentation** — themes are data-driven visual tokens and screen renderers. Navigation behavior is shared and cannot be reimplemented differently by a skin.
7. **Diagnostics** — optional focus/key event tracing for the target TV box, so a regression can be diagnosed from actual focus transitions instead of guessed modifiers.

## Migration and acceptance gates

- Migrate the shell/navigation first while retaining current renderers and data features.
- Migrate and validate Reelo Cinema, then the other home skins and All Apps.
- Validate every screen edge with D-pad: UP/DOWN/LEFT/RIGHT, OK, long-OK/MENU, BACK, return from launched app, and HOME.
- Verify focus never disappears, Back is handled on the first press, and focus returns to the previous logical area.
- Verify settings and pinned apps survive update installation.
- Run Release build, verify the production certificate, and publish only the production-signed APK artifact.
- Do not call the rebuild complete until the user tests it on the X88 Pro X5M.
