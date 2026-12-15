package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.RotationMath
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

sealed interface NorthReading {
    data class Ready(
        val magneticNorth: Degrees,
        val spread: Degrees,
        val trust: CompassTrust,
    ) : NorthReading

    data class NotReady(val problem: SurveyProblem) : NorthReading
}

class NorthEstimator {
    private data class Sample(
        val timestampNanos: Long,
        val magneticNorth: Degrees,
    )

    private data class CompassEvent(
        val orientation: DisplayAlignedRotation,
        val trust: CompassTrust,
        val timestampNanos: Long,
    )

    private val samples = ArrayDeque<Sample>()
    private var latest: CompassEvent? = null

    fun add(
        compass: DisplayAlignedRotation,
        tracked: DisplayAlignedRotation,
        trust: CompassTrust,
        timestampNanos: Long,
    ) {
        val event = CompassEvent(compass, trust, timestampNanos)
        val turning = latest?.let { isTurningFast(it, event) } ?: false
        latest = event
        if (trust == CompassTrust.UNRELIABLE) {
            samples.clear()
            return
        }
        if (turning) return
        samples.addLast(Sample(timestampNanos, RotationMath.headingBetween(reference = compass, tracked = tracked)))
        while (timestampNanos - samples.first().timestampNanos > WINDOW_NANOS) samples.removeFirst()
    }

    fun reading(): NorthReading {
        val trust = latest?.trust ?: return NorthReading.NotReady(SurveyProblem.CompassSilent)
        if (trust == CompassTrust.UNRELIABLE) return NorthReading.NotReady(SurveyProblem.CompassUnreliable)
        val isSteadyLongEnough =
            samples.size >= MIN_SAMPLES &&
                samples.last().timestampNanos - samples.first().timestampNanos >= MIN_SPAN_NANOS
        if (!isSteadyLongEnough) return NorthReading.NotReady(SurveyProblem.PhoneTurning)
        return averaged(trust)
    }

    private fun averaged(trust: CompassTrust): NorthReading {
        val radians = samples.map { it.magneticNorth.toRadians().value.toDouble() }
        val meanSine = radians.sumOf { sin(it) } / radians.size
        val meanCosine = radians.sumOf { cos(it) } / radians.size
        val agreement = hypot(meanSine, meanCosine).coerceIn(SMALLEST_AGREEMENT, 1.0)
        val spread = Degrees(Math.toDegrees(sqrt(-2.0 * ln(agreement))).toFloat())
        return if (spread > MAX_SPREAD) {
            NorthReading.NotReady(SurveyProblem.CompassUnsteady(spread))
        } else {
            NorthReading.Ready(
                magneticNorth = Degrees(Math.toDegrees(atan2(meanSine, meanCosine)).toFloat()),
                spread = spread,
                trust = trust,
            )
        }
    }

    private fun isTurningFast(
        before: CompassEvent,
        after: CompassEvent,
    ): Boolean {
        val elapsedNanos = after.timestampNanos - before.timestampNanos
        if (elapsedNanos <= 0L) return false
        val turned = before.orientation.angularDistanceTo(after.orientation)
        return turned.value * NANOS_PER_SECOND / elapsedNanos > MAX_TURN_DEGREES_PER_SECOND
    }

    private companion object {
        const val NANOS_PER_SECOND = 1_000_000_000f
        const val WINDOW_NANOS = 2_000_000_000L
        const val MIN_SPAN_NANOS = 1_800_000_000L
        const val MIN_SAMPLES = 20
        const val MAX_TURN_DEGREES_PER_SECOND = 30f
        const val SMALLEST_AGREEMENT = 1e-6
        val MAX_SPREAD = Degrees(5f)
    }
}
