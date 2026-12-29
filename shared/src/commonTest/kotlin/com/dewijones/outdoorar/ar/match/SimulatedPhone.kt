package com.dewijones.outdoorar.ar.match

import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.PictureClock
import com.dewijones.outdoorar.ar.math.PictureMoment
import com.dewijones.outdoorar.ar.math.PixelSize
import com.dewijones.outdoorar.ar.math.Radians
import com.dewijones.outdoorar.ar.math.UnitQuaternion
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

internal object TestPanorama {
    private const val PIXELS_PER_DEGREE = 4
    private const val HALF_WIDTH = 100
    private const val HALF_HEIGHT = 80
    private const val COLUMNS = 2 * HALF_WIDTH * PIXELS_PER_DEGREE
    private const val ROWS = 2 * HALF_HEIGHT * PIXELS_PER_DEGREE

    private val levels: FloatArray by lazy {
        val coarse = Blotches(cellDegrees = 9.0, seed = 1)
        val middle = Blotches(cellDegrees = 3.0, seed = 2)
        val fine = Blotches(cellDegrees = 1.2, seed = 3)
        FloatArray(COLUMNS * ROWS) { index ->
            val x = (index % COLUMNS).toDouble() / PIXELS_PER_DEGREE
            val y = (index / COLUMNS).toDouble() / PIXELS_PER_DEGREE
            (40.0 + 170.0 * (0.45 * coarse.at(x, y) + 0.35 * middle.at(x, y) + 0.2 * fine.at(x, y))).toFloat()
        }
    }

    fun levelAt(direction: Vec3): Double {
        val length = sqrt(direction.x * direction.x + direction.y * direction.y + direction.z * direction.z)
        val azimuth = atan2(direction.x, -direction.z) * 180.0 / PI
        val elevation = asin(direction.y / length) * 180.0 / PI
        val x = ((azimuth + HALF_WIDTH) * PIXELS_PER_DEGREE).coerceIn(0.0, COLUMNS - 2.0)
        val y = ((elevation + HALF_HEIGHT) * PIXELS_PER_DEGREE).coerceIn(0.0, ROWS - 2.0)
        val column = x.toInt()
        val row = y.toInt()
        val right = x - column
        val up = y - row
        val at = row * COLUMNS + column
        val low = levels[at] * (1.0 - right) + levels[at + 1] * right
        val high = levels[at + COLUMNS] * (1.0 - right) + levels[at + COLUMNS + 1] * right
        return low * (1.0 - up) + high * up
    }

    private class Blotches(
        private val cellDegrees: Double,
        seed: Int,
    ) {
        private val columns = (2 * HALF_WIDTH / cellDegrees).toInt() + 2
        private val rows = (2 * HALF_HEIGHT / cellDegrees).toInt() + 2
        private val corners = Random(seed).let { random -> DoubleArray(columns * rows) { random.nextDouble() } }

        fun at(
            x: Double,
            y: Double,
        ): Double {
            val column = (x / cellDegrees).toInt()
            val row = (y / cellDegrees).toInt()
            val right = eased(x / cellDegrees - column)
            val up = eased(y / cellDegrees - row)
            val at = row * columns + column
            val low = corners[at] * (1.0 - right) + corners[at + 1] * right
            val high = corners[at + columns] * (1.0 - right) + corners[at + columns + 1] * right
            return low * (1.0 - up) + high * up
        }
    }
}

internal fun eased(share: Double): Double {
    val inside = share.coerceIn(0.0, 1.0)
    return inside * inside * (3.0 - 2.0 * inside)
}

internal fun lookingRightBy(
    yawDegrees: Double,
    tiltDegrees: Double = 0.0,
    rollDegrees: Double = 0.0,
): UnitQuaternion {
    val yaw = UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Y, Radians(-radians(yawDegrees).toFloat()))
    val tilt = UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_X, Radians(radians(tiltDegrees).toFloat()))
    val roll = UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Z, Radians(radians(rollDegrees).toFloat()))
    return yaw * tilt * roll
}

internal object Turning {
    val stopAndGo: (Double) -> Double = { atMs ->
        val legs = atMs / 3_200.0
        val share = eased((legs - legs.toInt()) * 3.2 - 0.4)
        22.0 * if (legs.toInt() % 2 == 0) share else 1.0 - share
    }
    val steadily: (Double) -> Double = { atMs -> atMs * 0.018 }
    val barely: (Double) -> Double = { atMs -> 2.0 * sin(atMs / 700.0) }
}

internal class SimulatedPhone(
    private val lensDegrees: Double,
    private val delayMs: Double,
    private val yaw: (Double) -> Double = Turning.stopAndGo,
    private val size: PixelSize = PixelSize(90, 160),
    private val clock: PictureClock = PictureClock.SHOWN,
    private val wobble: Double = 1.0,
    private val pictureCostMs: Double = 1.0,
    private val look: (picture: Look) -> Double = { TestPanorama.levelAt(it.direction) },
) {
    private val noise = Random(5)

    fun lookAround(
        matcher: CameraMatcher,
        seconds: Double,
        startAtMs: Double = 0.0,
        until: (CameraMatchState) -> Boolean = { false },
    ) {
        if (matcher.state.phase is MatchPhase.NoPicture) matcher.pictureStarted()
        var atMs = startAtMs
        val endAtMs = startAtMs + seconds * 1_000.0
        while (atMs < endAtMs && !until(matcher.state)) {
            matcher.turned(DisplayAlignedRotation(poseAt(atMs)), DisplayRotation.ROTATION_0, toNanos(atMs))
            matcher.timePassed(atMs, mayMove = true)
            if (matcher.wantsPicture(atMs)) {
                matcher.picture(pictureAt(atMs - delayMs), PictureMoment(clock, atMs), pictureCostMs, nowMs = atMs)
            }
            atMs += SENSOR_STEP_MS
        }
    }

    private fun poseAt(atMs: Double): UnitQuaternion =
        lookingRightBy(
            yawDegrees = yaw(max(atMs, 0.0)),
            tiltDegrees = wobble * 3.0 * sin(atMs / 900.0),
            rollDegrees = wobble * 2.0 * sin(atMs / 1_300.0),
        )

    private fun pictureAt(takenAtMs: Double): GreyPicture {
        val rotation = RotationRows(poseAt(takenAtMs))
        val focal = max(size.width, size.height) / (2.0 * tan(radians(lensDegrees) / 2.0))
        return GreyPicture.of(size) { x, y ->
            val rayX = (x - (size.width - 1) / 2.0) / focal
            val rayY = ((size.height - 1) / 2.0 - y) / focal
            val direction =
                Vec3(
                    x = rotation.x(rayX, rayY).toFloat(),
                    y = rotation.y(rayX, rayY).toFloat(),
                    z = rotation.z(rayX, rayY).toFloat(),
                )
            val level = look(Look(direction, x.toDouble() / size.width, takenAtMs))
            (level + 4.0 * (noise.nextDouble() - 0.5)).toFloat()
        }
    }

    private companion object {
        const val SENSOR_STEP_MS = 16.0
    }
}

internal class Look(
    val direction: Vec3,
    val acrossShare: Double,
    val takenAtMs: Double,
)

// What a camera that also moves sees of a round wall and flat ground: where its line of sight meets the first of them.
internal fun wallAndGroundSeenFrom(
    position: Vec3,
    direction: Vec3,
    wallMeters: Double,
): Double {
    val flat = (direction.x * direction.x + direction.z * direction.z).toDouble()
    val along = (position.x * direction.x + position.z * direction.z).toDouble()
    val inside = (position.x * position.x + position.z * position.z).toDouble() - wallMeters * wallMeters
    val toWall = (-along + sqrt(max(along * along - flat * inside, 0.0))) / flat
    val toGround = if (direction.y < 0f) 1.5 / -direction.y else Double.POSITIVE_INFINITY
    return TestPanorama.levelAt(position + direction * minOf(toWall, toGround).toFloat())
}
