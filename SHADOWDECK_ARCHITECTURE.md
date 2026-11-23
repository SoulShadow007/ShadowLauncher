# ShadowDeck — architecture and rebuild plan

## Product direction

ShadowDeck is a standalone Android TV launcher. It is not a SlimBox product and must not display SlimBox branding in user-facing UI.

Visual research may draw inspiration from Pinterest moodboards and contemporary TV interfaces, but implementation must remain original and optimized for remote control.

## Target device and constraints

- Primary test device: X88 Pro X5M, 4 GB RAM / 64 GB storage, Android 14.
- Primary input: D-pad remote (UP / DOWN / LEFT / RIGHT / OK / BACK / HOME).
- Performance is a first-class requirement: avoid unnecessary recomposition, expensive image decoding on the main thread, oversized retained screen trees, and unbounded background work.
- Preserve production signing during migration.
- Keep `applicationId = com.slimbox.pulselauncher` and the current namespace temporarily so ShadowDeck can update the installed app without uninstalling it. Do not rename package identifiers until a deliberate migration plan exists.

## Architecture rules

### 1. App shell
A single root host owns lifecycle, settings, repositories, dialogs, and navigation state. UI screens do not own global navigation state.

### 2. Destination lifecycle
Only the active destination is composed unless a deliberately designed overlay is required. Screen transitions must not leave stale focus nodes attached to outgoing content.

### 3. Focus model
- Focus is modeled as logical destinations/regions, not references to lazy list children.
- Every screen declares stable initial-focus and restore-focus policies.
- Focus requests happen only after the target is composed and attached.
- Lazy lists use stable item keys and native spatial traversal where possible.
- Never store a FocusRequester for a virtualized item after it leaves composition.
- No cross-screen reuse of a FocusRequester.
- No arbitrary delay-based focus repair.

### 4. D-pad navigation graph
Define and test explicit transitions between major regions: top navigation, hero/actions, content shelves, app grid, and side/settings panels. BACK has one centralized priority order.

### 5. Themes
Themes are data-driven design tokens and screen renderers. A theme may change colors, typography, shapes, spacing, imagery, and motion; it must not redefine focus or navigation behavior.

### 6. Data and performance
Repositories and data loading are independent of composables. Use lifecycle-aware collection, bounded caches, lazy image loading, and cancellation when destinations leave the active state.

### 7. Diagnostics
Add opt-in focus/key event tracing with logical region, item key, current destination, and transition reason. Diagnostics must be removable/disableable in production builds.

## Rebuild sequence

1. Inventory existing features and compatibility requirements; do not blindly port unstable navigation code.
2. Build the minimal shell and deterministic focus graph.
3. Validate D-pad navigation on the physical X88 Pro X5M before adding complex shelves.
4. Add app catalog, pinned apps, recent apps, and app actions.
5. Add content shelves and Android TV recommendations; validate lazy-list edge cases.
6. Add theme system and visual direction from curated references.
7. Restore settings, backgrounds, slideshow, screensaver, weather/status, updater, and other retained features in isolated modules.
8. Run Release build and production-signature verification.
9. Device acceptance: repeat D-pad edge tests, cold start, return from apps, BACK/HOME, rapid key repeats, empty/loading/error states, and long-session stability.

## Acceptance gates

- No launcher crash during rapid repeated D-pad input.
- Focus highlight is always visible on the focused card.
- Focus never jumps to an unrelated row or disappears after returning from a preview.
- BACK is handled once and returns to the previous logical region.
- No screen retains stale focus targets after navigation.
- Main screen remains responsive while images and recommendations load.
- Settings and pinned apps survive in-place updates.
- A successful CI build is necessary but not sufficient; runtime acceptance requires device testing.
