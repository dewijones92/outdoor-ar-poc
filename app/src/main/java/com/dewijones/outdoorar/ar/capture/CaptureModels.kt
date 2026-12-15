package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.math.Seconds
import com.dewijones.outdoorar.ar.math.Vec3
import java.io.File

data class CaptureFrameSample(
    val elapsedSeconds: Seconds,
    val timestampNanos: Long,
    val sessionModeName: String,
    val trackingLabel: String,
    val yaw: Degrees,
    val pitch: Degrees,
    val roll: Degrees = Degrees.ZERO,
    val wasSlerpBlended: Boolean = false,
    val frameDeltaMs: Float = 33.33f,
    val rawImuOrientation: DisplayAlignedRotation = DisplayAlignedRotation.IDENTITY,
    val arCoreOrientation: DisplayAlignedRotation = DisplayAlignedRotation.IDENTITY,
    val arCorePosition: Vec3 = Vec3.ZERO,
    val displayRotation: DisplayRotation = DisplayRotation.ROTATION_0,
    val yawNudge: Degrees = Degrees.ZERO,
)

data class TelemetrySummary(
    val frameCount: Int = 0,
    val durationSeconds: Float = 0f,
    val averageFps: Float = 0f,
    val slerpBlendCount: Int = 0,
    val pausedFrameCount: Int = 0,
    val maxSingleFrameYawDelta: Degrees = Degrees.ZERO,
)

data class CaptureBuildInfo(
    val appVersionName: String,
    val appVersionCode: Int,
    val gitSha: String,
    val buildTimeUtc: String,
)

data class CaptureDeviceInfo(
    val deviceManufacturer: String,
    val deviceModel: String,
    val androidSdkInt: Int,
    val androidRelease: String,
    val arCoreVersion: String,
)

data class CaptureMetadata(
    val buildInfo: CaptureBuildInfo,
    val deviceInfo: CaptureDeviceInfo,
    val mode: String,
    val opacity: Opacity,
    val yawNudge: Degrees,
    val landmarkCount: Int,
    val telemetrySummary: TelemetrySummary,
    val userNote: String = "",
    val includesArCoreMp4: Boolean = false,
    val activeSceneId: String? = null,
    val activeSceneName: String? = null,
    val placedObjectCount: Int = 0,
)

data class CaptureBundleResult(
    val zipFile: File,
    val fileName: String,
    val fileSizeBytes: Long,
    val includesArCoreMp4: Boolean,
    val summary: TelemetrySummary,
)

sealed interface SendTarget {
    data object ShareSheet : SendTarget

    data class PrivateGitHubRelease(val repoSlug: String) : SendTarget
}
