<p align="center">
  <img src="docs/assets/prism-raw.png" alt="Prism RAW aperture icon" width="160">
</p>

# Prism RAW

**[Download Prism RAW for Android](https://github.com/PredatorWoah/rawr-x300Pro/releases/latest)**

Prism RAW installs alongside official Rawr. Keep both apps installed. Each has its own settings and permissions. Use the signed Prism RAW APK for updates.

## Built on Rawr

Prism RAW is an independent fork of [Rawr](https://github.com/adityawarmanfw/rawr) by [adityawarmanfw](https://github.com/adityawarmanfw). Their camera engine, RAW capture, GPU processing and renderer made this project possible. Thank you to the original developer and everyone who contributed to Rawr.

## What’s in this fork

An Android RAW based camera application with GPU image processing, film simulation, JPEG/DNG capture, video recording, and DNG renderer, rebuilt with an **Apple iOS 26 / Liquid Glass inspired interface**, **Pro Mode Manual Focus (`NEAR → ∞`) slider**, **universal resolution switching**, and **verified 50 MP RAW support** on both **Global (`V2514`)** and **Chinese (`V2502A` / `V2502DA`)** vivo X300 Pro models.

Requires RAW camera access and compatible Vulkan hardware. General device compatibility is not yet established.

## Screenshots

These earlier interface previews show the original Rawr branding.

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/assets/screenshots/photo-mode.jpg" alt="Photo Mode, Liquid Glass Capture" width="210" />
      <br /><sub><b>Photo Mode</b><br />Refractive lens & mode glass pills</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/screenshots/pro-manual-focus.jpg" alt="Pro Mode, Manual Focus Slider" width="210" />
      <br /><sub><b>Pro Mode + Manual Focus</b><br />5-tab precision dock &amp; NEAR–∞ ruler</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/screenshots/looks-drawer.jpg" alt="Looks & LUT Drawer" width="210" />
      <br /><sub><b>Looks &amp; LUTs</b><br />Origin-anchored frosted sheet</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/screenshots/settings-glass.jpg" alt="Liquid Glass Settings" width="210" />
      <br /><sub><b>Liquid Glass Settings</b><br />iOS 26 pills, cards &amp; switches</sub>
    </td>
  </tr>
</table>

## Liquid Glass UI Overhaul

- **Viewfinder-first obsidian & refractive glass design:** Floating translucent control islands keep the live preview, RGB histogram/waveform, and composition grid unobstructed while adapting cleanly across bright and dark scenes.
- **Refractive lens & mode selectors (`LiquidSegmentedPill`):** Drag across lenses (`0.6×`, `1×`, `3.5×`, etc.) or swipe between `Photo` and `Pro` with a live AGSL magnifying glass droplet, chromatic dispersion fringe, spring lift, and haptic boundary detents.
- **Pro Mode 5-tab Precision Dock (`ISO · Shutter · EV · WB · Focus`):**
  - Includes a dedicated **Focus** tab displaying `AF`, `AFL`, or live manual focus distance (`0.39 m`, `∞`, `%`).
  - Tactile **`NEAR → ∞`** manual focus ruler auto-enters `MF` on touch/drag with hyperfocal/anchor haptics, paired with a compact Liquid Glass **`AF` / `AFL` / `Auto`** pill to snap back to autofocus.
- **Universal resolution / sensor-mode badge:** Top-bar badge (`12.5 MP`, `25 MP`, `50 MP`, `200 MP`, `DCG`, `DSG`, `ISZ`) works across all multi-variant vivo, OPPO, and Xiaomi flagship profiles alongside the `RAW` / `RAW+JPG` / `JPG` toggle.
- **Origin-anchored spring popouts:** Monitoring scopes, Aspect Ratio, White Balance, Looks/LUTs, Lens Variants, and Pro Precision Dock smoothly expand from their trigger controls inside frosted `22 dp` glass sheets.
- **2-second press-and-hold contextual help (`holdDetail`):** Press and hold any capture button, lens segment, mode pill, or pro control for 2 seconds to reveal an unobtrusive frosted explanation banner.
- **Settings Liquid Glass overhaul:** All 21 Settings screens updated with live `GraphicsLayer` backdrop blur, Apple iOS 26 switches, frosted glass dropdown menus, glass selection pills, and glass dialogs/buttons.

## Supported Device Models

Built-in Camera2/HAL profiles preserved from upstream `v0.5.2` alongside expanded vivo X300 Pro Global and China support:

| Device | Models (`ro.product.model`) | Status | Key Camera / RAW Capabilities |
| --- | --- | --- | --- |
| **vivo X300 Pro (Global)** | `V2514` (`PD2502BF_EX`) | Verified | `UW`, `1x`, `3.5x` (12.5 MP) + **`H1x` (8192×6144)** & **`H3.5x` (8160×6144)** 50 MP RAW + low-ISO decision wait |
| **vivo X300 Pro (China)** | `V2502A` (verified), `V2502DA`, `PD2502*` | Verified (`V2502A`) | `UW`, `1x`, `3.5x`, `SELF` (`4080×3060`) + **`H1x` (8192×6144)** & **`H3.5x` (8160×6144)** 50 MP RAW + low-ISO decision wait |
| **vivo X300 Ultra** | `V2562` (verified), `V2547A`, `V2547DA` | Upstream built-in | 14/35/85 mm (`RAW10` & `RAW16` DCG), `H14`/`H35`/`H85` 50 MP, **`F35`/`F85` 200 MP**, `Z170`/`Z340` ISZ crops |
| **vivo X200 Ultra** | `V2454DA` (verified), `V2454A`, `V2454` | Upstream built-in | 14/35/85 mm, `H14` (50 MP), `Q35`/`Q85` (50 MP Quad), `F85` (200 MP), `SELF` |
| **vivo S50 Pro mini** | `V2527A` (verified) | Upstream built-in | `uw`, `1x`, `3x`, `H1x`/`H3x` (50 MP), `H1x25`/`H3x25` (25 MP), `f` front |
| **OPPO Find X8 Ultra** | `PKJ110` | Upstream built-in | `0.6x`, `1x`, `2x`, `3x`, `5.7x`, `6x`, `12x`, `H1x` (50 MP), `F1x` front |
| **OPPO Find X9 Ultra** | `CPH2841`, `PMA110`, `PMA120` | Upstream built-in | 50 MP native Quad RAW, 50 MP remosaiced Bayer RAW, 200 MP RAW (root profile) |
| **Xiaomi 17 Ultra** | `25128PNA1G` (verified), `25128PNA1C`, `2512BPNDAG/C/I` | Upstream built-in | Normal, `DCG`/`DSG`, 50 MP (`0.6x`–`4.3x`), `200>50`/`200>25`/`200 SF`, `ISZ`, Front (`Normal`/`DAG`) |
| **Xiaomi 15 Ultra** | `25010PN30G`, `25010PN30I`, `25010PN30C` | Upstream built-in | 14/23/69/95 mm + 50 MP modes, `95mm DCG`, `46/200/380mm ISZ`, `21mm front` |
| **Generic Android RAW** | Fallback profile | Upstream built-in | Standard `RAW_SENSOR` / `RAW16` Camera2 fallback on non-listed devices |

## vivo X300 Pro (`V2514` & `V2502A`), Verified RAW Details

Tested on `PD2502BF_EX_A_17.1.20.8.W30` (`V2514`) and `PD2502` (`V2502A`) (Dimensity 9500 / MT6993, Android 17). Native **50 MP RAW DNG** works reliably on both the Main (`H1x`) and 3.5x Telephoto (`H3.5x`) lenses, including in indoor/dim light, alongside standard 12.5 MP RAW on UW, 1x, and 3.5x (plus `SELF` `4080×3060` on China `V2502A`). Every `V2514` captured DNG was decoded pixel-by-pixel with `native/tinydng` (16/16 populated tiles, black ≈ 64, white = 1023, no 2×2 upscaling/replication).

| Lens | Resolution | CFA | Status | Notes |
| --- | --- | --- | --- | --- |
| `UW` | `4080 x 3060` (12.5 MP) | GRBG | Working | 16/16 tiles verified |
| `1x` | `4096 x 3072` (12.5 MP) | BGGR | Working | 16/16 tiles verified |
| `3.5x` | `4080 x 3072` (12.5 MP) | BGGR | Working | 16/16 tiles verified |
| `SELF` (`V2502A`) | `4080 x 3060` (12.5 MP) |, | Verified in probe logs | Front camera 1 standard RAW (`HSELF` 50 MP Quad Bayer deferred until vendor keys are logged) |
| **`H1x`** | **`8192 x 6144` (50 MP)** | BGGR | **Working** | `seamlessMode=259`, `highResolutionDngType=1`, `sensorMode=1` |
| **`H3.5x`** | **`8160 x 6144` (50 MP)** | BGGR | **Working** | Verified at preview ISO 317 → settles to ISO 50 before capture |
| `200 MP RAW` | `16320 x 12288` (cam 3) |, | Blocked in HAL | Pro Mode caps at 50 MP (`0x103`); 200 MP High-Res explicitly skips `RAW16` (`needAssignRaw16` returns `false`) |

- **How 50 MP RAW works (`H1x` / `H3.5x`):** In Photo or Pro mode, tap the top-bar `12.5 MP / 50 MP` pill or tap the active `1×` / `3.5×` lens a second time to pick `H1x` or `H3.5x`. Under the hood, Prism RAW acquires Vivo's `vivoFullSize` gate (key 40, restored to `0` on close) and sends Pro High-Res tags (`ai_highresolution=1`, `is_pro_mode=1`, `current_ui_module=16`, `advance_fullsize=1` on decision/still). Because Vivo's HAL drops back to 12.5 MP above `preview_iso > 500` (`getProRawCaptureControlInfo`), `fullSizeDecisionReady()` waits up to 6 decision callbacks for `ISO <= 100` (or the sensor minimum) across `V2514`, `V2502A`, and `V2502DA`.
- **Why 200 MP RAW isn't enabled on X300 Pro:** Confirmed across both Global `V2514` (`rawlens.probe` v2.07 + ~55 targeted `Shot23` live probes + live Stock Camera watch) and Chinese `V2502A` probe logs, Pro Mode (`0x600`) is hard-capped at 50 MP (`0x103`) while 200 MP High-Res (`0x1101` / `0x304`) skips app `RAW16` assignment (`CaptureDecisionRule::needAssignRaw16` returns `false`).
- **Windows build fixes:** Added NDK `windows-x86_64` `glslc` selection in `app/src/main/cpp/CMakeLists.txt` and host Python fallback when `uv` is absent in `native/image_scopes/CMakeLists.txt`.

Full test tables, logcat traces, and HAL reverse-engineering notes are in [docs/vivo-x300-pro.md](docs/vivo-x300-pro.md).

## Build

Use JDK 17 and an Android SDK on macOS, Linux, or Windows (`uv` optional on Windows for `embed_spirv.py`). Install the pinned components:

```sh
sdkmanager 'platforms;android-36' 'build-tools;36.0.0' 'ndk;29.0.14206865' 'cmake;3.31.6'
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.
Install explicitly with `adb install -r <apk>`. The debug application ID is
`com.rawr.camera.debug`; Prism RAW uses `com.rawr.camera.prism`. See [how to build and sign Prism RAW](docs/prism-raw.md).

See [build and signing](docs/build.md), [native architecture](app/src/main/cpp/ARCHITECTURE.md),
and [native modules](native/README.md).

## Checks

```sh
./gradlew :app:testDebugUnitTest :app:testReleaseUnitTest :app:lintDebug :app:lintRelease
cmake -S tests -B tmp/host-tests -G Ninja -DCMAKE_BUILD_TYPE=Debug
cmake --build tmp/host-tests --parallel 4
ctest --test-dir tmp/host-tests --output-on-failure
uv run --no-project tools/release/repository_hygiene.py
```

See [host tests](tests/README.md) for dependencies and sanitizers, and
[offline replay](docs/replay.md) for the retained MoltenVK tools and limitations.

## License

See [LICENSE](LICENSE), [NOTICE](NOTICE), and [third-party notices](THIRD_PARTY_NOTICES.md).
