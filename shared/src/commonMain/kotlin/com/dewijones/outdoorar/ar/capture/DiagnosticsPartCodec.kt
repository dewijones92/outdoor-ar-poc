package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.PreciseDegrees
import com.dewijones.outdoorar.ar.math.UnitQuaternion

object DiagnosticsPartCodec {
    const val FRAME_NUMBERS = 14
    const val READING_NUMBERS = 10
    private const val RELATIVE_EULER = 0.0
    private const val ABSOLUTE_EULER = 1.0
    private const val QUATERNION = 2.0
    private const val HAS_MOTION = 1
    private const val WALK_STEP = 2

    fun framesToNumbers(frames: List<DiagnosticsFrame>): DoubleArray =
        frames.flatMap { frame ->
            listOf(frame.atMs, frame.sensorMs, trackingNumber(frame)) +
                rotationNumbers(frame.live.quaternion) +
                rotationNumbers(frame.drawn.quaternion) +
                listOf(
                    frame.displayRotation.degrees.value.toDouble(),
                    frame.yawNudge.value.toDouble(),
                    frame.frameDeltaMs.toDouble(),
                )
        }.toDoubleArray()

    fun framesFromNumbers(numbers: DoubleArray): List<DiagnosticsFrame> =
        rows(numbers, FRAME_NUMBERS).map { row ->
            DiagnosticsFrame(
                atMs = row[0],
                sensorMs = row[1],
                hasMotion = row[2].toInt() % WALK_STEP == HAS_MOTION,
                live = DisplayAlignedRotation(rotationFrom(row, 3)),
                drawn = DisplayAlignedRotation(rotationFrom(row, 7)),
                displayRotation = DisplayRotation.fromDegrees(row[11].toInt()),
                yawNudge = Degrees(row[12].toFloat()),
                frameDeltaMs = row[13].toFloat(),
                walk = WalkTracking.entries.getOrNull(row[2].toInt() / WALK_STEP - 1),
            )
        }

    fun readingsToNumbers(readings: List<MotionReading>): DoubleArray =
        readings.flatMap { reading ->
            val header = listOf(reading.eventMs, reading.arrivalMs, reading.screenAngle.toDouble())
            when (reading) {
                is MotionReading.Euler ->
                    header +
                        listOf(
                            if (reading.isCompassReferenced) ABSOLUTE_EULER else RELATIVE_EULER,
                            reading.alpha.value,
                            reading.beta.value,
                            reading.gamma.value,
                            Double.NaN,
                            reading.compassHeading?.value ?: Double.NaN,
                            reading.compassAccuracy?.value ?: Double.NaN,
                        )
                is MotionReading.Quaternion ->
                    header + QUATERNION + rotationNumbers(reading.rotation) + listOf(Double.NaN, Double.NaN)
            }
        }.toDoubleArray()

    fun readingsFromNumbers(numbers: DoubleArray): List<MotionReading> =
        rows(numbers, READING_NUMBERS).map { row ->
            if (row[3] == QUATERNION) {
                MotionReading.Quaternion(
                    eventMs = row[0],
                    arrivalMs = row[1],
                    screenAngle = row[2].toInt(),
                    rotation = rotationFrom(row, 4),
                )
            } else {
                MotionReading.Euler(
                    eventMs = row[0],
                    arrivalMs = row[1],
                    screenAngle = row[2].toInt(),
                    alpha = PreciseDegrees(row[4]),
                    beta = PreciseDegrees(row[5]),
                    gamma = PreciseDegrees(row[6]),
                    isCompassReferenced = row[3] == ABSOLUTE_EULER,
                    compassHeading = degreesOrNull(row[8]),
                    compassAccuracy = degreesOrNull(row[9]),
                )
            }
        }

    private fun trackingNumber(frame: DiagnosticsFrame): Double {
        val motion = if (frame.hasMotion) HAS_MOTION else 0
        val walk = frame.walk?.let { (it.ordinal + 1) * WALK_STEP } ?: 0
        return (motion + walk).toDouble()
    }

    private fun rows(
        numbers: DoubleArray,
        width: Int,
    ): List<DoubleArray> =
        List(numbers.size / width) { index -> numbers.copyOfRange(index * width, (index + 1) * width) }

    private fun degreesOrNull(value: Double): PreciseDegrees? = if (value.isNaN()) null else PreciseDegrees(value)

    private fun rotationNumbers(rotation: UnitQuaternion): List<Double> =
        listOf(rotation.x.toDouble(), rotation.y.toDouble(), rotation.z.toDouble(), rotation.w.toDouble())

    private fun rotationFrom(
        row: DoubleArray,
        offset: Int,
    ): UnitQuaternion =
        UnitQuaternion.fromNormalizedOrIdentity(
            x = row[offset].toFloat(),
            y = row[offset + 1].toFloat(),
            z = row[offset + 2].toFloat(),
            w = row[offset + 3].toFloat(),
        )
}
