package com.dewijones.outdoorar.ar.photo

enum class PhotoLabel(
    val id: String,
    val text: String,
) {
    TAKE("take", "Photo"),
    TITLE("title", "Your photo"),
    PRIVACY("privacy", "The app keeps no copy of this photo once you close this."),
    SHARE("share", "Share"),
    SAVE("save", "Save to phone"),
    DELETE("delete", "Delete"),
    CLOSE("close", "Close"),
}

object PhotoText {
    const val CAMERA_IS_OFF = "The camera is off, so there is no picture to take a photo of."
    const val NOT_MADE = "The photo couldn't be made. Close this and try again."
    const val SAVED =
        "Look in this phone's Downloads or Files. On an iPhone, Share and then Save Image puts it with your photos."
    const val SAVED_INSTEAD =
        "This browser can't share a photo, so it was saved to this phone instead. Look in Downloads or Files."
    const val TAKE_A_SCREENSHOT =
        "The buttons are about to go away for 7 seconds. Take a screenshot then, with your phone's own buttons. " +
            "To get the buttons back sooner, tap the screen."

    fun fileName(timestampUtc: String): String = "outdoor-ar-photo_$timestampUtc.jpg"
}
