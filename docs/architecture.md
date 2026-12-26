# Outdoor AR Architecture

This document defines the tracking, rendering, and anti-jump architecture for `outdoor-ar-poc` on Google Pixel 7, and how it evolves into an outdoor heritage AR experience for the Roman forts at Dinefwr Park, Llandeilo, Carmarthenshire.

## 1. Google Pixel 7 Hardware Realities

Design choices in this repository are grounded in empirical outdoor testing on Google Pixel 7 (overcast UK garden footage with ~180 deg panning, 4-6 m walking parallax, a 10-15 m bare winter tree, up to 47% featureless sky, and fast ~68 deg/s dim-light pans):

| Subsystem | Pixel 7 Reality | Architectural Implication |
| :--- | :--- | :--- |
| ARCore Tier | Tier-1 first-party certified; calibrated camera-to-IMU extrinsics and hardware timestamps | Reliable 6DoF visual-inertial odometry (VIO) whenever textured ground, masonry, or wooden fencing is visible. |
| Main Camera | 50 MP binned (~82 deg diag FOV), OIS; ARCore takes raw camera control | Good overcast SNR, but dim shutter speeds (~1/53 s) blur fast pans and can temporarily drop tracking to `PAUSED`. |
| Depth Hardware | No LiDAR and no ToF sensor (LDAF autofocus only) | 100% reliant on software monocular Depth-from-Motion. |
| ARCore Depth API | `DEPTH16` buffer encodes 0-65.5 m, but practical accuracy is ~0.5 m to 5 m | Usable for nearby fences (1-5 m); unusable for 10-15 m bare branches, thin wires, or blank sky. |
| IMU and GNSS | 6-axis IMU + magnetometer + dual-frequency GNSS (L1+L5) | `TYPE_GAME_ROTATION_VECTOR` gives gravity-locked pitch/roll (0 deg tilt drift) and ~0.5-2 deg/min yaw drift while ignoring magnetic interference from metal poles and fences. |

## 2. Dual Operating Modes

The proof-of-concept supports two selectable modes sharing the same math, sensor, and rendering foundation:

### Mode A: Pure 3DoF Transparent Sphere
- **Camera:** CameraX `PreviewView` in `ImplementationMode.COMPATIBLE` (`TextureView`).
- **Overlay:** Translucent OpenGL ES 3.0 inverted sphere (`EGL_ALPHA_SIZE = 8`, `PixelFormat.TRANSLUCENT`, `setZOrderMediaOverlay(true)`) textured with a 360-degree equirectangular RGBA PNG.
- **Orientation:** `Sensor.TYPE_GAME_ROTATION_VECTOR` remapped for display rotation, plus user horizontal drag yaw-nudge.
- **Strengths:** Zero scan friction, zero jumps when panning into blank sky or moving quickly in dim light, ideal for stationary overlooks and testing 360-degree visual overlays.
- **Limitation:** Does not track translation; nearby foreground objects slide with the viewer if you walk several meters.

### Mode B: ARCore 6DoF Hybrid
- **Layer 1 (Local 6DoF World):** ARCore 6DoF anchors placed via Plane/Depth hit-testing within ~5 m (e.g. dog on a wooden fence) or two-ray triangulation at ~6-15 m (e.g. cat in a distant tree trunk fork).
- **Layer 2 (Camera-Centered 3DoF Sky Dome):** Fixed virtual radius dome that follows `camera.position` and rotates with fused orientation (e.g. bird gliding in featureless sky or 360-degree horizon overlay).
- **Anti-Jump Pose Guard:** Bridges `PAUSED` states via `TYPE_GAME_ROTATION_VECTOR` rotation deltas and smoothly blends loop-closure pose updates.

## 3. Hybrid Anti-Jump Pipeline

```mermaid
flowchart LR
    CAM["Pixel 7 Camera + IMU"] --> AR["ARCore Session (6DoF VIO)"]
    IMU["SensorManager\nTYPE_GAME_ROTATION_VECTOR"] --> GUARD["Pose Guard and\nAnti-Jump Filter"]
    AR -->|"Pose + TrackingState"| GUARD

    GUARD -->|"TRACKING: fused 6DoF pose\nPAUSED: hold pos + IMU delta\nRelocalize: slerp / off-screen blend"| SCENE["Dual-Layer Scene"]

    SCENE --> L1["Layer 1: Local 6DoF World\nFence (<5m Plane/Depth)\nTree (~12m 2-Ray Triangulation)"]
    SCENE --> L2["Layer 2: 3DoF Sky Dome\nFollows camera.xyz, rotation only\nSky Bird / 360 PNG Overlay"]
    SCENE --> OPT["Pure 3DoF Sphere Mode\nCameraX + Translucent GLES3"]
```

## 4. Four Anti-Jump Engineering Rules

1. **Micro-walk warm-up:** Encourage 1-2 m of lateral movement viewing textured ground/fence before placing anchors so ARCore locks metric scale and builds a strong local map.
2. **Disable `InstantPlacement` auto-refinement snaps:** Never rely on `SCREENSPACE_WITH_APPROXIMATE_DISTANCE` transitioning suddenly to `FULL_TRACKING` for mid/far outdoor objects; place via explicit Plane/Depth (<5 m) or two-ray triangulation (6-15 m).
3. **Seamless `PAUSED` IMU carry-through:** When `camera.trackingState != TrackingState.TRACKING` (for example during fast dim-light pans or zenith sky tilt), hold the last known world translation and propagate camera orientation using `TYPE_GAME_ROTATION_VECTOR` deltas so AR content never freezes or vanishes.
4. **Slerped / off-screen loop-closure blending:** Decouple displayed anchor transforms from raw ARCore `Anchor.pose` updates. Blend pose corrections exponentially via slerp/lerp over ~350 ms while visible, or snap immediately when the object's bounding sphere is outside the camera frustum.

## 5. Two-Ray Triangulation for Distant Targets

Pixel 7 monocular depth degrades quadratically beyond 5 m. For targets at 6-15 m (such as a bare winter tree trunk or far fence post), two-ray triangulation recovers true metric depth without depth-guess parallax slide:

1. User aims at the target from vantage point A and taps -> records ray `R1 = (origin1, dir1)` in ARCore world space.
2. User steps ~1.5-2.5 m laterally to vantage point B and taps the same feature -> records ray `R2 = (origin2, dir2)`.
3. Closest-point intersection between `R1` and `R2` yields the 3D anchor coordinate, distance, baseline length, and parallax angle.
4. Reject degenerate inputs explicitly (`InsufficientParallax` when baseline or parallax angle is too small; `DivergingRays` when the closest intersection falls behind either camera).

## 6. Transparent 360-Degree Sphere Compositing Invariant

Android's `SurfaceView` punches a hole through the window layer. If both CameraX and OpenGL use `SurfaceView`, Z-ordering can render an opaque black GL background over the camera feed. To guarantee true RGBA alpha blending:

- Configure CameraX `PreviewView` with `PreviewView.ImplementationMode.COMPATIBLE` (`TextureView`).
- Configure `GLSurfaceView` with an 8-bit RGBA EGL config (`setEGLConfigChooser(8, 8, 8, 8, 16, 0)`), `holder.setFormat(PixelFormat.TRANSLUCENT)`, and `setZOrderMediaOverlay(true)`.
- Clear the GL framebuffer with `glClearColor(0f, 0f, 0f, 0f)` and enable `GL_BLEND` with standard alpha blending (`GL_SRC_ALPHA`, `GL_ONE_MINUS_SRC_ALPHA`).

## 7. Direct Bridge to Dinefwr Park Roman Forts

Open rural pastures over the Roman fort earthworks at Dinefwr Park (Llandeilo, Carmarthenshire) sit away from dense Street View coverage and change appearance seasonally, so ARCore Geospatial VPS will frequently report `VpsAvailability.UNAVAILABLE`.

The production Dinefwr Park app reuses this runtime through a **localize-then-lock** lifecycle:

1. **Geospatial Bootstrap (once per viewpoint):**
   - Query `Earth.checkVpsAvailabilityAsync()`. If available, resolve a `TerrainAnchor` for the fort coordinate frame.
   - If unavailable (expected in open pasture), initialize coarse origin from Pixel 7 dual-frequency GNSS (L1+L5) and refine heading/position with a two-landmark reticle alignment (for example Dinefwr Castle / Newton House silhouettes) or a physical trail-bench QR/marker anchor.
2. **Lock and Hand Off:**
   - Freeze the geospatial-to-local transform immediately so GPS jitter never enters the render loop.
   - Render nearby fort ditches, timber ramparts, and gatehouse structures (5-40 m) in the Local 6DoF World layer.
   - Render distant horizon silhouettes, hilltop callouts, and sky elements on the 3DoF Sky Dome layer.
   - Offer the Pure 3DoF Overlook Mode for stationary visitors at trail benches.

## 8. Single-Brain State, Type-Level Invariants, and DRY Data

To keep tracking math and session lifecycle reliable across both Pixel 7 garden experiments and Dinefwr Park, this codebase enforces core invariants at compile time (see [ADR 0004](adr/0004-single-brain-and-type-invariants.md)):

- **One Brain (`ArSessionMode` + `ArEngineReducer`):** Runtime session state (`Pure3DoF`, `ArCoreLive(recording)`, `ArCoreReplay(datasetUri, playback)`) and tracking inputs (`LiveTrackingInput` vs `ReplayFrameInput` with no live IMU field) are modeled as exhaustive sealed types driven by a pure reducer. Illegal combinations (recording during replay, desk IMU leaking into MP4 replay, competing UI effects) are unrepresentable.
- **Zero-Cost Value Units and Refined Math:** Physical units (`Degrees`, `Radians`, `Meters`, `PositiveMeters`, `Opacity`, `Seconds`), normalized math types (`UnitQuaternion`, `UnitVec3`), and coordinate-frame tags (`SensorWorldRotation` vs `DisplayAlignedRotation`) prevent silent unit swaps, degenerate vectors, and unremapped sensor matrices at compile time.
- **DRY Single Source of Truth:** Shared domain definitions such as 360-degree landmark metadata live in a single canonical manifest (`app/src/main/assets/garden_landmarks.json`) consumed by asset generation scripts, runtime Kotlin code, and regression tests.

## 9. One Brain for Android and the PWA

The brain described in section 8 lives in the Kotlin Multiplatform `shared` module (see [ADR 0007](adr/0007-kotlin-multiplatform-shared-brain.md)):

- **Shared:** units and refined math types, rotation and sky-dome maths, two-ray triangulation, the anti-jump pose filter, the sensor trace format, GPS fix choice, north averaging, the survey session and scene anchoring, scene models, meshes, the 360 sphere's geometry, the GLSL ES 3.00 shaders and the draw plan, the sun's position and the light of the place, the shadow plan, the phases and texts of the web's photo, the rules and state of the web's 360 picture, matching the web's camera, picking, dragging and viewport gestures, the scene file format, the capture and problem-recording format with its coordinate filter, the capability list, and the single-brain actions, state, reducers and status text.
- **Android only (`app`):** Compose screens, CameraX, ARCore, OpenGL ES calls, `SensorManager` tracking and surveying, location, field capture files and upload, and file storage.
- **PWA (`web/`):** a thin TypeScript shell that drives the same brain through a small `@JsExport` facade, built from the module's JavaScript target (see [ADR 0008](adr/0008-pwa-web-shell-and-capability-notices.md)). It starts in look-around (3DoF) mode, from `RelativeOrientationSensor` or `deviceorientation`, with WebGL2 drawing the shared meshes over the camera. The projection follows the picture's real size, and objects are drawn as the phone was held when the picture was taken (see [ADR 0010](adr/0010-web-picture-lens-delay-and-solid-shell.md)). It measures the camera's lens and the picture's delay by itself, by comparing pictures with the gyro while the person turns, and in walk-around AR real things hide objects where the phone measures depth (see [ADR 0013](adr/0013-web-matches-its-camera-and-hides-behind-real-things.md)). It can also show a see-through 360 picture, drawn behind the objects, where Android draws its sphere over them (see [ADR 0011](adr/0011-web-360-picture.md)). It lights objects like the place they stand in and draws their shadows on the ground (see [ADR 0016](adr/0016-light-shadows-surfaces-and-the-fort.md)). A person can take a photo (see [ADR 0017](adr/0017-web-photo-button.md)), or record a problem and send the file themselves (see [ADR 0009](adr/0009-web-diagnostics-recordings.md)). Chrome on Android phones with ARCore also has walk-around AR (6DoF) through WebXR, in the same world as look-around, so a scene moves between the two (see [ADR 0012](adr/0012-web-walk-around-ar.md)). iPhone and iPad stay on 3DoF, unless the person turns on an experiment that gets its poses from the closed 8th Wall engine (see [ADR 0015](adr/0015-walk-around-on-iphone-with-8th-wall.md)).

The Android app consumes the module's JVM build, so no Android API can enter the brain. Reducers take the time and any new object id from the action, so the same inputs give the same state on every platform.
