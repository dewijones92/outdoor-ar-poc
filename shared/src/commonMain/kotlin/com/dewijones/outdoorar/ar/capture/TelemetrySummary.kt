package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.math.Degrees

data class TelemetrySummary(
    val frameCount: Int = 0,
    val durationSeconds: Float = 0f,
    val averageFps: Float = 0f,
    val slerpBlendCount: Int = 0,
    val pausedFrameCount: Int = 0,
    val maxSingleFrameYawDelta: Degrees = Degrees.ZERO,
)
