package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.text.FixedDecimal
import kotlin.math.floor

object DiagnosticsText {
    const val TIME_LIMIT = "The recording stopped by itself after five minutes, so the file stays small enough to send."
    const val SHARED = "Shared."
    const val SHARE_CANCELLED = "Not shared."
    const val SAVED = "Look in this phone's Downloads or Files, then attach the file to a message to send it."
    const val SAVED_INSTEAD =
        "This browser can't share this kind of file, so it was saved to this phone instead. Look in Downloads or " +
            "Files, then attach it to a message."
    const val PACKING_FAILED = "The file couldn't be made. Try again, or record it again."
    const val VIDEO_UNSUPPORTED = "This browser can't record the camera's picture, so the recording goes on without it."
    const val UNFINISHED = "A recording from last time was not sent. Do you want to keep it?"

    private const val COPY_STAYS = "The app keeps its copy until you delete it or record again."
    private const val COPY_GOES = "The app keeps no copy once you close this."
    private const val MILLIS_PER_SECOND = 1_000.0
    private const val SECONDS_PER_MINUTE = 60
    private const val BYTES_PER_KILOBYTE = 1_000.0
    private const val BYTES_PER_MEGABYTE = 1_000_000.0

    fun contents(withCameraVideo: Boolean): List<String> =
        listOfNotNull(
            "Which way the phone pointed, its motion and compass readings, how smoothly the picture ran, and in " +
                "walk-around AR how far you moved.",
            "What you tapped, what the app wrote in its log, and any errors.",
            "The browser, the screen size, the camera's settings, which permissions were given, and whether a 360 " +
                "picture was on, but never that picture or its name.",
            "How accurate your location was and how many metres it moved, but never where you are.",
            "The camera's picture, without sound, but not while you walk around. It may show people or your home."
                .takeIf { withCameraVideo },
        )

    fun withCopyNote(
        message: String,
        hasBeenShared: Boolean,
    ): String = "$message ${if (hasBeenShared) COPY_GOES else COPY_STAYS}"

    fun clock(elapsedMs: Double): String {
        val totalSeconds = floor(elapsedMs.coerceAtLeast(0.0) / MILLIS_PER_SECOND).toInt()
        val seconds = (totalSeconds % SECONDS_PER_MINUTE).toString().padStart(2, '0')
        return "${totalSeconds / SECONDS_PER_MINUTE}:$seconds"
    }

    fun size(bytes: Double): String =
        if (bytes < BYTES_PER_MEGABYTE) {
            "${FixedDecimal.format((bytes / BYTES_PER_KILOBYTE).coerceAtLeast(1.0), 0)} KB"
        } else {
            "${FixedDecimal.format(bytes / BYTES_PER_MEGABYTE, 1)} MB"
        }
}
