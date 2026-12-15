# ADR 0001: Hybrid 6DoF World and 3DoF Sky Dome Architecture

- **Status:** Accepted
- **Date:** 2026-12-15

## Context

Empirical inspection of real Google Pixel 7 outdoor garden video showed two simultaneous requirements that break single-mode AR designs:

1. **Walking parallax (6DoF needed):** Walking 4-6 m across a lawn toward a wooden fence and back creates strong foreground parallax. A pure 3DoF gyro-only renderer causes nearby objects (such as a dog perched on a fence) to slide unnaturally with the viewer.
2. **Featureless sky, distant targets, and dim motion blur (naive 6DoF fails):** Up to 47% of frames are blank overcast sky, distant trees sit 10-15 m away (outside Pixel 7's reliable ~0.5-5 m monocular Depth range), and fast ~68 deg/s dim-light return pans risk ARCore `PAUSED` tracking states and loop-closure snaps.

Furthermore, the long-term target -- Roman fort earthworks in open rural pasture at Dinefwr Park -- will frequently lack ARCore Geospatial VPS coverage and requires jump-free viewing across both nearby earthworks and open sky/horizons.

## Decision

Adopt a **dual-mode, dual-layer architecture**:

- **Pure 3DoF Transparent Sphere Mode:** CameraX preview composited under an OpenGL ES 3.0 translucent inverted sphere driven by magnetometer-free `Sensor.TYPE_GAME_ROTATION_VECTOR` with manual yaw-nudge alignment.
- **ARCore 6DoF Hybrid Mode:**
  - **Layer 1 (Local 6DoF World):** Nearby targets (<5 m) placed via Plane/Depth hit-testing; distant targets (6-15 m) placed via two-ray triangulation rather than `InstantPlacement` auto-refinement.
  - **Layer 2 (Camera-Centered 3DoF Sky Dome):** Sky objects and 360-degree horizon overlays follow camera translation and rotate with fused orientation.
  - **Anti-Jump Pose Guard:** Carries rotation through ARCore `PAUSED` states using `TYPE_GAME_ROTATION_VECTOR` deltas and blends loop-closure pose corrections via slerp or off-screen snapping.

## Consequences

### Positive
- Eliminates visible snaps during sky pans, dim-light motion blur, and loop closures.
- Supports both zero-friction stationary 360-degree sphere experiments and real walking parallax in a single codebase.
- Maps directly to the Dinefwr Park "localize-then-lock" architecture without rewriting the core rendering or tracking loop.

### Negative / Trade-offs
- More moving parts than a single-mode CameraX or ARCore template (requires explicit coordinate-frame math, sensor fallback handoff, and two-ray triangulation UX).
- Distant targets beyond ~5 m still cannot achieve pixel-accurate occlusion behind thin winter twigs or wires on non-LiDAR Pixel 7 hardware; placement UX must keep objects cleanly foregrounded or perched atop solid structures.
