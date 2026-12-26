# Field Capture and GitHub Releases Guide

This guide covers installing signed debug APKs directly on a Pixel 7 from GitHub Releases and capturing outdoor field telemetry (and ARCore datasets) for offline debugging and CI regression testing. Section 5 covers recording a problem in the web app.

## 1. Installing APKs on Pixel 7 from GitHub Releases

Every push to `main` and every version tag (`v*.*.*`) automatically builds and verifies the app in GitHub Actions (`.github/workflows/release.yml`), then publishes the APK to GitHub Releases:

- **Latest preview build (`latest-preview`):** rolling pre-release updated automatically on every `main` merge (`outdoor-ar-poc-latest-preview.apk`).
- **Tagged milestone builds (e.g. `v0.1.0`):** immutable GitHub Releases (`outdoor-ar-poc-v0.1.0.apk`).

To install directly on Pixel 7 without a USB cable:

1. Open the GitHub Releases page for `dewijones92/outdoor-ar-poc` in Chrome on the Pixel 7.
2. Tap the `.apk` asset under the release you want (`outdoor-ar-poc-v0.1.0.apk` or `outdoor-ar-poc-latest-preview.apk`).
3. Open the downloaded `.apk` and allow "Install unknown apps" for Chrome if prompted.
4. Check the top HUD card in the app to confirm the installed version and commit SHA (for example `v0.1.0 (abc1234)`).

### Updating an installed build

Release builds are now signed with one permanent key, so a newer build installs over an older one and keeps your saved scenes.

Builds up to and including `v0.2.0`, and `latest-preview` builds from before this change, were each signed with a different throwaway key. Android refuses to update from those (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`), so moving from one of them needs one last uninstall. **Uninstalling deletes your saved scenes, along with any field captures and ARCore recordings still on the phone.** Share or copy off any captures and recordings you want to keep first. Scenes cannot be exported from the app.

To check that an APK came from this repository's release workflow, compare its certificate with the permanent one:

```bash
apksigner verify --print-certs outdoor-ar-poc-latest-preview.apk
# SHA-256: fdad0c10e7c0c98471ca75dca76f91971e3c7ab6ef12f80a6c48208100fc1ea9
```

Builds you make yourself, and the APK artifacts attached to Pull Request checks, still use an ordinary debug key. They do not install over a release build.

## 2. Field Capture Mode

The **Field Capture** button works in both **3DoF Sphere** mode and **ARCore Hybrid** mode:

1. Tap **Field Capture** to start recording:
   - In **3DoF Sphere** mode, records live `TYPE_GAME_ROTATION_VECTOR` orientation, yaw/pitch, yaw nudge, and frame timing.
   - In **ARCore Hybrid** mode (when ARCore is active), coordinates ARCore MP4 recording alongside per-frame ARCore + IMU telemetry.
2. Walk, pan, or tilt toward the sky to exercise outdoor tracking behavior.
3. Tap **Stop Capture**. The app packs a single self-contained archive in `field_captures/capture_<YYYYMMDD_HHMMSS>_<gitSha>.zip` containing:
   - `capture_metadata.json` — app version, commit SHA, build timestamp, device/Android/ARCore version, mode, opacity, yaw nudge, landmark count, optional user note, and telemetry summary (never contains tokens or secrets).
   - `telemetry.csv` — human-readable per-frame summary (`frame,elapsed_sec,mode,tracking,yaw_deg,pitch_deg,roll_deg,slerp_blended,frame_delta_ms`).
   - `sensor_trace.json` — full quaternion + pose trace serialized via `SensorTraceCodec` in the exact schema consumed by `SensorTraceReplayTest`.
   - `arcore_dataset.mp4` — included when captured during an active ARCore Hybrid session (streamed uncompressed into the zip so large MP4s stay fast and low-memory).

## 3. Sending a Capture Bundle Privately

After stopping a capture, the **Field Capture Ready** dialog offers two private transfer options:

### Option A: Share / Drive (Zero Setup)

Tap **Share / Drive** to open the Android Sharesheet via `FileProvider` and send the `.zip` directly to Google Drive, Nearby Share / Quick Share, or email. No credentials or tokens are required.

### Option B: 1-Tap Private GitHub Upload (Optional)

You can upload capture archives directly to the private companion repository `dewijones92/outdoor-ar-captures` as GitHub Release assets:

1. On GitHub, open **Settings -> Developer settings -> Personal access tokens -> Fine-grained tokens**.
2. Click **Generate new token** with:
   - **Repository access:** Only select repositories -> `dewijones92/outdoor-ar-captures`
   - **Repository permissions:** `Contents: Read and write` (no other permissions needed)
3. In the app, tap **Settings**, confirm the repository slug (`dewijones92/outdoor-ar-captures`), paste the fine-grained PAT, and tap **Save**.
   - The PAT is encrypted at rest using Android Keystore (AES-256-GCM) and is never logged or written into capture archives.
   - Tap **Clear Stored PAT** at any time to remove it.
4. On any finished capture, add an optional note and tap **Upload GitHub**. The app creates a timestamped release in the private captures repo and streams the `.zip` asset directly over HTTPS.

## 4. Replaying Captured Traces in CI

A recording from the Android app or the web app becomes a permanent regression test like this:

1. Turn it into a trace. The tool reads only `sensor_trace.json`, copies only the numbers of the motion, starts the clock at zero, and leaves coordinates, notes, scene names, dates and pictures behind:
   ```bash
   python3 tools/trace_from_recording.py capture_20261225_101500_abc1234.zip tent-slides-left \
     --says "The tent slides left when the phone turns right" --from 12 --to 20
   ```
   Keep the part short with `--from` and `--to`, in seconds. The zip itself never goes into this repository.
2. `RecordedProblemsReplayTest` now replays it through `SensorTraceCodec` and `AntiJumpPoseFilter`. It checks that every pose is a real direction and that looking around never lags behind the phone.
3. Those checks hold for any recording, so they may pass although the problem is there. Add a test for what went wrong this time, see it fail, and then repair the code.
4. If `arcore_dataset.mp4` was captured, copy it to the Pixel 7 and load it via **ARCore Hybrid -> Replay MP4** to check the picture as well.

A trace holds how the phone moved and what was drawn. It cannot show a fault in the camera's picture, the screen or the browser: those need a browser test ([the testing pyramid](testing-pyramid.md)).

## 5. Recording a Problem in the Web App

The web app makes the same kind of file on any phone, including an iPhone ([ADR 0009](adr/0009-web-diagnostics-recordings.md)). It never contains coordinates or scene names.

### What to ask an iPhone user to do

Send them this:

> 1. Open the link in Safari and tap **Record a problem**, then **Start recording**.
> 2. Tap **Start**, and say yes to motion and the camera.
> 3. Tap **New scene**, give it a name, and place three objects.
> 4. Stand still. Turn slowly left, then right, a few times. Then do it faster.
> 5. Tap **Stop** at the top. Write what you saw, for example "the tent slid to the left".
> 6. Tap **Share** and send the file to me. If there is no share sheet, it is in the Files app, under Downloads.

If it has already gone wrong, they tap **Record**, then **Report a problem just now**, which keeps the last minute.

To judge whether objects keep up with the picture, ask them to tick **Also record the camera's picture** first, and to point the phone away from people.

To answer the compass question in ADR 0008, ask for a recording with the phone tilted back past upright, towards something whose direction you know.

### Reading and replaying it

- `sensor_trace.json` has the Android format, so section 4 works for it as it is. It holds the pose each frame was drawn with.
- `motion.csv` has the browser's own readings, with `event_ms` and `arrival_ms` on the page's clock. A steady gap between the two is the sensor's delay. `compass_heading_deg` next to `beta_deg` answers the question about readings past upright.
- `events.jsonl` has one JSON object per line. Look for `frame-rate`, which also says `picture_delay_ms` and whether it was `measured` or `estimated`, the lens in use (`lens_deg`) and who set it (`lens_from`), and why the app has not matched itself to the camera yet (`pairs_refused`, `last_match`); for `tap`, with what it did; and for `log-warn` and `error`.
- `walk` lines in `events.jsonl` follow walk-around AR ([ADR 0012](adr/0012-web-walk-around-ar.md)): its phase, the height the ground was found at, and how many metres the phone was from its start. `source=` says whether the poses came from `webxr` or from the `8th-wall` experiment, and `tracking=` what that engine said about its tracking. Its version is under `walk` in `capture_metadata.json`. `telemetry.csv` marks those frames `web_walk_around`, with `PAUSED` while the phone had lost its place.
- `capture_metadata.json` says which commit it was, so check that one out first.

These files belong in the private `dewijones92/outdoor-ar-captures` repository, never in this one.
