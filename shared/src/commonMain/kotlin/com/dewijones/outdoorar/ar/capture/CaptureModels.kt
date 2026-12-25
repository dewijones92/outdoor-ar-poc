package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.math.Seconds
import com.dewijones.outdoorar.ar.math.Vec3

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

data class CaptureBuildInfo(
    val appVersionName: String,
    val appVersionCode: Int,
    val gitSha: String,
    val buildTimeUtc: String,
)

sealed interface CaptureDevice {
    val description: String
}

data class CaptureDeviceInfo(
    val deviceManufacturer: String,
    val deviceModel: String,
    val androidSdkInt: Int,
    val androidRelease: String,
    val arCoreVersion: String,
) : CaptureDevice {
    override val description: String
        get() = "$deviceManufacturer $deviceModel (Android $androidRelease, API $androidSdkInt)"
}

data class CaptureBrowserInfo(
    val factsByGroup: Map<String, Map<String, String>>,
    val cameraVideoName: String? = null,
) : CaptureDevice {
    override val description: String
        get() = factsByGroup["browser"]?.get("userAgent") ?: "Unknown browser"
}

data class CaptureMetadata(
    val buildInfo: CaptureBuildInfo,
    val deviceInfo: CaptureDevice,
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
