package com.dewijones.outdoorar.ar.arcore

import android.content.Context
import android.net.Uri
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
import com.google.ar.core.PlaybackStatus
import com.google.ar.core.RecordingStatus
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.PlaybackFailedException
import com.google.ar.core.exceptions.RecordingFailedException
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
    val isRecording: Boolean = false,
    val isReplaying: Boolean = false,
    val datasetLabel: String? = null,
    val statusDetail: String = "3DoF Gyro Active",
)

class ArCoreHybridController(
    private val context: Context,
    private val rotationTracker: GameRotationTracker,
    private val poseFilter: AntiJumpPoseFilter = AntiJumpPoseFilter(),
    private val datasetManager: ArCoreDatasetManager = ArCoreDatasetManager(context),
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
    private var activeRecordingName: String? = null
    private var activePlaybackUri: Uri? = null
    private var activePlaybackLabel: String? = null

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
                        isRecording = false,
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
            val playbackUri = activePlaybackUri
            if (playbackUri != null && activeSession.playbackStatus == PlaybackStatus.NONE) {
                try {
                    activeSession.setPlaybackDatasetUri(playbackUri)
                } catch (exc: PlaybackFailedException) {
                    Log.w(TAG, "Failed to bind ARCore playback dataset URI", exc)
                    activePlaybackUri = null
                    activePlaybackLabel = null
                    _state.value =
                        _state.value.copy(
                            isReplaying = false,
                            datasetLabel = null,
                            statusDetail = "Replay failed: ${exc.message ?: "invalid dataset"}",
                        )
                }
            }

            return try {
                activeSession.resume()
                isResumed = true
                lastFrameTimestampNanos = 0L
                val replaying = activePlaybackUri != null
                _state.value =
                    _state.value.copy(
                        sessionActive = true,
                        isReplaying = replaying,
                        datasetLabel = activePlaybackLabel ?: activeRecordingName,
                        statusDetail =
                            if (replaying) {
                                "Replaying ${activePlaybackLabel ?: "ARCore dataset"}"
                            } else {
                                "ARCore session resumed"
                            },
                    )
                true
            } catch (exc: CameraNotAvailableException) {
                Log.w(TAG, "Camera unavailable while resuming ARCore session", exc)
                isResumed = false
                _state.value =
                    _state.value.copy(
                        sessionActive = false,
                        isRecording = false,
                        source = TrackingSource.ARCORE_IMU_FALLBACK,
                        statusDetail = "Camera busy; IMU fallback active",
                    )
                false
            }
        }

    fun pauseSession() =
        synchronized(sessionLock) {
            stopRecordingLocked()
            isResumed = false
            configuredTextureId = 0
            runCatching { session?.pause() }
            _state.value = _state.value.copy(sessionActive = false, isRecording = false)
        }

    fun close() =
        synchronized(sessionLock) {
            stopRecordingLocked()
            isResumed = false
            configuredTextureId = 0
            pendingFirstRay = null
            activePlaybackUri = null
            activePlaybackLabel = null
            runCatching { session?.close() }
            session = null
            poseFilter.reset()
            _state.value =
                _state.value.copy(
                    sessionActive = false,
                    isRecording = false,
                    isReplaying = false,
                    datasetLabel = null,
                )
        }

    fun startRecording(): Result<String> =
        synchronized(sessionLock) {
            val activeSession = session
            if (activeSession == null || !isResumed) {
                return Result.failure(IllegalStateException("ARCore session must be active before recording"))
            }
            if (activePlaybackUri != null) {
                return Result.failure(IllegalStateException("Exit replay before starting a new recording"))
            }
            if (activeSession.recordingStatus == RecordingStatus.OK) {
                val existing = activeRecordingName ?: "recording.mp4"
                return Result.success(existing)
            }

            val prepared =
                datasetManager.prepareNewRecording().getOrElse { exc ->
                    return Result.failure(exc)
                }

            return try {
                val config = datasetManager.buildRecordingConfig(activeSession, prepared.uri)
                activeSession.startRecording(config)
                activeRecordingName = prepared.displayName
                _state.value =
                    _state.value.copy(
                        isRecording = true,
                        datasetLabel = prepared.displayName,
                        statusDetail = "Recording ${prepared.displayName}",
                    )
                Result.success(prepared.displayName)
            } catch (exc: RecordingFailedException) {
                Log.w(TAG, "Failed to start ARCore recording", exc)
                _state.value =
                    _state.value.copy(
                        isRecording = false,
                        statusDetail = "Recording failed: ${exc.message ?: "unsupported"}",
                    )
                Result.failure(exc)
            }
        }

    fun stopRecording(): Result<String?> =
        synchronized(sessionLock) {
            val savedName = stopRecordingLocked()
            Result.success(savedName)
        }

    fun startPlayback(uri: Uri): Boolean =
        synchronized(sessionLock) {
            stopRecordingLocked()
            val label = datasetManager.resolveDisplayName(uri)
            resetSessionForModeSwitchLocked()
            activePlaybackUri = uri
            activePlaybackLabel = label

            // ARCore requires setPlaybackDatasetUri on a paused session prior to resume().
            val newSession = createConfiguredSession() ?: return false
            return try {
                newSession.setPlaybackDatasetUri(uri)
                newSession.resume()
                isResumed = true
                lastFrameTimestampNanos = 0L
                _state.value =
                    _state.value.copy(
                        sessionActive = true,
                        isRecording = false,
                        isReplaying = true,
                        datasetLabel = label,
                        statusDetail = "Replaying $label",
                    )
                true
            } catch (exc: PlaybackFailedException) {
                Log.w(TAG, "ARCore playback failed for $label", exc)
                resetSessionForModeSwitchLocked()
                activePlaybackUri = null
                activePlaybackLabel = null
                _state.value =
                    _state.value.copy(
                        sessionActive = false,
                        isReplaying = false,
                        datasetLabel = null,
                        source = TrackingSource.ARCORE_IMU_FALLBACK,
                        statusDetail = "Replay failed: ${exc.message ?: "incompatible MP4"}",
                    )
                false
            } catch (exc: CameraNotAvailableException) {
                Log.w(TAG, "Unable to resume playback session", exc)
                resetSessionForModeSwitchLocked()
                activePlaybackUri = null
                activePlaybackLabel = null
                _state.value =
                    _state.value.copy(
                        sessionActive = false,
                        isReplaying = false,
                        datasetLabel = null,
                        source = TrackingSource.ARCORE_IMU_FALLBACK,
                        statusDetail = "Replay interrupted; IMU fallback active",
                    )
                false
            }
        }

    fun exitPlayback(): Boolean =
        synchronized(sessionLock) {
            activePlaybackUri = null
            activePlaybackLabel = null
            resetSessionForModeSwitchLocked()
            _state.value = _state.value.copy(isReplaying = false, datasetLabel = null)
            resumeSession()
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

            processArCoreFrame(activeSession, frame)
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

    private fun stopRecordingLocked(): String? {
        val activeSession = session
        val recordingName = activeRecordingName
        if (activeSession != null && activeSession.recordingStatus == RecordingStatus.OK) {
            try {
                activeSession.stopRecording()
            } catch (exc: RecordingFailedException) {
                Log.w(TAG, "Error stopping ARCore recording", exc)
            }
        }
        activeRecordingName = null
        if (recordingName != null) {
            _state.value =
                _state.value.copy(
                    isRecording = false,
                    datasetLabel = activePlaybackLabel,
                    statusDetail = "Saved $recordingName",
                )
        }
        return recordingName
    }

    private fun resetSessionForModeSwitchLocked() {
        isResumed = false
        configuredTextureId = 0
        lastFrameTimestampNanos = 0L
        pendingFirstRay = null
        runCatching { session?.pause() }
        runCatching { session?.close() }
        session = null
        poseFilter.reset()
    }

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
                    isRecording = false,
                    isReplaying = false,
                    source = TrackingSource.ARCORE_IMU_FALLBACK,
                    statusDetail = "ARCore unavailable; IMU fallback active",
                )
            null
        }

    private fun processArCoreFrame(
        activeSession: Session,
        frame: Frame,
    ) {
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

        val isReplaying = activePlaybackUri != null
        val recordingActive = activeSession.recordingStatus == RecordingStatus.OK
        val playbackFinished = isReplaying && activeSession.playbackStatus == PlaybackStatus.FINISHED

        val filtered: FilteredPose =
            when {
                camera.trackingState == TrackingState.TRACKING -> {
                    val pose = camera.displayOrientedPose
                    val arPosition = Vec3(pose.tx(), pose.ty(), pose.tz())
                    val arOrientation = Quaternion(pose.qx(), pose.qy(), pose.qz(), pose.qw()).normalized()
                    // Replay frames must not mix in the live phone's desk IMU, which would cause false slerp lag.
                    poseFilter.updateArCoreTracking(
                        arCorePosition = arPosition,
                        arCoreWorldFromCamera = arOrientation,
                        imuWorldFromCamera = if (isReplaying) null else imuSample.rawWorldFromCamera,
                        deltaTimeSeconds = dtSeconds,
                        yawNudgeDegrees = nudge,
                        snapImmediately = isReplaying,
                    )
                }
                isReplaying -> poseFilter.holdPausedPose(yawNudgeDegrees = nudge)
                else ->
                    poseFilter.updateArCorePausedWithImuFallback(
                        imuWorldFromCamera = imuSample.rawWorldFromCamera,
                        yawNudgeDegrees = nudge,
                    )
            }

        val yawPitch = RotationMath.extractYawPitchDegrees(filtered.orientation)
        val detail =
            buildFrameStatusDetail(
                filtered = filtered,
                recordingActive = recordingActive,
                recordingName = activeRecordingName,
                isReplaying = isReplaying,
                playbackLabel = activePlaybackLabel,
                playbackFinished = playbackFinished,
            )

        _state.value =
            _state.value.copy(
                source = filtered.source,
                position = filtered.position,
                orientation = filtered.orientation,
                yawDegrees = yawPitch.yawDegrees,
                pitchDegrees = yawPitch.pitchDegrees,
                isRecording = recordingActive,
                isReplaying = isReplaying,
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

private fun buildFrameStatusDetail(
    filtered: FilteredPose,
    recordingActive: Boolean,
    recordingName: String?,
    isReplaying: Boolean,
    playbackLabel: String?,
    playbackFinished: Boolean,
): String =
    when {
        playbackFinished -> "Replay finished (${playbackLabel ?: "dataset"})"
        recordingActive -> "Recording ${recordingName ?: "dataset"}"
        isReplaying -> "Replaying ${playbackLabel ?: "dataset"}"
        filtered.source == TrackingSource.ARCORE_TRACKING && filtered.wasSlerpBlended ->
            "ARCore 6DoF (smoothing relocalization)"
        filtered.source == TrackingSource.ARCORE_TRACKING -> "ARCore 6DoF + Sky Dome"
        filtered.source == TrackingSource.ARCORE_IMU_FALLBACK ->
            "ARCore paused; IMU gyro carry-through"
        else -> "3DoF Gyro Active"
    }
