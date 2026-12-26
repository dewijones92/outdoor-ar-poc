# ADR 0009: Problem Recordings in the Web App

- **Status:** Accepted, extended by [ADR 0012](0012-web-walk-around-ar.md) (what a recording holds while walking around) and [ADR 0017](0017-web-photo-button.md) (a photo is the second thing that can leave the app, and is never part of a recording)
- **Date:** 2026-12-25

## Context

The web app is tried on phones we do not hold, first of all an iPhone in Safari. When somebody says "the tent slid when I turned", nothing on our side shows what the phone measured. Safari's developer tools need a Mac and a cable. The Android app already has Field Capture for this (`capture_metadata.json`, `telemetry.csv`, `sensor_trace.json`), and ADR 0008 left a question about `webkitCompassHeading` that only readings from a real iPhone can answer.

The app must also keep its promise that nothing leaves the phone by itself, and that nobody learns where a person is.

## Decision

### 1. The person records it, sees what it holds, and sends it

- **Record a problem** is on the start page and in the AR view. A red bar with the time shows while it records. **Stop** opens a sheet with a box for notes, a list of what the file contains, its size, and **Share**, **Save to phone** and **Delete**.
- The app also always keeps the last 60 seconds in memory. **Report a problem just now** turns that into the same file, for when it has already happened.
- There is no upload and no server. A file leaves the phone only through the browser's share sheet or a download, each on its own tap. A browser that cannot share a zip gets the download, which is a normal path and not an error. Closing the share sheet is not an error either.

### 2. What the file holds

One zip, `capture_<date>_<time>_<commit>.zip`, in the Android app's format plus two files:

| File | Contents |
| --- | --- |
| `capture_metadata.json` | App version and commit, browser, screen, permissions, what the browser lacks, camera settings, lens, source of motion readings, scene id and number of objects, whether a 360 picture was on ([ADR 0011](0011-web-360-picture.md)), the person's note |
| `telemetry.csv`, `sensor_trace.json` | One line per frame: the pose the picture was drawn with, in the Android format, so the same replay code reads it |
| `motion.csv` | Every motion and compass reading as the browser gave it, with the time of the event and the time it arrived |
| `events.jsonl` | Taps, drags, buttons, log lines, errors, frame rate, picture delay, page and camera changes, survey results, and in walk-around AR the phases and how many metres the phone moved |
| `camera.mp4` or `camera.webm` | Only if the person ticked it for this recording. The camera stops while the app is hidden and during walk-around AR, so the picture goes on in `camera-2`, `camera-3` and so on |

`motion.csv` has `webkitCompassHeading`, its accuracy, `beta` and `gamma` in one row, which is what the open question in ADR 0008 needs: hold the phone past upright towards a known heading and compare.

The `deviceorientationabsolute` listener runs only during a survey or a recording. Its readings during a recording go to the recorder alone. They never reach the camera orientation or the placement of a scene (ADR 0005).

### 3. Never where somebody is

- Latitude, longitude and altitude never go in. A location fix is noted only as its accuracy, its age and how many metres it is from the first fix.
- `CoordinateScrubber`, in shared code, also goes over every log line, error, fact and note. It removes labelled coordinates, pairs of precise numbers that look like coordinates, and any number close to a coordinate the app has just been given. It removes the distance, the direction and the shift to a saved spot from the placement log too, because those together with a known spot give a position.
- Scene names are left out, because people name scenes after places. The scene id is a random code.
- The camera's picture is off, has no sound, and has to be ticked again for each recording. The tick says that it may show people or a home.
- The filters are tested in shared code, and an end-to-end test opens a saved file after a survey at a made-up place and looks for its coordinates.

### 4. It must not cause the problem it records

- Notes go into fixed-size buffers. Nothing is formatted or written while frames are drawn, except a small part saved every three seconds. A failure inside the recorder is caught there and never reaches the frame loop.
- A recording stops by itself after five minutes. The video stops at about 60 MB in all.
- A recording in progress is saved in parts to IndexedDB (`outdoor-ar-diagnostics`), and a report of the last minute is saved there when it is made, so a crash or a reload does not lose them. The next start asks whether to keep or delete it. It is deleted once shared or deleted, or when a new recording starts. **Save to phone** does not delete it, because a browser does not say whether a download worked. If the browser refuses to store it, the recording goes on in memory.
- The zip is written by a small store-only writer in shared code, checked against known bytes, so no package was added.

## Consequences

- One file from somebody who is not technical answers most questions about sensors, timing and lens.
- The file still holds personal things: the browser's name, how the phone moved, the note and, if ticked, the picture. Send it privately, and never commit one to this repository.
- A log line that puts a coordinate in a form the filter does not know would slip through. New log lines must not contain them, as before; the filter is the second lock.
- A saved spot's distance and direction cannot be read from a recording, so a wrong spot has to be judged from the accuracy, the north readings and the note.
