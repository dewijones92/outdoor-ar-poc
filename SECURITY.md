# Security and Privacy Policy

## Privacy and On-Device Processing

`outdoor-ar-poc` processes all sensor and media data strictly on-device:

- **Camera frames** (CameraX and ARCore) are used solely for live preview and local visual-inertial tracking. Frames are never uploaded to external servers. The web app records the camera's picture only when you tick it for one problem recording, and keeps that on the phone until you share it, delete it or start another recording. It also keeps one picture for a moment when you tap **Photo**.
- **IMU sensor streams** (`TYPE_GAME_ROTATION_VECTOR`) remain in memory for real-time orientation tracking and are not transmitted or logged remotely.
- **Location and compass** are read for up to 15 seconds when you create, open, locate or save the spot of a scene, and again if tracking restarts while that scene is open. The coordinates are stored only in that scene's file in the app's private storage. They are never written to logs, telemetry or capture bundles. Android's own backup can include the app's files if you have it turned on.
- **Problem recordings in the web app** start and stop with your tap. The app lists what the file holds, and nothing is sent unless you share or save it yourself. It never holds coordinates: a location is noted only as its accuracy, its age and how far it moved. The app also keeps the last 60 seconds of the same notes in memory, never the picture, and forgets them when it is closed. See [ADR 0009](docs/adr/0009-web-diagnostics-recordings.md).
- **Photos in the web app** are made only when you tap **Photo**, and leave the app only when you then tap **Share** or **Save to phone**. The app keeps a photo in memory while its sheet is open, never stores it, and never puts it in a log or a recording. It writes no place into the file; the file's name holds the date and time. While you walk around, the app cannot see the camera's picture and only hides its buttons, so that you can take a screenshot. See [ADR 0017](docs/adr/0017-web-photo-button.md).
- **User-selected 360-degree PNG assets** loaded through the Android document picker are read locally as OpenGL textures and never leave the device.
- **A 360 picture you choose in the web app** is stored in the browser on your phone, with its opacity, until you remove it or clear the site's data. It is never sent anywhere. Its file name is not stored. The stored copy can still hold what the camera wrote into the file, such as a place, unless the app had to shrink it. A problem recording notes only whether a picture is on, whether it is built in or your own, its size in pixels, its opacity and its turn. See [ADR 0011](docs/adr/0011-web-360-picture.md).
- **The walk-around experiment on iPhone and iPad** uses a closed engine by another company. It is off, and not downloaded, until you turn it on. It comes from this app's own site and works on the phone. The page refuses web requests, sockets and beacons to any other site. Browsers offer no such lock for direct calls between browsers (WebRTC), so only a test watches for those. That test uses the real engine and fails if it tries to reach anybody else. It runs for a short time and with a made-up camera, so it cannot prove what the engine does in every case. See [ADR 0015](docs/adr/0015-walk-around-on-iphone-with-8th-wall.md).
- **No analytics or telemetry SDKs** are bundled in this proof-of-concept.

## Repository Secret Hygiene

Signing keystores (`*.keystore`, `*.jks`, `*.p12`), API keys, `local.properties`, and service credentials must never be committed to this repository. The `pr-quality` CI workflow automatically rejects common secret and keystore file patterns on Pull Requests.

The permanent key that signs published APKs is held in this repository's GitHub Actions secrets, with an offline copy kept by the owner. Only the release workflow reads it. Pull Request checks never receive it. Before publishing, the release workflow checks the APK's certificate and stops if it is not the expected one.

## Reporting a Vulnerability

If you discover a security or privacy issue in this repository:

1. Do **not** open a public GitHub issue with exploit details.
2. Report it privately using GitHub's **Report a vulnerability** feature under the repository's **Security** tab (GitHub Security Advisories).
3. Include a clear description of the issue, affected files or versions, and steps to reproduce.

Reports are acknowledged as soon as practical, typically within 5 business days.
