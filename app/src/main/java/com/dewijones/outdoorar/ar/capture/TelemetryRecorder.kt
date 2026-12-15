package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.SensorTraceDocument
import com.dewijones.outdoorar.ar.math.SensorTraceFrame
import java.io.BufferedWriter
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.util.Locale
import kotlin.math.roundToInt

data class TelemetrySnapshot(
    val samples: List<CaptureFrameSample>,
    val summary: TelemetrySummary,
)

class TelemetryRecorder(
    private val maxSamples: Int = MAX_SAMPLES,
) {
    private val lock = Any()
    private val samples = ArrayDeque<CaptureFrameSample>()
    private var recording = false

    fun start() =
        synchronized(lock) {
            samples.clear()
            recording = true
        }

    fun isRecording(): Boolean = synchronized(lock) { recording }

    fun record(sample: CaptureFrameSample) =
        synchronized(lock) {
            if (!recording) return
            // Skip duplicate camera timestamps emitted when a 60Hz GL render loop polls a 30Hz ARCore feed.
            if (sample.timestampNanos > 0L && samples.lastOrNull()?.timestampNanos == sample.timestampNanos) {
                return
            }
            if (samples.size >= maxSamples) {
                samples.removeFirst()
            }
            samples.addLast(sample)
        }

    fun stopAndSnapshot(): TelemetrySnapshot =
        synchronized(lock) {
            recording = false
            val copied = samples.toList()
            TelemetrySnapshot(
                samples = copied,
                summary = computeSummary(copied),
            )
        }

    fun reset() =
        synchronized(lock) {
            recording = false
            samples.clear()
        }

    companion object {
        const val MAX_SAMPLES = 18_000
        private const val CSV_HEADER =
            "frame,elapsed_sec,mode,tracking,yaw_deg,pitch_deg,roll_deg,slerp_blended,frame_delta_ms"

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

        fun writeCsv(
            samples: List<CaptureFrameSample>,
            outputStream: OutputStream,
        ) {
            val writer = BufferedWriter(OutputStreamWriter(outputStream, Charsets.UTF_8))
            writer.write(CSV_HEADER)
            writer.newLine()
            samples.forEachIndexed { index, sample ->
                writer.write(
                    String.format(
                        Locale.US,
                        "%d,%.4f,%s,%s,%.3f,%.3f,%.3f,%b,%.2f",
                        index,
                        sample.elapsedSeconds.value,
                        sample.sessionModeName,
                        sample.trackingLabel,
                        sample.yaw.value,
                        sample.pitch.value,
                        sample.roll.value,
                        sample.wasSlerpBlended,
                        sample.frameDeltaMs,
                    ),
                )
                writer.newLine()
            }
            writer.flush()
        }

        fun toSensorTraceDocument(
            samples: List<CaptureFrameSample>,
            description: String,
        ): SensorTraceDocument {
            val summary = computeSummary(samples)
            val fps = summary.averageFps.roundToInt().coerceIn(1, 120)
            val baseTime = samples.firstOrNull()?.elapsedSeconds?.value ?: 0f
            val traceFrames =
                samples.mapIndexed { idx, sample ->
                    val imuYawPitch = RotationMath.extractYawPitch(sample.rawImuOrientation)
                    val arYawPitch = RotationMath.extractYawPitch(sample.arCoreOrientation)
                    SensorTraceFrame(
                        frame = idx,
                        timeSec = (sample.elapsedSeconds.value - baseTime).coerceAtLeast(0f),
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
            return SensorTraceDocument(
                description = description,
                fps = fps,
                frames = traceFrames,
            )
        }
    }
}
