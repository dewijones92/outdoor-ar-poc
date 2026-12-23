## Summary

<!-- Concise description of what this PR delivers. If stacked on another PR, state the base PR and merge order here. -->

## Motivation / Why

<!-- Why is this change needed? Link related issues or ADRs. -->

## Changes Made

-

## Verification and Test Evidence

<!-- Paste exact commands run and observed outcomes (unit tests, ktlint, detekt, Android Lint, debug APK build, CI checks). -->

```bash
# Example:
# ./gradlew ktlintCheck detekt testDebugUnitTest lintDebug assembleDebug
```

## AR Stability and Quality Checklist

- [ ] `review-pr` reviewed the latest commit, and every finding was fixed or answered
- [ ] Lifecycle hygiene verified (camera, ARCore session, OpenGL surface, and `SensorManager` listeners pause/unregister cleanly)
- [ ] Tracking stability invariants preserved (no `InstantPlacement` auto-refinement snaps; transparent EGL + CameraX `COMPATIBLE` Z-ordering intact)
- [ ] Type-level invariants, single-brain state machine, and DRY single source of truth preserved (no scattered mode booleans, bare-float unit leaks, or duplicated landmark/config constants)
- [ ] Unit tests added or updated for math, coordinate transforms, and state transitions

## 📸 Evidence

<!-- What is true now, one line each, for CI to prove. The cheapest proof that would catch the mistake is enough. Or one line: No evidence needed: the reason.
- no-snap (test "part of a test's name"): what should be true
- 04-scene-with-cube (screenshot): what should be on the screen. The id is the name of the picture: page.screenshot({ path: `${SHOTS}/04-scene-with-cube.png` }) in web/tests/e2e.
-->

## Checked on a Device

<!-- What CI cannot show: Pixel 7 checks or field-test notes for UI, rendering, or outdoor AR changes. State "N/A" for non-UI/docs PRs. -->

## Risks and Rollback

<!-- Call out edge cases, hardware assumptions, or CI/workflow impacts, and how to revert cleanly if needed. -->
