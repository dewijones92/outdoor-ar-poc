package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.PreciseDegrees
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.Seconds
import com.dewijones.outdoorar.ar.math.UnitQuaternion

enum class WalkTracking(val label: String) {
    FOUND("TRACKING"),
    LOST("PAUSED"),
}

data class DiagnosticsFrame(
    val atMs: Double,
    val sensorMs: Double,
    val hasMotion: Boolean,
    val live: DisplayAlignedRotation,
    val drawn: DisplayAlignedRotation,
    val displayRotation: DisplayRotation,
    val yawNudge: Degrees,
    val frameDeltaMs: Float,
    val walk: WalkTracking? = null,
) {
    fun toSample(startMs: Double): CaptureFrameSample {
        val drawnAngles = RotationMath.extractYawPitch(drawn)
        return CaptureFrameSample(
            elapsedSeconds =
                Seconds.clamped(
                    value = ((atMs - startMs) / MILLIS_PER_SECOND).toFloat(),
                    min = 0.0001f,
                    max = 3600f,
                ),
            timestampNanos = ((if (hasMotion && walk == null) sensorMs else atMs) * NANOS_PER_MILLI).toLong(),
            sessionModeName = if (walk == null) MODE else MODE_WALK_AROUND,
            trackingLabel = walk?.label ?: if (hasMotion) TRACKING_GYRO else TRACKING_NONE,
            yaw = drawnAngles.yaw,
            pitch = drawnAngles.pitch,
            frameDeltaMs = frameDeltaMs,
            rawImuOrientation = live,
            arCoreOrientation = drawn,
            displayRotation = displayRotation,
            yawNudge = yawNudge,
        )
    }

    companion object {
        const val MODE = "pure_3dof"
        const val MODE_WALK_AROUND = "web_walk_around"
        const val MODE_BOTH = "pure_3dof_and_web_walk_around"
        const val TRACKING_GYRO = "GYRO_3DOF"
        const val TRACKING_NONE = "NO_MOTION"
        private const val MILLIS_PER_SECOND = 1_000.0
        private const val NANOS_PER_MILLI = 1_000_000.0
    }
}

sealed interface MotionReading {
    val eventMs: Double
    val arrivalMs: Double
    val screenAngle: Int

    data class Euler(
        override val eventMs: Double,
        override val arrivalMs: Double,
        override val screenAngle: Int,
        val alpha: PreciseDegrees,
        val beta: PreciseDegrees,
        val gamma: PreciseDegrees,
        val isCompassReferenced: Boolean = false,
        val compassHeading: PreciseDegrees? = null,
        val compassAccuracy: PreciseDegrees? = null,
    ) : MotionReading

    data class Quaternion(
        override val eventMs: Double,
        override val arrivalMs: Double,
        override val screenAngle: Int,
        val rotation: UnitQuaternion,
    ) : MotionReading
}

data class DiagnosticsEvent(
    val atMs: Double,
    val kind: String,
    val detail: String,
)

data class DiagnosticsSnapshot(
    val startMs: Double,
    val endMs: Double,
    val frames: List<DiagnosticsFrame>,
    val readings: List<MotionReading>,
    val events: List<DiagnosticsEvent>,
) {
    val samples: List<CaptureFrameSample> by lazy {
        val kept = ArrayList<CaptureFrameSample>(frames.size)
        frames.forEach { frame ->
            val sample = frame.toSample(startMs)
            if (!CaptureTelemetry.isRepeatOf(kept.lastOrNull(), sample)) kept.add(sample)
        }
        kept
    }

    companion object {
        fun joined(parts: List<DiagnosticsSnapshot>): DiagnosticsSnapshot? {
            if (parts.isEmpty()) return null
            return DiagnosticsSnapshot(
                startMs = parts.minOf { it.startMs },
                endMs = parts.maxOf { it.endMs },
                frames = parts.flatMap { it.frames },
                readings = parts.flatMap { it.readings },
                events = parts.flatMap { it.events },
            )
        }
    }
}
