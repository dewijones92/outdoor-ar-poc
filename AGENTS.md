# AGENTS.md

Engineering instructions and invariants for AI coding agents working in `dewijones92/outdoor-ar-poc`.

## Repository Purpose

Native Android (Kotlin + Jetpack Compose) outdoor AR proof-of-concept targeting Google Pixel 7, combining:
1. A Pure 3DoF Transparent 360-degree Sphere mode (CameraX + OpenGL ES 3.0 translucent sphere + `TYPE_GAME_ROTATION_VECTOR`).
2. An ARCore 6DoF Hybrid mode (local 6DoF world layer + 3DoF Sky Dome + `TYPE_GAME_ROTATION_VECTOR` `PAUSED`-state fallback + slerp/off-screen anti-jump filter).

This runtime is the direct foundation for an outdoor heritage AR app for the Roman forts at Dinefwr Park, Llandeilo, Carmarthenshire.

The pure brain (math, geo, scene models and meshes, state reducers) lives in the Kotlin Multiplatform `shared` module so that the Android app and the PWA in `web/` use the same code (see [docs/adr/0007-kotlin-multiplatform-shared-brain.md](docs/adr/0007-kotlin-multiplatform-shared-brain.md)). Screens are not shared. The PWA is a thin TypeScript shell over the brain's JavaScript build, with look-around (3DoF) mode only for now (see [docs/adr/0008-pwa-web-shell-and-capability-notices.md](docs/adr/0008-pwa-web-shell-and-capability-notices.md)).

## Repository Layout

```text
.github/
  ISSUE_TEMPLATE/         Structured issue forms (bug, feature, outdoor AR field test)
  workflows/
    pr-quality.yml        PR title/body, secret/size guard, YAML and markdown link checks
    android-ci.yml        JDK 21 + Gradle ktlint, detekt, app and shared unit tests, lint, debug APK
    web-ci.yml            Shared JS library, PWA typecheck, Vitest, Playwright smoke test, GitHub Pages deploy
    ai-review.yml         Posts the `AI review` commit status: has CodeRabbit reviewed the PR's head?
  PULL_REQUEST_TEMPLATE.md
.coderabbit.yaml          CodeRabbit review configuration and path instructions
docs/
  architecture.md         Hardware realities, dual-layer pipeline, Dinefwr bridge
  adr/                    Architecture Decision Records
shared/                   Kotlin Multiplatform brain: jvm() for Android, js(IR) for the PWA
  src/commonMain/kotlin/com/dewijones/outdoorar/
    ar/math/              Units, quaternion, rotation, Mat4, camera lens, device-orientation angles,
                          triangulation, sky-dome math, pose filter, trace codec
    ar/geo/               GPS fix choice, north averaging, survey session, and scene anchoring
    ar/scene/             Scene models, geo offsets, scene JSON codec, transforms
    ar/scene/mesh/        Procedural meshes, shaders, draw plan, ray picking, object dragging, render snapshot
    ar/state/             Single-brain actions, state, reducers, viewport gestures, status text and log lines
    ar/capability/        DeviceCapability: the one list of what the app needs, used by Android and the PWA
    ar/capture/           TelemetrySummary (used by the reducer)
    ar/text/              FixedDecimal: common replacement for String.format("%.Nf")
  src/jsMain/kotlin/com/dewijones/outdoorar/web/
                          @JsExport facade for the PWA: WebEngine and WebCatalog
  src/commonTest/         kotlin.test tests, run on the JVM and on Node.js
  src/jsTest/             Tests of the @JsExport facade, run on Node.js
  src/jvmTest/            JVM-only tests (FixedDecimal parity with String.format)
  src/testFixtures/       Test fixtures compiled into both shared and app tests
app/
  src/main/
    assets/               Bundled transparent 360 equirectangular test PNG
    java/com/dewijones/outdoorar/
      ar/capture/         Field capture recording, bundle packing, sharing and upload
      ar/math/            GZIP stream reader for sensor traces
      ar/scene/           File-backed SceneRepository and Android location provider
      ar/scene/mesh/      OpenGL ES scene object renderer
      ar/sensor/          Magnetometer-free TYPE_GAME_ROTATION_VECTOR tracker, one-off scene surveyor
      ar/sphere/          Translucent OpenGL ES 3.0 inverted-sphere renderer
      ar/arcore/          ARCore session wrapper, IMU fallback, anti-jump pose guard
      ui/                 Jetpack Compose camera + sphere overlay + controls + HUD
  src/test/               JUnit tests for Android-side code, trace replay and sphere assets
web/                      PWA shell: TypeScript + Vite + vite-plugin-pwa over the shared brain's JS build
  index.html              Start page and the camera view
  capabilities.html       Info page, one section per DeviceCapability
  src/brain.ts            The only import of the Kotlin library (@shared/brain)
  src/capabilities/       Support checks, the notice queue and its view, the info page
  src/sensors/            Orientation feed and the one-off GPS + compass survey
  src/render/             WebGL2 renderer using the shared shaders and meshes
  tests/unit/             Vitest unit tests
  tests/e2e/              Playwright smoke test (headless Chromium, fake camera)
tools/ci/                 AI review gate script and its tests
config/detekt/            Detekt static analysis ruleset
gradle/                   Version catalog (libs.versions.toml) and Gradle wrapper
```

## Build, Lint, and Test Commands

Set `ANDROID_HOME` to the local Android SDK (for example `/home/dewi/code/android-sdk`) and run:

```bash
./gradlew ktlintCheck detekt testDebugUnitTest :shared:allTests lintDebug assembleDebug
```

All six tasks must exit 0 with zero errors before opening or updating a PR. `:shared:allTests` runs the shared tests on the JVM and on Node.js (Gradle downloads Node.js on first use).

For a change to `web/` or to `shared/src/jsMain`, also build the brain's JavaScript library and run the web checks, as the `web-ci` job does:

```bash
./gradlew :shared:jsBrowserProductionLibraryDistribution
cd web
npm ci
npm run typecheck
npm run test:unit
npm run build
npx playwright install chromium
npm run test:e2e
```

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
8. **Type-level units, refined math, and frame safety:** Use `@JvmInline value class` units (`Degrees`, `Radians`, `Meters`, `PositiveMeters`, `Opacity`, `Seconds`, and the double-precision `PreciseDegrees` and `PreciseRadians` for geographic maths and browser orientation angles), smart-constructed `UnitQuaternion`/`UnitVec3`, and distinct coordinate-frame tags (`SensorWorldRotation` vs `DisplayAlignedRotation`) so unit swaps, unnormalized math, and unremapped sensor orientations fail at compile time.
9. **DRY single source of truth:** Keep shared landmark definitions and domain constants in one canonical manifest consumed by generators, runtime code, and tests rather than duplicating numeric constants.
10. **One shared brain, platform-free:** Code in `shared/src/commonMain` must not use Android, `java.*`, `javax.*`, `String.format`, `System.*` or `synchronized`. Format numbers with `FixedDecimal`, generate ids with `kotlin.uuid.Uuid`, and pass time and new ids into reducers through actions so they stay pure. Put new pure logic in `shared`, not in `app`, so the Android app and the PWA cannot drift (see [docs/adr/0007-kotlin-multiplatform-shared-brain.md](docs/adr/0007-kotlin-multiplatform-shared-brain.md)). Tests for shared code use `kotlin.test` in `commonTest` and must pass on both the JVM and JS.
11. **Thin web shell:** `web/` holds browser plumbing only (DOM, camera, sensor events, storage, WebGL2 calls, timers). Anything that decides behaviour, such as placement, dragging, surveys, north, status text, capability texts, shaders and meshes, lives in `shared` and reaches the shell through the `@JsExport` facade in `shared/src/jsMain`. Import the library only through `web/src/brain.ts`. The compass is read only during the one-off north survey, as on Android (invariant 2), and `absolute` `deviceorientation` readings never drive the camera. Survey callbacks carry their survey id. Scene writes go through `SceneStore.saveIfUnchanged` so a stale tab cannot overwrite or resurrect another tab's record, and sensors, camera and surveys stop while the page is hidden (ADR 0008, section 6). Keep the web UI on a light theme.
