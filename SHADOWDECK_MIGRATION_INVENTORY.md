# ShadowDeck — Legacy Code Inventory

Branch: `shadowdeck-rebuild`
Baseline audited: `347221bb8617b646cd1a19bcd62a964b03f46544`

This is a static source inventory, not a claim that the current code has passed a device test.

## Current source layout

| File | Approx. size | Responsibility visible from source | Migration decision |
|---|---:|---|---|
| `MainActivity.kt` | 1.2 KB | Activity entry point, HOME intent tick, Compose host | Replace with a small ShadowDeck host; preserve HOME intent behavior |
| `LauncherScreen.kt` | 58 KB | Main screen, global UI state, navigation, focus requesters, app loading, previews, weather, settings, background selection, updater coordination | Do not port as a unit. Split into host/state/navigation/features |
| `Ui.kt` | 97 KB | Shared visual components, theme styling, controls and screen building blocks | Audit component-by-component; migrate visual tokens/components only |
| `HomeLayouts.kt` | 23 KB | Multiple home layouts and presentation variants | Preserve layout concepts as independent renderers behind one stable host |
| `ReeloCinema.kt` | 24 KB | Reelo-specific cinematic home and preview presentation | Rebuild presentation after focus contract is stable; do not inherit its focus graph |
| `Apps.kt` | 34 KB | Installed-app model, discovery/launch and app-related actions | Preserve domain behavior; isolate package manager access from UI |
| `PreviewRepository.kt` | 12 KB | Android TV Watch Next / recommendations provider access and poster lookup | Candidate for reuse after API/permission review; keep all I/O off main thread |
| `Weather.kt` | 27 KB | Weather data/model and network/cache behavior | Candidate for reuse as an isolated repository |
| `NetWidget.kt` | 5.5 KB | Network/status widget | Optional feature; isolate and load lazily |
| `Network.kt` | 4.2 KB | Network measurements/status helpers | Optional feature; isolate and avoid polling while not visible |
| `Screensavers.kt` | 19 KB | Background/screensaver modes and media handling | Preserve feature requirements; redesign lifecycle/resource handling |
| `Updater.kt` | 16 KB | Update check/download/install flow | Preserve only after security and signing-flow audit |
| `Header.kt` | 3 KB | Header presentation | Reusable visual reference, not a navigation owner |

## Findings that affect the rebuild

1. **The old screen is a monolith.** `LauncherScreen.kt` owns unrelated state for apps, focus, previews, settings, weather, backgrounds, network status and updates. This makes lifecycle and focus behavior difficult to reason about.
2. **Focus ownership is fragmented.** The screen creates several top-level `FocusRequester` instances, while Reelo Cinema creates additional requesters inside its own composable. That makes cross-region focus transitions dependent on composition/attachment timing.
3. **Feature rendering and navigation are coupled.** Home layout/theme choices are made inside the same broad screen flow that owns app and preview state. ShadowDeck will make navigation independent of theme/layout selection.
4. **The current app identity is intentionally retained.** The namespace/applicationId remain `com.slimbox.pulselauncher` for update compatibility. The visible label is ShadowDeck. Do not change package ID or signing key during this rebuild.
5. **Preferences are legacy-coupled.** The current screen reads `gedyhome_slimbox_ru`. Migration must read existing preferences and move them safely; do not silently reset user settings.
6. **The current Gradle setup is Compose-based but old.** It uses compile/target SDK 34 and Kotlin/Compose compiler 1.5.10. Dependency/toolchain upgrades should be a separate controlled change, not mixed into the first navigation rewrite.

## Feature preservation checklist

- [ ] Installed apps, launch, pin/unpin, sorting and app actions
- [ ] Recent apps
- [ ] Android TV Watch Next and recommendations previews
- [ ] Reelo Cinema presentation and native-app integration
- [ ] Themes: Graphite, Art Deco, Cinema, Reelo Cinema, Ocean, PlayStation, Apple TV
- [ ] Wallpapers: static image, GIF, video, folder/slideshow
- [ ] Weather and city selection
- [ ] Time/date/greeting and device status
- [ ] Network information
- [ ] Settings and preference migration
- [ ] Screensaver / Zen mode
- [ ] Update check, download and install
- [ ] Default HOME / Leanback launcher behavior

## ShadowDeck implementation order

### Phase 0 — Protect compatibility
- Keep applicationId, namespace and production signing unchanged.
- Preserve the existing preference namespace and define explicit migration keys.
- Keep the old implementation available as a reference until replacement screens pass acceptance.

### Phase 1 — Minimal shell and focus contract
- One Activity and one root Compose host.
- A small explicit destination model: Home, Apps, Settings.
- A single focus coordinator owned by the root host.
- Stable logical focus IDs; no passing FocusRequester instances between feature composables.
- Focus requests only after the target is composed and attached; no arbitrary delay-based fixes.
- D-pad behavior specified and tested for every region, including empty/loading states and Back.

### Phase 2 — App catalog
- Isolated installed-app repository.
- Stable package-name keys.
- Deterministic initial focus and return-focus behavior.
- No weather, artwork lookup or previews on the critical navigation path.

### Phase 3 — Home layouts and themes
- Layouts receive immutable UI state and callbacks.
- Themes are visual tokens only; they cannot own or override navigation.
- Add layouts incrementally, starting with a lightweight reference design.

### Phase 4 — Optional features
- Previews, Reelo, weather, network status, backgrounds, screensaver and updater.
- Each feature lifecycle-aware and independently loadable.

## Acceptance gates

- A successful CI build is necessary but not sufficient.
- Install/update over the existing production app without uninstalling or clearing data.
- Test on the X88 Pro X5M (Android 14): cold start, repeated D-pad traversal, Home key, Back, empty app list, large app list, app launch/return, screen resume.
- Exercise all focus transitions repeatedly, especially Home ↔ Apps ↔ Preview and Reelo preview navigation.
- No crash, blank screen, lost focus, invisible focus indicator or requirement to press OK/Back to recover navigation.
- Measure startup and navigation responsiveness before adding decorative effects.
