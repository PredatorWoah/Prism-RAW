<p align="center">
  <img src="docs/assets/rawr-logo.png" alt="Rawr logo" width="200">
</p>

# Rawr

An Android RAW based camera application with GPU image processing, film simulation, JPEG/DNG
capture, video recording, and DNG renderer.

Requires RAW camera access and compatible Vulkan hardware. General device compatibility is not yet established.

## vivo X300 Pro (V2514) — Verified RAW Support

Tested on `PD2502BF_EX_A_17.1.20.8.W30` (Dimensity 9500 / MT6993, Android 17). Native **50 MP RAW DNG** works reliably on both the Main (`H1x`) and 3.5x Telephoto (`H3.5x`) lenses — including in indoor/dim light — alongside standard 12.5 MP RAW on UW, 1x, and 3.5x. Every captured DNG was fully decoded pixel-by-pixel with `native/tinydng` (16/16 populated tiles, black ≈ 64, white = 1023, no 2×2 upscaling/replication).

| Lens | Resolution | CFA | Status | Notes |
| --- | --- | --- | --- | --- |
| `UW` | `4080 x 3060` (12.5 MP) | GRBG | Working | 16/16 tiles verified |
| `1x` | `4096 x 3072` (12.5 MP) | BGGR | Working | 16/16 tiles verified |
| `3.5x` | `4080 x 3072` (12.5 MP) | BGGR | Working | 16/16 tiles verified |
| **`H1x`** | **`8192 x 6144` (50 MP)** | BGGR | **Working** | `seamlessMode=259`, `highResolutionDngType=1`, `sensorMode=1` |
| **`H3.5x`** | **`8160 x 6144` (50 MP)** | BGGR | **Working** | Verified at preview ISO 317 → settles to ISO 50 before capture |
| `200 MP RAW` | `16320 x 12288` (cam 3) | — | Blocked in HAL | Pro Mode caps at 50 MP (`0x103`); 200 MP High-Res explicitly skips `RAW16` (`needAssignRaw16` returns `false`) |

- **How 50 MP RAW works (`H1x` / `H3.5x`):** In Photo mode, tap the selected `1x` or `3.5x` lens a second time to pick `H1x` or `H3.5x`. Under the hood, RAWR acquires Vivo's `vivoFullSize` gate (key 40, restored to `0` on close) and sends Pro High-Res tags (`ai_highresolution=1`, `is_pro_mode=1`, `current_ui_module=16`, `advance_fullsize=1` on decision/still). Because Vivo's HAL drops back to 12.5 MP above `preview_iso > 500` (`getProRawCaptureControlInfo`), commit `5a80625` (`fullSizeDecisionReady()`) waits up to 6 decision callbacks for `ISO <= 100` (or the sensor minimum) so stale high-ISO frames don't trigger a fallback. On live indoor tests at preview ISO 317, it waited three callbacks, fired on the fourth at ISO 50, and saved full `8160 x 6144` DNGs.
- **Why 200 MP RAW isn't enabled:** Confirmed across both Global `V2514` (`com.matthew.rawlens.probe` v2.07 + ~55 targeted `Shot23` live probes + live Stock Camera watch) and Chinese `V2502A` probe logs, no legitimate Camera2 path delivers a populated `16320 x 12288` `RAW_SENSOR` buffer. ARM64 disassembly of the vivo VCF/VAS/VAF HAL libraries proves three independent walls:
  - **Pro Mode (`0x600`) is hard-capped at 50 MP:** `AdvanceHighResSLController::decideSeamlessResult` only emits `seamlessMode=0x103` (50 MP `FULL_BAYER` mode 9) or `1`/`2`, and `getProRawCaptureControlInfo` only sets `needRemosaic=2` (50 MP). Requesting `16320 x 12288` `RAW_SENSOR` in Pro Mode fills at most a `4/16` (`8160 x 6144`) or `1/16` (`4080 x 3072`) top-left corner.
  - **200 MP High-Res (`0x1101` / `0x304`) explicitly skips app `RAW16`:** `getNiceHex200mCaptureControlInfo` hardcodes `["niceHex200m", "frameselectOnly"]` (2 algos), and `CaptureDecisionRule::needAssignRaw16` returns `false` whenever `numAlgos == 2 && containsAlgo("frameselectOnly")`. Even well below `ScenedetectTuningParams.json` thresholds (`aeLuxIndex=161.08 <= 200.0`, ISO `50` / gain `1.0 <= 4.0`, `1.9 ms <= 33 ms`), `16320 x 12288` `RAW_SENSOR` always returns `0/16` (all zeros).
  - **Forcing RAW/ProRAW or alternate formats deadlocks or aborts:** `vivo.control.is_ProRaw_on=1/2` (`CopyNodeCaptureDecisionRule`, `0xf -> 0xd -> 0x10`) or `ultra_highresolution=1 + advance_fullsize=1` times out at 30 s across all tested sessions (even with 36 KB OTP supplied via `remosaicOTPData`); `RAW10` at `16320 x 12288` aborts `cameraserver` (`__ubsan_handle_negate_overflow_minimal_abort`); `RAW_PRIVATE` fails `createStreamLocked`.
- **Front 50 MP note (`V2502A` logs):** The Chinese `V2502A` `rawlens-check-logs` report also confirmed `HSELF` (front camera 1, `8160 x 6144` quad Bayer, `colour blocks 2`), which is not yet added to the `V2514` profile.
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
`com.rawr.camera.debug`; release uses `com.rawr.camera`.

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
