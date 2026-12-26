# outdoor-ar-poc 🏛️

**First read [how we work](https://github.com/dewijones92/semel-scriptum-ubique-valet/blob/main/working-rules.md)**, the rules all
of Dewi's repositories share: building, testing, pull requests, reviews and batches. To print it:
`gh api -H 'Accept: application/vnd.github.raw' repos/dewijones92/semel-scriptum-ubique-valet/contents/working-rules.md`.
This file holds only what is different or easy to get wrong here.

## Repository Purpose

Native Android (Kotlin + Jetpack Compose) outdoor AR proof-of-concept targeting Google Pixel 7, combining:
1. A Pure 3DoF Transparent 360-degree Sphere mode (CameraX + OpenGL ES 3.0 translucent sphere + `TYPE_GAME_ROTATION_VECTOR`).
2. An ARCore 6DoF Hybrid mode (local 6DoF world layer + 3DoF Sky Dome + `TYPE_GAME_ROTATION_VECTOR` `PAUSED`-state fallback + slerp/off-screen anti-jump filter).

This runtime is the direct foundation for an outdoor heritage AR app for the Roman forts at Dinefwr Park, Llandeilo, Carmarthenshire.

The pure brain (math, geo, scene models and meshes, state reducers) lives in the Kotlin Multiplatform `shared` module so that the Android app and the PWA in `web/` use the same code (see [docs/adr/0007-kotlin-multiplatform-shared-brain.md](docs/adr/0007-kotlin-multiplatform-shared-brain.md)). Screens are not shared. The PWA is a thin TypeScript shell over the brain's JavaScript build, with look-around (3DoF) mode everywhere (see [docs/adr/0008-pwa-web-shell-and-capability-notices.md](docs/adr/0008-pwa-web-shell-and-capability-notices.md)) and walk-around AR (6DoF, WebXR) in Chrome on Android phones that have ARCore (see [docs/adr/0012-web-walk-around-ar.md](docs/adr/0012-web-walk-around-ar.md)). iPhones and iPads have a walk-around experiment with the closed 8th Wall engine, off by default (see [docs/adr/0015-walk-around-on-iphone-with-8th-wall.md](docs/adr/0015-walk-around-on-iphone-with-8th-wall.md)).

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
npx playwright install chromium webkit
npm run test:e2e
```

`npm run test:update` needs the site of the version before in `web/sites/before`, and `npm run test:pictures` only fits the pictures that CI makes. `phonetest` needs an emulator. CI runs all three.

## Rules of This Repository

- **Tests for the pure brain** use `kotlin.test` in `shared/src/commonTest` and must pass on both the JVM and JS. Tests for
  Android-side code use JUnit in `app/src/test`. Maths, coordinate transforms and tracking states need edge cases with a known
  answer.
- **An update must never break what worked or lose what people made** (see [docs/testing-pyramid.md](docs/testing-pyramid.md) and
  [docs/adr/0014-testing-pyramid.md](docs/adr/0014-testing-pyramid.md)). A repair starts with a failing test, at the lowest level
  that can show the fault. A change to stored data keeps the update test and every frozen sample green: add samples, never change
  old ones. Look at every new picture before you approve it. Never add a retry, or make a test looser, to get it green.
- **Commit messages are Conventional Commits** too, not only pull request titles.
- **A comment is welcome for one thing only:** maths, OpenGL or EGL order, or a hardware quirk that the code cannot show.
- **A decision about tracking, rendering, a dependency or how this repository runs** gets a record in `docs/adr/`, in the same
  pull request.

## AR Domain Invariants

Preserve these invariants when modifying or extending AR code (see [docs/adr/0004-single-brain-and-type-invariants.md](docs/adr/0004-single-brain-and-type-invariants.md)):

1. **Transparent sphere compositing:** `GLSurfaceView` must configure an 8-bit alpha EGL chooser (`EGL_ALPHA_SIZE = 8`), `holder.setFormat(PixelFormat.TRANSLUCENT)`, and `setZOrderMediaOverlay(true)`, and CameraX `PreviewView` must use `PreviewView.ImplementationMode.COMPATIBLE` (`TextureView`) so alpha transparency blends over the live camera rather than rendering an opaque black surface.
2. **Magnetometer-free 3DoF orientation:** Use `Sensor.TYPE_GAME_ROTATION_VECTOR` (gyro + accelerometer only), not `TYPE_ROTATION_VECTOR`, to eliminate compass snaps near metal fences, poles, and vehicles. The one permitted use of `TYPE_ROTATION_VECTOR` is the short, one-off north measurement that places a saved scene; its result must never reach the camera orientation (see [docs/adr/0005-compass-once-for-north-never-for-tracking.md](docs/adr/0005-compass-once-for-north-never-for-tracking.md)).
3. **Sensor lifecycle safety:** Register and unregister `SensorManager` listeners strictly on resume/pause so backgrounded sessions never leak sensors or battery.
4. **No `InstantPlacement` auto-refinement snaps:** Do not rely on ARCore `InstantPlacement` auto-refinement for mid/far outdoor anchors; use Plane/Depth within ~5 m and two-ray triangulation for distant targets (6 m to 15 m).
5. **Continuous tracking through `PAUSED`:** When `camera.trackingState != TrackingState.TRACKING`, keep rendering smoothly by carrying orientation forward from `TYPE_GAME_ROTATION_VECTOR` deltas rather than freezing or hiding AR content.
6. **On-device privacy:** Nothing is ever sent automatically: no camera frames, ARCore point clouds, sensor readings, or user-selected PNGs. There are two ways out, and each needs the person's own taps: a recording (Field Capture on Android, Record a problem on the web) that the person starts, sees described, and then shares or saves; and a photo on the web that the person takes, sees, and then shares or saves. A photo stays in memory, is never stored, logged or recorded by the app, holds no place, and is gone when its sheet closes. The page never asks WebXR for `camera-access`. The web camera video is off unless they tick it for that recording. Coordinates belong only in the scene file: never put them in logs, telemetry, recordings, photos, or capture bundles (see [docs/adr/0009-web-diagnostics-recordings.md](docs/adr/0009-web-diagnostics-recordings.md) and [docs/adr/0017-web-photo-button.md](docs/adr/0017-web-photo-button.md)).
7. **Single-brain state machine:** Represent mutually exclusive modes (`Pure3DoF`, `ArCoreLive`, `ArCoreReplay`) and tracking inputs with exhaustive `sealed interface` hierarchies transitioned through a pure reducer; never scatter competing mode booleans across composables and controllers.
8. **Type-level units, refined math, and frame safety:** Use `@JvmInline value class` units (`Degrees`, `Radians`, `Meters`, `PositiveMeters`, `Opacity`, `Seconds`, and the double-precision `PreciseDegrees` and `PreciseRadians` for geographic maths and browser orientation angles), smart-constructed `UnitQuaternion`/`UnitVec3`, and distinct coordinate-frame tags (`SensorWorldRotation` vs `DisplayAlignedRotation`) so unit swaps, unnormalized math, and unremapped sensor orientations fail at compile time.
9. **DRY single source of truth:** Keep shared landmark definitions and domain constants in one canonical manifest consumed by generators, runtime code, and tests rather than duplicating numeric constants.
10. **One shared brain, platform-free:** Code in `shared/src/commonMain` must not use Android, `java.*`, `javax.*`, `String.format`, `System.*` or `synchronized`. Format numbers with `FixedDecimal`, generate ids with `kotlin.uuid.Uuid`, and pass time and new ids into reducers through actions so they stay pure. Put new pure logic in `shared`, not in `app`, so the Android app and the PWA cannot drift (see [docs/adr/0007-kotlin-multiplatform-shared-brain.md](docs/adr/0007-kotlin-multiplatform-shared-brain.md)). Tests for shared code use `kotlin.test` in `commonTest` and must pass on both the JVM and JS.
11. **Thin web shell:** `web/` holds browser plumbing only (DOM, camera, sensor events, storage, WebGL2 calls, timers). Anything that decides behaviour, such as placement, dragging, surveys, north, status text, capability texts, shaders and meshes, lives in `shared` and reaches the shell through the `@JsExport` facade in `shared/src/jsMain`. Import the library only through `web/src/brain.ts`. The compass is used only for the one-off north survey, as on Android (invariant 2). A problem recording may note compass readings, but they never reach the camera or a scene's placement, and `absolute` `deviceorientation` readings never drive the camera. Drawing, taps and drags use the pose from when the picture was taken, and surveys use the live pose (see [docs/adr/0010-web-picture-lens-delay-and-solid-shell.md](docs/adr/0010-web-picture-lens-delay-and-solid-shell.md)). The app measures its lens and picture delay itself from small grey copies of the camera's picture, which stay in memory and are never stored, logged or recorded; a match by hand wins, and doubt changes nothing (see [docs/adr/0013-web-matches-its-camera-and-hides-behind-real-things.md](docs/adr/0013-web-matches-its-camera-and-hides-behind-real-things.md)). In walk-around AR the pose, the projection and the picture come from the same frame of its `WalkSource` (WebXR, or 8th Wall on iPhone and iPad), so there is no lens, delay or smoothing there; `WalkReducer` holds its phases, `WalkAlignment` joins its world to look-around's, and `web/src/walk/` holds the calls to the source only (see [docs/adr/0012-web-walk-around-ar.md](docs/adr/0012-web-walk-around-ar.md)). The 8th Wall engine stays behind a switch that is off by default, is not fetched before that, and is never opened up, changed or committed; the page's Content-Security-Policy and `eighthWallReal.spec.ts` guard that it contacts nobody, and neither may be loosened without the owner (see [docs/adr/0015-walk-around-on-iphone-with-8th-wall.md](docs/adr/0015-walk-around-on-iphone-with-8th-wall.md)). Light and shadows are decided in `shared` (`ar/light`, `ShadowPlan`). The sun's height and direction, and the direction of a shadow, together with the time tell roughly where somebody is, so they are never logged or recorded; doubt about the light looks like a neutral day (see [docs/adr/0016-light-shadows-surfaces-and-the-fort.md](docs/adr/0016-light-shadows-surfaces-and-the-fort.md)). Survey callbacks carry their survey id. Scene writes go through `SceneStore.saveIfUnchanged` so a stale tab cannot overwrite or resurrect another tab's record, and sensors, camera and surveys stop while the page is hidden (ADR 0008, section 6). Keep the web UI on a light theme.
