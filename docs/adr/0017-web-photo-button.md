# ADR 0017: A Photo Button in the Web App

- **Status:** Accepted. Tested with a made-up camera in Chromium. Nobody has tried it on a real phone yet.
- **Date:** 2026-12-26

## Context

People want to show others what they see: a fort on the hill behind the house. The phone's own screenshot also shows the app's buttons, and it has only as many pixels as the screen.

Until now a problem recording was the only thing that could leave the app ([ADR 0009](0009-web-diagnostics-recordings.md)). A photo is a second way out, so it needs the same care: by the person's own tap only, and nothing in it that says where they are.

## Decision

### 1. Looking around: the app puts the photo together

- **Photo** is in the top bar of the camera view. It waits for the camera's next picture, for at most half a second, and takes that one. The objects are drawn with the pose that belongs to it, as on the screen ([ADR 0010](0010-web-picture-lens-delay-and-solid-shell.md)).
- The photo is the part of the camera's picture that is on the screen, in the camera's own pixels, with the 360 picture, the objects and their shadows over it. It has no buttons, no notices and no selection ring.
- It has at most 1920 × 1080 pixels in all. A larger camera picture is made smaller, because the graphics card holds such a picture several times over, and an older iPhone has little memory.
- The scene's canvas forgets its picture as soon as the browser has shown it. So the app gives the canvas the size of the photo, draws, copies, and puts the screen back, all in one go.
- If the camera is off, a sheet says so. No empty photo is made.

### 2. Walking around: the phone takes a screenshot

A page has no camera picture during a WebXR session unless it asks for `camera-access`, and this app does not ask. With the 8th Wall experiment the picture is in the engine's canvas, which the app leaves alone ([ADR 0015](0015-walk-around-on-iphone-with-8th-wall.md)). So in both cases **Photo** does something else:

1. A sentence says for 5 seconds what is about to happen: take a screenshot with the phone's own buttons.
2. The app's controls, notices and selection ring go away for 7 seconds.
3. They come back by themselves. They also come back at once after a touch, when the walk ends, and when the app is hidden. The timer does not depend on pictures being drawn, so **Stop walking** always returns.

### 3. Privacy

- A photo is made only by a tap on **Photo**. It leaves the app only by a second tap, on **Share** or **Save to phone**, in the same way as a recording. A browser that cannot share files saves it instead.
- The photo stays in memory. It is never stored by the app, never logged and never part of a recording. When the sheet closes, the app lets go of it. After **Save**, the browser may need the file a little longer to write it, so its address inside the page ends after a minute at most.
- The file is made from colours only, so the app writes no place, name or phone model into it. The file's name holds the date and time in UTC. What can be seen in the picture can of course still show where it was taken.

Invariant 6 in [AGENTS.md](../../AGENTS.md) and [SECURITY.md](../../SECURITY.md) now name two ways out: a recording, and a photo.

### 4. Where the parts are

`PhotoReducer`, `PhotoFrame` and `PhotoText` in `shared` hold the phases, the part of the picture and the words. `web/src/photo/` draws, copies and shares.

## Consequences

- There is no video, and there are no filters or a gallery.
- On an iPhone, **Save to phone** puts the photo in Files. **Share**, then **Save Image**, puts it with the other photos. The sheet says so.
- A photo made while the camera's picture is still being matched ([ADR 0013](0013-web-matches-its-camera-and-hides-behind-real-things.md)) is as well or badly aligned as the screen was.
- **Still to check on a real iPhone and a Pixel 7:**
  - whether the photo shows the same as the screen, also while the phone moves;
  - memory on an older iPhone with a 360 picture and the fort in the scene;
  - whether the screen flickers when the photo is taken;
  - that Safari's share sheet offers **Save Image**, and what Safari writes into the file by itself;
  - whether 7 seconds are enough for a screenshot, and whether the phone's own screenshot shows the camera, the objects and nothing else.
