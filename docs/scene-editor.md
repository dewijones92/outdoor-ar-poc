# Scene Editor

A scene is a named set of 3D objects saved on the phone. Scenes work in both **3DoF Sphere** and **ARCore Hybrid** mode. Use ARCore Hybrid if you want to walk around the objects.

## Using It

### Create a scene

1. Tap **Scenes**.
2. Enter a name. Tap **Use GPS** to fill in the latitude and longitude, or type them in.
3. Tap **Create**. The scene opens and the control deck shrinks to one row. Tap **More** to bring the other controls back, and **Less** to hide them again.

### Place an object

1. Tap **+ Object** and choose an asset.
2. Tap the screen where you want it.

- Ground objects stand where your touch meets the ground, between 1 m and 15 m away. If you tap at or above the horizon, the object goes 3.5 m away in that direction.
- Sky objects (Bird, Crow and Floating Ring) go 12 m away in the direction you tapped.

### Drag an object

Put a finger on an object and drag. It is selected and moves until you lift your finger.

- Ground objects keep their height. Drag left or right to swing one around you, down to bring it closer and up to send it further away, between 1 m and 15 m. You can grab any part of the object, including the top of something tall.
- A ground object whose base is level with the phone or higher, such as a cat lifted into a tree, only swings left and right. Its distance stays the same. Use **Z-**, **Z+**, **X-** and **X+** to change it.
- Sky objects stay the same distance away and follow your finger.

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

## Current Limits

- **Latitude and longitude do not position the scene.** They are only used to show how far away each scene is in the list.
- **A scene does not reopen in the same real-world spot.** In ARCore Hybrid mode, objects are placed relative to where the phone was, and which way it was facing, when the ARCore session started. In 3DoF Sphere mode there is no position tracking, and the forward direction comes from the gyro sensor's own starting reference. To line a scene up again, start from the same spot facing the same way, then use **Align**.
- **Align only rotates.** It cannot shift the scene sideways, forwards or up.
- **The ground is assumed, not detected.** Ground objects are placed 1.2 m below the phone, so they can look too high or too low on slopes or if you hold the phone at a different height. Correct this with **Y-** and **Y+**.
