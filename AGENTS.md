# AGENTS.md

Engineering instructions and invariants for AI coding agents working in `dewijones92/outdoor-ar-poc`.

## Repository Purpose

Native Android (Kotlin + Jetpack Compose) outdoor AR proof-of-concept targeting Google Pixel 7, combining:
1. A Pure 3DoF Transparent 360-degree Sphere mode (CameraX + OpenGL ES 3.0 translucent sphere + `TYPE_GAME_ROTATION_VECTOR`).
2. An ARCore 6DoF Hybrid mode (local 6DoF world layer + 3DoF Sky Dome + `TYPE_GAME_ROTATION_VECTOR` `PAUSED`-state fallback + slerp/off-screen anti-jump filter).

This runtime is the direct foundation for an outdoor heritage AR app for the Roman forts at Dinefwr Park, Llandeilo, Carmarthenshire.

## Planned Repository Layout

```text
.github/
  ISSUE_TEMPLATE/         Structured issue forms (bug, feature, outdoor AR field test)
  workflows/
    pr-quality.yml        PR title/body, secret/size guard, YAML and markdown link checks
    android-ci.yml        JDK 21 + Gradle ktlint, detekt, unit tests, lint, debug APK
    ai-review.yml         Posts the `AI review` commit status: has CodeRabbit reviewed the PR's head?
  PULL_REQUEST_TEMPLATE.md
.coderabbit.yaml          CodeRabbit review configuration and path instructions
docs/
  architecture.md         Hardware realities, dual-layer pipeline, Dinefwr bridge
  adr/                    Architecture Decision Records
app/
  src/main/
    assets/               Bundled transparent 360 equirectangular test PNG
    java/com/dewijones/outdoorar/
      ar/math/            Pure Kotlin quaternion, rotation, triangulation, sky-dome math
      ar/geo/             Pure Kotlin GPS fix choice, north averaging, and scene anchoring
      ar/sensor/          Magnetometer-free TYPE_GAME_ROTATION_VECTOR tracker, one-off scene surveyor
      ar/sphere/          Translucent OpenGL ES 3.0 inverted-sphere renderer
      ar/arcore/          ARCore session wrapper, IMU fallback, anti-jump pose guard
      ui/                 Jetpack Compose camera + sphere overlay + controls + HUD
  src/test/               JUnit unit tests for math and tracking logic
tools/ci/                 AI review gate script and its tests
config/detekt/            Detekt static analysis ruleset
gradle/                   Version catalog (libs.versions.toml) and Gradle wrapper
```

## Build, Lint, and Test Commands

Set `ANDROID_HOME` to the local Android SDK (for example `/home/dewi/code/android-sdk`) and run:

```bash
./gradlew ktlintCheck detekt testDebugUnitTest lintDebug assembleDebug
```

All five tasks must exit 0 with zero errors before opening or updating a PR.

## Mandatory Workflow Rules

- **PR-only policy:** Never commit or push directly to `main`. Always work on a topic branch (`feat/`, `fix/`, `chore/`, `docs/`, `refactor/`, `test/`) and open a Pull Request.
- **Parallel work isolation:** When working alongside other branches or agents, use a separate `git worktree` rather than sharing a working directory.
- **AI review gate:** Every PR needs a CodeRabbit review of its head commit before it can merge (the `AI review` commit status, [docs/adr/0006-coderabbit-reviews-every-pull-request.md](docs/adr/0006-coderabbit-reviews-every-pull-request.md)). Comment `@coderabbitai review` on the PR after opening it and after every push, and answer or resolve its threads. If the status is stuck, re-run the gate with `gh workflow run ai-review.yml -f pr=<number>`. Never remove the check from the ruleset yourself: that is the owner's call.
- **Conventional Commits:** Every commit message and PR title must follow Conventional Commits (`<type>(<scope>): <summary>`).
- **No emojis:** Never include emojis in commits, PR titles, PR descriptions, docs, or source code.
- **No trivial comments:** Keep Kotlin code clean and self-explanatory. Put rationale in commit messages, PR descriptions, and ADRs. Reserve inline comments for non-obvious math, OpenGL/EGL subtleties, or hardware quirks.
- **No secrets or large files:** Never commit keystores, `local.properties`, credentials, or files larger than 5 MB.

## AR Domain Invariants

Preserve these invariants when modifying or extending AR code (see [docs/adr/0004-single-brain-and-type-invariants.md](docs/adr/0004-single-brain-and-type-invariants.md)):

1. **Transparent sphere compositing:** `GLSurfaceView` must configure an 8-bit alpha EGL chooser (`EGL_ALPHA_SIZE = 8`), `holder.setFormat(PixelFormat.TRANSLUCENT)`, and `setZOrderMediaOverlay(true)`, and CameraX `PreviewView` must use `PreviewView.ImplementationMode.COMPATIBLE` (`TextureView`) so alpha transparency blends over the live camera rather than rendering an opaque black surface.
2. **Magnetometer-free 3DoF orientation:** Use `Sensor.TYPE_GAME_ROTATION_VECTOR` (gyro + accelerometer only), not `TYPE_ROTATION_VECTOR`, to eliminate compass snaps near metal fences, poles, and vehicles. The one permitted use of `TYPE_ROTATION_VECTOR` is the short, one-off north measurement that places a saved scene; its result must never reach the camera orientation (see [docs/adr/0005-compass-once-for-north-never-for-tracking.md](docs/adr/0005-compass-once-for-north-never-for-tracking.md)).
3. **Sensor lifecycle safety:** Register and unregister `SensorManager` listeners strictly on resume/pause so backgrounded sessions never leak sensors or battery.
4. **No `InstantPlacement` auto-refinement snaps:** Do not rely on ARCore `InstantPlacement` auto-refinement for mid/far outdoor anchors; use Plane/Depth within ~5 m and two-ray triangulation for distant targets (6 m to 15 m).
5. **Continuous tracking through `PAUSED`:** When `camera.trackingState != TrackingState.TRACKING`, keep rendering smoothly by carrying orientation forward from `TYPE_GAME_ROTATION_VECTOR` deltas rather than freezing or hiding AR content.
6. **On-device privacy:** Never transmit camera frames, ARCore point clouds, sensor readings, or user-selected PNGs off the device. Coordinates belong only in the scene file: never put them in logs, telemetry, or capture bundles.
7. **Single-brain state machine:** Represent mutually exclusive modes (`Pure3DoF`, `ArCoreLive`, `ArCoreReplay`) and tracking inputs with exhaustive `sealed interface` hierarchies transitioned through a pure reducer; never scatter competing mode booleans across composables and controllers.
8. **Type-level units, refined math, and frame safety:** Use `@JvmInline value class` units (`Degrees`, `Radians`, `Meters`, `PositiveMeters`, `Opacity`, `Seconds`), smart-constructed `UnitQuaternion`/`UnitVec3`, and distinct coordinate-frame tags (`SensorWorldRotation` vs `DisplayAlignedRotation`) so unit swaps, unnormalized math, and unremapped sensor orientations fail at compile time.
9. **DRY single source of truth:** Keep shared landmark definitions and domain constants in one canonical manifest consumed by generators, runtime code, and tests rather than duplicating numeric constants.
