package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.text.FixedDecimal

data class FrameRateReport(
    val framesPerSecond: Double,
    val longestMs: Double,
    val longFrames: Int,
) {
    val summary: String
        get() =
            "fps=${FixedDecimal.format(framesPerSecond, 1)} longest_ms=${FixedDecimal.format(longestMs, 1)} " +
                "long_frames=$longFrames"
}

class FrameRateMeter(
    private val reportEveryMs: Double = 1_000.0,
    private val longFrameMs: Double = 50.0,
) {
    private var startedAtMs: Double? = null
    private var previousMs = 0.0
    private var count = 0
    private var longestMs = 0.0
    private var longFrames = 0

    var lastFrameMs = 0.0
        private set

    fun add(atMs: Double): FrameRateReport? {
        val startedAt = startedAtMs
        if (startedAt == null) {
            begin(atMs)
            lastFrameMs = 0.0
            return null
        }
        lastFrameMs = (atMs - previousMs).coerceAtLeast(0.0)
        previousMs = atMs
        count++
        longestMs = maxOf(longestMs, lastFrameMs)
        if (lastFrameMs > longFrameMs) longFrames++
        val spanMs = atMs - startedAt
        if (spanMs < reportEveryMs) return null
        return FrameRateReport(count * 1_000.0 / spanMs, longestMs, longFrames).also { begin(atMs) }
    }

    fun pause() {
        startedAtMs = null
    }

    private fun begin(atMs: Double) {
        startedAtMs = atMs
        previousMs = atMs
        count = 0
        longestMs = 0.0
        longFrames = 0
    }
}
