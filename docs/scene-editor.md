# Scene Editor

A scene is a named set of 3D objects saved on the phone. Scenes work in both **3DoF Sphere** and **ARCore Hybrid** mode. Use ARCore Hybrid if you want to walk around the objects. In the web app that is **Walk around**, in Chrome on Android phones with Google Play Services for AR. There, real things in front of an object hide it on phones that can measure how far away they are; **Hide behind real things** turns that off.

## Using It

### Create a scene

1. Tap **Scenes**.
2. Enter a name and tap **Create here**. Allow precise location if you are asked.
3. The scene opens and the control deck shrinks to one row. Tap **More** to bring the other controls back, and **Less** to hide them again.

The app then spends up to 15 seconds finding your position with GPS and north with the compass. You can add objects while it works, and nothing moves when it finishes. The card at the top says **Spot saved**, or **Spot not saved** and why.

### Place an object

1. Tap **+ Object** and choose an asset.
2. Tap the screen where you want it.

- Ground objects stand where your touch meets the ground, between 1 m and 15 m away. If you tap at or above the horizon, the object goes 3.5 m away in that direction.
- The Fish is a ground object: it swims just above the ground. The Roman Well stands on it and is about as tall as a person can reach.
- **Small Roman fort** is about 34 m across. Tap where you want its gate, with about 30 m of space behind it. The gate goes there, at least 10 m away, and faces you. Use **Walk around**, or ARCore Hybrid, to go in.
- Sky objects (Bird, Crow and Floating Ring) go 12 m away in the direction you tapped.

### Drag an object

Put a finger on an object and drag. It is selected and moves until you lift your finger.

- Ground objects keep their height. Drag left or right to swing one around you, down to bring it closer and up to send it further away, between 1 m and 15 m. You can grab any part of the object, including the top of something tall.
- A ground object whose base is level with the phone or higher, such as a cat lifted into a tree, only swings left and right. Its distance stays the same. Use **Z-**, **Z+**, **X-** and **X+** to change it.
- Sky objects stay the same distance away and follow your finger.

To move the Small Roman fort, tap one of its walls first and then drag the wall. Until it is selected, a drag on it counts as a drag where there is no object, so that you can look around and place things inside it.

Dragging where there is no object nudges the yaw, as it does with no scene open.

### Adjust an object

Tap an object to select it. The inspector card lets you:

- Move it in 0.5 m steps with **X-**, **X+**, **Y-**, **Y+**, **Z-** and **Z+**. Y is height.
- Change its size with the slider, and turn it in 22.5 degree steps with **Rot**.
- Switch it between **Ground 6DoF** and **Sky 3DoF**.
- **Copy** or **Delete** it.

Tap **Done**, or an empty part of the view, to clear the selection.

### Align the scene

Tap **Align**, then drag left or right to rotate the whole scene around its origin. Tap **Lock**, or tap the view, to finish.

### Reopen a scene

Changes are saved as you make them. Tap **Scenes**, then **Open** next to the scene.

If the scene has a saved spot, the card at the top says **Finding your position...** and the objects stay hidden until the app knows where they go. They then appear at their real-world spot. Hold the phone steady, away from metal, with a clear view of the sky.

The scene is shown around you instead, and the card says why, when:

- You are more than 100 m from its spot. The card gives the distance and direction.
- Location is off or not allowed, or no good GPS position arrives.
- The compass is unreliable or unsteady. Move the phone in a figure of eight, then tap **Align** and **Locate again**.

The app measures again whenever you switch mode, rotate the phone, or come back to the app, because those can change its sense of direction. Your open scene, objects, and editor controls stay open across screen rotation. It does not measure while you replay a recording.

### Correct or save the spot

Tap **Align** to show these controls:

- **Left**, **Right**, **Nearer** and **Further** move the whole scene 0.5 m relative to the way you are facing. This corrects GPS error for now and is not saved. Nudging or rotating a scene from its saved spot updates the top status card to show it has been adjusted until you tap **Save this spot** or **Locate again**.
- **Locate again** repeats the measurement and places the scene again.
- **Save this spot** keeps the scene where you see it now. Use it after correcting the position, or to give an older scene a saved spot.

## Taking a Photo in the Web App

Tap **Photo** at the top of the camera view. You get the camera's picture with the objects in it and without buttons, to share, save or delete. While you walk around, the app cannot see the camera's picture, so the buttons go away for 7 seconds and you take a screenshot with the phone's own buttons.

## Light and Shadows in the Web App

When a scene stands at its saved spot, light and shadows come from where the sun is at that moment. Otherwise the light is soft and comes from high up. The app cannot see clouds, so on a grey day its shadows are stronger than the real ones.

## Current Limits

- **The spot is approximate.** Phone GPS is usually several metres out, and a phone compass several degrees out. Objects far from the scene's starting point are affected most by a compass error.
- **A steady magnetic disturbance is not detected.** Beside a car or a metal fence, the compass can be wrong without looking unsteady, and the scene is then turned.
- **3DoF Sphere mode does not follow you as you walk.** It places the scene for where you were standing when it measured. Tap **Locate again** after you move, or use ARCore Hybrid mode.
- **Scenes made before spots were saved have none.** They open around you, as before, until you tap **Save this spot**.
- **Height is not saved from GPS.** Align cannot move the scene up or down. Use **Y-** and **Y+** on each object.
- **The ground is assumed, not detected,** except in the web app's walk-around AR, which looks for it before you can place anything. Everywhere else, ground objects are placed 1.2 m below the phone, so they can look too high or too low on slopes or if you hold the phone at a different height. Correct this with **Y-** and **Y+**.
