# ADR 0005: Use the Compass Once to Find North, Never for Tracking

- **Status:** Accepted
- **Date:** 2026-12-15

## Context

A saved scene should reopen at the same real-world spot. That needs two facts about the moment it was saved and the moment it is reopened: where the phone is, and which way is north.

Neither tracking mode knows north. `TYPE_GAME_ROTATION_VECTOR` starts from an arbitrary direction, and an ARCore session starts from wherever the phone was pointing. For a phone that is standing still, the only north reference that needs no network service is the magnetometer, through `TYPE_ROTATION_VECTOR`.

The project has deliberately kept the magnetometer out of tracking (AGENTS.md, invariant 2), because metal fences, poles and vehicles make it jump, and every jump would move the whole view.

ARCore's Geospatial API would also give position and heading. It needs a Google Cloud project, a network connection and sending camera-derived data to Google, and its best accuracy depends on Street View coverage, which a park may not have.

## Decision

1. **Measure north once.** Compare `TYPE_ROTATION_VECTOR` with the current tracking orientation at the same moments. The turn between them about the vertical axis is the north of the tracking world. Average it over a sliding 2 second window as a circular mean and add the magnetic declination from `GeomagneticField`. The rotation vector can still be converging when it starts, so stop early only when the window has settled: a spread of 1 degree or less, and no more than 0.5 degrees between the means of its two halves. Otherwise take the latest window after 8 seconds, or when the measurement ends if that is sooner, and treat the compass as low accuracy.
2. **Keep the compass out of tracking.** The result is one number used to place the scene once. No compass value reaches the camera orientation, and both listeners are unregistered when the measurement ends and on pause.
3. **Reject bad readings.** An unreliable magnetometer, a spread of more than 5 degrees, or a phone that is turning quickly fails the measurement. The app then shows the scene around the user and says why.
4. **Measure position the same way.** Use live location updates for up to 15 seconds, only fixes less than 10 seconds old, and reject anything worse than 25 m. Stop early only when two fixes taken at different times agree within their combined accuracy and the better one is within 5 m. Fixes less than half a second apart count as one, because the GPS and fused providers can report the same location. When fixes disagree, the largest group that agrees wins, then the newest. A single fix is used only if no other arrives in time.
5. **Tie a placement to one tracking frame.** Changing mode, restarting ARCore or pausing can change the tracking world's north and origin, so the app measures again. A result from an earlier frame or another scene is discarded.
6. **Never measure during ARCore replay.** The live phone's position and compass say nothing about a recording (ADR 0004).
7. **Use one transform.** The renderer, picker, placer and dragger all read the same `SceneTransform` from the reducer, so what is drawn and what is touched cannot disagree.

## Consequences

### Positive
- A scene reopens near its real-world spot in both modes, without a network service or an account.
- A metal fence can spoil one measurement, which the user can repeat, but cannot make the view jump.
- The maths and the choice of readings are pure classes with JVM tests.

### Negative / Trade-offs
- Consumer GPS is metres out and a phone compass is several degrees out. At 20 m from the scene's origin, 5 degrees is about 1.7 m sideways. The user has to correct the rest by eye.
- A magnetic disturbance that is steady, such as standing beside a car, gives a wrong north that passes the spread check.
- A compass that is converging very slowly can look settled while it is still a degree or two out.
- Opening a scene takes a few seconds, about 8 seconds if the compass does not settle, and up to 15 seconds with a weak GPS signal.
- Every pause or change of mode measures again, so the scene can come back in a slightly different place.
