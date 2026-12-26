# Testing, ARCore Dataset Recording, and Deterministic Replay

[The testing pyramid](testing-pyramid.md) says which level of test catches what, and where a new test belongs. This page describes the sensor traces, the ARCore datasets and the evidence.

This repository combines two complementary verification layers so outdoor AR tracking regressions can be caught both in GitHub Actions CI and against real Pixel 7 field captures.

## 1. Automated CI Regression Suite (Headless JVM)

Every Pull Request executes `./gradlew ktlintCheck detekt testDebugUnitTest :shared:allTests lintDebug assembleDebug` in `.github/workflows/android-ci.yml`.

Tests for the shared brain (quaternion math, two-ray triangulation, sky-dome projections, the inside-facing sphere geometry, the pose filter, GPS and north averaging, scene picking and dragging, the scene file format, and the reducers) live in `shared/src/commonTest` and use `kotlin.test`. `:shared:allTests` runs each of them twice: on the JVM (`:shared:jvmTest`) and as JavaScript on Node.js (`:shared:jsTest`), so a difference between the Android and web builds fails CI. `shared/src/jvmTest` holds JVM-only checks, such as `FixedDecimal` matching `String.format` exactly.

Tests for Android-side code (field capture, `SceneRepository` files, the `SphereMesh` OpenGL buffers, and the screen interactions) stay in `app/src/test` and run with `testDebugUnitTest`. Fixtures used by both, such as `GeoFixture` and `ViewportFixture`, live in `shared/src/testFixtures` and are compiled into both test source sets. The app suite also runs two deterministic regression tests:

- **`SensorTraceReplayTest`**: replays two complementary traces parsed through the shared `SensorTraceCodec` into `AntiJumpPoseFilter`:
  - **Synthetic garden walk trace** (`app/src/test/resources/traces/garden_walk_regression_trace.json`, 120 frames / 4 s at 30 fps): enforces zero slerp lag during brisk 72 deg/s IMU-matched sweeps, bounded per-frame angular steps (no single-frame teleport) on an injected 12 deg ARCore loop-closure snap, convergence within 0.6 s after relocalization, and frozen 6DoF translation with smooth IMU carry-through across a 15-frame `PAUSED` sky-tilt dropout and recovery.
  - **Full untrimmed 63.5 s real Pixel 7 field capture trace** (`app/src/test/resources/traces/pixel7_garden_63s_trace.json.gz`, 1,865 deduplicated 30 fps frames / ~140 KB gzipped): replays the entire 63.5 s outdoor capture through Kotlin `AntiJumpPoseFilter` + `RotationMath` offline in < 1 s, enforcing strictly increasing timestamps, finite unit quaternions, bounded angular steps, and zero false slerp blends, while exporting the exact per-frame Kotlin filtered poses to `app/build/reports/ar-replay/pixel7_garden_63s_filtered.json`.
- **`SphereAssetRegressionTest`**: reads `app/src/main/assets/sample_garden_sphere.png` directly in JVM, validates its 2048x1024 RGBA dimensions and >85% transparent background, and verifies via `SkyDomeMath` and `SphereGeometry` that all four painted test markers (Cat, Dog, Bird, Dinefwr Fort Gate) align with opaque pixels while open sky stays fully transparent.

## 1b. External Test Datasets (`datasets/manifest.json`) and Automated Visual CI Replay

Large raw ARCore `.mp4` test videos are stored outside git history as versioned public GitHub Release assets (`test-datasets-v1`) and referenced strictly by SHA-256 hash in `datasets/manifest.json`:

```bash
# 1. Run Kotlin unit tests (exports app/build/reports/ar-replay/pixel7_garden_63s_filtered.json)
export ANDROID_HOME=/path/to/android-sdk
./gradlew ktlintCheck detekt testDebugUnitTest :shared:allTests lintDebug assembleDebug

# 2. Download and SHA-256-verify the full 63.5 s Pixel 7 ARCore MP4 into git-ignored datasets/cache/
python3 tools/fetch_datasets.py

# 3. Composite Kotlin filtered 360-degree sphere output onto the full 63.5 s video + generate jitter diagnostics
python3 tools/render_ci_ar_preview.py --save-sample-frames
```

This produces inspectable CI artifacts (uploaded on every PR by `.github/workflows/android-ci.yml` as `ar-visual-replay-preview`):
- `app/build/reports/ar-replay/ci_ar_output.mp4` -- full 63.5 s portrait video compositing our app's exact Kotlin-filtered 360-degree transparent sphere (`app/src/main/assets/sample_garden_sphere.png`) + HUD telemetry onto the real Pixel 7 recording.
- `app/build/reports/ar-replay/jitter_report.png` -- 3-panel diagnostic chart comparing raw Pixel 7 ARCore, IMU, and Kotlin filtered yaw/pitch/steps across all 63.5 s.
- Automated assertions fail CI if the rendered video is corrupt, duration diverges, overlay coverage drops near zero, or false slerp blends exceed threshold.

Run the full suite locally:

```bash
export ANDROID_HOME=/path/to/android-sdk
./gradlew ktlintCheck detekt testDebugUnitTest :shared:allTests lintDebug assembleDebug
```

## 1c. The Web App in CI

`web-ci` runs the Vitest unit tests, an update test, a comparison with approved pictures ([how](testing-pyramid.md#approving-pictures)), and Playwright in two browsers:

- **Chromium with a made-up camera, location and motion:** scenes, sheets, object pictures, losing and getting back the graphics context, matching the lens by hand, the app matching itself to a made-up camera that turns, a refused and a taken camera, a stand-in for walk-around AR with and without a real wall, a stand-in for the 8th Wall engine, the real 8th Wall engine with a watch on every address it could contact, a 360-pixel phone, and a recording that is saved, opened and searched for coordinates.
- **WebKit, Safari's engine, with an iPhone's screen size:** the start page, starting without a camera, recording, stopping and saving, walking with a stand-in for the 8th Wall engine, and loading the real one. It is not a real iPhone: it has no motion sensors, iOS permission questions, share sheet or camera, so those need a person with a phone ([field capture guide](field-capture-and-releases.md#5-recording-a-problem-in-the-web-app)).

If `eighthWallReal.spec.ts` reports an address that is not our own site, or something that the page's lock had to stop, don't change the test: ask the owner first ([ADR 0015](adr/0015-walk-around-on-iphone-with-8th-wall.md)). A search for `dewidebug [privacy]` in the log finds each address.

## 1d. Evidence for a Pull Request

A claim under "📸 Evidence" in a pull request points at something CI made, and the reviewer judges it ([ADR 0006](adr/0006-coderabbit-reviews-every-pull-request.md)):

- **A test**, by a part of its name. `android-ci` keeps the results of the app, shared and emulator tests, and `web-ci` those of the Vitest and Playwright tests.
- **A picture of the web app**, by its id: the screenshots in `web/tests/e2e/`, such as `04-scene-with-cube`. For a new one, add `` page.screenshot({ path: `${SHOTS}/<id>.png` }) `` to a test that already has the screen open. The id is small letters, digits and dashes.
- **A picture of the Android app** on the emulator, by the id that `AppOnAPhoneTest` gives it, such as `phone-after-the-update`.
- **The replay chart**, as `jitter-report`: raw ARCore, IMU and Kotlin-filtered poses over the 63.5 s capture.

The frames of the replay video are left out, because they show a real garden. The emulator has no ARCore, so a claim about ARCore needs a unit test, or a check on a Pixel 7 described in the pull request.

## 2. Recording an ARCore Dataset on Pixel 7

ARCore's Recording and Playback API records synchronized camera frames, IMU gyro/accelerometer streams, and ARCore metadata into a single `.mp4` dataset so you can reproduce an exact garden walk or Dinefwr Park field run repeatedly indoors at your desk.

1. Install the debug APK onto your Pixel 7:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
2. Switch the app to **ARCore Hybrid** mode and take a 2-second micro-walk so ARCore locks tracking.
3. Tap **Rec** in the control deck, walk your test route (for example, a 20-second garden pan, fence approach, and sky tilt, or a Dinefwr Park viewpoint sweep), and tap **Stop Rec**.
4. Recordings are written to app-private external storage on the device (`Android/data/com.dewijones.outdoorar/files/arcore_datasets/arcore_<timestamp>.mp4`) with `autoStopOnPause = true` so backgrounding cleanly finalizes the file.

Pull recorded datasets to your local machine (keep them in the gitignored `datasets/` folder):

```bash
mkdir -p datasets
adb pull /sdcard/Android/data/com.dewijones.outdoorar/files/arcore_datasets/. datasets/
```

## 3. Replaying a Recorded ARCore Dataset Deterministically

1. Push a saved dataset back to any Pixel 7 (or pick it directly from device storage):
   ```bash
   adb push datasets/arcore_20261215_140000.mp4 /sdcard/Download/
   ```
2. In **ARCore Hybrid** mode, tap **Replay MP4** and select the recorded `.mp4` dataset via Android's document picker.
3. The controller pauses and recreates the ARCore `Session`, binds the URI via `Session.setPlaybackDatasetUri(uri)` prior to `Session.resume()`, and drives the exact same hybrid pose guard and 360-degree sphere renderer over the recorded frames.
4. Tap **Exit Replay** at any time to close the playback session and return to the live rear camera.

## 4. Privacy Hygiene for Public Repositories

Never commit real outdoor garden or field-test `.mp4` recordings to this public repository:
- Personal videos and ARCore datasets contain home surroundings, visual geometry, and sensor metadata, and typically exceed GitHub's 5 MB artifact limit enforced by `pr-quality.yml`.
- Both `datasets/` and `*.mp4` are explicitly listed in `.gitignore` to prevent accidental commits.
- Only lightweight, privacy-sanitized numeric traces (in `app/src/test/resources/traces/`) belong in version control for CI regression checks. Any slice derived from real hardware must contain only relative local pose/orientation numbers with re-zeroed relative `timeSec`/`timestampNs` (zero raw boot-uptime/wall-clock timestamps, zero GPS/location data, zero user notes, and zero video/images), while full raw bundles are archived exclusively in the private companion repository (`dewijones92/outdoor-ar-captures`).
