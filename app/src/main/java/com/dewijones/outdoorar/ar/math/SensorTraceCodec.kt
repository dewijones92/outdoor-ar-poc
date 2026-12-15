package com.dewijones.outdoorar.ar.math

import java.io.InputStream
import java.util.Locale
import java.util.zip.GZIPInputStream

data class SensorTraceFrame(
    val frame: Int,
    val timeSec: Float,
    val trackingState: String,
    val imuYaw: Degrees,
    val imuPitch: Degrees,
    val arYaw: Degrees,
    val arPitch: Degrees,
    val timestampNs: Long = 0L,
    val dtSeconds: Float = 1f / 30f,
    val phase: String = "capture",
    val posX: Float = 0f,
    val posY: Float = 0f,
    val posZ: Float = 0f,
    val rawImuOrientation: DisplayAlignedRotation = DisplayAlignedRotation.IDENTITY,
    val arCoreOrientation: DisplayAlignedRotation = DisplayAlignedRotation.IDENTITY,
    val displayRotation: DisplayRotation = DisplayRotation.ROTATION_0,
    val yawNudge: Degrees = Degrees.ZERO,
    val wasSlerpBlended: Boolean = false,
) {
    fun toTrackingInput(): TrackingInput {
        val dt = Seconds.clamped(dtSeconds)
        return when (trackingState) {
            "TRACKING" ->
                TrackingInput.ArCoreLiveTracking(
                    arCorePosition = Vec3(posX, posY, posZ),
                    arCoreOrientation = arCoreOrientation,
                    liveImuOrientation = rawImuOrientation,
                    deltaTime = dt,
                    yawNudge = yawNudge,
                )
            "GYRO_3DOF" ->
                TrackingInput.Gyro3Dof(
                    imuOrientation = rawImuOrientation,
                    yawNudge = yawNudge,
                )
            else ->
                TrackingInput.ArCoreLivePaused(
                    liveImuOrientation = rawImuOrientation,
                    yawNudge = yawNudge,
                )
        }
    }
}

data class SensorTraceDocument(
    val description: String,
    val fps: Int,
    val frames: List<SensorTraceFrame>,
)

object SensorTraceCodec {
    fun toJson(document: SensorTraceDocument): String {
        val sb = StringBuilder(document.frames.size * 240 + 256)
        sb.append("{\n")
        sb.append("  \"description\": \"").append(escapeJson(document.description)).append("\",\n")
        sb.append("  \"fps\": ").append(document.fps).append(",\n")
        sb.append("  \"frameCount\": ").append(document.frames.size).append(",\n")
        sb.append("  \"frames\": [\n")
        document.frames.forEachIndexed { idx, f ->
            val imuQ = f.rawImuOrientation.quaternion
            val arQ = f.arCoreOrientation.quaternion
            sb.append("    {\n")
            sb.append("      \"frame\": ").append(f.frame).append(",\n")
            sb.append("      \"timeSec\": ").append(fmt(f.timeSec)).append(",\n")
            sb.append("      \"timestampNs\": ").append(f.timestampNs).append(",\n")
            sb.append("      \"dtSeconds\": ").append(fmt(f.dtSeconds)).append(",\n")
            sb.append("      \"phase\": \"").append(escapeJson(f.phase)).append("\",\n")
            sb.append("      \"trackingState\": \"").append(escapeJson(f.trackingState)).append("\",\n")
            sb.append("      \"imuYawDeg\": ").append(fmt(f.imuYaw.value)).append(",\n")
            sb.append("      \"imuPitchDeg\": ").append(fmt(f.imuPitch.value)).append(",\n")
            sb.append("      \"arYawDeg\": ").append(fmt(f.arYaw.value)).append(",\n")
            sb.append("      \"arPitchDeg\": ").append(fmt(f.arPitch.value)).append(",\n")
            sb.append("      \"posX\": ").append(fmt(f.posX)).append(",\n")
            sb.append("      \"posY\": ").append(fmt(f.posY)).append(",\n")
            sb.append("      \"posZ\": ").append(fmt(f.posZ)).append(",\n")
            sb.append("      \"imuQx\": ").append(fmt(imuQ.x)).append(",\n")
            sb.append("      \"imuQy\": ").append(fmt(imuQ.y)).append(",\n")
            sb.append("      \"imuQz\": ").append(fmt(imuQ.z)).append(",\n")
            sb.append("      \"imuQw\": ").append(fmt(imuQ.w)).append(",\n")
            sb.append("      \"arQx\": ").append(fmt(arQ.x)).append(",\n")
            sb.append("      \"arQy\": ").append(fmt(arQ.y)).append(",\n")
            sb.append("      \"arQz\": ").append(fmt(arQ.z)).append(",\n")
            sb.append("      \"arQw\": ").append(fmt(arQ.w)).append(",\n")
            sb.append("      \"displayRotationDeg\": ").append(f.displayRotation.degrees.value.toInt()).append(",\n")
            sb.append("      \"yawNudgeDeg\": ").append(fmt(f.yawNudge.value)).append(",\n")
            sb.append("      \"wasSlerpBlended\": ").append(f.wasSlerpBlended).append("\n")
            sb.append("    }")
            if (idx < document.frames.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append("  ]\n")
        sb.append("}\n")
        return sb.toString()
    }

    fun parseStream(
        inputStream: InputStream,
        gzipped: Boolean = false,
    ): SensorTraceDocument {
        val effective = if (gzipped) GZIPInputStream(inputStream) else inputStream
        val jsonText = effective.bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parseJson(jsonText)
    }

    fun parseJson(jsonText: String): SensorTraceDocument {
        val description = extractOptionalString(jsonText, "description") ?: "Sensor trace"
        val fps = extractOptionalFloat(jsonText, "fps")?.toInt() ?: 30
        val objectRegex = Regex("\\{[^{}]*\"frame\"\\s*:[^{}]*\\}")
        var previousTimeSec = 0f

        val frames =
            objectRegex.findAll(jsonText).map { match ->
                val block = match.value
                val frameIdx = extractRequiredFloat(block, "frame").toInt()
                val timeSec = extractRequiredFloat(block, "timeSec")
                val dtSec =
                    extractOptionalFloat(block, "dtSeconds")
                        ?: if (frameIdx == 0) 1f / fps.coerceAtLeast(1) else (timeSec - previousTimeSec)
                previousTimeSec = timeSec

                val imuYaw = Degrees(extractRequiredFloat(block, "imuYawDeg"))
                val imuPitch = Degrees(extractRequiredFloat(block, "imuPitchDeg"))
                val arYaw = Degrees(extractRequiredFloat(block, "arYawDeg"))
                val arPitch = Degrees(extractRequiredFloat(block, "arPitchDeg"))

                val rawImuOri =
                    extractQuaternionOrNull(block, "imu")
                        ?: yawPitchToAlignedRotation(imuYaw, imuPitch)
                val arCoreOri =
                    extractQuaternionOrNull(block, "ar")
                        ?: yawPitchToAlignedRotation(arYaw, arPitch)

                SensorTraceFrame(
                    frame = frameIdx,
                    timeSec = timeSec,
                    timestampNs = extractOptionalLong(block, "timestampNs") ?: (timeSec * 1_000_000_000.0).toLong(),
                    dtSeconds = dtSec.coerceAtLeast(1e-3f),
                    phase = extractOptionalString(block, "phase") ?: "capture",
                    trackingState = extractOptionalString(block, "trackingState") ?: "PAUSED",
                    imuYaw = imuYaw,
                    imuPitch = imuPitch,
                    arYaw = arYaw,
                    arPitch = arPitch,
                    posX = extractOptionalFloat(block, "posX") ?: 0f,
                    posY = extractOptionalFloat(block, "posY") ?: 0f,
                    posZ = extractOptionalFloat(block, "posZ") ?: 0f,
                    rawImuOrientation = rawImuOri,
                    arCoreOrientation = arCoreOri,
                    displayRotation =
                        DisplayRotation.fromDegrees(extractOptionalFloat(block, "displayRotationDeg")?.toInt() ?: 0),
                    yawNudge = Degrees(extractOptionalFloat(block, "yawNudgeDeg") ?: 0f),
                    wasSlerpBlended = extractOptionalBoolean(block, "wasSlerpBlended") ?: false,
                )
            }.toList()

        return SensorTraceDocument(
            description = description,
            fps = fps,
            frames = frames,
        )
    }

    fun yawPitchToAlignedRotation(
        yaw: Degrees,
        pitch: Degrees,
    ): DisplayAlignedRotation {
        val yawQuat = UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Y, (-yaw).toRadians())
        val pitchQuat = UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_X, pitch.toRadians())
        return DisplayAlignedRotation(yawQuat * pitchQuat)
    }

    private fun extractQuaternionOrNull(
        block: String,
        prefix: String,
    ): DisplayAlignedRotation? {
        val qx = extractOptionalFloat(block, "${prefix}Qx") ?: return null
        val qy = extractOptionalFloat(block, "${prefix}Qy") ?: return null
        val qz = extractOptionalFloat(block, "${prefix}Qz") ?: return null
        val qw = extractOptionalFloat(block, "${prefix}Qw") ?: return null
        return DisplayAlignedRotation(UnitQuaternion.fromNormalizedOrIdentity(qx, qy, qz, qw))
    }

    private fun extractRequiredFloat(
        jsonBlock: String,
        key: String,
    ): Float = extractOptionalFloat(jsonBlock, key) ?: error("Missing numeric field '$key'")

    private fun extractOptionalFloat(
        jsonBlock: String,
        key: String,
    ): Float? {
        val regex = Regex("\"$key\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)")
        return regex.find(jsonBlock)?.groupValues?.get(1)?.toFloatOrNull()
    }

    private fun extractOptionalLong(
        jsonBlock: String,
        key: String,
    ): Long? {
        val regex = Regex("\"$key\"\\s*:\\s*(-?\\d+)")
        return regex.find(jsonBlock)?.groupValues?.get(1)?.toLongOrNull()
    }

    private fun extractOptionalString(
        jsonBlock: String,
        key: String,
    ): String? {
        val regex = Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"")
        return regex.find(jsonBlock)?.groupValues?.get(1)
    }

    private fun extractOptionalBoolean(
        jsonBlock: String,
        key: String,
    ): Boolean? {
        val regex = Regex("\"$key\"\\s*:\\s*(true|false)")
        return regex.find(jsonBlock)?.groupValues?.get(1)?.toBooleanStrictOrNull()
    }

    private fun fmt(value: Float): String = String.format(Locale.US, "%.5f", value)

    private fun escapeJson(raw: String): String =
        raw.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")
}
