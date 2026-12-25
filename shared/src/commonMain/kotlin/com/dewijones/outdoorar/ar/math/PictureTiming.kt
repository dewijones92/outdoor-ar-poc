package com.dewijones.outdoorar.ar.math

import com.dewijones.outdoorar.ar.text.FixedDecimal

class PictureTiming {
    private var clock: Clock = Clock.NoPicture

    fun pictureStarted() {
        clock = Clock.Untimed
    }

    fun pictureStopped() {
        clock = Clock.NoPicture
    }

    fun frameShown(
        capturedAtMs: Double?,
        shownAtMs: Double,
    ) {
        val isBelievable = capturedAtMs != null && shownAtMs - capturedAtMs in 0.0..LONGEST_DELAY_MS
        clock =
            if (capturedAtMs != null && isBelievable) {
                Clock.Frame(capturedAtMs, label = "measured")
            } else {
                Clock.Frame(shownAtMs - TYPICAL_DELAY_MS, label = "estimated")
            }
    }

    fun poseTimeMs(nowMs: Double): Double? =
        when (val current = clock) {
            is Clock.NoPicture -> null
            is Clock.Untimed -> nowMs - TYPICAL_DELAY_MS
            is Clock.Frame -> current.capturedAtMs.coerceAtLeast(nowMs - LONGEST_DELAY_MS)
        }

    fun summary(nowMs: Double): String {
        val delayMs = poseTimeMs(nowMs)?.let { nowMs - it } ?: 0.0
        return "picture_delay_ms=${FixedDecimal.format(delayMs, 1)} picture_clock=${clock.label}"
    }

    private sealed interface Clock {
        val label: String

        data object NoPicture : Clock {
            override val label = "none"
        }

        data object Untimed : Clock {
            override val label = "untimed"
        }

        data class Frame(
            val capturedAtMs: Double,
            override val label: String,
        ) : Clock
    }

    companion object {
        const val TYPICAL_DELAY_MS = 60.0
        const val LONGEST_DELAY_MS = 250.0
    }
}
