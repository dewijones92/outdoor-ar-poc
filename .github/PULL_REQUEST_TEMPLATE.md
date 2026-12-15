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

- [ ] PR title and commits follow Conventional Commits with no emojis
- [ ] No trivial/narrating code comments; rationale captured in commit/PR/ADR
- [ ] No secrets, keystores, `local.properties`, or files > 5 MB committed
- [ ] Lifecycle hygiene verified (camera, ARCore session, OpenGL surface, and `SensorManager` listeners pause/unregister cleanly)
- [ ] Tracking stability invariants preserved (no `InstantPlacement` auto-refinement snaps; transparent EGL + CameraX `COMPATIBLE` Z-ordering intact)
- [ ] Type-level invariants, single-brain state machine, and DRY single source of truth preserved (no scattered mode booleans, bare-float unit leaks, or duplicated landmark/config constants)
- [ ] Unit tests added or updated for math, coordinate transforms, and state transitions

## Visual / Device Evidence

<!-- For UI, rendering, or outdoor AR changes: describe Pixel 7 / emulator checks, attach screenshots, or link field-test notes. State "N/A" for non-UI/docs PRs. -->

## Risks and Rollback

<!-- Call out edge cases, hardware assumptions, or CI/workflow impacts, and how to revert cleanly if needed. -->
