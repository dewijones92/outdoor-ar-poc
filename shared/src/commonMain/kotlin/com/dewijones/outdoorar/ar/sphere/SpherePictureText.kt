package com.dewijones.outdoorar.ar.sphere

import com.dewijones.outdoorar.ar.text.FixedDecimal

enum class SpherePictureLabel(
    val id: String,
    val text: String,
) {
    TITLE(id = "title", text = "360 picture"),
    INTRO(
        id = "intro",
        text =
            "Lay a see-through picture over the camera that goes all the way round you. Turn round to look at the " +
                "rest of it.",
    ),
    BUILT_IN(id = "built-in", text = "Try one that comes with the app:"),
    OPENING(id = "opening", text = SpherePictureText.OPENING),
    CHOOSE(id = "choose", text = "Choose a picture from this phone"),
    CHOOSE_HELP(
        id = "choose-help",
        text = "It has to be a 360 picture, which is twice as wide as it is high. It stays on this phone.",
    ),
    SHOW_KEPT(id = "show-kept", text = "Show your picture from last time"),
    FORGET_KEPT(id = "forget-kept", text = "Delete your picture from this app"),
    OPACITY(id = "opacity", text = "Opacity"),
    TURN_LEFT(id = "turn-left", text = "Turn left"),
    PUT_MIDDLE(id = "put-middle", text = "Put the middle here"),
    TURN_RIGHT(id = "turn-right", text = "Turn right"),
    CHANGE(id = "change", text = "Change"),
    REMOVE(id = "remove", text = "Remove"),
    DONE(id = "done", text = "Done"),
    CLOSE(id = "close", text = "Close"),
}

object SpherePictureText {
    const val OPENING = "Getting the picture ready..."
    const val POINT_AND_TAP = "Point the phone where the middle of the picture belongs, then tap Put the middle here."
    const val NEARLY_THE_RIGHT_SHAPE =
        "This picture is not quite twice as wide as it is high, so things in it may look stretched."
    const val NOT_KEPT = "This browser couldn't keep your picture, so you will have to choose it again next time."

    fun message(state: SpherePictureState): String? =
        state.problem?.let(::problem) ?: OPENING.takeIf { state.phase is SpherePicturePhase.Opening }

    fun hint(state: SpherePictureState): String {
        val showing = state.phase.resting ?: return ""
        return listOfNotNull(
            POINT_AND_TAP.takeIf { showing.middle is SphereMiddle.Guessed },
            NEARLY_THE_RIGHT_SHAPE.takeIf { showing.picture.shape == SpherePictureShape.NEARLY_TWICE_AS_WIDE },
            NOT_KEPT.takeIf { state.showsChosen && state.keeping is SpherePictureKeeping.RefusedByBrowser },
        ).joinToString(" ")
    }

    fun problem(problem: SpherePictureProblem): String =
        when (problem) {
            is SpherePictureProblem.WrongShape ->
                "That doesn't look like a 360 picture. Those are twice as wide as they are high, and this one is " +
                    "${problem.size.width} by ${problem.size.height}. Please choose another one."
            is SpherePictureProblem.TooBig ->
                "That picture is too big for a phone's browser. Make a copy that is 4096 wide and 2048 high, and " +
                    "choose that one."
            is SpherePictureProblem.Unreadable ->
                "That picture couldn't be opened. Please try again, or choose another one."
            is SpherePictureProblem.NotFetched ->
                "That picture couldn't be fetched. Check your internet connection, then try again."
            is SpherePictureProblem.CannotShow ->
                "This browser couldn't show the picture. Close other tabs, or try a smaller picture."
            is SpherePictureProblem.KeptGone ->
                "Your picture from last time is no longer on this phone. Please choose it again."
            is SpherePictureProblem.NotDeleted ->
                "This browser couldn't delete your picture, so it is still on this phone. Please try again."
        }

    fun forRecording(state: SpherePictureState): String {
        val showing = state.phase.resting ?: return "off"
        val source =
            when (val from = showing.source) {
                is SpherePictureSource.BuiltIn -> "built-in ${from.picture.id}"
                is SpherePictureSource.Chosen -> "chosen"
            }
        val size = showing.picture.size
        val turn = FixedDecimal.format(showing.middle.azimuth.value, 0)
        return "on source=$source size=${size.width}x${size.height} opacity=${showing.opacity.percentInt()}% " +
            "turn_deg=$turn"
    }
}
