package com.dewijones.outdoorar.ar.access

data class AccessCard(
    val title: String,
    val words: String,
)

object PhoneAccessText {
    const val OPENING = "Opening the camera"
    const val TRY_AGAIN = "Try again"
    const val CARRY_ON = "Carry on without it"

    private val motionCard =
        AccessCard(
            title = "The view can't follow your phone",
            words =
                "Tap Try again and choose Allow. If you aren't asked, close this page, open it again, tap Start and " +
                    "choose Allow. Until then, drag across the screen to look around.",
        )

    fun card(access: PhoneAccess): AccessCard? =
        when (val camera = access.camera) {
            CameraPicture.Off -> null
            CameraPicture.Opening, is CameraPicture.Showing -> motionCard.takeIf { access.isMotionRefused }
            is CameraPicture.Missing -> cardFor(camera.problem)
        }

    private fun cardFor(problem: CameraProblem): AccessCard =
        when (problem) {
            CameraProblem.NOT_ALLOWED ->
                AccessCard(
                    title = "The camera isn't allowed",
                    words =
                        "Tap Try again and choose Allow. If you aren't asked, allow the camera for this website in " +
                            "your browser's settings, then close this page and open it again.",
                )
            CameraProblem.NOT_FOUND ->
                AccessCard(
                    title = "No camera was found",
                    words = "You can carry on: objects show on a plain background.",
                )
            CameraProblem.NOT_OFFERED ->
                AccessCard(
                    title = "This browser can't open the camera",
                    words = "Open this page in Safari on an iPhone, or in Chrome on an Android phone.",
                )
            CameraProblem.BUSY ->
                AccessCard(
                    title = "The camera didn't start",
                    words = "Another app may be using it. Close that app, then tap Try again.",
                )
            CameraProblem.STOPPED ->
                AccessCard(
                    title = "The camera stopped",
                    words = "Another app may have taken it. Tap Try again to bring it back.",
                )
        }
}
