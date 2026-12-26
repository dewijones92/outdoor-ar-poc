package com.dewijones.outdoorar.ar.capability

import com.dewijones.outdoorar.ar.walk.WalkExperiment
import com.dewijones.outdoorar.ar.walk.WalkOffer

enum class DeviceCapability(
    val id: String,
    val title: String,
    val missing: String,
    val meaning: String,
    val details: String,
    val whatToDo: String,
) {
    SECURE_CONTEXT(
        id = "secure-context",
        title = "Secure connection (https)",
        missing = "This page wasn't opened over a secure (https) connection.",
        meaning = "The browser blocks the camera, motion sensors and location, so the app can't work.",
        details =
            "Browsers only let a page use the camera, the motion sensors and your location when the page " +
                "comes over a secure https connection, or from your own computer while it is being developed.",
        whatToDo = "Open the app from its https address.",
    ),
    WEBGL2(
        id = "webgl2",
        title = "3D graphics (WebGL2)",
        missing = "This browser can't draw 3D graphics with WebGL2.",
        meaning = "The objects can't be shown, so there is nothing to see over the camera.",
        details =
            "The app draws its objects with WebGL2, which nearly every current browser has. It can be " +
                "missing in very old browsers, turned off in the browser's settings, or blocked by a " +
                "graphics driver problem.",
        whatToDo =
            "Update the browser, or try Chrome or Safari. If hardware acceleration is turned off in the " +
                "browser's settings, turn it back on.",
    ),
    CAMERA(
        id = "camera",
        title = "Camera",
        missing = "The camera can't be used.",
        meaning = "You'll see the objects on a plain background instead of over the camera view.",
        details =
            "The app shows the rear camera's picture behind the objects. The browser asks your permission " +
                "the first time, and only offers the camera on a secure (https) page.",
        whatToDo =
            "Allow camera access when the browser asks. If you said no before, open the site settings " +
                "(the icon next to the address), allow the camera, then reload the page.",
    ),
    MOTION_SENSORS(
        id = "motion-sensors",
        title = "Motion sensors",
        missing = "The phone's motion sensors can't be read.",
        meaning = "The view won't follow the phone as you turn it. Drag across the screen to look around instead.",
        details =
            "The app uses the gyroscope and accelerometer to know which way the phone points. Desktop " +
                "computers don't have them. On an iPhone, Safari asks your permission the first time you " +
                "tap Start.",
        whatToDo =
            "Use a phone or tablet. On an iPhone, tap Start and choose Allow when asked about motion and " +
                "orientation. If you chose Don't Allow, close the tab and open the page again.",
    ),
    COMPASS(
        id = "compass",
        title = "Compass",
        missing = "No compass reading is available.",
        meaning = "Scenes can't be saved to a real place or found there again, but you can still place objects.",
        details =
            "When you save a scene's spot, the app takes one compass reading to find north, together with " +
                "your GPS position. It never uses the compass to turn the view, because compasses jump near " +
                "metal. Chrome on Android and Safari on iPhone give compass readings; most desktop browsers " +
                "don't.",
        whatToDo =
            "Use Chrome on Android or Safari on an iPhone. Move away from metal and cars, and move the phone " +
                "in a figure of eight to calibrate the compass.",
    ),
    LOCATION(
        id = "location",
        title = "Location (GPS)",
        missing = "Your location can't be read.",
        meaning = "Scenes can't be saved to a real place or found again when you come back.",
        details =
            "Saving a scene's spot records where you are, using GPS, so the scene can be put back in the " +
                "same place later. Your location stays on this device; the app never sends it anywhere.",
        whatToDo =
            "Allow location access when the browser asks, and turn on location, including precise location, " +
                "for the browser in the phone's settings. Stand with a clear view of the sky for the best fix.",
    ),
    WALK_AROUND_AR(
        id = "walk-around-ar",
        title = "Walk-around AR",
        missing = "Walk-around AR isn't available on this device or browser.",
        meaning = "You're in the simpler 'look around' mode: objects turn with you, but don't stay put as you walk.",
        details =
            "Walk-around AR tracks where the phone is as well as which way it points, so you can walk up to " +
                "an object and around it. It needs an Android phone with Google Play Services for AR (ARCore). The " +
                "web version does it in Chrome on those phones: tap Start, then Walk around. The Android app does " +
                "it too. Look-around mode uses the motion sensors only, which know which way the phone points but " +
                "not where it is.",
        whatToDo =
            "On an Android phone, open the web version in Chrome or install the Android app, and keep Google Play " +
                "Services for AR up to date. Not every Android phone can do it. iPhone browsers don't offer " +
                "walk-around AR. On a recent iPhone or iPad you can turn on an experiment that does it: tap Try " +
                "walking around.",
    ),
    ;

    val notice: String
        get() = "$missing $meaning"

    companion object {
        const val BROWSER_OFFERS_WALK_AROUND =
            "This browser offers walk-around AR. You start by looking around: tap Walk around in the camera view, " +
                "and objects stay put as you walk."

        fun byIdOrNull(id: String): DeviceCapability? = entries.firstOrNull { it.id == id }

        const val EXPERIMENT_IS_ON =
            "The walk-around experiment is on. You start by looking around: tap Walk around in the camera view to " +
                "walk up to objects."

        fun lookAroundModeText(offer: WalkOffer): String =
            when (offer) {
                is WalkOffer.None -> WALK_AROUND_AR.meaning
                is WalkOffer.Browser -> BROWSER_OFFERS_WALK_AROUND
                is WalkOffer.Experiment ->
                    when (offer.choice) {
                        WalkExperiment.OFF -> WALK_AROUND_AR.meaning
                        WalkExperiment.ON -> EXPERIMENT_IS_ON
                    }
            }
    }
}
