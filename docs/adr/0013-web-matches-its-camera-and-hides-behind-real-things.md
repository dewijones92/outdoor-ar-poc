# ADR 0013: The Web App Matches Its Own Camera, and Real Things Hide Objects

- **Status:** Accepted. Tested with made-up pictures and a stand-in for WebXR. **No real phone has checked either part yet.**
- **Date:** 2026-12-26

## Context

Two things still gave the web app away:

1. **Sliding while turning.** ADR 0010 gave the picture a lens and a delay, but both started as guesses: 66 degrees and 60 ms. A person could correct the lens by hand with two careful taps, and nobody could correct the delay. A phone app knows its camera; a browser says neither number.
2. **Objects in front of everything.** In walk-around AR (ADR 0012) an object behind a wall was drawn over the wall.

## Decision

### 1. The app measures its camera while the person looks around

When the phone only turns, everything far away moves across the picture by an amount that depends on the turn and the lens alone. The gyro knows the turn, so the lens follows from the movement. While the speed of the turn changes, the delay shows as well, because the picture then lags by a different amount each time.

- `web/src/cameraMatch.ts` copies the camera's picture to one small grey canvas, 160 pixels long, at most every 75 ms, and less often if copying is slow or the phone is still. All the rest is in `shared` (`ar/match`).
- `CameraMatcher` keeps at most 30 of these pictures, for as long as it is looking. A picture that took long to look at makes it wait longer for the next one, but never more than 0.6 seconds while the phone turns: a slow phone would otherwise miss every turn. It pairs two that are 6 to 18 degrees and at most 2.5 seconds apart.
- `PictureMatcher` finds how small blocks moved between the two. It leaves out what is more than 10 degrees below the horizon, because the ground is near, and picks well-spaced 2D textured corners in the overlapping area above the horizon rather than a fixed grid so sky and portrait cropping do not starve a pair. It searches ±5 pixels around the coarse prediction so an unmeasured camera delay does not push real matches off the edge of the search window, and gives a pair up when there is too little to hold on to, such as plain sky, or when the two do not look alike.
- `CameraFit` looks for the one lens and the one delay that explain all pairs together.

### 2. It would rather say nothing than something wrong

An answer counts only when all of this holds:

| Check | Limit |
| --- | --- |
| Pairs | at least 10 |
| Pairs that agree with the answer | at least 75% |
| What the pairs miss by, together | under 1.2 pixels of the small picture |
| How much points in one pair differ | under 0.45 pixels |
| Lens: uncertainty, and the two halves of the pairs apart | under 0.6 and 1 degree, and 40 to 100 degrees |
| Delay: uncertainty, and the two halves apart | under 5 ms and 12 ms, and not at the edge of −40 to 200 ms |

The lens can be accepted without the delay: a perfectly steady turn shows the first and not the second. These limits were tuned on made-up pictures, not on real ones.

### 3. Nothing jumps, and the person's own choice wins

- A measured lens glides in at 2.5 degrees a second and the delay at 25 ms a second, and both wait while a finger moves something in the view.
- **Match the camera** by hand always wins over the app. After **Go back to the standard view** the app leaves the camera alone until it is next opened.
- The result is kept on the phone as one line of text and used from the first picture next time. The app looks again after 100 seconds, and changes only for more than 0.4 degrees or 4 ms. If 120 pairs give no answer, it rests for 30 seconds; partial good pairs collected before reaching 10 are kept across that pause instead of starting over at zero.
- The delay belongs to a clock. A browser either says when a picture was taken or only when it was shown, so a delay measured on one is not used on the other.
- Nothing changes on the screen during a match by hand or while a scene's spot is being measured. In walk-around AR there is nothing to measure, because the page has no camera picture then.

### 4. The pictures stay in memory

The small grey pictures are never stored, logged, recorded or sent. Only the lens, the delay and how sure the app is are kept, and a problem recording may hold those.

### 5. Real things hide objects in walk-around AR

- The session asks for `depth-sensing` as an **optional** feature, `cpu-optimized`, 16-bit. A phone or browser without it starts walking as before and shows no button for it.
- The depth is measured by the phone and handed to the page as distances. This is not the camera's picture, and the app still never asks for `camera-access`.
- A second program, used only when a frame has depth, compares each point of an object with the measured distance. The look-around view, the object pictures and Android use the same program as before. If the second one does not work on a phone, objects are drawn as before.
- **Doubt shows the object.** Where the depth is unknown, the object is drawn. A real thing must be nearer by more than 0.15 m plus 7% of the distance, and by twice that near an object's base, because the ground it stands on is measured too. The edge fades instead of cutting. These numbers are careful guesses.
- **Hide behind real things** turns it off for when the depth is poor. The choice lasts until the page is closed.

## Consequences

- Most people never need **Match the camera**. It stays for places where the app cannot measure.
- **Near things make the lens come out too narrow, and the app cannot tell.** A phone is turned with the arms, not around its lens, so near things shift a little more. In made-up tests with a true lens of 66 degrees and everything 6 m away, it read about 62; at 15 m about 64.4, and at 25 m about 65.1. A sway or a slow walk at that distance costs about the same half degree. Outdoors, with far things in view, this is small. In a room it is not, and the check after 100 seconds then corrects it only where the view is far.
- A gyro that reads 10% wrong would give a lens about 5 degrees off. The objects would still keep still against the background while turning, because the same gyro turns them.
- Real depth from an ordinary camera is good to a few metres and blurry at edges, so a far wall will hide little and edges will not be sharp.
- Not built: hiding objects in look-around mode, which has no depth, and on Android, which could use the same shader.
- **Still to check on a real iPhone and a Pixel 7:**
  - whether the app matches itself outdoors within a minute, and to the same numbers each time;
  - what copying the picture costs (`cost_ms` in the log), and heat and battery;
  - rolling shutter and picture stabilisation, which the made-up pictures do not have and which could change the lens with the turning speed;
  - whether the lens changes when the phone focuses near;
  - whether Chrome on the Pixel 7 gives depth in the format asked for, how good it is on grass and stone, and the frame rate with it.
