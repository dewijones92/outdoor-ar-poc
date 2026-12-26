package com.dewijones.outdoorar.ar.math

import com.dewijones.outdoorar.ar.text.FixedDecimal

enum class PictureClock(
    val label: String,
    val usualDelayMs: Double,
) {
    CAPTURED(label = "measured", usualDelayMs = 0.0),
    SHOWN(label = "estimated", usualDelayMs = PictureTiming.TYPICAL_DELAY_MS),
}

data class PictureMoment(
    val clock: PictureClock,
    val atMs: Double,
)

class PictureTiming(private val delayMs: (PictureClock) -> Double = PictureClock::usualDelayMs) {
    private var latest: Latest = Latest.NoPicture

    val moment: PictureMoment?
        get() = (latest as? Latest.Frame)?.moment

    fun pictureStarted() {
        latest = Latest.Untimed
    }

    fun pictureStopped() {
        latest = Latest.NoPicture
    }

    fun frameShown(
        capturedAtMs: Double?,
        shownAtMs: Double,
    ) {
        val isBelievable = capturedAtMs != null && shownAtMs - capturedAtMs in 0.0..LONGEST_DELAY_MS
        latest =
            Latest.Frame(
                if (capturedAtMs != null && isBelievable) {
                    PictureMoment(PictureClock.CAPTURED, capturedAtMs)
                } else {
                    PictureMoment(PictureClock.SHOWN, shownAtMs)
                },
            )
    }

    fun poseTimeMs(nowMs: Double): Double? =
        when (val current = latest) {
            is Latest.NoPicture -> null
            is Latest.Untimed -> nowMs - delayMs(PictureClock.SHOWN)
            is Latest.Frame ->
                (current.moment.atMs - delayMs(current.moment.clock)).coerceAtLeast(nowMs - LONGEST_DELAY_MS)
        }

    fun summary(nowMs: Double): String {
        val behindMs = poseTimeMs(nowMs)?.let { nowMs - it } ?: 0.0
        return "picture_delay_ms=${FixedDecimal.format(behindMs, 1)} picture_clock=${latest.label}"
    }

    private sealed interface Latest {
        val label: String

        data object NoPicture : Latest {
            override val label = "none"
        }

        data object Untimed : Latest {
            override val label = "untimed"
        }

        data class Frame(val moment: PictureMoment) : Latest {
            override val label: String
                get() = moment.clock.label
        }
    }

    companion object {
        const val TYPICAL_DELAY_MS = 60.0
        const val LONGEST_DELAY_MS = 250.0
    }
}
