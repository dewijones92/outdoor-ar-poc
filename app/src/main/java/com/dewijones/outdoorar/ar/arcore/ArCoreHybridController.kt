package com.dewijones.outdoorar.ar.arcore

import android.content.Context
import android.util.Log
import com.dewijones.outdoorar.ar.math.AntiJumpPoseFilter
import com.dewijones.outdoorar.ar.math.CameraRay
import com.dewijones.outdoorar.ar.math.FilteredPose
import com.dewijones.outdoorar.ar.math.Quaternion
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.TrackingSource
import com.dewijones.outdoorar.ar.math.TriangulationResult
import com.dewijones.outdoorar.ar.math.TwoRayTriangulator
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.sensor.GameRotationTracker
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.UnavailableException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ArCoreAvailabilityState {
    UNKNOWN,
    SUPPORTED_INSTALLED,
    NEEDS_INSTALL,
    UNSUPPORTED,
}

sealed interface NearSurfacePlacementResult {
    data class PlacedNearAnchor(
        val position: Vec3,
        val distanceMeters: Float,
        val surfaceType: String,
    ) : NearSurfacePlacementResult

    data class BeyondReliableDepthRange(
        val estimatedDistanceMeters: Float,
    ) : NearSurfacePlacementResult

    data object NoHit : NearSurfacePlacementResult
}

data class HybridTrackingSnapshot(
    val availability: ArCoreAvailabilityState = ArCoreAvailabilityState.UNKNOWN,
    val sessionActive: Boolean = false,
    val source: TrackingSource = TrackingSource.GYRO_3DOF,
    val position: Vec3 = Vec3.ZERO,
    val orientation: Quaternion = Quaternion.IDENTITY,
    val yawDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val depthApiSupported: Boolean = false,
    val statusDetail: String = "3DoF Gyro Active",
)

class ArCoreHybridController(
    private val context: Context,
    private val rotationTracker: GameRotationTracker,
    private val poseFilter: AntiJumpPoseFilter = AntiJumpPoseFilter(),
) {
    private val sessionLock = Any()

    @Volatile
    private var session: Session? = null

    @Volatile
    private var isResumed = false

    @Volatile
    private var configuredTextureId: Int = 0

    @Volatile
    private var lastFrameTimestampNanos: Long = 0L

    private var pendingFirstRay: CameraRay? = null

    private val _state = MutableStateFlow(HybridTrackingSnapshot())
    val state: StateFlow<HybridTrackingSnapshot> = _state.asStateFlow()

    fun checkAvailability(): ArCoreAvailabilityState {
        val mapped =
            runCatching {
                when (ArCoreApk.getInstance().checkAvailability(context)) {
                    ArCoreApk.Availability.SUPPORTED_INSTALLED -> ArCoreAvailabilityState.SUPPORTED_INSTALLED
                    ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD,
                    ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED,
                    -> ArCoreAvailabilityState.NEEDS_INSTALL
                    ArCoreApk.Availability.UNKNOWN_CHECKING,
                    ArCoreApk.Availability.UNKNOWN_ERROR,
                    ArCoreApk.Availability.UNKNOWN_TIMED_OUT,
                    -> ArCoreAvailabilityState.UNKNOWN
                    ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE -> ArCoreAvailabilityState.UNSUPPORTED
                }
            }.getOrElse {
                ArCoreAvailabilityState.UNSUPPORTED
            }
        _state.value = _state.value.copy(availability = mapped)
        return mapped
    }

    fun resumeSession(): Boolean =
        synchronized(sessionLock) {
            val availability = checkAvailability()
            if (availability != ArCoreAvailabilityState.SUPPORTED_INSTALLED) {
                isResumed = false
                _state.value =
                    _state.value.copy(
                        sessionActive = false,
                        source = TrackingSource.ARCORE_IMU_FALLBACK,
                        statusDetail =
                            when (availability) {
                                ArCoreAvailabilityState.NEEDS_INSTALL -> "ARCore update required; IMU fallback active"
                                ArCoreAvailabilityState.UNSUPPORTED -> "ARCore unsupported; IMU fallback active"
                                else -> "ARCore unavailable; IMU fallback active"
                            },
                    )
                return false
            }

            val activeSession = session ?: createConfiguredSession() ?: return false
            return try {
                activeSession.resume()
                isResumed = true
                lastFrameTimestampNanos = 0L
                _state.value =
                    _state.value.copy(
                        sessionActive = true,
                        statusDetail = "ARCore session resumed",
                    )
                true
            } catch (exc: CameraNotAvailableException) {
                Log.w(TAG, "Camera unavailable while resuming ARCore session", exc)
                isResumed = false
                _state.value =
                    _state.value.copy(
                        sessionActive = false,
                        source = TrackingSource.ARCORE_IMU_FALLBACK,
                        statusDetail = "Camera busy; IMU fallback active",
                    )
                false
            }
        }

    fun pauseSession() =
        synchronized(sessionLock) {
            isResumed = false
            configuredTextureId = 0
            runCatching { session?.pause() }
            _state.value = _state.value.copy(sessionActive = false)
        }

    fun close() =
        synchronized(sessionLock) {
            isResumed = false
            configuredTextureId = 0
            pendingFirstRay = null
            runCatching { session?.close() }
            session = null
            poseFilter.reset()
            _state.value = _state.value.copy(sessionActive = false)
        }

    fun resetFilter() {
        poseFilter.reset()
        pendingFirstRay = null
    }

    fun updateFromGlThread(
        oesTextureId: Int,
        viewportWidth: Int,
        viewportHeight: Int,
        displayRotation: Int,
    ): Frame? =
        synchronized(sessionLock) {
            val activeSession = session
            if (activeSession == null || !isResumed) {
                stepImuFallbackOnly()
                return null
            }

            if (configuredTextureId != oesTextureId) {
                activeSession.setCameraTextureName(oesTextureId)
                configuredTextureId = oesTextureId
            }
            activeSession.setDisplayGeometry(displayRotation, viewportWidth, viewportHeight)

            val frame =
                try {
                    activeSession.update()
                } catch (exc: CameraNotAvailableException) {
                    Log.w(TAG, "ARCore frame update failed; holding IMU fallback", exc)
                    stepImuFallbackOnly()
                    return null
                }

            processArCoreFrame(frame)
            return frame
        }

    fun hitTestNearSurface(
        frame: Frame,
        screenX: Float,
        screenY: Float,
        maxReliableDepthMeters: Float = PIXEL_7_RELIABLE_DEPTH_METERS,
    ): NearSurfacePlacementResult {
        val hits = frame.hitTest(screenX, screenY)
        for (hit in hits) {
            val trackable = hit.trackable
            val isValidPlane = trackable is Plane && trackable.isPoseInPolygon(hit.hitPose)
            val isValidDepth = trackable is DepthPoint
            if (!isValidPlane && !isValidDepth) continue

            val distance = hit.distance
            if (distance > maxReliableDepthMeters) {
                return NearSurfacePlacementResult.BeyondReliableDepthRange(distance)
            }
            val pose = hit.hitPose
            val surfaceLabel = if (isValidPlane) "Plane" else "DepthPoint"
            return NearSurfacePlacementResult.PlacedNearAnchor(
                position = Vec3(pose.tx(), pose.ty(), pose.tz()),
                distanceMeters = distance,
                surfaceType = surfaceLabel,
            )
        }
        return NearSurfacePlacementResult.NoHit
    }

    fun captureTriangulationRay(ray: CameraRay): TriangulationResult? {
        val first = pendingFirstRay
        if (first == null) {
            pendingFirstRay = ray
            return null
        }
        pendingFirstRay = null
        return TwoRayTriangulator.triangulate(firstRay = first, secondRay = ray)
    }

    fun clearPendingTriangulation() {
        pendingFirstRay = null
    }

    fun currentOrientation(): Quaternion = _state.value.orientation

    private fun createConfiguredSession(): Session? =
        try {
            val newSession = Session(context)
            val config =
                Config(newSession).apply {
                    // InstantPlacement auto-refinement snaps distant outdoor anchors; disable it explicitly.
                    instantPlacementMode = Config.InstantPlacementMode.DISABLED
                    planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                    updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                    focusMode = Config.FocusMode.AUTO
                    depthMode =
                        if (newSession.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) {
                            Config.DepthMode.AUTOMATIC
                        } else {
                            Config.DepthMode.DISABLED
                        }
                }
            newSession.configure(config)
            session = newSession
            _state.value =
                _state.value.copy(
                    depthApiSupported = config.depthMode == Config.DepthMode.AUTOMATIC,
                )
            newSession
        } catch (exc: UnavailableException) {
            Log.w(TAG, "Unable to create ARCore session; falling back to IMU", exc)
            _state.value =
                _state.value.copy(
                    availability = ArCoreAvailabilityState.UNSUPPORTED,
                    sessionActive = false,
                    source = TrackingSource.ARCORE_IMU_FALLBACK,
                    statusDetail = "ARCore unavailable; IMU fallback active",
                )
            null
        }

    private fun processArCoreFrame(frame: Frame) {
        val camera = frame.camera
        val imuSample = rotationTracker.orientation.value
        val nudge = rotationTracker.currentYawNudgeDegrees()
        val nowNanos = frame.timestamp
        val dtSeconds =
            if (lastFrameTimestampNanos > 0L && nowNanos > lastFrameTimestampNanos) {
                (nowNanos - lastFrameTimestampNanos) / 1_000_000_000f
            } else {
                DEFAULT_FRAME_DT_SECONDS
            }
        lastFrameTimestampNanos = nowNanos

        val filtered: FilteredPose =
            if (camera.trackingState == TrackingState.TRACKING) {
                val pose = camera.displayOrientedPose
                val arPosition = Vec3(pose.tx(), pose.ty(), pose.tz())
                val arOrientation = Quaternion(pose.qx(), pose.qy(), pose.qz(), pose.qw()).normalized()
                poseFilter.updateArCoreTracking(
                    arCorePosition = arPosition,
                    arCoreWorldFromCamera = arOrientation,
                    imuWorldFromCamera = imuSample.rawWorldFromCamera,
                    deltaTimeSeconds = dtSeconds,
                    yawNudgeDegrees = nudge,
                )
            } else {
                poseFilter.updateArCorePausedWithImuFallback(
                    imuWorldFromCamera = imuSample.rawWorldFromCamera,
                    yawNudgeDegrees = nudge,
                )
            }

        val yawPitch = RotationMath.extractYawPitchDegrees(filtered.orientation)
        val detail =
            when (filtered.source) {
                TrackingSource.ARCORE_TRACKING ->
                    if (filtered.wasSlerpBlended) {
                        "ARCore 6DoF (smoothing relocalization)"
                    } else {
                        "ARCore 6DoF + Sky Dome"
                    }
                TrackingSource.ARCORE_IMU_FALLBACK -> "ARCore paused; IMU gyro carry-through"
                TrackingSource.GYRO_3DOF -> "3DoF Gyro Active"
            }

        _state.value =
            _state.value.copy(
                source = filtered.source,
                position = filtered.position,
                orientation = filtered.orientation,
                yawDegrees = yawPitch.yawDegrees,
                pitchDegrees = yawPitch.pitchDegrees,
                statusDetail = detail,
            )
    }

    private fun stepImuFallbackOnly() {
        val imuSample = rotationTracker.orientation.value
        val filtered =
            poseFilter.updateArCorePausedWithImuFallback(
                imuWorldFromCamera = imuSample.rawWorldFromCamera,
                yawNudgeDegrees = rotationTracker.currentYawNudgeDegrees(),
            )
        val yawPitch = RotationMath.extractYawPitchDegrees(filtered.orientation)
        _state.value =
            _state.value.copy(
                source = TrackingSource.ARCORE_IMU_FALLBACK,
                position = filtered.position,
                orientation = filtered.orientation,
                yawDegrees = yawPitch.yawDegrees,
                pitchDegrees = yawPitch.pitchDegrees,
            )
    }

    companion object {
        private const val TAG = "ArCoreHybridController"
        private const val PIXEL_7_RELIABLE_DEPTH_METERS = 5.0f
        private const val DEFAULT_FRAME_DT_SECONDS = 1f / 30f
    }
}
