# ADR 0007: Kotlin Multiplatform Shared Brain for Android and the PWA

- **Status:** Accepted
- **Date:** 2026-12-18

## Context

The app is to run in two places:

1. **Native Android**, as now: Jetpack Compose, CameraX, ARCore and OpenGL ES (ADR 0002).
2. **A PWA in the browser**: Android Chrome with WebXR for 6DoF, and iPhone Safari with orientation sensors for 3DoF only.

Both need the same brain: units and refined math types, the anti-jump pose filter, triangulation, sky-dome maths, GPS fix choice and north averaging, scene models and meshes, the scene JSON format, picking and dragging, and the single-brain reducers and status text (ADR 0004 and ADR 0005). Writing that twice, once in Kotlin and once in TypeScript, would let the two drift, which is the class of bug ADR 0004 exists to prevent.

The screens do not need to be shared. Android keeps its native camera, sensor and rendering code, and the web shell will be a thin browser layer that calls the brain.

Options considered for sharing the brain:

1. **Rewrite the brain in TypeScript** and use it from Android through a WebView or a JS engine. This adds a bridge to every frame on Android and loses the Kotlin type-level invariants.
2. **Kotlin Multiplatform** with the brain in `commonMain`, compiled to JVM bytecode for Android and to JavaScript for the PWA.
3. **Kotlin/Wasm** for the web target. Safari support for the Wasm GC proposal arrived late, and the iPhone path is the one that most needs to work without WebXR.

## Decision

Use **Kotlin Multiplatform** with a `shared` Gradle module.

1. **What lives in `shared`:** everything in `ar/math`, `ar/geo`, `ar/scene` (including `mesh`) and `ar/state` that does not touch Android or `java.*`, plus `TelemetrySummary`, which the reducer uses. Package names are unchanged, so Android code imports the same names as before.
2. **What stays in `app`:** anything that uses Android, `java.io`, `java.net`, GZIP or OpenGL: `ar/capture`, `ar/sensor`, `ar/sphere`, `ar/arcore`, `ui`, `SceneRepository` (files), `DeviceLocationProvider`, `SceneObjectRenderer` (GLES), and the GZIP stream reader for sensor traces.
3. **Targets:** `jvm()` and `js(IR) { browser(); nodejs() }`.
   - The Android app consumes the **`jvm()`** target rather than `androidTarget()`. The brain has no Android dependencies, and a plain JVM target makes that a compile-time rule: an `android.*` import in `shared` does not compile. It also keeps the Android Gradle plugin and SDK out of the module, so its tests are plain JVM tests. The Kotlin Gradle plugin treats a `jvm` variant as compatible with an Android consumer, which is the documented way to share a JVM-only library with an Android app.
   - The JS target is built as a library (`binaries.library()`) with ES modules (`useEsModules()`), ready for a web shell to import. Nothing is exported with `@JsExport` yet; that belongs with the web shell.
4. **Tests:** tests for shared code are written with `kotlin.test` in `commonTest` and run on both targets (`:shared:allTests`). JS tests run on **Node.js** rather than a headless browser. The brain has no DOM or browser API dependency, so Node exercises the same compiled JavaScript without needing Chrome and Karma on the CI runner. Test fixtures used by both modules live in `shared/src/testFixtures/kotlin` and are compiled into both test source sets.
5. **Java-only APIs are replaced with common equivalents that give the same results:**
   - `String.format(Locale.US, "%.Nf")` becomes `FixedDecimal.format`, which reproduces Java's fixed-point output for doubles. A JVM test compares it with `String.format` on random values and on rounding ties. A `Float` is rounded from its own shortest decimal form rather than from its exact binary value widened to a double, because the browser has no 32-bit floats and only the shortest form is the same on both platforms. So `1.15f` to one decimal is `1.2` on Android and in the browser, where `String.format` gave `1.1`; ordinary values print as before, and only exact ties in that shortest form, or digits beyond a float's precision, can differ.
   - What can still print differently on the two platforms: a `Float` that is computed at run time (arithmetic such as `meters / 1000f`, `Double.toFloat()`, or a number parsed from text). Android rounds it to 32 bits; Kotlin/JS keeps the full double. The two print differently only when that rounding moves the value across a rounding tie at the requested number of decimals, which needs the value to be within half a float step of the tie (a relative distance of about 6e-8). Example: a distance worked out as 1149.99997 m becomes 1150 m as a float on Android and prints "1.2 km", while the browser keeps 1149.99997 m and prints "1.1 km". `FixedDecimalJvmParityTest` and `FixedDecimalJsTest` pin that example on each platform. Literals, ties written in source, and doubles print the same on both. Making runtime floats agree would need a 32-bit shortest-digits printer for JS (round with `Math.fround`, then search for the shortest decimal that rounds back), which is not worth it for a distance or accuracy label.
   - `java.util.UUID` becomes `kotlin.uuid.Uuid`.
   - The reducer no longer reads the clock or generates ids. Actions carry the time and any new object id, set by the caller.
   - `EnumMap` plus `synchronized` becomes a map of `lazy` values with the same build-once behaviour.
   - `Math.toDegrees`, `Math.toRadians` and `Math.floorMod` become common helpers and `Int.mod`.
6. **CI:** the required `android-ci` check runs ktlint and detekt on both modules, the app's unit tests, the shared module's JVM and JS tests, Android Lint and the debug APK build.

## Consequences

### Positive
- One brain, written once, for Android and the PWA. A fix to the pose filter, the scene format or the status text reaches both.
- The brain cannot depend on Android by accident.
- Every shared test runs twice, on the JVM and as JavaScript, so a platform difference shows up in CI.
- The reducer is now strictly pure: time and ids come in with the action.

### Negative / Trade-offs
- One more Gradle module, and a Node.js download on first build.
- Kotlin/JS has no 32-bit `Float`: float maths runs in double precision in the browser, so results can differ from Android in the last digits. Tests use tolerances, and anything that must match exactly, such as text, goes through `FixedDecimal`.
- `FixedDecimal` is proven equal to `String.format` on the JDK used by CI. On the phone, ART's own formatter was used before. Both take digits from the shortest decimal form of the value, so a difference would need an exact tie at the last kept digit.
- Angle conversions use `x * (PI / 180)`, as JDK 21 does. Older Android runtimes divide first, so results can differ in the last bit of a double.
- Exporting the brain to TypeScript still needs `@JsExport` wrappers, written with the web shell.
