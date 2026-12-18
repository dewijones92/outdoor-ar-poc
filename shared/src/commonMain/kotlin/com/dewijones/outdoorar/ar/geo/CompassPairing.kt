package com.dewijones.outdoorar.ar.geo

import kotlin.math.abs

object CompassPairing {
    const val MAX_GAP_NANOS = 100_000_000L

    fun isPaired(
        compassAtNanos: Long,
        trackedAtNanos: Long,
    ): Boolean = abs(compassAtNanos - trackedAtNanos) <= MAX_GAP_NANOS
}
