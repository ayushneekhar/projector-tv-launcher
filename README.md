# Arc — Apple TV (tvOS)-Inspired Android TV Launcher

A fast, zero-jank, cinema-dark Android TV home launcher built specifically for the **Lumio Arc 7** 1080p projector (`com.neekhar.projectortvlauncher`).

See [DESIGN.md](DESIGN.md) for the full tvOS 17/18/26 design research, focus graph, artwork pipeline, and performance engineering architecture.

---

## Highlights

- **Dynamic Full-Bleed Top Shelf (~52% Viewport):**
  - Focus **Jellyfin** (`com.neekhar.jellyfinprojectortv`) in the Top Row Dock → live **Continue Watching & Up Next** cinematic backdrops + interactive 16:9 resume cards straight from your local Jellyfin server (`http://192.168.0.7:8096`). Press **Up → OK** for **1-click resume** straight into playback.
  - Focus any other app → smooth crossfade into a dark cinema ambient hero tailored from the app's artwork palette.
- **Iconic tvOS Focus Engine & Floating Frosted Dock:**
  - 6-slot floating dark-glass Top Row Dock + 6-column All Apps Grid.
  - Spring-physics focus scale (`1.0f → 1.09f`) inside `graphicsLayer`, subtle top-lit specular edge rim, ambient drop shadow, and classic tvOS **focus-only app labels** (zero neon borders or clutter).
- **Adaptive 16:9 Artwork Synthesis:**
  - Uses official Leanback banners when available and synthesizes off-thread dark-palette 16:9 tiles for sideloaded square-icon apps, pre-scaled to `320×180` and disk-cached for instant cold starts.
- **tvOS-Style Right-Side Control Center:**
  - Click the top-right translucent **Clock + Wi-Fi + Bluetooth** pill to open quick controls for **Ambient / Sleep**, **Wi-Fi**, **Bluetooth**, **TV Settings**, **Jellyfin Top Shelf** (Quick Connect + Password), **Hidden Apps**, **Reload & Clear Cache**, and **In-App GitHub Releases Self-Updater**.
- **Remote-First App Management:**
  - **Hold OK** (or press **Menu**) on any tile → **Pin/Unpin Top Row**, **Move App** (live D-pad Reorder Mode across Dock & Grid), **Hide App**, **App Info**, or **Uninstall**.

---

## Install on Lumio Arc 7 via ADB

Download the latest release APK from [GitHub Releases](https://github.com/ayushneekhar/projector-tv-launcher/releases/latest) and run:

```bash
adb connect 192.168.0.19:5555
adb install -r arc-tv-launcher-v1.0.2-release.apk
adb shell cmd package set-home-activity com.neekhar.projectortvlauncher/.MainActivity
```

*(Future updates can be installed directly inside **Control Center → Software Update** with automatic SHA-256 verification.)*

---

## Building & CI

All unit tests and Debug/Release APK builds run on GitHub Actions (`.github/workflows/ci.yml` & `.github/workflows/release.yml`):

- Push / PR to `main` → `./gradlew testDebugUnitTest assembleDebug`
- Tag `v*` → `./gradlew testDebugUnitTest assembleRelease` + automated GitHub Release with `SHA256SUMS.txt`

### Interactive Top Shelf (v1.2.0)

Press Up from the Dock or the first row of Apps to focus the Hero. From deeper grid rows, move to the left edge and press Left. Down returns to the selected tile.

Allow notification access for Arc Launcher in Android settings to enable playback history and media controls. Android grants broad notification access. Arc uses the listener to observe media sessions and does not read notification contents. It stores the most recent title, artist, playback position and artwork reference per app on the device. Clear app data to remove history. Without access or shared session metadata, the app launch action still works.

F1 TV uses Jolpica’s current-season calendar, refreshed after 12 hours with an offline fallback. Times are local. Live windows are estimates based on scheduled starts and typical durations. Active F1 playback takes priority.
