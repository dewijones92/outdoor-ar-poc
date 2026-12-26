# ADR 0014: A Testing Pyramid That Protects People Who Update

- **Status:** Accepted
- **Date:** 2026-12-26

## Context

The web app updates itself, and the Android app is installed over the one before. The owner's rule is that a new version must not break what worked, and that nobody may lose what they made.

There were many tests of the parts, and none of these:

- going from the version people have to the new one;
- opening data that an older version wrote;
- comparing how the screens look;
- starting the Android app at all;
- opening the published site after a release.

## Decision

### 1. The levels, and what belongs in each

Many quick tests at the bottom, few slow ones at the top. A test goes in the lowest level that can show the fault.

| Level | What belongs there | Required job |
| --- | --- | --- |
| Shared brain | Every decision, calculation and text | `android-ci` |
| Frozen data | One sample of everything the apps store, for each form it ever had | `android-ci`, `web-ci` |
| Replayed motion | Movement from real recordings, without places or pictures | `android-ci` |
| Shell units | Files, buffers and browser plumbing | `android-ci`, `web-ci` |
| Whole web app | The paths people take, in Chromium and in Safari's engine | `web-ci` |
| Pictures | The main screens, compared with approved pictures | `web-ci` |
| Whole Android app | Starting, permission, a scene, turning, ending and opening again, on an emulator | `android-ci` |
| Update | From the version before to this one, with everything a person can make | `web-ci`, `android-ci` |
| Live site | The published address, after each release | None: `live-site` runs after the merge |

[The testing pyramid](../testing-pyramid.md) is the practical guide.

### 2. The rules

- A repair starts with a failing test, at the lowest level that can show the fault.
- Every change to stored data keeps the update test and all frozen samples green. New samples are added, and old ones are never changed.
- The live site is checked after each release.
- No retries, and no looser checks to get a test green.

### 3. The update test builds both versions

CI builds the site of the commit before and the new one, and serves them one after the other at one address, with the caching that GitHub Pages uses. A real browser with its real service worker goes from one to the other. The Android job installs one APK over the other. Both are built in the same job, so they share a debug key. The key for releases stays out of pull requests.

### 4. The required checks keep their names

`web-ci` and `android-ci` are now small jobs that wait for the parts and fail unless all of them passed. They always run, because GitHub counts a required job that was skipped as passed. The parts run side by side.

### 5. The Android tests live in their own module

`phonetest` instruments itself, not the app. A test inside the app's process would end together with the app, so it could not end it, update it and open it again. It uses UiAutomator and what a person can see.

### 6. CI makes the pictures, and a person approves them

A missing picture fails the job, like a different one does. The new pictures are handed over as an artifact, and somebody looks at them before they are committed.

## Alternatives considered

- **Keep a copy of the last release** instead of building it: quicker, but it goes stale, and a pull request would need access to it.
- **Only frozen data, and no update test:** cheaper, but it cannot see a service worker that never lets go, or a file missing from the offline copy.
- **A service for comparing pictures:** nicer to use, but the pictures would leave GitHub, and it needs an account and a key.
- **Approving pictures by themselves on `main`:** no work, but then nobody looks.
- **A ready-made emulator action:** fewer lines, but a third party's code would run in a required job. The plain SDK commands are about as short.
- **Returning to the version before by itself** when the live check fails: not safe. An older version may not read what the new one stored, and the fault may be in the hosting. A person reverts with a pull request.

## Consequences

- A change that loses data, gets people stuck on an old version, or changes a screen by accident cannot merge unnoticed.
- A wanted change to a main screen needs one more step: look at the new pictures and commit them.
- CI does more. The parts run side by side, so the wait grows less than the work.
- Emulators and browsers fail now and then for reasons of their own. That is worth finding out each time.

## Limits

- No CI proves tracking, the compass, GPS or the camera on a real iPhone or Pixel.
- WebKit on Linux is not Safari on an iPhone. The update test runs in Chromium only.
- The emulator has no ARCore, so the ARCore mode is only covered by unit tests and replays.
- The update test goes one version back. Frozen data covers older versions, but only what was frozen.
- The debug key hides signing faults: only a real release shows that an update installs with the permanent key.
