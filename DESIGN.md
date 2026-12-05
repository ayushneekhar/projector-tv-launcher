# Arc — Apple TV (tvOS)-Inspired Android TV Launcher

> **Target Hardware:** Lumio Arc 7 (1080p Android TV Projector, constrained RAM)  
> **Package ID:** `com.neekhar.projectortvlauncher`  
> **Repository:** `ayushneekhar/projector-tv-launcher`  
> **Stack:** Kotlin · Jetpack Compose for TV · Coil 3 · OkHttp · DataStore · Coroutines

---

## 1. Design Philosophy & Apple tvOS Research

Apple TV (tvOS 17, tvOS 18, and tvOS 26) remains the benchmark for 10-foot living-room interfaces because it ruthlessly eliminates visual noise while making remote-control spatial navigation effortless. Unlike stock Android TV / Google TV launchers—which bombard the screen with ad carousels, mismatched row densities, and heavy translucent shadows—tvOS relies on four interlocking principles:

### 1.1 The Full-Bleed Dynamic Top Shelf (`TVTopShelfCarouselContent`)
* On Apple TV, the upper **~50–55% of the 1920×1080 viewport** is not dead space or a generic wallpaper; it is a living **Top Shelf** stage directly coupled to whichever app is currently focused in the **Top Row (Dock)**.
* **Dynamic Content Feed (Jellyfin Integration):** When **Jellyfin** (`com.neekhar.jellyfinprojectortv`, or official `org.jellyfin.androidtv`) is focused in the Top Row, the Top Shelf seamlessly switches to a live **Continue Watching & Up Next** cinematic hero stage backed by Ayush's local Jellyfin server (`http://192.168.0.7:8096`).
  * A full-bleed 16:9 cinematic backdrop crossfades gently behind a refined bottom-left scrim, showing the active episode/movie title, series/episode code (`S02 · E04`), remaining time, and subtle mint progress bar.
  * Below the hero metadata sits a compact horizontal strip of focusable 16:9 Top Shelf episode/movie cards. Pressing **UP** from the Dock lifts focus straight onto the Top Shelf strip; pressing **OK** immediately launches `com.neekhar.jellyfinprojectortv` **and** dispatches a targeted Jellyfin Remote Control `PlayNow` command (`/Sessions/{sessionId}/Playing` matching `Client = "Jellyfin Projector TV"` on the local device) alongside intent extras—delivering genuine **1-click resume** straight into playback without modifying Jellyfin Projector TV.
* **Ambient App Showcase (All Other Apps):** When any other Dock app (YouTube, Spotify, F1 TV, Crunchyroll, Twitch, Hotstar, VLC, Sparkle, Nuvio, etc.) is focused, the Top Shelf smoothly crossfades to a bespoke cinematic backdrop:
  * Uses the app's high-res banner or an off-thread extracted dark palette wash (clamped saturation & luminance for projector contrast), paired with clean editorial typography (App Name, category/launch hint, and subtle metadata) so the Top Shelf always feels alive, cohesive, and distraction-free.
* **Graceful Scroll Transition:** When the user presses **DOWN** past the Dock into the full App Grid, the Top Shelf smoothly collapses/scrolls upward cleanly, giving full viewport room to browse the 6-column library without competing for attention.

### 1.2 The 6-Column Grid & Floating Frosted Dock (tvOS 18 + tvOS 26 Liquid Glass)
* **Why 6 Columns:** Apple moved the tvOS Home Screen from 5 columns to **6 columns** in tvOS 17/18 to match modern 16:9 widescreen proportions, fit the most-used streaming apps above the fold without horizontal scrolling, and maintain balanced horizontal rhythm.
* **Floating Top Row Dock:** The top 6 pinned apps sit inside a translucent **frosted dark capsule** (`RoundedCornerShape(22.dp)`, `#BA111111` surface fill with a crisp top-edge specular rim `White @ 15% → White @ 4%` vertical brush inspired by tvOS 26 **Liquid Glass**). On low-RAM Android TV GPUs, real-time `RenderEffect` backdrop blur over animated bitmaps causes frame drops; instead, Arc achieves the Liquid Glass material feel via layered translucent tonal fills, directional specular borders, and controlled scrim gradients at a fraction of the GPU cost.
* **Card Geometry:** Every app card follows a strict **16:9 widescreen aspect ratio** (`cornerRadius = 14.dp`, exact tvOS squircle feel). At 1080p (`960×540 dp` logical TV canvas at `xhdpi`), with `48.dp` horizontal overscan margins and `18.dp` column gutters, each of the 6 cards renders at roughly `129×73 dp` (`258×146 px`) inside the Dock and matching proportions in the 6-column grid below—cleanly readable from 8–12 feet away.

### 1.3 Iconic tvOS Focus Engine & Micro-Interactions
Apple's HIG forbids relying on color alone to indicate focus, and equally forbids garish neon outlines that ruin dark-room cinema aesthetics:
* **Spring Elevation & Scale:** Focused tiles animate smoothly from `1.0f → 1.09f` using spring physics (`stiffness = 460f`, `dampingRatio = 0.72f`) applied **exclusively inside `Modifier.graphicsLayer`**, so focus changes never trigger relayout or recompose adjacent tiles.
* **Specular Top-Edge Rim & Ambient Shadow:** Focused cards gain a subtle `1.25.dp` top-lit specular border (`White 38%` top → `White 12%` bottom), a soft dark ambient shadow (`shadowElevation = 18.dp`), and a faint upper-edge glass sheen (`White 8%` → transparent)—zero neon borders, zero blue/purple halos.
* **Minimalist Focus-Only Titles:** Exactly like tvOS, app labels are **hidden (`alpha = 0f`) when unfocused** so the Dock and App Grid look like a clean gallery of artwork. On focus, the app title glides up and fades in (`alpha = 1f`, `150ms`) directly beneath the lifted card with single-line ellipsis truncation.
* **Reorder ("Jiggle") Mode:** Triggered from the App Context Menu (`Move`), the focused tile elevates with subtle mint directional chevron badges (`← ↑ ↓ →`). Pressing D-pad directions immediately swaps the app across Dock slots or Grid positions; pressing `OK` or `BACK` commits the order to DataStore.

### 1.4 Typography, Color System, and Overscan Restraint
Projectors amplify washed-out grays and harsh chromatic aberration, so Arc enforces a strict true-black cinema palette aligned with `jellyfin-projector-tv`:

| Token | Hex / Value | Usage |
|---|---|---|
| `CanvasBlack` | `#000000` | Primary background & screensaver base (maximizes projector contrast) |
| `CanvasElevated` | `#0A0A0A` | Subtle tonal floor beneath the App Grid |
| `GlassDock` | `#BF121212` | Floating Top Row Dock capsule fill |
| `GlassDrawer` | `#EB121212` | Control Center & Context Menu frosted panel |
| `SurfaceCard` | `#161616` | Fallback tile base & Control Center buttons |
| `SurfaceFocused` | `#242424` | Focused button / row fill in Control Center |
| `SpecularTop` | `#61FFFFFF` | Focused card top-edge specular rim (38% white) |
| `SpecularBottom` | `#1FFFFFFF` | Focused card bottom-edge rim (12% white) |
| `TextPrimary` | `#F5F5F5` | Hero titles, clock, focused card labels |
| `TextSecondary` | `#A8A8A8` | Subtitles, metadata, date |
| `TextFaint` | `#6E6E6E` | Subtle hints, section labels |
| `AccentMint` | `#3DDC97` | Playback progress bar, active indicators, update badge (NO blue/purple!) |
| `WarnAmber` | `#F2B544` | Reorder mode / connectivity warning |
| `DangerCoral` | `#F2685A` | Uninstall / Disconnect / Error states |

* **Safe-Area Overscan:** `48.dp` horizontal (`96 px` = 5%), `28.dp` vertical (`56 px` = 5.2%), ensuring zero clipping on ceiling-mounted or keystoned projector throws.
* **Typography:** Clean geometric sans-serif (`FontFamily.SansSerif`, weights `Medium` / `SemiBold` / `Bold`—never `Thin` or `Light`), with `fontFeatureSettings = "tnum"` tabular numerals for clocks, episode timestamps, and remaining duration.

### 1.5 tvOS Control Center Quick-Overlay
Modeled directly on the tvOS 17/18/26 right-side vertical panel:
* **Trigger:** Minimal translucent pill pinned to the **top-right safe corner** showing live tabular clock (`HH:mm`), Wi-Fi signal icon, Bluetooth audio indicator (highlighted subtly when audio device connected), and a tiny mint indicator dot if a launcher update is available. Also accessible via hardware `MENU` key from the top area or long-pressing `BACK` on Home.
* **Drawer Layout (`360.dp` wide, `24.dp` rounded glass card floating `20.dp` from screen edges over dimmed backdrop):**
  1. **Status Header:** Large tabular clock (`42.sp`), weekday + date, live Wi-Fi network state, and Bluetooth connection state.
  2. **2×2 Quick Controls Grid:**
     * **Ambient / Sleep** (launches Arc's true-black Ambient Screensaver or triggers Android Dream/Sleep)
     * **Wi-Fi** (`Settings.ACTION_WIFI_SETTINGS`)
     * **Bluetooth** (`Settings.ACTION_BLUETOOTH_SETTINGS`)
     * **TV Settings** (`Settings.ACTION_SETTINGS`)
  3. **Launcher & Integration Controls:**
     * **Jellyfin Top Shelf** — Quick Connect (6-digit code) or Username/Password sign-in, server URL (`http://192.168.0.7:8096` default), live connection status, manual refresh, or disconnect.
     * **Hidden Apps** — View count & restore any hidden system/bloat apps.
     * **Reload Apps & Clear Cache** — Re-scans packages and flushes the pre-scaled tile cache.
     * **Ambient Screensaver Toggle** — Enables/disables the 5-minute burn-in/lamp-friendly drifting clock + dimmed backdrop overlay.
     * **Software Update** — Built-in GitHub Releases self-updater (`ayushneekhar/projector-tv-launcher`) with SHA-256 verification and 1-click sideload install.

---

## 2. Adaptive 16:9 Artwork Pipeline (Every App Looks Native)

Android TV hosts a mix of native Leanback apps (which provide `320×180` 16:9 `banner` drawables) and sideloaded mobile/TV apps (which only ship a square adaptive icon). Left untreated, square icons stretched or dumped into gray boxes break the Apple TV illusion instantly.

Arc solves this with an **off-thread `AppTileArtworkRenderer` + Coil 3 custom `Fetcher`**:
1. **Tier 1 — Native TV Banner:** Queries `ActivityInfo.banner` then `ApplicationInfo.banner` via `PackageManager`. When present, decodes directly into a pre-scaled **`320×180` bitmap** (exact 16:9) with aspect-fill cropping.
2. **Tier 2 — Synthesized tvOS Adaptive Tile:** When an app only exposes a square icon (`loadIcon`), Arc:
   * Downsamples the icon to `24×24` pixels off-thread and runs a deterministic, zero-dependency **`TilePaletteExtractor`** (ignoring transparent/near-black/near-white pixels) to compute a rich brand hue.
   * Clamps the extracted color into a **projector-safe dark cinema range** (HSV luminance `0.16–0.28`, saturation `0.28–0.58`) so no tile ever looks garish or neon, while preserving immediate brand recognition (e.g., Spotify deep forest green, YouTube crimson charcoal, Crunchyroll warm burnt amber, VLC deep terracotta, Twitch muted plum-charcoal—wait: for purple-brand icons like Twitch, clamping brightness low keeps the card tasteful without polluting launcher chrome).
   * Renders a **`320×180` `Bitmap`** combining:
     * Subtle diagonal dark gradient background derived from the clamped brand tint
     * Soft centered radial spotlight behind the icon
     * Crisp centered app icon (`96×96 px`) with rounded clip (`22 px`) and soft elevation drop shadow
3. **Aggressive Caching:**
   * Coil 3 memory cache capped at **18% of heap** (~32–48 MB max on 2 GB TV devices) + `50 MB` disk cache for remote Jellyfin backdrops.
   * Pre-scaled `320×180` bitmaps consume only **~230 KB** each in memory (`40 apps ≈ 9 MB`), eliminating GC pauses and main-thread `Drawable` inflation completely.

---

## 3. Performance & D-Pad Engineering (Lumio Arc 7)

### 3.1 Sub-150ms Cold Start Budget
| Phase | Target | Strategy |
|---|---|---|
| `Application.onCreate()` | `< 15 ms` | Lazy `OkHttpClient`, lazy `Coil` `ImageLoader`, zero synchronous disk/PM reads |
| First Compose Frame | `< 60 ms` | Immediate `#000000` window background (`Theme.ArcLauncher`), render skeleton/cached Dock state immediately |
| Package Discovery | `< 75 ms` | Single background `Dispatchers.IO` pass querying `CATEGORY_LEANBACK_LAUNCHER` + `CATEGORY_LAUNCHER`, merged & deduplicated by package name (excluding self), sorting via pure deterministic `LauncherAppOrganizer` |
| Tile Bitmap Decode | Async | Off-thread Coil 3 `AppTileFetcher` decodes visible tiles on demand; zero `Drawable` work on UI thread |
| Jellyfin Top Shelf | Async | Non-blocking `Dispatchers.IO` fetch after first frame; cached last-known Continue Watching JSON persisted in DataStore for instant display on wake |

### 3.2 Zero-Jank 60fps Compose Architecture
* All UI models (`InstalledApp`, `TopShelfMediaItem`, `LauncherUiState`, `ControlCenterStatus`) are annotated `@Immutable`.
* Every `LazyRow` / `LazyColumn` uses stable keys (`key = { app.packageName }`, `key = { item.id }`).
* Focus scale (`1.0f → 1.09f`), border alpha, and shadow elevation animate via `animateFloatAsState` read inside `Modifier.graphicsLayer { ... }` and `drawWithContent { ... }` — avoiding composition and layout passes when hammering the D-pad at 10+ presses/sec.
* App changes (`ACTION_PACKAGE_ADDED`, `REMOVED`, `REPLACED`, `CHANGED`) are observed via a lightweight `BroadcastReceiver` that triggers an incremental reload without losing focus.

### 3.3 Deterministic Focus Graph (Zero Focus Traps)
```text
┌──────────────────────────────────────────────────────────────────────┐
│  [Top Shelf: Active Jellyfin Card Strip]         [Status Pill: Clock]│
│                 ▲  │                                   ▲  │          │
│                 │  ▼                                   │  ▼          │
│  ┌──────────────┴──────────────────────────────────────┴──────────┐  │
│  │  FLOATING DOCK (Top Row):  [Slot 0] [Slot 1] [2] [3] [4] [5]   │  │
│  └──────────────┬─────────────────────────────────────────────────┘  │
│                 │  ▲ (Up from Row 0 returns to matching Dock col)    │
│                 ▼  │                                                 │
│  ALL APPS GRID (6 columns per row):                                  │
│  [Row 0: 0..5]                                                       │
│  [Row 1: 6..11]                                                      │
│  ...                                                                 │
└──────────────────────────────────────────────────────────────────────┘
```
* **Launch / Resume Focus:** Frame-safe `RequestInitialFocus` retries across `withFrameNanos` until Dock Slot 0's `FocusTargetNode` attaches, guaranteeing immediate D-pad control on boot or when pressing the hardware `HOME` button.
* **Home Key Handling:** Because `MainActivity` runs with `launchMode="singleTask"` and `CATEGORY_HOME`, pressing `HOME` while already on the launcher closes any open overlay (Control Center / Context Menu / Settings / Screensaver), exits Reorder mode, scrolls smoothly back to top, and returns focus to Dock Slot 0.
* **Overlay Focus Isolation:** Whenever Control Center, App Context Menu, Jellyfin Link Modal, or Hidden Apps Modal is open, the underlying home canvas applies `focusProperties { onEnter = { cancelFocusChange() } }` so focus can never leak behind a modal. Closing the overlay increments a `focusRestoreNonce` that returns focus directly to the trigger element.
* **Long-Press OK Detection:** Handled via `onPreviewKeyEvent` tracking `KEYCODE_DPAD_CENTER` / `KEYCODE_ENTER` hold duration (`>= 450ms` or `repeatCount >= 4`) — reliably opening the App Context Menu on Android TV remotes where touch long-press doesn't exist, plus supporting `KEYCODE_MENU` as an instant shortcut!

---

## 4. Module & Package Architecture

```text
com.neekhar.projectortvlauncher
├── ArcLauncherApp.kt              # Application + AppContainer + Coil 3 ImageLoader factory
├── MainActivity.kt                # HOME + LEANBACK_LAUNCHER Activity, key dispatch, HOME reset
├── core/
│   ├── theme/
│   │   └── Theme.kt               # Pure cinema dark tokens, typography, tabular numerals
│   ├── storage/
│   │   └── LauncherPreferences.kt # DataStore: pinned dock, custom order, hidden apps, Jellyfin creds, ambient toggle
│   ├── ui/
│   │   ├── TvFocus.kt             # RequestInitialFocus + FocusNavigationMath helpers
│   │   ├── IdleScreensaver.kt     # 5-min projector-safe drifting clock + backdrop screensaver
│   │   └── GlassComponents.kt     # tvOS specular borders, frosted capsules, clean TV buttons
│   └── update/
│       └── ApkUpdater.kt          # GitHub Releases self-updater (ayushneekhar/projector-tv-launcher)
├── data/
│   ├── apps/
│   │   ├── AppModels.kt           # @Immutable InstalledApp, AppLaunchTarget
│   │   ├── LauncherAppOrganizer.kt# Pure sorting, smart default Dock seeding, pinning, reordering, hiding
│   │   ├── AppRepository.kt       # PackageManager discovery + BroadcastReceiver live refresh
│   │   ├── TilePaletteExtractor.kt# Fast deterministic 24x24 brand tint extractor (pure Kotlin)
│   │   └── AppTileFetcher.kt      # Coil 3 Fetcher rendering pre-scaled 320x180 banners / adaptive tiles
│   ├── jellyfin/
│   │   ├── JellyfinTopShelfModels.kt # DTOs & @Immutable TopShelfMediaItem
│   │   ├── JellyfinTopShelfClient.kt # Auth (QuickConnect + Password), Resume/NextUp fetch, 1-click Remote Play
│   │   └── JellyfinTopShelfParser.kt # Pure JSON parsing, Resume+NextUp merging, image URL & progress formatting
│   └── system/
│       └── SystemStatusMonitor.kt # Live clock, Wi-Fi SSID/connected state, Bluetooth audio device state
└── ui/
    ├── LauncherViewModel.kt       # Single reactive StateFlow + actions (pin, reorder, hide, launch, Jellyfin sync)
    ├── LauncherRoot.kt            # Main layout orchestrating Top Shelf, Floating Dock, 6-col Grid & Overlays
    ├── topshelf/
    │   └── TopShelfStage.kt       # Dynamic full-bleed Top Shelf (Jellyfin Continue Watching + Ambient App Hero)
    ├── grid/
    │   ├── AppCardTile.kt         # tvOS 16:9 focus-elevated card, specular rim, focus-only label, reorder badges
    │   └── FloatingDockRow.kt     # Frosted 6-slot Top Row Dock capsule
    ├── controlcenter/
    │   ├── StatusClockPill.kt     # Top-right translucent clock + Wi-Fi/BT status trigger
    │   └── ControlCenterDrawer.kt # tvOS right-side Control Center drawer + system toggles + update card
    └── modals/
        ├── AppContextMenu.kt      # Long-press OK modal (Pin/Unpin, Move, Hide, App Info, Uninstall)
        ├── JellyfinSetupModal.kt  # Quick Connect + Username/Password + Server URL modal
        └── HiddenAppsModal.kt     # Unhide hidden bloat apps modal
```

---

## 5. Verification & CI/CD Plan

* **Zero Local Gradle Execution:** All compilation, unit tests, and APK packaging run exclusively on GitHub Actions (`ubuntu-latest`, JDK 21, Android SDK 35) to keep laptop memory safe.
* **Unit Test Suite (`app/src/test`):**
  1. `LauncherAppOrganizerTest` — Smart Dock seeding (prioritizing Jellyfin, YouTube, Spotify, etc.), Pin/Unpin slot swapping, D-pad Reorder across Dock & Grid, Hide/Unhide filtering, deduplication.
  2. `JellyfinTopShelfParserTest` — Parsing Jellyfin `/Items/Resume` + `/Shows/NextUp` responses, deduplicating overlapping items, episode code formatting (`S01 · E04`), progress percentage & remaining minutes math, backdrop/thumb URL resolution.
  3. `FocusNavigationAndPaletteTest` — Column-preserving Dock ↔ Grid index mapping, Grid row/column neighbor bounds, `TilePaletteExtractor` brand color clamping into projector-safe luminance/saturation bounds, `ApkUpdateLogic` semver & SHA-256 verification.
* **Workflows:**
  * `.github/workflows/ci.yml` — Runs `./gradlew testDebugUnitTest assembleDebug` on pushes and pull requests to `main`, uploading debug APK and test reports on failure.
  * `.github/workflows/release.yml` — Runs on version tags (`v*`) and `workflow_dispatch`, executes `./gradlew testDebugUnitTest assembleRelease`, computes `SHA256SUMS.txt`, and publishes a GitHub Release with release APK + ADB install instructions for Lumio Arc 7.
