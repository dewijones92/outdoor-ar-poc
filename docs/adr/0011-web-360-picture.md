# ADR 0011: A See-Through 360 Picture in the Web App

- **Status:** Accepted
- **Date:** 2026-12-25

## Context

The Android app can lay a see-through 360 picture (equirectangular, twice as wide as it is high) over the camera. The web app could only show placed objects. People with an iPhone should be able to see such a picture too, from the same code where possible, and it has to be as steady as the objects are.

A browser makes some of this harder: it blends the page's canvas with the video itself, a phone gives a tab little memory, the graphics context can go away at any time, and look-around mode has no lasting idea of north.

## Decision

### 1. What is shared and what is the shell's

- `shared` has the sphere's geometry, its shaders, the list of built-in pictures, the rules for shape and size, the state with its reducer, and every text. Android now draws with the same geometry and vertex shader. What it draws has not changed.
- `web/` reads a file, unpacks it, stores it and makes the WebGL2 calls. It reaches the rest through `WebSphere`.
- The built-in pictures, the Roman fort and the garden sample, are one file each, in `app/src/main/assets`. The Roman fort is used with its maker's permission. The web build takes them from there and puts them in the offline cache. To add another, put a file whose name ends in `_sphere.png`, `_sphere.jpg` or `_sphere.webp` there and add one entry to `BuiltInSpherePicture`. Keep it under 5 MB, the limit of the offline cache. A test checks that the file exists and has the right shape.

### 2. Behind the objects

- On the web the picture is drawn first and without depth, so **placed objects are always in front of it**. The picture stands for what is far away, and an object somebody is moving must not disappear behind it.
- **Android draws its sphere over the objects, and this does not change that.** The two apps differ here on purpose for now.
- Taps and drags never look at the picture, so they reach the objects as before.
- It uses the same lens and the same picture-time pose as the objects (ADR 0010), so the two cannot slide against each other.

### 3. Premultiplied colour

- The texture and the web canvas hold premultiplied colour. See-through pixels in a PNG are often black underneath. With plain colour, filtering mixes that black in and draws a dark fringe.
- This also changes the canvas for objects. Their smoothed edges over the camera used to come out a little too dark and are now right. The inside of an object looks the same.
- Android keeps its own fragment shader, because its surface blends in its own way.

### 4. Which pictures are accepted

| Picture | What happens |
| --- | --- |
| Within 1% of twice as wide as high | Shown |
| 1% to 5% off | Shown, with a note that it may look stretched |
| More than 5% off | Refused, and the message says its size |
| Over 80 MB, or more pixels than 8192 by 4096 | Refused as too big |
| Longest side over 4096, or over what the graphics chip takes | Shrunk once, then shown |

An image element gives the size before the pixels are unpacked, so a bad picture is refused early. The old texture is deleted before the new one is made, and the canvas used for shrinking gives its memory back at once. Unpacking and uploading happen when a picture is opened and after a lost graphics context, never while drawing or dragging. The limits are careful guesses for a phone, not measurements.

### 5. Which way it faces

A picture opens with its middle where the phone points. A built-in picture can name another direction as its front: the Roman fort opens with its gate straight ahead. That is a guess, so a hint asks the person to point the phone and tap **Put the middle here**. **Turn left** and **Turn right** move it 2 degrees at a time.

The direction lasts only for the session and is not saved, because look-around mode starts from a new, unknown direction each time. When the app was in the background the sensors stop too, so the hint comes back and the picture stays where it was until somebody puts it right.

### 6. Remembering a chosen picture

- A picture from the phone is kept in IndexedDB (`outdoor-ar-360-picture`) with its opacity, and offered again next time. It never appears by itself. **Remove** deletes it, and so does **Delete your picture from this app** in the sheet.
- There is one kept picture. A new one replaces it. Built-in pictures are not kept.
- If the browser refuses to store it, the picture still shows and the app says it was not kept. If it cannot be deleted, the app says that as well.
- The file's name is not stored. A shrunk picture is a new image without the original's extra data. One that did not need shrinking is stored as it was, so it can still hold what its camera wrote in it, such as a place. It stays on the phone like the rest.
- `LocalDatabase` opens the database again when Safari has closed it in the background. Problem recordings use it too.

### 7. Nothing leaves the phone

A problem recording may note that a picture is on, whether it is built in or chosen, its size in pixels, its opacity and its turn. It never holds the picture, its name or an error text about it. If the person ticks the camera's picture, the video has the camera only, not the 360 picture.

## Consequences

- The sphere's shape, the built-in list and its files are each kept in one place for both apps. Android still offers only the garden sample until its own screen gets a list.
- A saved scene does not remember a 360 picture or its direction. Tying a picture to a scene's north would need its own decision.
- A browser can clear its storage when space is short. The app asks it not to, but it may still do so.
- Until this change the web app never worked without internet. The offline list held `manifest.webmanifest` twice, with two versions, and the service worker stops at such a list. The plugin adds that file itself, so `globPatterns` in `web/vite.config.ts` must not name it. A test now opens the whole app offline.
- The tests check known pixel values in Chromium and in WebKit on a computer. **Still to check on a real iPhone and a Pixel 7:** memory with a big picture, how smooth it is, the look over a real camera, choosing from the photo library (iPhone photos may arrive as HEIC or be converted), and coming back from the background.
