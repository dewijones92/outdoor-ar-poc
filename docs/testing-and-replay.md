# Testing, ARCore Dataset Recording, and Deterministic Replay

This repository combines two complementary verification layers so outdoor AR tracking regressions can be caught both in GitHub Actions CI and against real Pixel 7 field captures.

## 1. Automated CI Regression Suite (Headless JVM)

Every Pull Request executes `./gradlew ktlintCheck detekt testDebugUnitTest lintDebug assembleDebug` in `.github/workflows/android-ci.yml`. Beyond unit tests for quaternion math, two-ray triangulation, sky-dome projections, and `SphereMesh` inside-facing winding, the suite runs two deterministic regression tests:

- **`SensorTraceReplayTest`**: replays two complementary traces parsed through the shared `SensorTraceCodec` into `AntiJumpPoseFilter`:
  - **Synthetic garden walk trace** (`app/src/test/resources/traces/garden_walk_regression_trace.json`, 120 frames / 4 s at 30 fps): enforces zero slerp lag during brisk 72 deg/s IMU-matched sweeps, bounded per-frame angular steps (no single-frame teleport) on an injected 12 deg ARCore loop-closure snap, convergence within 0.6 s after relocalization, and frozen 6DoF translation with smooth IMU carry-through across a 15-frame `PAUSED` sky-tilt dropout and recovery.
  - **Sanitized real Pixel 7 field capture trace** (`app/src/test/resources/traces/pixel7_real_field_capture_trace.json`, 515 deduplicated 30 fps frames / 18 s from real Pixel 7 outdoor turns): locks in real hardware IMU-to-camera exposure phase lead (~33-66 ms) and enforces strictly increasing timestamps, finite unit quaternions, bounded per-frame angular steps, and zero false slerp blends on smooth outdoor motion.
- **`SphereAssetRegressionTest`**: reads `app/src/main/assets/sample_garden_sphere.png` directly in JVM, validates its 2048x1024 RGBA dimensions and >85% transparent background, and verifies via `SkyDomeMath` and `SphereMesh` that all four painted test markers (Cat, Dog, Bird, Dinefwr Fort Gate) align with opaque pixels while open sky stays fully transparent.

Run the full suite locally:

```bash
export ANDROID_HOME=/path/to/android-sdk
./gradlew ktlintCheck detekt testDebugUnitTest lintDebug assembleDebug
```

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
- Only lightweight, privacy-sanitized numeric traces (`app/src/test/resources/traces/*.json`) belong in version control for CI regression checks. Any slice derived from real hardware must contain only relative local pose/orientation numbers with re-zeroed relative `timeSec`/`timestampNs` (zero raw boot-uptime/wall-clock timestamps, zero GPS/location data, zero user notes, and zero video/images), while full raw bundles are archived exclusively in the private companion repository (`dewijones92/outdoor-ar-captures`).
