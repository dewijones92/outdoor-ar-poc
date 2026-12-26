# ADR 0015: Walk-Around AR on iPhone and iPad with 8th Wall, as an Experiment

- **Status:** Accepted as an experiment that is off by default. Tested with a stand-in for the engine, and the real engine is loaded, started and stopped with a made-up camera. **Nobody has walked with it on a real iPhone yet.**
- **Date:** 2026-12-26

## Context

On an iPhone or iPad the web app can only look around (3DoF). Safari has no WebXR AR, so nothing tells a web page where the phone is ([ADR 0012](0012-web-walk-around-ar.md)). A person who walks towards a fort's watchtower sees it slide along with them.

8th Wall publishes a closed engine that finds the phone's place from the camera's picture and the motion sensors, inside an ordinary web page. It is free of charge, under a licence with conditions.

### What else was considered

| Option | Why not |
| --- | --- |
| Look-around only | Still what everybody gets. It does not answer whether walking could work on an iPhone. |
| Waiting for Safari to offer WebXR AR | Nothing to build on today. If it comes, `WalkOffer` picks it by itself, and this experiment is no longer offered. |
| Another engine | The open ones we know of follow markers or pictures, not open ground, and the commercial ones cost money. This was not a full market search. |
| Our own tracking | Months of work to reach something worse. |
| A native iPhone app (ARKit) | The best tracking, but another app to build, sign and publish, and nothing to open from a link. It remains the way to go if the experiment shows that people want this. |

## Decision

### 1. Off by default, and nothing is fetched until it is used

- **Try walking around** appears on the start page and in the camera view only on an iPhone or iPad without WebXR AR that has a camera, motion sensors, WebGL2 and WebAssembly SIMD (about iOS 16.4). `WalkOffer` in `shared` decides that.
- It opens a sheet with one switch. The sheet says in plain words that it is an experiment, that objects may wobble, how big the download is and who made the engine.
- The choice is kept on the phone as `outdoor-ar.walk-experiment` = `on`. Anything else, or nothing, means off. Turning it off forgets the choice, stops a walk that is going on and deletes the engine's files.
- With the switch off no address below `engine/` is asked for.

### 2. One walk, two sources

- `WalkSource` is a sealed type with `WebXr` and `EighthWall`. The phases, the joining of the two worlds, placing, dragging, drawing, the texts and the recordings are the ones of ADR 0012. A source only says whether it covers the whole phone, and whether the person can restart its tracking.
- In the shell, `WalkFrames` is the one interface between the walk and a source. `webXrFrames.ts` and the folder `eighthWall/` are its two sides.
- The engine opens the camera itself, so the app lets go of its own first, but only once the engine is loaded. Every end goes one way: the engine stops, its camera tracks are stopped, its canvas goes, and the look-around camera comes back.

### 3. Pose, projection and picture from one engine frame

- The engine calls a pipeline module of ours. `onUpdate` gives the pose and the projection of the picture it is about to show, and `onRender` draws our objects on our own canvas, which lies over the engine's. There is no lens setting, delay or smoothing from look-around (invariant 11).
- Its axes are ours: right-handed, y up, looking along -Z. `EighthWallCamera` checks that a projection looks that way and refuses the frame if not.
- The scale is `absolute`, so a metre is meant to be a metre. That needs some movement at the start, and the text asks for it.
- The engine's ground is the plane y = 0. While the ground is wanted, the point where the middle of the view meets that plane counts as a sighting, with the same limits as in ADR 0012. So the ground is only found while the person points the phone at it.
- Only the status `NORMAL` counts as knowing the place. Otherwise the last place is held and the gyro turns the view. **Start again** restarts the engine's tracking, and the ground has to be found again.
- Real things cannot hide objects here, because the engine gives no depth. That button stays hidden.

### 4. When something goes wrong

A download that fails or stalls for 30 seconds, an engine that does not get ready in a minute, a refused camera, refused motion sensors, an error inside the engine, lost graphics, a phone call and hiding the page all lead back to looking around, with a sentence that says what happened and **Try again** where that can help.

### 5. Where the engine's files come from

- The npm package `@8thwall/engine-binary` is pinned to one exact version. The build copies its `dist` folder, unchanged and with its licence, to `engine/8thwall-<version>/` on our own site. The files are not in this repository.
- They are not in the list that every visitor downloads. After the first use the page keeps them in a cache of their own whose name holds the version. The service worker only reads that cache, so a late request cannot bring back files that were deleted. That way, walking also works in a field without signal. A new version has a new address, and the old copy is deleted.

### 6. Privacy

The engine's documentation says nothing about telemetry, and its licence does not allow looking inside. So the app does not trust it:

- **A lock.** Both pages carry a Content-Security-Policy that stops web requests, sockets and beacons to any other site. It holds for the whole app, with the switch on or off.
- **What the lock cannot stop.** Browsers have no such lock for direct calls between browsers (WebRTC). Only the watch below looks for those, and it sees one short run with a made-up camera.
- **A watch.** A browser test uses the real engine twice, once with the lock and once without, and records every request, socket, beacon, peer connection and worker. An address that is not our own fails it, and so does anything the lock had to stop. That test must never be loosened. If it goes red, the experiment stops until the owner has decided.
- A recording names the engine, its version, its tracking status and the poses, as in ADR 0012. It holds no coordinates and no camera picture from the walk.

### 7. The licence

The engine is **not open source**. It is used under the [XR Engine License Agreement](https://github.com/8thwall/engine/blob/main/LICENSE), and the MIT licence of this repository does not cover it.

| The licence says | What we do |
| --- | --- |
| Only in its original form, as part of an app; no changes, no looking inside | The build copies the folder as it is, and a test compares the served engine and licence with the published ones. The code was written from the public documentation. |
| Keep all notices, name the maker, the agreement and the missing warranty | The notice is in the page's source, next to the switch and in the README. The licence file is served with the engine. |
| No hint that the maker approves of the app | The text next to the switch says that it does not. |
| Not in a product that costs money **and** gets much of its worth from the engine | The app is free. **Ask the maker before charging for anything.** |
| Either side can end it with five days' notice, and at once after a breach. All copies then have to be destroyed | See "Taking it out" below. |
| Whoever uses it pays for claims against the maker that come from that use, and gets no warranty | The owner carries this risk personally. It is one more reason for a small experiment. |

### 8. Taking it out

1. Delete `web/src/walk/eighthWall/`, the dependency, and `copyWalkEngine`, `walkEngine` and the caching rule in `web/vite.config.ts`.
2. Remove `WalkSource.EighthWall`. The compiler then points at every place that has to go with it.
3. Publish. Then delete the old site artifacts and CI caches that hold the engine's files.
4. Keep the deleting of caches whose name starts with `outdoor-ar-walk-engine-` for some releases, so that phones lose their copies too.

Looking around, WebXR walking and all scenes go on as before.

## Consequences

- An iPhone can try what an Android phone does, in the same scenes, without an app store.
- The published site grows by about 31 MB, which only people who turn the switch on download a part of (about 7 MB).
- The app depends on closed code that nobody here can repair.
- **Still to check on a real iPhone:**
  - whether objects stay put on grass, and whether a metre is a metre;
  - how long starting takes, and whether the ground is found when the person points at it;
  - that objects and the engine's picture lie exactly over each other, also after turning the phone;
  - handing over the camera in both directions, in Safari and in the app on the home screen;
  - whether iOS asks for the camera again;
  - a phone call, a locked screen, heat, battery and frame rate.
