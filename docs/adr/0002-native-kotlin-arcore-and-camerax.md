# ADR 0002: Native Kotlin, Jetpack Compose, ARCore, CameraX, and OpenGL ES 3.0

- **Status:** Accepted
- **Date:** 2026-12-15

## Context

We need to choose a client technology stack for the Pixel 7 outdoor AR PoC that:
- Gives direct, low-latency access to Android `SensorManager` (`TYPE_GAME_ROTATION_VECTOR`), CameraX `PreviewView`, and ARCore `Session`/`Frame`/`TrackingState`.
- Allows fine-grained control over EGL translucency (`EGL_ALPHA_SIZE = 8`, `PixelFormat.TRANSLUCENT`) so transparent 360-degree RGBA PNG spheres blend directly over the live camera preview.
- Builds and tests fast in standard Gradle CI (JDK 21, `ktlint`, `detekt`, JUnit, Android Lint) without heavyweight proprietary editor licenses or multi-gigabyte engine runtimes.
- Leaves a direct path to ARCore Geospatial API (`Earth` / `TerrainAnchor`) for Dinefwr Park.

Alternatives considered:
1. **Unity + AR Foundation + ARCore Extensions:** Strong 3D authoring and future iOS portability, but significantly heavier CI/build loop and more friction wiring custom Android `TYPE_GAME_ROTATION_VECTOR` `PAUSED`-state pose overrides and transparent CameraX overlays.
2. **Flutter / React Native with AR plugins:** Adds platform-channel indirection between camera textures, OpenGL contexts, and high-rate IMU callbacks.
3. **Native Android (Kotlin + Jetpack Compose + CameraX + ARCore + OpenGL ES 3.0):** Direct SDK access, tiny APK, zero bridge overhead, deterministic pure-Kotlin unit testing for all math and pose-guard logic.

## Decision

Build the proof-of-concept as a **native Android Kotlin + Jetpack Compose** application (`com.dewijones.outdoorar`) using:
- **CameraX** (`PreviewView` in `COMPATIBLE` / `TextureView` mode) + **OpenGL ES 3.0** (`GLSurfaceView` with translucent EGL config) for the Pure 3DoF Transparent Sphere mode.
- **ARCore SDK (`com.google.ar:core`)** for 6DoF session management, tracking state, and hit-testing in Hybrid mode.
- **Android `SensorManager` (`TYPE_GAME_ROTATION_VECTOR`)** exposed via Kotlin `StateFlow` for magnetometer-free orientation and `PAUSED`-state IMU fallback.
- **Pure Kotlin math modules (`ar/math/`)** decoupled from Android framework classes so quaternion slerp, display-rotation remapping, two-ray triangulation, and sky-dome UV math run as fast host JVM JUnit tests.

## Consequences

### Positive
- Fast Gradle build and CI verification (`ktlintCheck`, `detekt`, `testDebugUnitTest`, `lintDebug`, `assembleDebug`) with no external engine toolchain required.
- Exact control over EGL alpha compositing, ARCore pose overrides, and lifecycle cleanup.
- Clean separation between Android platform glue and host-testable pure Kotlin AR math.

### Negative / Trade-offs
- Android-only for the PoC (no out-of-the-box iOS build; acceptable since Google Pixel 7 is the target device and Dinefwr Park validation starts on Android).
- Full PBR 3D asset rendering (e.g. Roman fort `.glb` reconstructions) will later integrate Google Filament on top of this same Kotlin + ARCore foundation.
