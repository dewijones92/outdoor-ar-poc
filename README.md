# outdoor-ar-poc

Native Android (Kotlin + Jetpack Compose) proof-of-concept for smooth, jump-free outdoor AR on Google Pixel 7, built as the runtime foundation for a future heritage AR experience covering the Roman forts at Dinefwr Park, Llandeilo, Carmarthenshire.

## Problem Statement

Outdoor consumer AR on a phone without LiDAR faces two opposing failure modes:

- **Pure 3DoF gyro-only tracking** (`TYPE_GAME_ROTATION_VECTOR` over CameraX) never jumps during standing pans, sky tilt, or low-light motion blur, but breaks as soon as the user walks because nearby objects slide with the viewer instead of showing real parallax.
- **Naive ARCore 6DoF placement** (`InstantPlacement` + unguarded anchors) handles close walking parallax well, but suffers depth-guess slide on distant targets (>5 m), tracking pauses during fast dim-light pans or featureless sky tilt, and jarring single-frame relocalization snaps after walking away and returning.

This PoC addresses both by implementing two complementary modes sharing the same sensor, math, and rendering primitives.

## Project Structure

- `app/` -- The native Android app: Compose screens, CameraX, ARCore, OpenGL ES rendering, sensors, field capture, and file storage.
- `shared/` -- The pure brain, written once in Kotlin Multiplatform: units and math, the anti-jump pose filter, triangulation, GPS and north averaging, scene models and meshes, the scene file format, and the single-brain reducers. Android uses its JVM build; the PWA uses its JavaScript build. See [ADR 0007](docs/adr/0007-kotlin-multiplatform-shared-brain.md).
- `web/` -- The PWA: a thin TypeScript shell (Vite, vite-plugin-pwa, WebGL2) over the shared brain. See [ADR 0008](docs/adr/0008-pwa-web-shell-and-capability-notices.md).

## The PWA

Once GitHub Pages is switched on for this repository, the PWA is published from `main` to <https://dewijones92.github.io/outdoor-ar-poc/>. Open that link on the phone, tap **Start**, and allow the camera and motion sensors. Location is asked for only when you save a scene's spot or find it again. To install it, use **Add to Home screen** (Safari: Share, then Add to Home Screen); it then works offline.

| Browser | What you get |
| --- | --- |
| Chrome on Android | Look-around mode (3DoF) over the camera; compass and GPS to save and find a scene's spot. On phones with Google Play Services for AR, **Walk around** in the camera view starts walk-around AR (6DoF, WebXR): objects stay put while you walk up to them, and real things in front of them hide them on phones that can measure that. |
| Safari on iPhone or iPad | Look-around mode over the camera. Safari asks for motion permission when you tap Start. Compass and GPS to save and find a scene's spot. iPhone browsers have no walk-around AR of their own. On iOS 16.4 or newer, **Try walking around** turns on an experiment that does it with the 8th Wall engine ([ADR 0015](docs/adr/0015-walk-around-on-iphone-with-8th-wall.md)). It is off by default, and nobody has tried it on a real iPhone yet. |
| Desktop browsers | The objects over a webcam, if there is one. No motion sensors or compass, so drag across the screen to look around; scenes cannot be saved to a real place. |

Tap **360 picture** to lay a see-through 360 picture over the camera: the Roman fort (used with its maker's permission), the garden sample, or one of your own that is twice as wide as it is high. **Roman fort** also has its own button in the camera view, so it is one tap away. Your own picture stays on the phone and is offered again next time, until you remove it. Point the phone and tap **Put the middle here** each time you open the app, because it cannot remember which way you were facing.

Objects have the light of the place they stand in and throw shadows on the ground. When a scene stands at its saved spot, the light comes from where the sun is. **Small Roman fort**, in the list of objects, is about 34 m across and has a gate you can walk through. It is a typical fort, not a copy of a real one ([ADR 0016](docs/adr/0016-light-shadows-surfaces-and-the-fort.md)).

The app matches itself to the phone's camera while you turn, so objects stay put against the background. If they still slide, tap **Camera**, then **Match the camera**. Tap **Photo** to take a picture of what you see and share or save it; while you walk around, it hides the buttons so that you can take a screenshot ([ADR 0017](docs/adr/0017-web-photo-button.md)). If something goes wrong, tap **Record**: you get one file to send, as described in the [field capture guide](docs/field-capture-and-releases.md#5-recording-a-problem-in-the-web-app).

When the browser lacks something, a short notice says what is missing and what that means; tap it for the [capabilities page](web/capabilities.html), which explains each one. The Android app is still the full experience.

Each pull request's `web-ci` run builds the site and uploads it as the `github-pages` artifact, along with Playwright screenshots in the `web-playwright-…` artifacts.

## Modes and Capabilities

### 1. Pure 3DoF Transparent Sphere Mode
- Live CameraX camera feed (`PreviewView` in `COMPATIBLE` / `TextureView` mode) composited underneath a translucent OpenGL ES 3.0 inverted sphere (`EGL_ALPHA_SIZE=8`, `PixelFormat.TRANSLUCENT`).
- Driven by magnetometer-free `Sensor.TYPE_GAME_ROTATION_VECTOR` (gravity-locked pitch/roll, immune to metal fences and poles, zero compass snaps).
- Loads transparent 360-degree equirectangular RGBA PNG overlays (ships with a bundled test overlay and supports loading custom PNGs via Android's document picker).
- Includes an opacity slider (0% to 100%) and one-finger horizontal drag yaw nudge for rapid outdoor horizon alignment.

### 2. ARCore 6DoF Hybrid Mode
- **Layer 1 (Local 6DoF World):** Plane/Depth placement for near surfaces within Pixel 7's reliable monocular depth zone (~0.5 m to 5 m, such as a garden fence) and two-ray triangulation for distant targets (~6 m to 15 m, such as a tree trunk) to avoid depth-guess parallax slide.
- **Layer 2 (Camera-Centered 3DoF Sky Dome):** Translates with the camera and rotates with fused orientation for infinite-distance targets (such as a bird in featureless overcast sky) and 360-degree horizon overlays.
- **Anti-Jump Pose Guard:** Deliberately disables `InstantPlacement` auto-refinement snaps, carries orientation seamlessly through `PAUSED` tracking states using `TYPE_GAME_ROTATION_VECTOR` deltas, and blends loop-closure pose updates smoothly via slerp or off-screen snapping.

## Bridge to Dinefwr Park Roman Forts

This PoC is not throwaway code. Open rural pastures over the Roman fort earthworks at Dinefwr Park will frequently return `VpsAvailability.UNAVAILABLE`, and seasonal foliage prevents reliable visual relocalization across open fields.

The production Dinefwr Park architecture builds directly on this runtime via a **localize-then-lock** pattern:

1. **Bootstrap once at a viewpoint:** Query ARCore Geospatial VPS / `TerrainAnchor` where available, or fall back to Pixel 7 dual-frequency GNSS (L1+L5) combined with two-landmark alignment or a physical trail signpost marker.
2. **Lock and run:** Freeze the geospatial-to-local transform and hand rendering to this exact hybrid local 6DoF + 3DoF Sky Dome + IMU-guarded engine so visitors can walk around nearby fort earthworks with true parallax and zero GPS jitter.

See [docs/architecture.md](docs/architecture.md) for full technical details and [docs/adr/](docs/adr/0001-hybrid-6dof-and-3dof-sky-dome.md) for architectural decisions.

## Target Hardware and Requirements

- **Primary test device:** Google Pixel 7 (Android 14+, ARCore Tier-1 certified, 50 MP binned main camera ~82 deg diagonal FOV, monocular Depth-from-Motion ~0.5 m to 5 m effective range, no LiDAR/ToF).
- **Build toolchain:** JDK 21 (Temurin recommended), Android SDK with platform and build tools matching `gradle/libs.versions.toml`, Gradle Wrapper (`./gradlew`).

## Build and Verification Quickstart

Once the Android Gradle project is present on your branch:

```bash
export ANDROID_HOME=/path/to/android-sdk

# Run formatting, static analysis, app and shared unit tests, Android Lint, and build debug APK
./gradlew ktlintCheck detekt testDebugUnitTest :shared:allTests lintDebug assembleDebug

# Install debug build onto a connected Pixel 7
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Development Workflow

Every change is a pull request, by the [rules all of Dewi's repositories share](https://github.com/dewijones92/semel-scriptum-ubique-valet). It merges when `pr-quality`, `android-ci`, `web-ci` and `AI review` are green.

- [AGENTS.md](AGENTS.md) -- Repository rules and domain invariants for AI coding agents.
- [docs/architecture.md](docs/architecture.md) -- Pixel 7 sensor constraints, dual-layer pipeline, anti-jump rules, and Dinefwr Park roadmap.
- [docs/scene-editor.md](docs/scene-editor.md) -- Creating, placing, dragging, adjusting, aligning, and reopening 3D scenes, with current limits.
- [docs/field-capture-and-releases.md](docs/field-capture-and-releases.md) -- Installing Pixel 7 APKs from GitHub Releases, Field Capture mode, Share/Drive & private GitHub upload, and CI replay.
- [docs/testing-pyramid.md](docs/testing-pyramid.md) -- Where a test belongs, how to approve pictures, how to change stored data, and what to do when the live site fails.
- [docs/adr/0001-hybrid-6dof-and-3dof-sky-dome.md](docs/adr/0001-hybrid-6dof-and-3dof-sky-dome.md) -- Hybrid 6DoF + 3DoF Sky Dome architecture decision.
- [docs/adr/0002-native-kotlin-arcore-and-camerax.md](docs/adr/0002-native-kotlin-arcore-and-camerax.md) -- Native Kotlin, Jetpack Compose, ARCore, CameraX, and OpenGL ES choice.
- [docs/adr/0003-pr-only-quality-gates.md](docs/adr/0003-pr-only-quality-gates.md) -- PR-only workflow and automated quality gates.
- [docs/adr/0004-single-brain-and-type-invariants.md](docs/adr/0004-single-brain-and-type-invariants.md) -- Single-brain state machine, type-level units/frames, and DRY single source of truth.
- [docs/adr/0005-compass-once-for-north-never-for-tracking.md](docs/adr/0005-compass-once-for-north-never-for-tracking.md) -- Why saved scenes use the compass once to find north and tracking never does.
- [docs/adr/0006-coderabbit-reviews-every-pull-request.md](docs/adr/0006-coderabbit-reviews-every-pull-request.md) -- An agent reviews every pull request, by shared rules.
- [docs/adr/0007-kotlin-multiplatform-shared-brain.md](docs/adr/0007-kotlin-multiplatform-shared-brain.md) -- One Kotlin Multiplatform brain for the Android app and the PWA.
- [docs/adr/0008-pwa-web-shell-and-capability-notices.md](docs/adr/0008-pwa-web-shell-and-capability-notices.md) -- The PWA web shell, capability notices, and GitHub Pages hosting.
- [docs/adr/0009-web-diagnostics-recordings.md](docs/adr/0009-web-diagnostics-recordings.md) -- Recording a problem in the web app: what the file holds, and why it never says where you are.
- [docs/adr/0010-web-picture-lens-delay-and-solid-shell.md](docs/adr/0010-web-picture-lens-delay-and-solid-shell.md) -- Web lens and picture delay, graphics loss, new versions, and Safari's engine in CI.
- [docs/adr/0011-web-360-picture.md](docs/adr/0011-web-360-picture.md) -- The 360 picture in the web app: behind the objects, which pictures are accepted, and what is kept on the phone.
- [docs/adr/0012-web-walk-around-ar.md](docs/adr/0012-web-walk-around-ar.md) -- Walk-around AR in the web app through WebXR: entering and leaving, one world for both modes, finding the ground, and what is still to be checked on a real phone.
- [docs/adr/0013-web-matches-its-camera-and-hides-behind-real-things.md](docs/adr/0013-web-matches-its-camera-and-hides-behind-real-things.md) -- How the web app measures its camera's lens and delay by itself, and how real things hide objects in walk-around AR.
- [docs/adr/0014-testing-pyramid.md](docs/adr/0014-testing-pyramid.md) -- Which level of test catches what, and how an update is kept from breaking things or losing data.
- [docs/adr/0015-walk-around-on-iphone-with-8th-wall.md](docs/adr/0015-walk-around-on-iphone-with-8th-wall.md) -- The walk-around experiment for iPhone and iPad: why it is off by default, how privacy is guarded, what the engine's licence asks for, and how to take it out.
- [docs/adr/0016-light-shadows-surfaces-and-the-fort.md](docs/adr/0016-light-shadows-surfaces-and-the-fort.md) -- Light from the sun and the camera, real shadows, surfaces, the fort to walk through, and what is still to be checked on a real phone.
- [docs/adr/0017-web-photo-button.md](docs/adr/0017-web-photo-button.md) -- The photo button in the web app: how the photo is put together, what happens while walking around, and why it never says where you are.
- [docs/adr/0018-renovate-keeps-dependencies-up-to-date.md](docs/adr/0018-renovate-keeps-dependencies-up-to-date.md) -- What updates the dependencies, what merges by itself, and what waits for a person.
- [SECURITY.md](SECURITY.md) -- Privacy stance (on-device processing) and vulnerability reporting.
- [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) -- Community participation standards.

## License

MIT License. See [LICENSE](LICENSE). It does not cover the engine below.

### Third-party software with its own licence

This product includes the XR Engine software developed by Niantic Spatial, Inc. Copyright © 2026 Niantic Spatial, Inc. All rights reserved. License: https://github.com/8thwall/engine/blob/main/LICENSE

The XR Engine is used under the XR Engine License Agreement, which says that it comes as it is, without any warranty. It is not open source. It is not in this repository: the web build copies the unchanged npm package `@8thwall/engine-binary`, with its licence file, into the published site. Niantic Spatial did not make this app and has not approved it. Ask them before you charge money for anything built with it. [ADR 0015](docs/adr/0015-walk-around-on-iphone-with-8th-wall.md) lists the terms and how each is met.
