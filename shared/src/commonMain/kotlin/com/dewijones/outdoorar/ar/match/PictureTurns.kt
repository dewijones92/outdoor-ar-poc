package com.dewijones.outdoorar.ar.match

import com.dewijones.outdoorar.ar.math.OrientationHistory
import com.dewijones.outdoorar.ar.math.PixelSize
import com.dewijones.outdoorar.ar.math.UnitQuaternion
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.tan

private const val NANOS_PER_MILLI = 1_000_000.0
private const val HALF_TURN_DEGREES = 180.0

internal fun toNanos(ms: Double): Long = (ms * NANOS_PER_MILLI).toLong()

internal fun radians(degrees: Double): Double = degrees * PI / HALF_TURN_DEGREES

// How the camera turned between two pictures, for every picture delay that is tried. The turn takes a direction seen
// by the later camera to the same direction seen by the earlier one.
class PictureTurns private constructor(private val turns: List<UnitQuaternion>) {
    fun forDelay(delayMs: Double): UnitQuaternion {
        val steps = ((delayMs - SHORTEST_DELAY_MS) / STEP_MS).coerceIn(0.0, turns.lastIndex.toDouble())
        val before = steps.toInt().coerceAtMost(turns.lastIndex - 1)
        return turns[before].slerp(turns[before + 1], (steps - before).toFloat())
    }

    companion object {
        const val SHORTEST_DELAY_MS = -40.0
        const val LONGEST_DELAY_MS = 200.0
        private const val STEP_MS = 10.0

        fun between(
            orientations: OrientationHistory,
            earlierAtMs: Double,
            laterAtMs: Double,
        ): PictureTurns? {
            val steps = ((LONGEST_DELAY_MS - SHORTEST_DELAY_MS) / STEP_MS).toInt()
            val turns =
                (0..steps).mapNotNull { step ->
                    val delayMs = SHORTEST_DELAY_MS + step * STEP_MS
                    val earlier = orientations.at(toNanos(earlierAtMs - delayMs))?.quaternion
                    val later = orientations.at(toNanos(laterAtMs - delayMs))?.quaternion
                    if (earlier == null || later == null) null else earlier.conjugate() * later
                }
            return if (turns.size > steps) PictureTurns(turns) else null
        }
    }
}

// Where a point of the later picture was in the earlier one when the camera only turned: point to ray, turn, ray to
// point. The camera looks along -Z with +X right and +Y up, and pictures count down from the top.
internal class TurnedView(
    turn: UnitQuaternion,
    size: PixelSize,
    longSideDegrees: Double,
) {
    private val focal = max(size.width, size.height) / (2.0 * tan(radians(longSideDegrees) / 2.0))
    private val middleX = (size.width - 1) / 2.0
    private val middleY = (size.height - 1) / 2.0
    private val matrix = RotationRows(turn)

    var x = 0.0
        private set
    var y = 0.0
        private set

    fun project(
        fromX: Double,
        fromY: Double,
    ): Boolean {
        val rayX = (fromX - middleX) / focal
        val rayY = (middleY - fromY) / focal
        val away = -matrix.z(rayX, rayY)
        if (away < NEAREST_IN_FRONT) return false
        x = middleX + focal * matrix.x(rayX, rayY) / away
        y = middleY - focal * matrix.y(rayX, rayY) / away
        return true
    }

    private companion object {
        const val NEAREST_IN_FRONT = 0.05
    }
}

internal class RotationRows(rotation: UnitQuaternion) {
    private val qx = rotation.x.toDouble()
    private val qy = rotation.y.toDouble()
    private val qz = rotation.z.toDouble()
    private val qw = rotation.w.toDouble()
    private val xx = 1.0 - 2.0 * (qy * qy + qz * qz)
    private val xy = 2.0 * (qx * qy - qw * qz)
    private val xz = 2.0 * (qx * qz + qw * qy)
    private val yx = 2.0 * (qx * qy + qw * qz)
    private val yy = 1.0 - 2.0 * (qx * qx + qz * qz)
    private val yz = 2.0 * (qy * qz - qw * qx)
    private val zx = 2.0 * (qx * qz - qw * qy)
    private val zy = 2.0 * (qy * qz + qw * qx)
    private val zz = 1.0 - 2.0 * (qx * qx + qy * qy)

    // Each is one part of the turned ray (rayX, rayY, -1).
    fun x(
        rayX: Double,
        rayY: Double,
    ): Double = xx * rayX + xy * rayY - xz

    fun y(
        rayX: Double,
        rayY: Double,
    ): Double = yx * rayX + yy * rayY - yz

    fun z(
        rayX: Double,
        rayY: Double,
    ): Double = zx * rayX + zy * rayY - zz
}
