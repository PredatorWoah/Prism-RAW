<p align="center">
  <img src="docs/assets/prism-raw.png" alt="Prism RAW 4A Titanium lens icon" width="160">
</p>

# Prism RAW

**[Download Prism RAW for Android](https://github.com/PredatorWoah/Prism-RAW/releases/latest)**

Prism RAW installs alongside official Rawr. Keep both apps installed. Each has its own settings and permissions. Use the signed Prism RAW APK for updates.

## Built on Rawr & MacroStack

Prism RAW is an independent fork of [Rawr](https://github.com/adityawarmanfw/rawr) by [adityawarmanfw](https://github.com/adityawarmanfw). Their camera engine, RAW capture, GPU processing and renderer made this project possible. On-device focus stacking (`STACK` mode) integrates the pure-Kotlin alignment and fusion engine from [MacroStack](https://github.com/macrostackapp/macrostack) (GPL-3.0). Thank you to the developers and contributors of both projects.

## What’s in this fork

An Android RAW camera application with GPU image processing, film simulation, JPEG/DNG capture, and a built-in DNG renderer — built around the **Titanium Liquid Glass** design language and a focused **Photo · Pro · Night · Portrait · Stack** stills experience (**Prism RAW 0.8.9**). Highlights include **live AGSL Liquid Glass refraction** across `Chrome`, `Frosted`, and `Clear` surfaces (with minimize/resume glass persistence), **floating viewfinder Glass Islands** (`Pro`, `Portrait`, `Stack`, `Photo EV`), a **brushed metallic red-dot Leica shutter with tactile press darkening**, a **3D cylindrical Frosted Glass film-stock drum with 18 built-in sharp GPU looks**, **all-8-ratio viewfinder fixes with true full-bleed `Full` (`20:9`)**, **MacroStack on-device focus stacking**, **Portrait Studio (on-demand MiDaS depth AI + linear-light Vulkan bokeh)**, **Auto-ETTR**, **origin-anchored spring pop-outs**, **opt-in 2× Multi-Frame Super Resolution**, a **native-album-grade Swipe Gallery with fixed pinch-zoom**, **parallel LJPEG92 DNG encoding & quality upgrades**, **verified 50 MP RAW support** on **Global (`V2514`)** and **Chinese (`V2502A` / `V2502DA`)** vivo X300 Pro models (plus dynamic `V2515` routing), and **built-in OnePlus 12 (`CPH2573`) & OnePlus Nord 5 (`CPH2707`)** profiles (`2×`/`6×` hardware ISZ, `50 MP` Main & Front, `32 MP` Front).

Requires RAW camera access and compatible Vulkan hardware. General device compatibility is not yet established.

## Screenshots

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/assets/screenshots/prism-leica-photo.jpg" alt="Prism Leica Photo Mode" width="210" />
      <br /><sub><b>Prism Leica Photo</b><br />Vulcanite body, red-dot shutter &amp; micrometer EV</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/screenshots/prism-film-drum.jpg" alt="3D Film-Stock Drum with 18 Looks" width="210" />
      <br /><sub><b>3D Film-Stock Drum</b><br />18 built-in GPU looks &amp; snap-scroll canisters</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/screenshots/prism-pro-mode.jpg" alt="Pro Mode Manual Controls" width="210" />
      <br /><sub><b>Pro Mode</b><br />ISO · Shutter · EV · WB · MF &amp; Auto-ETTR</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/screenshots/prism-macro-stack.jpg" alt="MacroStack Focus Stacking Mode" width="210" />
      <br /><sub><b>MacroStack Focus</b><br />A–B focus bracket &amp; on-device fusion</sub>
    </td>
  </tr>
</table>

## What's New in Prism RAW 0.8.9

- **OnePlus 12 (`CPH2573` + regional siblings `CPH2581` / `CPH2583` / `PJD110`) Built-In Profile:** Added full probe- and diagnostics-verified camera support covering `0.6x` (12 MP `4000×3000` IMX581), `1x` (12.5 MP `4096×3072` LYT-808) + **`H1x` (50 MP `8192×6144` separate-photo-session RAW)**, **`2x ISZ` (`46 mm`, hardware sensor mode `19`, `30 fps`, visually confirmed `1×1` Bayer)**, `3x` (16 MP `4624×3472` OV64B), **`6x ISZ` (`140 mm`, hardware sensor mode `20`, `24.8 fps`, visually confirmed `1×1` Bayer)**, `SELF` (8 MP `3280×2464`), and **`HSELF32` (32 MP `6560×4928` front RAW)**. *(All modes confirmed 10-bit `whiteLevel = 1023` hardware RAW; no hardware DCG/16-bit mode was present in either the RawLens probe or Rawr diagnostics.)*
- **OnePlus Nord 5 (`CPH2707`) Built-In Profile:** Added probe-verified `0.6x` (8 MP `3264×2448` UW), `1x` (12.5 MP `4096×3072` Main) + **`H1x` (50 MP `8192×6144` RAW)**, and `SELF` (12.5 MP `4096×3072` Front) + **`HSELF` (50 MP `8192×6144` front RAW)**.
- **OEM-Blocked YUV-Only Camera Diagnostics (`CameraProbe.cpp`, `LensEditorPickers.kt`):** Clearly identifies cameras that only expose YUV/JPEG because the OEM HAL blocks `RAW_SENSOR`/`RAW10` (such as OnePlus 13R's 2× telephoto) in **Settings → Lens → Camera Picker** instead of displaying a vague `"no usable RAW"` label.
- **Native Separate Photo-Session YUV Companion Support (`CameraDeviceSession.cpp`):** Enabled fixed `640×480` YUV companion surfaces in `separatePhotoSession` full-resolution RAW captures required by Qualcomm/OnePlus `0x100000` high-res HAL streams.
- **Single-Frame DNG Sub-Active-Array Geometry Fix (`DngMetadataAdapter.cpp`):** Added centered even-CFA-aligned fallback mapping for sensors whose advertised RAW stream is slightly inset from `preCorrectionActiveArray` without populating `scaler.rawCropRegion` — fixing `"unresolved stored RAW geometry"` single-frame DNG failures on OnePlus 12's OV64B (`4608×3456` inside `4624×3472`).
- **Hardware ISZ Zoom-Anchor Promotion & `32 MP` Resolution Chips (`ZoomTopology.kt`, `ObsidianBar.kt`):** Promoted verified hardware ISZ lenses sharing a physical sensor (`2x ISZ`, `6x ISZ`) to first-class optical zoom stops (`0.6 · 1 · 2 · 3 · 6 · 10`) while keeping top-bar resolution cycling cleanly scoped to `1x ↔ 50 MP`, excluding `HSELF32` from rear zoom anchors, and adding **`32 MP`** resolution badges for `HSELF32`.

## What's New in Prism RAW 0.8.8

- **Titanium Liquid Glass UI & Live AGSL Refraction:** Restored genuine live AGSL refraction across `Chrome`, `Frosted`, and `Clear` surfaces (with enriched edge dispersion and vibrancy in `LiquidLens.kt`), fixed the minimize/resume glass-loss bug (`GlassSource` `HandlerThread` lifecycle fix), refined origin-anchored spring pop-outs across all top-bar strips, palettes, and sheets, restored Titanium Liquid Glass Settings with a solid `#08090B` subpage header, and added luminous center-glowing dial ticks with smooth motion fade.
- **Full-Space Viewfinder, Floating Glass Islands & Leica Shutter:** Maximized live viewfinder space with floating bottom Glass Islands (`Pro`, `Portrait`, `Stack`, `Photo EV`) that vanish in Photo mode and never overlap the right-edge quick stack; restored the brushed metallic concentric red-dot Leica shutter with tactile press darkening and haptics; fixed zoom pill horizontal stop-swiping; restored the fixed 3D cylindrical scrollable film-stock drum over `Frosted` Liquid Glass with live preview.
- **All-8-Ratio Viewfinder Overhaul (`4:3`, `3:2`, `5:4`, `1:1`, `16:9`, `Full`, `2.39`, `XPan`):** Eliminated per-ratio `SurfaceView` jumping and swapchain churn; locked `ScopeLayer` (`RGB`/`Luma`/`Parade`/`Vectorscope`) 1:1 to `SurfaceView`'s exact `swapExtent`; enabled true full-bleed `Full`/`2.39`/`XPan` behind floating Liquid Glass top and bottom bars with a top-bar touch guard and unobstructed palette headers.
- **In-App Gallery Zoom Fix:** Replaced the async `Animatable.snapTo` race inside the gesture loop with synchronous gesture state, transition-frame skip on finger lift, and single-finger-only inertial fling to eliminate random jumps when pinching and panning.
- **Native DNG Speed & Quality Upgrades:**
  - Bounded-batch parallel LJPEG92 tile encoding (up to 4 threads, bit-identical output — ~2.05 s full 50 MP DNG save on `V2514`).
  - Parallel 4-phase CFA noise measurement (`≥ 2 MP`, deterministic merge).
  - 4-thread Gallery DNG preview decoding (`DngProbe.cpp`).
  - DNG 1.3 optional `OpcodeList1` `FixBadPixelsList` from Camera2 `hotPixelMap`.
  - Single-frame measured `NoiseProfile` fallback when vendor HAL omits or zeros `sensorNoiseProfile`.

## What's New in Prism RAW 0.8.5

### Ported from Upstream [Rawr](https://github.com/adityawarmanfw/rawr) (`2a5b6e9..60f5ed3`, PRs `#247–#270`)
*(Includes upstream contributions from [`utalpt/rawr`](https://github.com/utalpt/rawr) and [`apos-fandango/rawr-xiaomi14u`](https://github.com/apos-fandango/rawr-xiaomi14u) merged into Rawr `main`.)*

- **Rexolution — 24 MP GPU Super Resolution for Rexture** (`#269`, `#270`, `adityawarmanfw/rawr`): Opt-in under **`Settings → Multiframe → Rexture → Rexolution`**. Refines completed 12.5 MP Rexture merges onto a finer `5648×4252` (24 MP) grid on the GPU (`~525 ms` on X300 Pro) with live **`24 MP`** top-bar badge. Mutually exclusive with Prism's `2× SR`, skipped on 50 MP / Quad Merge, and includes the `#270` memory-plan fix so phones with sufficient RAM aren't skipped.
- **Chroma Denoise Noise-Ceiling Cap & Merged Night DNG Noise** (`#259`, `#268`, `adityawarmanfw/rawr`): Prevents clean multiframe texture from being misread as noise (stopping desaturated fine detail), and improves noise measurement for merged low-light DNGs.
- **Highlight Color Rendering & Photo Viewfinder Accuracy** (`#247` with `utalpt/rawr` & `apos-fandango/rawr-xiaomi14u`, `#248` with `utalpt/rawr`): Inpaint Opposed keeps clipped warm lamps neutral white; Color Propagation distance-weights nearby colors; Photo viewfinder now shows **Photo's** highlight settings instead of Video's.
- **Lens-Switch Shutter Wait & Instant S/I Exposure** (`#250` with `apos-fandango/rawr-xiaomi14u` & `utalpt/rawr`): Presses right after a lens switch wait up to `2–3 s` for the new lens's exposure instead of silently dropping frames; changing shutter in `S` or ISO in `I` applies immediately without being swallowed by the total-exposure deadband.
- **Rexture Hot/Warm Pixel Removal & Major GPU/Memory Speedups** (`#257` with `utalpt/rawr`, `#253` & `#265` with `apos-fandango/rawr-xiaomi14u` & `utalpt/rawr`, `#251` with `apos-fandango/rawr-xiaomi14u`, `#254`, `#255`, `#260`, `#263`):
  - Automatic hot & faint warm pixel repair (`≥ 1/40 s`, non-quad Rexture), fp16 alignment pyramid, narrowed `3×3` half-res search, and overlapped GPU setup (`1354 → 1039 ms` on 30-frame 12 MP).
  - Local Tone pyramid rewrite (level-0 own buffer fixes 50 MP `8192×6144` blowouts on Adreno 750, `fp32` stills pre-Adreno 800, 12 MP scratch `77 → 36 MB`).
  - Parallel JPEG render engine build during merge (`~200 ms` faster after lens switch), per-look gainmap shaders (`23 → 9 ms`), GPU/RGBA16F 3D-texture DCP tables, every-other-frame viewfinder dehaze, and CPU-readable multiframe ring (`~270 ms` faster journal).
  - On `V2514` 50 MP captures, GPU denoise dropped from `853–1055 ms → 488.5 ms` and post-demosaic from `404–564 ms → 154.6 ms`.
- **Burst Reliability, CFA/Quad Fixes & `.craw` Burst Dumps** (`#256`, `#258` with `utalpt/rawr`, `#261`, `#262`, `#264`, `#266`, `#267`): Quick-tap burst metadata lifetime fix, journal `v21/v22` recovery preserving look/P3/crop, sensor CFA order fix when native RGB is off, quad flag preserved on saved burst reloads, `FrameRoute.h` centralization, and standard `_BURST.craw` dumps replacing `.rzsl`. *(Video backend fixes `#249/#251/#252` are included in C++ only; Prism stays photo-focused with zero video UI.)*

### Prism RAW Fixes & Polish (Phase 12G & Phase 13)
- **Full-Resolution MacroStack Focus Stacking & Steady MF:** Added `android:largeHeap="true"` and dynamic `180–420 MB` fusion memory budget so `STACK` outputs full **`~12.25 MP` (`3031×4043`)** instead of downscaling to `3.03 MP` (`1508×2012`); added lens-switch/diopter settle polling, per-frame MF re-assertion, auto-MF on mode entry, and tap-blocking during capture.
- **LUT & 3D Film Drum Overhaul:** Recalibrated 13 built-in looks' 4-ways chroma from nuclear `8–24%` to photographic ranges (shadows-only slate tint on `Nordic Matte`, cleaner `Kodak Gold`); imported `.cube` LUTs now start from a clean neutral base instead of inheriting previous tonemaps/B&W/chroma (fixing cold-boot orange-red casts); live `60 ms` PixelCopy previews stay active while the drum is open with a `450 ms` settle delay.
- **Default Image Quality, Telephoto Shutter & Logarithmic MF:** Default `Wavelet` denoise + `Medium` (3-iteration RL) sharpening with a one-time `v38 → v39` migration for existing installs; focal-length-aware handheld `shutterStartNs` (~`1/focal` with OIS) in `NativeCameraController.cpp`; logarithmic `FocusLadder.scrub()` with magnetic `NEAR`/`Hyperfocal`/`∞` detents and `3500 ms` loupe ceiling.
- **Prism Design System & UI Polish:** Strict 4/8pt tokens (`PrismSpace` / `PrismRadius` / `PrismSize` / `PrismSurface` / `PrismBorder` / `PrismType`), unclipped Pro mode refractive glass bubble mid-drag, widened `208.dp` LUT chip, non-truncating compact HUD, solid `#08090B` Settings subpage header with hairline divider (zero scrolled-text bleed), and **`24 MP`** top-bar chip for active Rexolution.

## What's New in Prism RAW 0.8.1

- **50 MP / High-Res RAW & Multi-Device Hotfix:**
  - Restored tapping the **active optical zoom stop** (`1×`, `3×`, `0.6×`, `3.5×`) on the bottom zoom pill to open the **Sensor Resolution** pop-out without interfering with horizontal stop-swiping or double-tap zoom ruler access.
  - Added compact top-bar spacing for narrower displays (`< 390 dp`, including vivo X300 Global `V2515`) so `12.5 MP` / `50 MP` and `RAW+JPG` never feel crowded.
  - Fixed high-resolution tier preservation across optical zoom switches (`H*`, `Q*`, `F*`, `*F`, `50MP`, `H*25`) and distinct resolution pop-out labels (vivo S50 Pro Mini `25 MP`, OPPO Find X9 Ultra `2x`).
  - Added automatic one-time recovery of missing built-in 50/200 MP photo-stream routes in stale custom (`user`) lens profiles without overwriting user edits.
  - Portrait mode now drops high-res routes to their standard binned sibling (matching Night & Stack) and restores the previous lens on exit.

## What's New in Prism RAW 0.8.0

- **Prism Leica Ground-Up UI Overhaul:**
  - Procedural seamless **Leica vulcanite pebble-leatherette camera-body texture** (`CameraBodyTexture`) across the top registration bar, telemetry strip, letterbox bezel, and lower rangefinder bay (cached `128×128` `ShaderBrush`, zero per-frame allocations).
  - **Brushed metallic Leica shutter** with fine concentric lathe marks, stationary outer chassis ring, progressive gunmetal/collar darkening on press, and inset red enamel dot.
  - **Machined micrometer dials** (`LeicaMicrometerWell`) with strictly per-tick Gaussian glow (`Off · Soft · Neon`), live requested EV readouts while scrubbing, and a **Photo Dial** switcher (`EV ▾ · ZOOM ▾ · DIAL ▸`).
  - **Origin-anchored spring pop-outs** across the entire top bar (`Sensor Resolution`, `Dynamic Range`, `Output Format`), telemetry strip (`Aspect`, `Highlight/ETTR`, `Monitoring`), and floating `3D Film-Stock Drum`.
  - **True `Full` (`20:9`) full-screen viewfinder** alongside native **`4:3`** sensor framing, aspect-inscribed composition grids, and strict active-rect tap-to-focus (black bars & lower bay never trigger focus).
  - **Structurally redesigned 4-bank Settings** (`Camera · Color · Files · System`) with live status cards, indexed search, section jump menu, and smooth pop-out activity transitions.
  - **Unclipped refractive zoom pill:** Droplet shader draws cleanly outside track clip bounds across `0.6 · 1× · 2 · 3.5 · 5 · 10`.
- **3D Film-Stock Drum & 18 Built-In Looks:**
  - True cylindrical **3D perspective film-canister drum** (`SnapPosition.Center` exact viewport centering, haptic center ticks, auto-apply on settle, and single unified strength chip).
  - **15 new everyday + niche looks** out of the box alongside `PRISM NTRL`, `AgX PRISM`, and `PRISM MONO`: `Portra 400`, `Kodak Gold`, `Classic Chrome`, `Fuji 400H`, `Ektar 100`, `Velvia Vivid`, `Leica Classic`, `Golden Hour`, `Cine 800T`, `Kodachrome 64`, `Tri-X Noir`, `Acros 100`, `Tokyo Neon`, `Teal & Orange`, and `Nordic Matte`.
  - All 15 new looks run on the razor-sharp **`~12–22 ms` GPU Tonemap (`Sigmoid`/`AgX`/`Filmic`) + `ColorBalanceRGB` + `ColorEqualizer`** pipeline (full SpektraFilm stocks remain intact in `Settings → Film Sim`).
- **MacroStack On-Device Focus Stacking (`STACK` Mode):**
  - Integrated the pure-Kotlin alignment and fusion engine from [MacroStack](https://github.com/macrostackapp/macrostack) (`Depth Map` / `DMAP` and `Pyramid` / `PMAX` merge methods, GPL-3.0).
  - Set Near (`A`) and Far (`B`) focus limits on the MF micrometer dial, pick `5F / 10F / 15F / 20F`, and tap shutter: Prism automatically drops to single-frame `12.5 MP` (disabling `HDR+` during bracketing), parks each MF step cleanly, fuses in the background to `PRISM_STACK_*.jpg` with EXIF metadata, optionally deletes temporary bracket frames (`AUTO` vs `KEEP`), and restores `50 MP / HDR+` and `AF` on exit.
- **Portrait Studio (On-Device Depth AI + Vulkan Linear-Light Bokeh):**
  - Optional on-demand MiDaS Small FP16 depth model (`~33.5 MB`, OpenCL GPU accelerated, private no-backup storage) keeps the base APK lean.
  - Scene-referred `RGBA16F` Vulkan optical bokeh (`Portrait.comp`) supporting `f/1.4–f/16`, tap-to-focus depth plane, and `Circular / Cat's-Eye / Biotar Swirl / Planar` iris shapes.
  - Live `PORTRAIT` mode (`35 / 50 / 85 mm` focal plates + micrometer aperture dial) and non-destructive Gallery refocus & full-res JPEG export (`PRISM_*_Portrait.jpg`).
- **Pro Darkroom & Ergonomics:**
  - **One-tap Auto-ETTR** (`Off · HL Safe · ETTR +0.5 · ETTR +1.0`).
  - **Focus Peaking color picker** (`Green · Red · Cyan · White`) wired end-to-end through C++/JNI/Vulkan.
  - **Optional Focus Loupe** (`Off · 2× · 4×` in `Settings → Monitoring`, default `Off` so MF never unexpectedly zooms the viewfinder).
  - **Non-destructive Gallery EXIF photo frames** (`Minimal · InfoStrip · GalleryCard` × `Light / Dark`) and **Golden Ratio / Diagonals / Golden Spiral** composition guides.

## What's New in Prism RAW 0.7.5

- **Native-Style Multi-Stop Zoom Pill & Cleaner Capture UI:** Floating viewfinder zoom pill (`0.6 ·· 1× ·· 2 ·· 3.5 ·· 5 ·· 10` on X300 Pro; adapts dynamically to `3×` on X300 / non-telephoto phones, and includes `7×` only on devices with verified hardware ISZ routes like `Z170`) with subtle dot dividers, variant picker morph on tapping an active optical stop (`1x`/`H1x`, `3.5x`/`H3.5x`), and drag/long-press to open the `0.6×–20×` precision ruler (showing `ISZ` / `CROP` badges). Includes a new **`Zoom Labels` (`1× / 2×` vs `mm`)** toggle in **`Settings → Display & Control`** (synced with `Control Center → Customize`), a cleaner top bar without the redundant zoom chip, a right-edge floating **`Monitor · Looks · Aspect`** quick stack, and a centered **`Photo · Pro · Night`** mode bar.
- **2× Multi-Frame Super Resolution (Opt-In, up to 50 MP from 12.5 MP):** Local Bayer kernel regression (`PRISM_SR`) over aligned RAW bursts (`Rexture` or `HDR+ Quality`, ≥3 frames, **`Settings → Multiframe → 2× Super Resolution`** with a live **`2× SR`** top-bar badge) reconstructing `8192×6144` 16-bit DNG + cropped JPEG (`~1.4 s` SR pass on Dimensity 9500). Includes dynamic worker offset buffers, `< 512×512` dimension guards, bracketed HDR headroom preservation, 1× `hotPixelMap` clearing, settings backup persistence (`prism_super_resolution_2x`), and safe native 1× fallback.
- **Dedicated Night Mode (`Photo · Pro · Night`):** Gyroscope-based handheld stability tracker (`NightStabilityTracker`) with a live **`HOLD STILL`** / stability ring capture overlay (`NightCaptureOverlay`), automatic burst-safe configuration, and clean flash/resolution gating.
- **Top-Bar HDR+ Controls, Inline Strips & Pro Ergonomics:** One-tap **`HDR+` / `Ultra HDR` / `Off`** chip with floating Liquid Glass inline option strips (`Format`, `HDR`), Pro double-tap Auto reset, and classic focal-length stops (`28–135 mm`).
- **Cross-Device DNG-Only Gallery & Zoom-Garble Fixes:** Raised native DNG preview ceiling (`1024 → 2048 px`) with safe striping clamp & float accumulation, hardened DNG detection & MediaStore persistence (fixing blank previews on vivo X300 `V2515` / Android 17), added `PreviewLoadState` error recovery & photo-access prompt, and built exact EXIF-aware `BitmapRegionDecoder` coordinate transforms (`GalleryRegionTransform`) to eliminate garbled tiles when zooming portrait/rotated photos.
- **Phase 9 Safe Hardware ISZ Findings (`V2514`):** Documented the 7-recipe live probe in [docs/vivo-x300-pro.md](docs/vivo-x300-pro.md) confirming safe `RAW16` preview sessions do not switch sensor mode on `V2514` without unstable `forceSensorMode`; `7×` is honestly gated to verified hardware ISZ profiles while 50 MP `H1x`/`H3.5x` continues to provide true 12.5 MP native-pitch crops.

## What's New in Prism RAW 0.7.0 (Titanium)

- **4A Titanium Identity & Custom Glass Gradients:** Machined titanium lens icon paired with configurable accents (**Solid**, **Prism**, **2-stop**, or **3-stop gradients**) in **Control Center → Customize**, propagated seamlessly across Capture, Control Center, Gallery, Auto-Updater, and Settings.
- **Honest `0.6×–20×` Digital Zoom:** Logarithmic Liquid Glass zoom ruler (`obsidian_zoom_trigger`), quick presets, and two-finger pinch-to-zoom with optical boundary hysteresis that preserves `50 MP` (`H1x`/`H3.5x`) variants on lens handoff. Live Vulkan preview, tap-to-focus, spot-AE, and face boxes track the exact crop window pixel-for-pixel; JPEGs crop honestly with zero upscaling and record `DigitalZoomRatio` EXIF while DNGs stay 100% full-frame raw.
- **Revamped Built-In Image Viewer:** Native-album-grade viewer with shared-element thumbnail open/close transitions, unified gesture arbitration (`HorizontalPager`, `1×–8×` pinch + `BitmapRegionDecoder` region tiling, double-tap `1:1`, inertial pan fling, single-tap chrome fade), finger-tracked **swipe-up Info Sheet** smoothly resizing and lifting the photograph, 4-channel **RGB + Luminance histogram**, separate **RAW / JPG spec switcher**, 5-column exposure strip (`ISO · Focal · EV · Aperture · Shutter`), Color/LUT and permission-free gated GPS metadata, **Copy EXIF**, synced bottom **filmstrip**, burst grouping, **Favorites**, `All / Favorites / RAW` filter, tap-toggle & hold-to-compare RAW vs JPG, and explicit deletion confirmation showing exact filenames, formats, and sizes.
- **Pro Controls & Smoothness Overhaul:** Per-axis **Auto** release on ISO/Shutter/EV, one-tap Pro **Reset**, subtle per-line ruler haptics, Favorite Looks pinned first, and `onTrimMemory` cache hygiene. Draw-loop allocation caching, isolated 10 Hz Pro header reads, and 80 ms heavy-sheet glass cadence cut Photo idle legacy jank **`76% → 23%`** (`p95 28 ms → 21 ms`), Control Center legacy jank **`48% → 8.8%`** (`Slow UI 10 → 1`, `Slow draws 62 → 29`), and reduced lint issues **`22 → 1`** (`VendorCameraGate` `PrivateApi` only).
- **vivo X300 Global (`V2515`) Support:** Dynamic probe-based routing for direct cameras `2/3/4` (`UW`, `1x`, `3x`) with sensor-gated experimental 50 MP photo routes alongside verified `V2514` and `V2502A`/`V2502DA` X300 Pro support.

## Liquid Glass UI Overhaul (Prism 0.6)

- **Prism Iridescent Glass Selection:** Selected controls, active toggles (`Flash`, `HL`, `50 MP`), `Photo · Pro` and lens pills, Control Center tiles, Looks cards, and Settings switches/sliders/QuickTiles use a cohesive **Violet → Pink → Blue** iridescent gradient rim and translucent tinted glass fill on deep obsidian surfaces.
- **Borderless Floating Control Center (`Quick · Exposure · Image · MEM · Customize`):** Triggered from bottom-right `...` or swiping down on the viewfinder — floats cleanly over the preview in a height-capped, vertically scrollable 5-tab sheet with 8-tap rim-tapered Fibonacci frost blur, removing legacy fallback drawer transitions and jitter.
- **Photo · Pro Stills Focus:** Video recording controls are removed across the capture deck, drawers, and Settings search so stills capture stays fast and unobstructed.
- **Built-in Liquid Glass Swipe Gallery & EXIF Viewer:** Tap the gallery thumbnail for an in-app swipeable review sheet (`GalleryReviewSheet`) pairing matching `.dng` + `.jpg` captures, `1×–8×` pinch zoom & `1:1` double-tap loupe, expandable EXIF + live luma histogram, one-tap Rextone Lab launch, and explicit in-app delete confirmation.
- **Refractive Lens & Mode Selectors (`LiquidSegmentedPill`):** Drag across lenses (`0.6×` / `15mm`, `1×` / `24mm`, `3.5×` / `85mm`) or swipe `Photo · Pro` with an AGSL droplet lens, spring lift, chromatic fringe, and haptic detents — with a toggleable **Zoom ratio / 35 mm focal-length (`mm`)** display in Customize.
- **Floating Viewfinder HUD & Pro Ergonomics:**
  - Compact/extended floating **Viewfinder HUD pill** (`focal length · f/stop · shutter · ISO · EV`, expands to show WB & focus distance) that dodges compact scopes automatically.
  - One-tap **`HL` Highlight Protection** chip in the top bar for instant highlight-weighted metering.
  - Pro Mode 5-tab Precision Dock (`ISO · Shutter · EV · WB · Focus`) with continuous **green Focus Peaking in `MF`** and a tactile **`NEAR → ∞`** manual focus ruler.
  - Smooth origin-anchored spring popouts for Monitoring, Aspect Ratio, Looks/LUTs (with collapsible strength slider), and White Balance.
- **Universal Hold-for-Detail Tooltips (`holdDetail`):** Press and hold controls across Capture, Control Center, Gallery, and all Settings pages (~1.2 s) for a concise frosted explanation banner.
- **Settings Liquid Glass Overhaul:** Frosted `GraphicsLayer` headers/menus, Apple iOS 26 gradient capsule switches, glass QuickTiles (`Grid`, `Level`, `Zebra`, `Timer`), glass selection pills, and sliders.

## Performance, Flash, Diagnostics & Pro Tools

- **Flash Fixed Across All Lenses (12.5 MP & 50 MP):** Full-size capture-stream lenses (`H1x` 50 MP, `H3.5x` 50 MP) now fire `FLASH_MODE_SINGLE` and `TORCH` reliably alongside standard `1x`/`UW`/`3.5x` single and multiframe captures. On vivo's Pro-mode high-res session, repeating requests keep `rawrAe` / live AE and AWB unlocked when Flash is active and use brief live torch pre-metering (~420 ms, scaled for strobe headroom) instead of freezing ISO/WB or saving black 50 MP frames.
- **Live HAL & ZSL Burst Ring Diagnostics:** Inspect active camera/physical IDs, sensor/kept RAW dimensions, ZSL burst ring slot usage (`ready / pinned / free / MB`), live RAW & viewfinder FPS, AF engine state, and output mode via `Control Center → Quick → HAL & ZSL Diagnostics`.
- **Idle Preview Power-Save (`Off / 15 s / 30 s`):** Throttles background glass sampling (~5 Hz) and telemetry polling when idle and wakes in `0 ms` on touch or shutter press (`Settings → Capture`).
- **Shutter Guard & Optional AF-Ready Gate:** Always-on `350 ms` lens-switch guard buffers taps until a live frame arrives; optional **Wait for Focus Lock** (`Settings → Capture`, default off) waits up to `300 ms` while AF is actively scanning in `AF` mode.
- **Per-Lens AWB Tint Calibration (`-15` to `+15`):** Independent Green ↔ Magenta white-balance tint trim per lens (`Settings → Lens → Colour`), applied consistently across viewfinder preview and JPEG renders without modifying raw DNG pixels.
- **In-App GitHub Releases Auto-Updater:** Automatically checks `PredatorWoah/Prism-RAW` releases at first boot / launch (every 6 hours) and prompts with an obsidian Liquid Glass **Update Available** dialog with changelog, in-app APK download progress, and package installer handoff — plus on-demand checks under `Settings → About → Check for updates`.

## Supported Device Models

Built-in Camera2/HAL profiles preserved from upstream `v0.5.2` alongside expanded vivo X300 Pro Global and China support:

| Device | Models (`ro.product.model`) | Status | Key Camera / RAW Capabilities |
| --- | --- | --- | --- |
| **vivo X300 Pro (Global)** | `V2514` (`PD2502BF_EX`) | Verified | `UW`, `1x`, `3.5x` (12.5 MP) + **`H1x` (8192×6144)** & **`H3.5x` (8160×6144)** 50 MP RAW + low-ISO decision wait + 50 MP flash pre-metering |
| **vivo X300 Pro (China)** | `V2502A` (verified), `V2502DA`, `PD2502*` | Verified (`V2502A`) | `UW`, `1x`, `3.5x`, `SELF` (`4080×3060`) + **`H1x` (8192×6144)** & **`H3.5x` (8160×6144)** 50 MP RAW + low-ISO decision wait |
| **vivo X300 Global** | `V2515` | Probe-based, experimental | `UW`, `1x`, `3x` with optional 50 MP `HUW`, `H1x`, `H3x` |
| **vivo X300 Ultra** | `V2562` (verified), `V2547A`, `V2547DA` | Upstream built-in | 14/35/85 mm (`RAW10` & `RAW16` DCG), `H14`/`H35`/`H85` 50 MP, **`F35`/`F85` 200 MP**, `Z170`/`Z340` ISZ crops |
| **vivo X200 Ultra** | `V2454DA` (verified), `V2454A`, `V2454` | Upstream built-in | 14/35/85 mm, `H14` (50 MP), `Q35`/`Q85` (50 MP Quad), `F85` (200 MP), `SELF` |
| **vivo S50 Pro mini** | `V2527A` (verified) | Upstream built-in | `uw`, `1x`, `3x`, `H1x`/`H3x` (50 MP), `H1x25`/`H3x25` (25 MP), `f` front |
| **OnePlus 12** | `CPH2573` (verified), `CPH2581`, `CPH2583`, `PJD110` | Verified (`CPH2573`) | `0.6x` (12 MP UW), `1x` (12.5 MP) + **`H1x` (8192×6144)** 50 MP, **`2x ISZ`** (`46 mm`), `3x` (16 MP `4624×3472`), **`6x ISZ`** (`140 mm`), `SELF` (8 MP) + **`HSELF32` (6560×4928)** 32 MP front RAW (10-bit `whiteLevel = 1023`) |
| **OnePlus Nord 5** | `CPH2707` (`OP6131L1`) | Probe-verified | `0.6x` (8 MP UW), `1x` (12.5 MP Main), `SELF` (12.5 MP Front) + **`H1x` (8192×6144)** & **`HSELF` (8192×6144)** 50 MP RAW via separate photo session + YUV companion (10-bit `whiteLevel = 1023`) |
| **OPPO Find X8 Ultra** | `PKJ110` | Upstream built-in | `0.6x`, `1x`, `2x`, `3x`, `5.7x`, `6x`, `12x`, `H1x` (50 MP), `F1x` front |
| **OPPO Find X9 Ultra** | `CPH2841`, `PMA110`, `PMA120` | Upstream built-in | 50 MP native Quad RAW, 50 MP remosaiced Bayer RAW, 200 MP RAW (root profile) |
| **Xiaomi 17 Ultra** | `25128PNA1G` (verified), `25128PNA1C`, `2512BPNDAG/C/I` | Upstream built-in | Normal, `DCG`/`DSG`, 50 MP (`0.6x`–`4.3x`), `200>50`/`200>25`/`200 SF`, `ISZ`, Front (`Normal`/`DAG`) |
| **Xiaomi 15 Ultra** | `25010PN30G`, `25010PN30I`, `25010PN30C` | Upstream built-in | 14/23/69/95 mm + 50 MP modes, `95mm DCG`, `46/200/380mm ISZ`, `21mm front` |
| **Generic Android RAW** | Fallback profile | Upstream built-in | Standard `RAW_SENSOR` / `RAW16` Camera2 fallback on non-listed devices |

## OnePlus 12 (`CPH2573`) & OnePlus Nord 5 (`CPH2707`), Verified RAW Details

Both OnePlus profiles use `RAW16` with standard 10-bit hardware sensor output (`black ≈ 64`, `white = 1023`). Full-resolution high-MP captures (`H1x`, `HSELF`, `HSELF32`) run through a dedicated `separatePhotoSession` with `usage = 0x100000` and a fixed `640×480` targeted YUV companion stream.

- **OnePlus 12 (`CPH2573`, Snapdragon 8 Gen 3 `SM8650`, Android 17):**
  - `0.6x` (`id 3`, IMX581): `4000×3000` (`12 MP`), standard RAW16.
  - `1x` (`id 0`, LYT-808): `4096×3072` (`12.5 MP`) + **`H1x`** (`8192×6144` `50 MP` separate photo session).
  - **`2x ISZ`** (`id 0`, `46 mm`): `4096×3072`, `org.codeaurora.qcamera3.sensor_meta_data.current_mode = [19]`, `30 fps`, visually confirmed `1×1` normal Bayer 2× sensor zoom.
  - `3x` (`id 4`, OV64B): `4624×3472` (`16 MP`), standard RAW16.
  - **`6x ISZ`** (`id 5`, physical `4`, `140 mm`): `4608×3456` (`16 MP`), `com.oplus.engineercamera.agingtest.mode.select = [20]` (`byte`, `sessionAndRequest`), `24.8 fps`, visually confirmed `1×1` normal Bayer 2× sensor zoom. Single-frame DNGs save cleanly via the new centered sub-active-array geometry fallback in `DngMetadataAdapter.cpp`.
  - `SELF` (`id 1`, IMX615): `3280×2464` (`8 MP`) + **`HSELF32`** (`6560×4928` `32 MP` separate photo session, vertical mirror).
  - Confirmed excluded: `48 MP` UW (`8000×6000`) & `64 MP` Tele (`9248×6944`) crash camera service with preview; no hardware DCG / 12–16-bit mode was present in either the RawLens probe (`447` `sensor_mode_info` entries, all `bitDepth = 10`) or Rawr diagnostics (`1,088` audited frames, all `whiteLevel = 1023`).
- **OnePlus Nord 5 (`CPH2707`, Snapdragon 8s Gen 3 `SM8635`, Android 17):**
  - `0.6x` (`id 3`): `3264×2448` (`8 MP`), standard RAW16.
  - `1x` (`id 2`): `4096×3072` (`12.5 MP`) + **`H1x`** (`8192×6144` `50 MP` separate photo session).
  - `SELF` (`id 1`): `4096×3072` (`12.5 MP`) + **`HSELF`** (`8192×6144` `50 MP` separate photo session, vertical mirror).

## vivo X300 Global (`V2515`)

The December 2026 Camera2 probe returned standard RAW frames on direct cameras 2, 3, 4 and 5. Prism prefers 2 for main, 3 for telephoto and 4 for ultrawide. Camera 5 reports a much longer focal length. It does not replace the normal telephoto.

The experimental 50 MP RAW and JPEG path requires matching RAW16 preview geometry and a matching sensor mode. It requests 8160 × 6144 on the main and ultrawide, or 8192 × 6144 on the telephoto. JPEG size depends on the active crop. These full-size captures still need verification on a base X300. If the provider rejects a mode, select the standard lens. The 16320 × 12288 sensor entry alone does not establish a working 200 MP RAW output.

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
