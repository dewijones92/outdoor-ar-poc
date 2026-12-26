# ADR 0016: Light, Shadows, Surfaces and a Fort to Walk Through

- **Status:** Accepted. The maths is tested on known values and the drawing in Chromium with software graphics. How it looks and how fast it is on a real phone is still to be checked.
- **Date:** 2026-12-26

## Context

Objects in the web app looked stuck on. They had flat colours, one fixed light whatever the place, the time and the weather, and a dark disc below them for a shadow. The Roman models were a few boxes, too small to stand next to.

It has to run at a steady 60 pictures a second on an iPhone 11 and a Pixel 7, download nothing, and give away nothing about where somebody is.

## Decision

### 1. Light that fits the place

- **Linear colour.** `LightShaders` is one piece of shader code for every program: colours are taken out of sRGB, lit by sky, ground and sun, and put back at the end.
- **The sun's direction** comes from the date, the time and the scene's place (`SunPosition`, after Meeus, *Astronomical Algorithms*). It is used only when the open scene stands at its saved spot, because only then is north known. The tests compare it with values from NASA's JPL Horizons for winter, summer, night and the southern half of the world.
- **No sun direction** means a soft light from high up: at night, without a saved spot, or when the scene is shown around the person instead. Near the horizon the sun fades into that soft light. Shadows are never drawn for a sun lower than 12 degrees, so they never become endless.
- **Brightness and warmth** come from the small copy of the camera's picture that the app already makes to match its lens ([ADR 0013](0013-web-matches-its-camera-and-hides-behind-real-things.md)). While that matching rests, one copy every 3 seconds is enough. In WebXR the session asks for `light-estimation` as an **optional** feature. With 8th Wall the neutral light is used.
- **Doubt looks like a good neutral day.** A phone camera brightens a dark picture by itself, so both numbers may move the objects only a little: brightness between 0.7 and 1.1, warmth by a tenth of red and blue. Small changes are ignored and the rest glides in over a few seconds.
- WebXR also offers the direction of the strongest light. It is not used: it can jump, and indoors it would point at a lamp.

### 2. Real shadows in the web app

Looked at:

| Way | Why (not) |
| --- | --- |
| The painted disc | Same shape for everything, and two of them are darker where they overlap |
| Flattening each object onto the ground | Cheap, but hard edges, doubled darkness where parts overlap, and no shade on the objects themselves |
| **One shadow map** | Chosen. The scene is drawn once from the light's side, distances only. The ground and every object look up whether something is nearer to the light. |

- The map is 2048 points wide under the sun and 512 for the soft light, whose shadow is blurred anyway. It is drawn again only when an object or the light moves, so most pictures only read it.
- The ground stays see-through. A rectangle on it shows the shadow and nothing else.
- Each object also has a soft dark edge where it touches the ground, from footprints that the mesh gives, so it does not float.
- **Shadows do not add up.** The darkest one counts, so two that overlap are no darker than one.
- Objects in the sky throw no shadow.
- If a phone cannot make the map, the soft edges stay as the only shadow. After a lost graphics context everything is built again. Where walk-around AR measures real depth, real things hide shadows as they hide objects.

### 3. Surfaces

- Every part of a mesh has a `Material`: wood, rock, masonry, tile, thatch, leather, cloth, metal, turf, glow or plain. The shader works out a light grain from the place on the surface in metres. There are no pictures to download.
- A pattern fades out before it gets as small as two points of the screen, so nothing shimmers in the distance.
- The Roman models are built from shared parts (`RomanParts`) in believable sizes.

### 4. A small Roman fort

- **Small Roman fort** is about 34 m across: turf bank, palisade with a walkway, four corner towers, a gate between two towers that a person can walk through, tents, a barrack block, a well and a standard. It is a typical fort, not a copy of a real one.
- It has a bank with a hollow in front of the wall, and no dug ditch: the app cannot cut a hole into the camera's picture of the ground.
- **Placing:** the place that is tapped becomes the gate, at least 10 m away, and the fort faces the person.
- **Tapping** hits the real shape of the fort, not a ball around it. So a tap inside the fort reaches the ground or the things that stand there. A finger drags the fort only when it is already selected; otherwise nobody inside could turn the view or place anything.
- The selected fort lights up a little. It has no ring, because the ring would be tens of metres wide.
- It stays below 60,000 triangles and is built when it is first needed, which is also when the list of objects is first opened, for its picture.

### 5. Privacy

The height and direction of the sun, together with the time, tell roughly where on Earth somebody is. So **the sun's direction, and the direction of a shadow, are never logged or recorded.** The log may hold the source of the light, its brightness and its warmth, the kind and size of the shadow map, and the slowest picture.

### 6. Android

The Android app shares the meshes and the shader code, so it gets the surfaces, the better models, the fort and the linear light. It uses the neutral light and keeps its painted discs.

## Consequences

- A new object needs materials and footprints as well as a shape.
- Colours look a little different everywhere, because light now adds up in linear colour. The approved pictures change with it.
- The app does not know about clouds. On a grey day a scene with a saved spot still gets a sun, and its shadow is stronger than the real ones.
- The light does not know about real things that stand in the sun, such as a house.
- The ground is taken as flat. On a slope, a big fort and its shadow will float or sink at the edges.
- **Still to check on a real iPhone 11 or newer and a Pixel 7:**
  - the frame rate with the fort, close to it and inside it (`dewidebug [render]` notes the slowest picture), and heat and battery;
  - whether shadows fall the same way as real ones, which also tests the compass;
  - whether the edges of shadows are soft enough and the darkness fits grass and stone;
  - whether the grain looks right close up and stays calm in the distance;
  - whether brightness and warmth follow the camera without being noticed;
  - whether Chrome gives a light estimate while walking, and whether its scale fits the numbers in `PhoneLight`, which are careful guesses.
