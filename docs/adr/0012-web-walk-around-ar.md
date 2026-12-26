# ADR 0012: Walk-Around AR in the Web App

- **Status:** Accepted. Tested with a stand-in for WebXR, not yet on a real phone. Extended by [ADR 0013](0013-web-matches-its-camera-and-hides-behind-real-things.md): real things hide objects, and [ADR 0015](0015-walk-around-on-iphone-with-8th-wall.md): an experiment for iPhone and iPad.
- **Date:** 2026-12-26

## Context

The web app could only look around (3DoF): objects turn with the phone but slide along when the person walks. Chrome on an Android phone with Google Play Services for AR offers WebXR `immersive-ar` sessions, which know where the phone is as well as which way it points. iPhone browsers have no WebXR; [ADR 0015](0015-walk-around-on-iphone-with-8th-wall.md) covers them.

## Decision

### 1. A second mode, entered by a tap and always left cleanly

- Look-around stays the start. **Walk around** appears in the camera view where `isSessionSupported('immersive-ar')` says yes and WebGL2 works, or where the experiment of ADR 0015 is on. **Stop walking** ends it.
- The session asks for `local`, `hit-test` and `dom-overlay`, and for `depth-sensing` where the phone has it (ADR 0013). It never asks for `camera-access`, so the app cannot see the camera's picture in this mode.
- The page lets go of its own camera before the session starts, and takes it back after it, also when the browser refuses. The gyro keeps running all the time.
- Chrome ends the session on the Back button, on switching apps and on leaving full screen. Every end goes through the same path back to looking around, with a sentence that says what happened. Hiding the page ends the session too.
- Chrome answers most refusals with `NotSupportedError`, also when the person said no, so that message covers both reasons.

### 2. One hierarchy of phases in shared code

`WalkPhase` (off, starting, finding the ground, walking, tracking lost, ending) and `WalkReducer` decide what is allowed and what the screen says. The scene code sees the existing `ArSessionMode.ArCoreLive` and `TrackingWorld.ARCORE`. `WalkSource` says where the poses come from: WebXR, or the engine of ADR 0015. The web shell holds the calls to them only (`web/src/walk/`).

### 3. One world for both modes

`WalkAlignment` turns WebXR poses into the world the look-around mode uses. The first good pose is paired with the way the phone pointed at that moment, so objects and the 360 picture keep their direction. When the ground is found, it is put 1.2 m below the origin, where look-around assumes it. Saved scenes therefore need no new format.

- A scene without a saved spot keeps its place when walking starts. When walking stops, it is shifted by where the person stood, so it stays where it was around them. Hiding the app stops walking in the same way, and looking around keeps the shift when the app is hidden and shown again.
- A scene with a saved spot is measured again in each new world, as on Android.
- Dragging the empty background turns the view in look-around, but does nothing while walking, because there the real world decides the direction. **Align** still turns the scene.

### 4. The ground is measured, locked and then left alone

- A hit test from the middle of the view looks for the ground. A sighting counts if the surface is level to within about 15 degrees, 0.4 m to 3 m below the phone and at most 5 m away. Eight sightings within one second, spread over at least 0.4 s and agreeing to 5 cm, lock it. These numbers are careful guesses, not measurements.
- After that nothing refines it (invariant 4). **Find the ground again** is for a table top that was taken for the ground.
- Objects cannot be placed on the ground before the lock, and the app says why. Sky objects can.
- Taps and drags meet the locked plane from where the camera really is, from 0.3 m to 15 m away. Look-around and Android still assume 1.2 m below the camera and at least 1 m.

### 5. Drawing

- While a session draws, its frames also do what the page's own loop does otherwise, such as updating the buttons, messages and surveys, because a browser may stop the page's loop during a session. The session's frame gives the pose, the projection and the viewport, and the picture and its pose belong together, so there is no lens setting, no picture delay and no smoothing.
- `SceneRenderer.draw` sets the framebuffer and the viewport every time, so nothing of the session is left in the graphics state.
- Making the context fit for XR may lose it once. The renderer builds everything again, as after any loss (ADR 0010). A loss during the session ends it, because the session's framebuffer does not come back.

### 6. When the phone loses its place

- A missing pose or `emulatedPosition` counts as lost. The position is held and the gyro turns the view, through the same `AntiJumpPoseFilter` as Android. Coming back blends for at most one second.
- If the page gets no gyro readings during a session, the last view is held, or turned with the session's own orientation when it gives one.
- After a `reset` of the reference space, the next pose is joined to the last view and the ground has to be found again, because its height in the new space is unknown.

### 7. Touch, sheets and other apps

- The overlay's root (`#overlay`) holds the camera view, every sheet, the notices and the recording bar. `showModal()` puts a sheet in the browser's top layer, above the full-screen root. A sheet that is open when the session starts is closed, because it would lie underneath.
- Touches are handled as ordinary pointer events. Every `beforexrselect` is cancelled, so no tap counts twice.
- Sharing or saving a recording and choosing a picture leave walk-around first and then go on. So do **New scene**, **Save spot** and **Find again** when the browser would still ask about location. A measurement that starts by itself while walking does not ask: it says that location is not allowed.

### 8. Surveys and recordings

- A survey uses the walked position and direction of the last good frame. The compass is still only for the one-off north (ADR 0005).
- A recording goes on across the switch. It notes the phases, the ground's height and number of sightings, the turn between the worlds, and how many metres the phone is from where the walk started, at most once a second. It never holds coordinates.
- The camera's picture cannot be recorded while walking. The clip ends, a new one starts afterwards, and both the screen and the file say so.

## Consequences

- One scene can be made while looking around and walked up to later, or the other way round.
- Not built: WebXR anchors. Matching the light came later, with [ADR 0016](0016-light-shadows-surfaces-and-the-fort.md): the session also asks for `light-estimation` as an optional feature.
- The end-to-end tests use a stand-in for WebXR that draws on the page's canvas. **Still to check on a real Pixel 7:**
  - whether motion and compass readings reach the page during a session (without a compass, a survey says so and fails);
  - that the page's transparent canvas and sheets lie correctly over the camera, and that taps land where the finger is, also near the camera cut-out;
  - the on-screen keyboard in a sheet;
  - how fast the camera is handed over in both directions;
  - whether sharing and choosing a file still count as the person's tap after the session has ended (if not, sharing saves the file instead, and choosing needs a second tap);
  - how well the ground is found on grass, and the numbers in section 4;
  - heat, battery and frame rate.
