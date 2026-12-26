package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.PreciseDegrees
import com.dewijones.outdoorar.ar.math.UnitQuaternion
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class SavedRecordingSamplesTest {
    @Test
    fun framesKeptOnAPhoneInDecember2026StillOpen() {
        assertEquals(KEPT_FRAMES, DiagnosticsPartCodec.framesFromNumbers(FRAME_NUMBERS))
    }

    @Test
    fun readingsKeptOnAPhoneInDecember2026StillOpen() {
        assertEquals(KEPT_READINGS, DiagnosticsPartCodec.readingsFromNumbers(READING_NUMBERS))
    }

    @Test
    fun recordingsAreStillKeptTheSameWay() {
        assertContentEquals(FRAME_NUMBERS, DiagnosticsPartCodec.framesToNumbers(KEPT_FRAMES))
        assertContentEquals(READING_NUMBERS, DiagnosticsPartCodec.readingsToNumbers(KEPT_READINGS))
    }

    private companion object {
        val TURNED_AROUND = UnitQuaternion.fromNormalizedOrIdentity(x = 0f, y = 1f, z = 0f, w = 0f)
        val UPSIDE_DOWN = UnitQuaternion.fromNormalizedOrIdentity(x = 1f, y = 0f, z = 0f, w = 0f)

        val FRAME_NUMBERS =
            doubleArrayOf(1000.0, 990.0, 1.0) +
                doubleArrayOf(0.0, 1.0, 0.0, 0.0) +
                doubleArrayOf(1.0, 0.0, 0.0, 0.0) +
                doubleArrayOf(90.0, -2.5, 16.5) +
                doubleArrayOf(1016.0, 1006.0, 4.0) +
                doubleArrayOf(1.0, 0.0, 0.0, 0.0) +
                doubleArrayOf(0.0, 1.0, 0.0, 0.0) +
                doubleArrayOf(0.0, 0.0, 16.0)

        val KEPT_FRAMES =
            listOf(
                DiagnosticsFrame(
                    atMs = 1000.0,
                    sensorMs = 990.0,
                    hasMotion = true,
                    live = DisplayAlignedRotation(TURNED_AROUND),
                    drawn = DisplayAlignedRotation(UPSIDE_DOWN),
                    displayRotation = DisplayRotation.ROTATION_90,
                    yawNudge = Degrees(-2.5f),
                    frameDeltaMs = 16.5f,
                ),
                DiagnosticsFrame(
                    atMs = 1016.0,
                    sensorMs = 1006.0,
                    hasMotion = false,
                    live = DisplayAlignedRotation(UPSIDE_DOWN),
                    drawn = DisplayAlignedRotation(TURNED_AROUND),
                    displayRotation = DisplayRotation.ROTATION_0,
                    yawNudge = Degrees.ZERO,
                    frameDeltaMs = 16f,
                    walk = WalkTracking.LOST,
                ),
            )

        val READING_NUMBERS =
            doubleArrayOf(990.0, 991.5, 0.0, 0.0, 10.25, 80.5, -3.0, Double.NaN, Double.NaN, Double.NaN) +
                doubleArrayOf(995.0, 996.0, 90.0, 1.0, 20.0, 81.0, 4.0, Double.NaN, 200.5, 15.0) +
                doubleArrayOf(999.0, 999.5, 0.0, 2.0, 0.0, 1.0, 0.0, 0.0, Double.NaN, Double.NaN)

        val KEPT_READINGS =
            listOf(
                MotionReading.Euler(
                    eventMs = 990.0,
                    arrivalMs = 991.5,
                    screenAngle = 0,
                    alpha = PreciseDegrees(10.25),
                    beta = PreciseDegrees(80.5),
                    gamma = PreciseDegrees(-3.0),
                ),
                MotionReading.Euler(
                    eventMs = 995.0,
                    arrivalMs = 996.0,
                    screenAngle = 90,
                    alpha = PreciseDegrees(20.0),
                    beta = PreciseDegrees(81.0),
                    gamma = PreciseDegrees(4.0),
                    isCompassReferenced = true,
                    compassHeading = PreciseDegrees(200.5),
                    compassAccuracy = PreciseDegrees(15.0),
                ),
                MotionReading.Quaternion(
                    eventMs = 999.0,
                    arrivalMs = 999.5,
                    screenAngle = 0,
                    rotation = TURNED_AROUND,
                ),
            )
    }
}
