package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.SensorTraceDocument
import com.dewijones.outdoorar.ar.math.SensorTraceFrame
import com.dewijones.outdoorar.ar.text.FixedDecimal
import kotlin.math.roundToInt

object CaptureTelemetry {
    const val CSV_HEADER = "frame,elapsed_sec,mode,tracking,yaw_deg,pitch_deg,roll_deg,slerp_blended,frame_delta_ms"

    fun isRepeatOf(
        previous: CaptureFrameSample?,
        sample: CaptureFrameSample,
    ): Boolean = sample.timestampNanos > 0L && previous?.timestampNanos == sample.timestampNanos

    fun computeSummary(samples: List<CaptureFrameSample>): TelemetrySummary {
        if (samples.isEmpty()) return TelemetrySummary()

        val firstElapsed = samples.first().elapsedSeconds.value
        val lastElapsed = samples.last().elapsedSeconds.value
        val duration = (lastElapsed - firstElapsed).coerceAtLeast(0f)
        val averageFps =
            if (duration > 0.01f && samples.size > 1) {
                (samples.size - 1) / duration
            } else {
                samples.size.toFloat()
            }

        var slerpCount = 0
        var pausedCount = 0
        var maxYawDelta = Degrees.ZERO
        var prevYaw: Degrees? = null

        for (sample in samples) {
            if (sample.wasSlerpBlended) slerpCount++
            if (sample.trackingLabel == "PAUSED") pausedCount++
            prevYaw?.let { previous ->
                val delta = (sample.yaw - previous).normalizedSigned().abs()
                if (delta > maxYawDelta) maxYawDelta = delta
            }
            prevYaw = sample.yaw
        }

        return TelemetrySummary(
            frameCount = samples.size,
            durationSeconds = duration,
            averageFps = averageFps,
            slerpBlendCount = slerpCount,
            pausedFrameCount = pausedCount,
            maxSingleFrameYawDelta = maxYawDelta,
        )
    }

    fun csvLines(samples: List<CaptureFrameSample>): Sequence<String> =
        sequenceOf(CSV_HEADER) + samples.asSequence().mapIndexed(::csvLine)

    fun toSensorTraceDocument(
        samples: List<CaptureFrameSample>,
        description: String,
    ): SensorTraceDocument {
        val summary = computeSummary(samples)
        val baseTime = samples.firstOrNull()?.elapsedSeconds?.value ?: 0f
        return SensorTraceDocument(
            description = description,
            fps = summary.averageFps.roundToInt().coerceIn(1, 120),
            frames = samples.mapIndexed { index, sample -> traceFrame(index, sample, baseTime) },
        )
    }

    private fun csvLine(
        index: Int,
        sample: CaptureFrameSample,
    ): String =
        listOf(
            index.toString(),
            FixedDecimal.format(sample.elapsedSeconds.value, 4),
            sample.sessionModeName,
            sample.trackingLabel,
            FixedDecimal.format(sample.yaw.value, 3),
            FixedDecimal.format(sample.pitch.value, 3),
            FixedDecimal.format(sample.roll.value, 3),
            sample.wasSlerpBlended.toString(),
            FixedDecimal.format(sample.frameDeltaMs, 2),
        ).joinToString(",")

    private fun traceFrame(
        index: Int,
        sample: CaptureFrameSample,
        baseTimeSeconds: Float,
    ): SensorTraceFrame {
        val imuYawPitch = RotationMath.extractYawPitch(sample.rawImuOrientation)
        val arYawPitch = RotationMath.extractYawPitch(sample.arCoreOrientation)
        return SensorTraceFrame(
            frame = index,
            timeSec = (sample.elapsedSeconds.value - baseTimeSeconds).coerceAtLeast(0f),
            timestampNs = sample.timestampNanos,
            dtSeconds = (sample.frameDeltaMs / 1000f).coerceAtLeast(1e-3f),
            phase = sample.sessionModeName,
            trackingState = sample.trackingLabel,
            imuYaw = imuYawPitch.yaw,
            imuPitch = imuYawPitch.pitch,
            arYaw = arYawPitch.yaw,
            arPitch = arYawPitch.pitch,
            posX = sample.arCorePosition.x,
            posY = sample.arCorePosition.y,
            posZ = sample.arCorePosition.z,
            rawImuOrientation = sample.rawImuOrientation,
            arCoreOrientation = sample.arCoreOrientation,
            displayRotation = sample.displayRotation,
            yawNudge = sample.yawNudge,
            wasSlerpBlended = sample.wasSlerpBlended,
        )
    }
}
