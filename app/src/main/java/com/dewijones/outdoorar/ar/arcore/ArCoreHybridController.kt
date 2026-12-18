package com.dewijones.outdoorar.ar.arcore

import android.content.Context
import android.net.Uri
import android.util.Log
import com.dewijones.outdoorar.ar.capability.DeviceCapability
import com.dewijones.outdoorar.ar.capture.CaptureFrameSample
import com.dewijones.outdoorar.ar.capture.TelemetryRecorder
import com.dewijones.outdoorar.ar.math.AntiJumpPoseFilter
import com.dewijones.outdoorar.ar.math.CameraRay
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.FilteredPose
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.Seconds
import com.dewijones.outdoorar.ar.math.TrackedPose
import com.dewijones.outdoorar.ar.math.TrackingInput
import com.dewijones.outdoorar.ar.math.TrackingSource
import com.dewijones.outdoorar.ar.math.TriangulationResult
import com.dewijones.outdoorar.ar.math.TwoRayTriangulator
import com.dewijones.outdoorar.ar.math.UnitQuaternion
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.sensor.GameRotationTracker
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Camera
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
import java.io.File

enum class ArCoreAvailabilityState {
    UNKNOWN,
    SUPPORTED_INSTALLED,
    NEEDS_INSTALL,
    UNSUPPORTED,
}

sealed interface NearSurfacePlacementResult {
    data class PlacedNearAnchor(
        val position: Vec3,
        val distance: Meters,
        val surfaceType: String,
    ) : NearSurfacePlacementResult

    data class BeyondReliableDepthRange(
        val estimatedDistance: Meters,
    ) : NearSurfacePlacementResult

    data object NoHit : NearSurfacePlacementResult
}

data class HybridTrackingTelemetry(
    val availability: ArCoreAvailabilityState = ArCoreAvailabilityState.UNKNOWN,
    val source: TrackingSource = TrackingSource.GYRO_3DOF,
    val position: Vec3 = Vec3.ZERO,
    val orientation: DisplayAlignedRotation = DisplayAlignedRotation.IDENTITY,
    val yaw: Degrees = Degrees.ZERO,
    val pitch: Degrees = Degrees.ZERO,
    val depthApiSupported: Boolean = false,
    val playbackFinishedLabel: String? = null,
    val statusDetail: String = "3DoF Gyro Active",
    val livePose: TrackedPose? = null,
)

class ArCoreHybridController(
    private val context: Context,
    private val rotationTracker: GameRotationTracker,
    private val poseFilter: AntiJumpPoseFilter = AntiJumpPoseFilter(),
    private val datasetManager: ArCoreDatasetManager = ArCoreDatasetManager(context),
    private val telemetryRecorder: TelemetryRecorder? = null,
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

    @Volatile
    private var captureStartTimestampNanos: Long = 0L

    @Volatile
    private var lastRecordedArCoreTimestampNanos: Long = 0L

    @Volatile
    private var lastDisplayRotation: DisplayRotation = DisplayRotation.ROTATION_0

    private var pendingFirstRay: CameraRay? = null
    private var activeRecordingFile: File? = null
    private var activeRecordingName: String? = null
    private var activePlaybackUri: Uri? = null
    private var activePlaybackLabel: String? = null

    private val _telemetry = MutableStateFlow(HybridTrackingTelemetry())
    val telemetry: StateFlow<HybridTrackingTelemetry> = _telemetry.asStateFlow()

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
        _telemetry.value = _telemetry.value.copy(availability = mapped)
        return mapped
    }

    fun resumeLiveSession(): Result<Unit> =
        synchronized(sessionLock) {
            if (activePlaybackUri != null) {
                activePlaybackUri = null
                activePlaybackLabel = null
                resetSessionLocked()
            }
            val availability = checkAvailability()
            if (availability != ArCoreAvailabilityState.SUPPORTED_INSTALLED) {
                val reason = unavailableReason(availability)
                isResumed = false
                _telemetry.value =
                    _telemetry.value.copy(
                        source = TrackingSource.ARCORE_IMU_FALLBACK,
                        statusDetail = reason,
                    )
                return Result.failure(IllegalStateException(reason))
            }

            val activeSession =
                session ?: createConfiguredSession()
                    ?: return Result.failure(IllegalStateException(_telemetry.value.statusDetail))

            return try {
                activeSession.resume()
                isResumed = true
                lastFrameTimestampNanos = 0L
                _telemetry.value =
                    _telemetry.value.copy(
                        playbackFinishedLabel = null,
                        statusDetail = "ARCore session resumed",
                    )
                Result.success(Unit)
            } catch (exc: CameraNotAvailableException) {
                Log.w(TAG, "Camera unavailable while resuming ARCore session", exc)
                isResumed = false
                val reason = "Camera busy; IMU fallback active"
                _telemetry.value =
                    _telemetry.value.copy(
                        source = TrackingSource.ARCORE_IMU_FALLBACK,
                        statusDetail = reason,
                    )
                Result.failure(IllegalStateException(reason, exc))
            }
        }

    fun startPlayback(uri: Uri): Result<String> =
        synchronized(sessionLock) {
            stopRecordingLocked()
            val label = datasetManager.resolveDisplayName(uri)
            resetSessionLocked()
            activePlaybackUri = uri
            activePlaybackLabel = label

            // ARCore requires setPlaybackDatasetUri on a paused session prior to resume().
            val newSession =
                createConfiguredSession()
                    ?: run {
                        activePlaybackUri = null
                        activePlaybackLabel = null
                        return Result.failure(IllegalStateException(_telemetry.value.statusDetail))
                    }

            return try {
                newSession.setPlaybackDatasetUri(uri)
                newSession.resume()
                isResumed = true
                lastFrameTimestampNanos = 0L
                _telemetry.value =
                    _telemetry.value.copy(
                        playbackFinishedLabel = null,
                        statusDetail = "Replaying $label",
                    )
                Result.success(label)
            } catch (exc: PlaybackFailedException) {
                Log.w(TAG, "ARCore playback failed for $label", exc)
                failPlaybackLocked("Replay failed: ${exc.message ?: "incompatible MP4"}", exc)
            } catch (exc: CameraNotAvailableException) {
                Log.w(TAG, "Unable to resume playback session", exc)
                failPlaybackLocked("Replay interrupted; IMU fallback active", exc)
            }
        }

    fun pauseSession() =
        synchronized(sessionLock) {
            stopRecordingLocked()
            isResumed = false
            configuredTextureId = 0
            _telemetry.value = _telemetry.value.copy(livePose = null)
            runCatching { session?.pause() }
        }

    fun close() =
        synchronized(sessionLock) {
            stopRecordingLocked()
            activePlaybackUri = null
            activePlaybackLabel = null
            resetSessionLocked()
            _telemetry.value = _telemetry.value.copy(playbackFinishedLabel = null)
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
                return Result.success(activeRecordingName ?: "recording.mp4")
            }

            val prepared = datasetManager.prepareNewRecording().getOrElse { return Result.failure(it) }
            return try {
                activeSession.startRecording(datasetManager.buildRecordingConfig(activeSession, prepared.uri))
                activeRecordingFile = prepared.file
                activeRecordingName = prepared.displayName
                _telemetry.value = _telemetry.value.copy(statusDetail = "Recording ${prepared.displayName}")
                Result.success(prepared.displayName)
            } catch (exc: RecordingFailedException) {
                Log.w(TAG, "Failed to start ARCore recording", exc)
                val reason = "Recording failed: ${exc.message ?: "unsupported"}"
                _telemetry.value = _telemetry.value.copy(statusDetail = reason)
                Result.failure(IllegalStateException(reason, exc))
            }
        }

    fun stopRecording(): Result<File?> =
        synchronized(sessionLock) {
            Result.success(stopRecordingLocked())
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
            lastDisplayRotation = DisplayRotation.fromSurfaceRotation(displayRotation)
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
        maxReliableDepth: PositiveMeters = PIXEL_7_RELIABLE_DEPTH,
    ): NearSurfacePlacementResult {
        val hits = frame.hitTest(screenX, screenY)
        for (hit in hits) {
            val trackable = hit.trackable
            val isValidPlane = trackable is Plane && trackable.isPoseInPolygon(hit.hitPose)
            val isValidDepth = trackable is DepthPoint
            if (!isValidPlane && !isValidDepth) continue

            val distance = Meters(hit.distance)
            if (distance > maxReliableDepth.toMeters()) {
                return NearSurfacePlacementResult.BeyondReliableDepthRange(distance)
            }
            val pose = hit.hitPose
            val surfaceLabel = if (isValidPlane) "Plane" else "DepthPoint"
            return NearSurfacePlacementResult.PlacedNearAnchor(
                position = Vec3(pose.tx(), pose.ty(), pose.tz()),
                distance = distance,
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

    fun currentOrientation(): DisplayAlignedRotation = _telemetry.value.orientation

    private fun failPlaybackLocked(
        reason: String,
        exc: Throwable,
    ): Result<String> {
        resetSessionLocked()
        activePlaybackUri = null
        activePlaybackLabel = null
        _telemetry.value =
            _telemetry.value.copy(
                source = TrackingSource.ARCORE_IMU_FALLBACK,
                playbackFinishedLabel = null,
                statusDetail = reason,
            )
        return Result.failure(IllegalStateException(reason, exc))
    }

    private fun stopRecordingLocked(): File? {
        val activeSession = session
        val recordingFile = activeRecordingFile
        val recordingName = activeRecordingName
        if (activeSession != null && activeSession.recordingStatus == RecordingStatus.OK) {
            try {
                activeSession.stopRecording()
            } catch (exc: RecordingFailedException) {
                Log.w(TAG, "Error stopping ARCore recording", exc)
            }
        }
        activeRecordingFile = null
        activeRecordingName = null
        if (recordingName != null) {
            _telemetry.value = _telemetry.value.copy(statusDetail = "Saved $recordingName")
        }
        return recordingFile
    }

    private fun resetSessionLocked() {
        isResumed = false
        configuredTextureId = 0
        lastFrameTimestampNanos = 0L
        captureStartTimestampNanos = 0L
        lastRecordedArCoreTimestampNanos = 0L
        pendingFirstRay = null
        _telemetry.value = _telemetry.value.copy(livePose = null)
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
            _telemetry.value =
                _telemetry.value.copy(
                    depthApiSupported = config.depthMode == Config.DepthMode.AUTOMATIC,
                )
            newSession
        } catch (exc: UnavailableException) {
            Log.w(TAG, "Unable to create ARCore session; falling back to IMU", exc)
            _telemetry.value =
                _telemetry.value.copy(
                    availability = ArCoreAvailabilityState.UNSUPPORTED,
                    source = TrackingSource.ARCORE_IMU_FALLBACK,
                    statusDetail = DeviceCapability.WALK_AROUND_AR.notice,
                )
            null
        }

    private fun processArCoreFrame(
        activeSession: Session,
        frame: Frame,
    ) {
        val camera = frame.camera
        val imuSample = rotationTracker.orientation.value
        val nudge = rotationTracker.currentYawNudge()
        val nowNanos = frame.timestamp
        val dt =
            if (lastFrameTimestampNanos > 0L && nowNanos > lastFrameTimestampNanos) {
                Seconds.clamped((nowNanos - lastFrameTimestampNanos) / 1_000_000_000f)
            } else {
                DEFAULT_FRAME_DT
            }
        lastFrameTimestampNanos = nowNanos

        val isReplaying = activePlaybackUri != null
        val recordingActive = activeSession.recordingStatus == RecordingStatus.OK
        val playbackFinished = isReplaying && activeSession.playbackStatus == PlaybackStatus.FINISHED

        val trackingInput =
            buildArCoreTrackingInput(
                camera = camera,
                imuOrientation = imuSample.rawAlignedOrientation,
                dt = dt,
                yawNudge = nudge,
                isReplaying = isReplaying,
            )

        val filtered = poseFilter.step(trackingInput)
        val yawPitch = RotationMath.extractYawPitch(filtered.orientation)

        val recorder = telemetryRecorder
        if (recorder != null && recorder.isRecording()) {
            if (nowNanos != lastRecordedArCoreTimestampNanos) {
                if (captureStartTimestampNanos == 0L || nowNanos < captureStartTimestampNanos) {
                    captureStartTimestampNanos = nowNanos
                }
                recordArCoreTelemetrySample(
                    recorder = recorder,
                    trackingInput = trackingInput,
                    filtered = filtered,
                    nowNanos = nowNanos,
                    captureStartNanos = captureStartTimestampNanos,
                    dt = dt,
                    displayRotation = lastDisplayRotation,
                )
                lastRecordedArCoreTimestampNanos = nowNanos
            }
        } else {
            captureStartTimestampNanos = 0L
            lastRecordedArCoreTimestampNanos = 0L
        }

        val detail =
            buildFrameStatusDetail(
                filtered = filtered,
                recordingActive = recordingActive,
                recordingName = activeRecordingName,
                isReplaying = isReplaying,
                playbackLabel = activePlaybackLabel,
                playbackFinished = playbackFinished,
            )

        _telemetry.value =
            _telemetry.value.copy(
                source = filtered.source,
                position = filtered.position,
                orientation = filtered.orientation,
                yaw = yawPitch.yaw,
                pitch = yawPitch.pitch,
                playbackFinishedLabel = if (playbackFinished) activePlaybackLabel ?: "dataset" else null,
                statusDetail = detail,
                livePose = livePoseFrom(trackingInput),
            )
    }

    private fun stepImuFallbackOnly() {
        val imuSample = rotationTracker.orientation.value
        val filtered =
            poseFilter.step(
                TrackingInput.ArCoreLivePaused(
                    liveImuOrientation = imuSample.rawAlignedOrientation,
                    yawNudge = rotationTracker.currentYawNudge(),
                ),
            )
        val yawPitch = RotationMath.extractYawPitch(filtered.orientation)
        _telemetry.value =
            _telemetry.value.copy(
                source = TrackingSource.ARCORE_IMU_FALLBACK,
                position = filtered.position,
                orientation = filtered.orientation,
                yaw = yawPitch.yaw,
                pitch = yawPitch.pitch,
                livePose = null,
            )
    }

    companion object {
        private const val TAG = "ArCoreHybridController"
        private val PIXEL_7_RELIABLE_DEPTH = PositiveMeters.require(5.0f)
        private val DEFAULT_FRAME_DT = Seconds.require(1f / 30f)
    }
}

private fun unavailableReason(availability: ArCoreAvailabilityState): String =
    when (availability) {
        ArCoreAvailabilityState.NEEDS_INSTALL ->
            "Google Play Services for AR needs installing or updating. ${DeviceCapability.WALK_AROUND_AR.meaning}"
        else -> DeviceCapability.WALK_AROUND_AR.notice
    }

private fun livePoseFrom(trackingInput: TrackingInput): TrackedPose? =
    when (trackingInput) {
        is TrackingInput.ArCoreLiveTracking ->
            TrackedPose(
                orientation = trackingInput.arCoreOrientation,
                position = trackingInput.arCorePosition,
            )
        is TrackingInput.Gyro3Dof,
        is TrackingInput.ArCoreLivePaused,
        is TrackingInput.ReplayFrameTracking,
        is TrackingInput.ReplayFramePaused,
        -> null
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

private fun recordArCoreTelemetrySample(
    recorder: TelemetryRecorder,
    trackingInput: TrackingInput,
    filtered: FilteredPose,
    nowNanos: Long,
    captureStartNanos: Long,
    dt: Seconds,
    displayRotation: DisplayRotation,
) {
    val yawPitch = RotationMath.extractYawPitch(filtered.orientation)
    val elapsedSec =
        Seconds.clamped(
            value = (nowNanos - captureStartNanos) / 1_000_000_000f,
            min = 0.0001f,
            max = 3600f,
        )
    val meta =
        when (trackingInput) {
            is TrackingInput.ArCoreLiveTracking ->
                TelemetryFrameMeta(
                    modeName = "arcore_live",
                    trackingLabel = "TRACKING",
                    rawImu = trackingInput.liveImuOrientation ?: filtered.orientation,
                    rawAr = trackingInput.arCoreOrientation,
                    yawNudge = trackingInput.yawNudge,
                )
            is TrackingInput.ArCoreLivePaused ->
                TelemetryFrameMeta(
                    modeName = "arcore_live",
                    trackingLabel = "PAUSED",
                    rawImu = trackingInput.liveImuOrientation,
                    rawAr = filtered.orientation,
                    yawNudge = trackingInput.yawNudge,
                )
            is TrackingInput.ReplayFrameTracking ->
                TelemetryFrameMeta(
                    modeName = "arcore_replay",
                    trackingLabel = "TRACKING",
                    rawImu = trackingInput.recordedOrientation,
                    rawAr = trackingInput.recordedOrientation,
                    yawNudge = trackingInput.yawNudge,
                )
            is TrackingInput.ReplayFramePaused ->
                TelemetryFrameMeta(
                    modeName = "arcore_replay",
                    trackingLabel = "PAUSED",
                    rawImu = filtered.orientation,
                    rawAr = filtered.orientation,
                    yawNudge = trackingInput.yawNudge,
                )
            is TrackingInput.Gyro3Dof ->
                TelemetryFrameMeta(
                    modeName = "pure_3dof",
                    trackingLabel = "GYRO_3DOF",
                    rawImu = trackingInput.imuOrientation,
                    rawAr = filtered.orientation,
                    yawNudge = trackingInput.yawNudge,
                )
        }
    recorder.record(
        CaptureFrameSample(
            elapsedSeconds = elapsedSec,
            timestampNanos = nowNanos,
            sessionModeName = meta.modeName,
            trackingLabel = meta.trackingLabel,
            yaw = yawPitch.yaw,
            pitch = yawPitch.pitch,
            roll = Degrees.ZERO,
            wasSlerpBlended = filtered.wasSlerpBlended,
            frameDeltaMs = dt.value * 1000f,
            rawImuOrientation = meta.rawImu,
            arCoreOrientation = meta.rawAr,
            arCorePosition = filtered.position,
            displayRotation = displayRotation,
            yawNudge = meta.yawNudge,
        ),
    )
}

private data class TelemetryFrameMeta(
    val modeName: String,
    val trackingLabel: String,
    val rawImu: DisplayAlignedRotation,
    val rawAr: DisplayAlignedRotation,
    val yawNudge: Degrees,
)

private fun buildArCoreTrackingInput(
    camera: Camera,
    imuOrientation: DisplayAlignedRotation,
    dt: Seconds,
    yawNudge: Degrees,
    isReplaying: Boolean,
): TrackingInput =
    when {
        isReplaying && camera.trackingState == TrackingState.TRACKING -> {
            val pose = camera.displayOrientedPose
            TrackingInput.ReplayFrameTracking(
                recordedPosition = Vec3(pose.tx(), pose.ty(), pose.tz()),
                recordedOrientation =
                    DisplayAlignedRotation(
                        UnitQuaternion.fromNormalizedOrIdentity(pose.qx(), pose.qy(), pose.qz(), pose.qw()),
                    ),
                yawNudge = yawNudge,
            )
        }
        isReplaying -> TrackingInput.ReplayFramePaused(yawNudge = yawNudge)
        camera.trackingState == TrackingState.TRACKING -> {
            val pose = camera.displayOrientedPose
            TrackingInput.ArCoreLiveTracking(
                arCorePosition = Vec3(pose.tx(), pose.ty(), pose.tz()),
                arCoreOrientation =
                    DisplayAlignedRotation(
                        UnitQuaternion.fromNormalizedOrIdentity(pose.qx(), pose.qy(), pose.qz(), pose.qw()),
                    ),
                liveImuOrientation = imuOrientation,
                deltaTime = dt,
                yawNudge = yawNudge,
            )
        }
        else ->
            TrackingInput.ArCoreLivePaused(
                liveImuOrientation = imuOrientation,
                yawNudge = yawNudge,
            )
    }
