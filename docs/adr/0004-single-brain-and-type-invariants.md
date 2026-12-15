# ADR 0004: Single-Brain State Machine, Type-Level Invariants, and DRY Single Source of Truth

- **Status:** Accepted
- **Date:** 2026-12-15

## Context

Outdoor AR software combines tight physical math (quaternions, unit rays, angles in degrees vs radians, distances in meters), multiple coordinate frames (Android sensor ENU vs display-remapped OpenGL camera view), and mutually exclusive runtime modes (Pure 3DoF, ARCore Live with optional recording, and ARCore MP4 Replay).

When these invariants are represented only by bare `Float` parameters and independent boolean flags (`isRecording`, `isReplaying`, `activeReplayUri`, `mode`), entire classes of bugs remain representable and only fail on physical hardware:

1. **Illegal state combinations and races:** Separate booleans allow contradictory states (for example, recording while replaying, or two Compose effects racing to launch replay and resume a live ARCore session simultaneously).
2. **Cross-mode data leakage:** Passing a nullable live IMU parameter into a shared frame-processing path makes it easy to accidentally blend a stationary desk phone's live gyro into a recorded MP4 replay.
3. **Unit and frame mix-ups:** Bare `Float` arguments silently accept radians where degrees are expected, non-unit quaternions or zero vectors in slerp/triangulation, or unremapped Android sensor quaternions directly in OpenGL rendering.
4. **Configuration drift (violating DRY):** Duplicating landmark coordinates across a PNG generator script, app code, and regression tests allows assets and tests to silently diverge.

## Decision

Enforce correctness at compile time and through a single canonical state and data boundary:

1. **Single-Brain State Machine (Make Illegal States Unrepresentable):**
   - Represent operating mode and sub-phases with an exhaustive `sealed interface ArSessionMode` (`Pure3DoF`, `ArCoreLive(recording: RecordingPhase)`, `ArCoreReplay(datasetUri: Uri, playback: PlaybackPhase)`) transitioned exclusively through a pure `ArEngineReducer.reduce(state, action)` function.
   - Express frame tracking inputs via a sealed `TrackingInput` hierarchy so `ReplayFrameInput` has **no** `liveImu` field at the type level, making desk-IMU contamination of MP4 replay impossible to compile.
   - Eliminate scattered, duplicated boolean flags across UI composables and controllers; UI renders from and dispatches actions to this single state brain.
2. **Zero-Cost Value-Class Units and Refined Math Types:**
   - Use Kotlin `@JvmInline value class` wrappers (`Degrees`, `Radians`, `Meters`, `PositiveMeters`, `Opacity`, `Seconds`) with explicit conversions (`toRadians()`, `toDegrees()`) and smart constructors (`PositiveMeters.ofOrNull`, `Opacity.clamped`) so unit mismatches fail at compile time with zero heap allocation overhead.
   - Use smart-constructed refined math types (`UnitQuaternion`, `UnitVec3`) with private constructors so unnormalized quaternions and zero-length ray directions cannot enter slerp, matrix conversion, or two-ray triangulation.
   - Tag coordinate frames distinctly (`SensorWorldRotation` vs `DisplayAlignedRotation`) so raw Android sensor rotations cannot be passed into OpenGL without explicit display-rotation remapping.
3. **DRY Single Source of Truth:**
   - Store canonical domain data (such as garden/Dinefwr landmark coordinates, labels, and styling in `app/src/main/assets/garden_landmarks.json`) in one version-controlled manifest consumed by asset generators (`tools/`), runtime Kotlin code, and regression tests alike.

## Consequences

### Positive
- Eliminates whole categories of runtime AR bugs (boolean races, replay/IMU cross-talk, degree/radian swaps, unnormalized math inputs, unremapped display orientations) at compile time.
- Pure `ArEngineReducer` transitions are 100% deterministic and exhaustively testable in fast JVM unit tests without Android framework mocks.
- Landmark or configuration updates happen in one manifest file and propagate automatically to generated assets, runtime rendering, and CI regression checks.

### Negative / Trade-offs
- Adds modest boilerplate for value-class wrappers, sealed state definitions, and explicit conversions at Android SDK boundaries (such as `SensorEvent.values` and ARCore `Pose`).
- Requires discipline during code review to resist re-introducing convenience `Float` overloads or local UI boolean mirrors that bypass the single brain.
