# ADR 0010: Web Lens, Picture Delay and a Shell That Holds Up Outdoors

- **Status:** Accepted, extended by [ADR 0013](0013-web-matches-its-camera-and-hides-behind-real-things.md): the app now measures the lens and the delay by itself. The 66 degrees and 60 ms below are where it starts.
- **Date:** 2026-12-25

## Context

In the web app, objects slid against the background when the phone turned. There were two reasons:

1. **The lens.** The projection used the Pixel 7's 66 degrees over the height of the screen, whatever the picture's shape, how much of it `object-fit: cover` cut off, or which phone it was.
2. **The delay.** The camera's picture reaches the screen some time after it was taken, but objects were drawn with the newest motion reading, so they ran ahead during a turn.

The page also dimmed after a while, lost its objects for good if the browser took the graphics context away, used the browser's own pop-ups, and could be replaced by a new version in the middle of a session.

## Decision

### 1. The lens follows the picture

- `PictureLens` works from the angle along the picture's **long side**, the picture's real size and the viewport. Cover scales the picture and crops it; scaling a picture scales its focal length by the same factor, and cropping leaves it alone. A Pixel 7 held upright gives the same projection as before. The Android renderer is unchanged.
- The standard angle stays 66 degrees. A browser does not say what a phone's angle is, so **Camera → Match the camera** measures it: tap something far away, turn until it is near the edge, tap it again. `LensSolver` finds the angle for which both taps point the same way. It refuses a turn below 10 degrees, taps that disagree by more than 1.5 degrees, and angles outside 40 to 100 degrees, and then changes nothing. The result is kept on that phone and can be put back.

### 2. Objects wait for their picture

- `OrientationHistory` keeps half a second of poses. Objects are drawn with the pose, interpolated, from when the picture on screen was taken.
- That moment comes from `requestVideoFrameCallback`'s `captureTime` if the browser gives a believable one (0 to 250 ms old). If not, it is the time the picture was shown minus `PictureTiming.TYPICAL_DELAY_MS`, **60 ms. This is an estimate, not a measurement.** Recordings (ADR 0009) note once a second which of the two was used and the delay, and a recording with video shows whether 60 ms is right for that phone. Change the constant when there is evidence.
- Taps, drags and the lens match use the pose that was drawn, so a finger hits what the eye sees. A survey uses the live pose, because it pairs with a compass reading of the same moment. Without a camera there is no delay.

### 3. A shell that holds up

- **Camera and motion:** when the camera is refused, busy, missing or taken away, a card in the camera view says why and what to do, with **Try again**. A camera that another app took after more than five seconds is opened again without asking. Refused motion sensors get the same card.
- **Touch:** pinching does not zoom the camera view, unless the page was already zoomed, so that it can be zoomed back. Buttons look pressed under a finger.
- **Screen on:** a wake lock while the AR view is open, asked for again when the page returns.
- **Graphics lost:** `MeshPainter` holds everything that belongs to one graphics context. When the context is lost it is dropped, and when it is restored a new one is built.
- **Scenes kept:** after the first save the app calls `navigator.storage.persist()` and logs the answer. The browser may still say no.
- **New versions:** the service worker no longer takes over by itself. A waiting version is switched to only when the page has just been opened and nothing is running; otherwise it waits until the app is closed.
- **Sheets:** rename and delete are sheets inside the app, which close with Escape or a tap outside.
- **Object pictures:** drawn on the phone from the same meshes, in one short-lived second graphics context.
- **Installing:** the start page offers it where the browser does, and explains Share, then Add to Home Screen, in Safari on an iPhone or iPad. It can be dismissed for good and never appears over the AR view.

### 4. Safari's engine in CI

Playwright also runs WebKit, with an iPhone's screen size, for what works without a camera: the start page, starting, recording, stopping and saving. **This is not an iPhone.** It has no motion sensors, no iOS permission questions, no share sheet and no camera.

## Consequences

- Objects keep their place much better while turning, and one short set-up removes most of what is left on other phones.
- Objects trail the phone by the same amount as the picture, so the whole view has the camera's delay, as in a camera app.
- The lens match is only as good as the taps, and assumes something far away: walking or a near object spoils it, and a mismatch is refused.
- Still to check on a real iPhone: the delay, whether `captureTime` is given, the lens angle, the wake lock, the share sheet, and how the graphics context behaves after the app was in the background.
