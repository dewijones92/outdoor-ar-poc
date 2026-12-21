package com.dewijones.outdoorar.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dewijones.outdoorar.BuildConfig
import com.dewijones.outdoorar.ar.arcore.ArCoreHybridController
import com.dewijones.outdoorar.ar.capability.DeviceCapability
import com.dewijones.outdoorar.ar.capture.CaptureFrameSample
import com.dewijones.outdoorar.ar.capture.CaptureTokenStore
import com.dewijones.outdoorar.ar.capture.TelemetryRecorder
import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.math.Seconds
import com.dewijones.outdoorar.ar.math.TrackingSource
import com.dewijones.outdoorar.ar.scene.DeviceLocationProvider
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneRepository
import com.dewijones.outdoorar.ar.sensor.GameRotationTracker
import com.dewijones.outdoorar.ar.sensor.OrientationSample
import com.dewijones.outdoorar.ar.sensor.SceneSurveyor
import com.dewijones.outdoorar.ar.sphere.LandmarkManifest
import com.dewijones.outdoorar.ar.sphere.TransparentSphereRenderer
import com.dewijones.outdoorar.ar.state.ArCoreHardwarePhase
import com.dewijones.outdoorar.ar.state.ArEngineAction
import com.dewijones.outdoorar.ar.state.ArEngineState
import com.dewijones.outdoorar.ar.state.ArSessionMode
import com.dewijones.outdoorar.ar.state.CameraOwner
import com.dewijones.outdoorar.ar.state.CapturePhase
import com.dewijones.outdoorar.ar.state.ControlDeckMode
import com.dewijones.outdoorar.ar.state.PlaybackPhase
import com.dewijones.outdoorar.ar.state.RecordingPhase
import com.dewijones.outdoorar.ar.state.SceneEditorState
import com.dewijones.outdoorar.ar.state.ScenePlacementText
import com.dewijones.outdoorar.ar.state.SceneTool
import com.dewijones.outdoorar.ar.state.SceneViewportInteractions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import androidx.compose.material3.Surface as ComposeSurface

@Composable
fun OutdoorArScreen(viewModel: OutdoorArViewModel = remember { OutdoorArViewModel() }) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { granted ->
            hasCameraPermission = granted
        }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionGate(
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
        )
    } else {
        OutdoorArViewport(viewModel = viewModel)
    }
}

@Composable
private fun OutdoorArViewport(viewModel: OutdoorArViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    val engineState by viewModel.engineState.collectAsState()
    val pendingArchive by viewModel.pendingArchive.collectAsState()
    val captureNote by viewModel.captureNote.collectAsState()
    val stateRef = viewModel.stateRef
    val dispatch: (ArEngineAction) -> Unit =
        remember(viewModel) {
            { action ->
                viewModel.dispatch(action) { before, dispatched, after ->
                    logPlacementDecisions(before = before, action = dispatched, after = after)
                }
            }
        }

    val rotationTracker =
        remember(context, viewModel) {
            GameRotationTracker(context).apply { setYawNudge(viewModel.yawNudge) }
        }
    val telemetryRecorder = remember { TelemetryRecorder() }
    val tokenStore = remember(context) { CaptureTokenStore(context) }
    val sceneRepository = remember(context) { SceneRepository(SceneRepository.defaultDir(context)) }
    val locationProvider = remember(context) { DeviceLocationProvider(context) }
    var uploadConfig by remember(tokenStore) { mutableStateOf(tokenStore.loadConfig()) }
    var landmarkCount by remember { mutableStateOf(0) }
    var showSettingsDialog by rememberSaveable { mutableStateOf(false) }
    var showScenesDialog by rememberSaveable { mutableStateOf(false) }
    var showAssetPickerDialog by rememberSaveable { mutableStateOf(false) }
    var currentGeoOrigin by remember { mutableStateOf<GeoOrigin?>(null) }

    val withPreciseLocation = rememberPreciseLocationGate(locationProvider)

    val arCoreController =
        remember(context, rotationTracker, telemetryRecorder) {
            ArCoreHybridController(
                context = context,
                rotationTracker = rotationTracker,
                telemetryRecorder = telemetryRecorder,
            )
        }

    val surveyor = rememberSceneSurveyor(context, locationProvider, rotationTracker, arCoreController)

    val orientationSample by rotationTracker.orientation.collectAsState()
    val telemetry by arCoreController.telemetry.collectAsState()

    val renderer =
        remember(rotationTracker, arCoreController, stateRef) {
            TransparentSphereRenderer(
                orientationProvider = {
                    val snapshot = stateRef.get()
                    if (snapshot.cameraOwner == CameraOwner.ARCORE) {
                        arCoreController.currentOrientation()
                    } else {
                        rotationTracker.orientation.value.alignedOrientation
                    }
                },
                arFrameProvider = { oesTextureId, width, height, rotation ->
                    arCoreController.updateFromGlThread(
                        oesTextureId = oesTextureId,
                        viewportWidth = width,
                        viewportHeight = height,
                        displayRotation = rotation,
                    )
                },
                displayRotationProvider = { currentSurfaceRotation(context) },
                onDisplayRotationChanged = { rotation ->
                    rotationTracker.updateDisplayRotation(rotation)
                },
                sceneSnapshotProvider = { stateRef.get().sceneEditor.toRenderSnapshot() },
            )
        }

    LaunchedEffect(engineState.opacity) {
        renderer.setOpacity(engineState.opacity)
    }

    LaunchedEffect(orientationSample.yawNudge) {
        viewModel.updateYawNudge(orientationSample.yawNudge)
    }

    LaunchedEffect(engineState.sceneEditor.activeScene) {
        val active = engineState.sceneEditor.activeScene ?: return@LaunchedEffect
        sceneRepository.save(active)
    }

    LaunchedEffect(telemetry.playbackFinishedLabel) {
        val finishedLabel = telemetry.playbackFinishedLabel ?: return@LaunchedEffect
        dispatch(ArEngineAction.ReplayFinished(finishedLabel))
    }

    LaunchedEffect(Unit) {
        arCoreController.checkAvailability()
        dispatch(ArEngineAction.ScenesLoaded(sceneRepository.listAll()))
        currentGeoOrigin = locationProvider.lastKnownGeoOrigin()
        runCatching { LandmarkManifest.loadFromAssets(context).landmarks.size }
            .onSuccess { count -> landmarkCount = count }
        restoreActiveSphereTexture(
            context = context,
            viewModel = viewModel,
            renderer = renderer,
            dispatch = dispatch,
        )
    }

    CollectGyroTelemetryEffect(
        context = context,
        orientationSample = orientationSample,
        active = engineState.isFieldCapturing && engineState.cameraOwner == CameraOwner.CAMERAX,
        telemetryRecorder = telemetryRecorder,
    )

    BindArLifecycleEffect(
        context = context,
        lifecycleOwner = lifecycleOwner,
        rotationTracker = rotationTracker,
        arCoreController = arCoreController,
        telemetryRecorder = telemetryRecorder,
        surveyor = surveyor,
        dispatch = dispatch,
    )

    RunSceneSurveyEffect(
        request = engineState.sceneEditor.survey,
        surveyor = surveyor,
        rotationTracker = rotationTracker,
        dispatch = dispatch,
    )

    SyncArSessionEffect(
        sessionMode = engineState.sessionMode,
        isLifecycleResumed = engineState.isLifecycleResumed,
        renderer = renderer,
        arCoreController = arCoreController,
        dispatch = dispatch,
    )

    val pngPickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            coroutineScope.launch {
                SphereTextureLoader.loadFromDocumentUri(context, uri)
                    .onSuccess { loaded ->
                        viewModel.setCustomTextureUri(uri.toString())
                        renderer.queueTextureBitmap(loaded.bitmap)
                        dispatch(ArEngineAction.TextureLoaded(label = loaded.displayName, isCustom = true))
                    }
                    .onFailure { exc ->
                        dispatch(ArEngineAction.TextureLoadFailed(exc.message ?: "Failed to decode selected PNG"))
                    }
            }
        }

    val replayPickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                dispatch(ArEngineAction.StartReplayRequested(uri.toString()))
            }
        }

    val arCoreOwnsPose = engineState.cameraOwner == CameraOwner.ARCORE
    val displayedYaw = if (arCoreOwnsPose) telemetry.yaw else orientationSample.yaw
    val displayedPitch = if (arCoreOwnsPose) telemetry.pitch else orientationSample.pitch
    val trackingBadge =
        resolveTrackingBadge(
            state = engineState,
            sensorAvailable = orientationSample.sensorAvailable,
            telemetrySource = telemetry.source,
        )

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black),
    ) {
        CameraPreviewLayer(
            active = engineState.cameraOwner == CameraOwner.CAMERAX,
            modifier = Modifier.fillMaxSize(),
        )

        SphereOverlayLayer(
            renderer = renderer,
            modifier = Modifier.fillMaxSize(),
        )

        SceneViewportGestureLayer(
            stateRef = stateRef,
            renderer = renderer,
            rotationTracker = rotationTracker,
            dispatch = dispatch,
            modifier = Modifier.fillMaxSize(),
        )

        StatusHudCard(
            badge = trackingBadge,
            modeLabel = if (engineState.isHybridSelected) "ARCore Hybrid" else "3DoF Sphere",
            yaw = displayedYaw,
            pitch = displayedPitch,
            yawNudge = orientationSample.yawNudge,
            textureLabel = engineState.textureLabel,
            bannerMessage = engineState.bannerMessage,
            sceneStatus = ScenePlacementText.statusFor(engineState.sceneEditor),
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .fillMaxWidth(),
        )

        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            engineState.sceneEditor.selectedObject?.let { selected ->
                SelectedObjectInspectorCard(
                    placedObject = selected,
                    onUpdateObject = { updated ->
                        dispatch(ArEngineAction.UpdatePlacedObject(updated, System.currentTimeMillis()))
                    },
                    onDuplicate = {
                        dispatch(
                            ArEngineAction.DuplicateSelectedObject(PlacedObjectId.random(), System.currentTimeMillis()),
                        )
                    },
                    onDelete = { dispatch(ArEngineAction.DeleteSelectedObject(System.currentTimeMillis())) },
                    onClearSelection = { dispatch(ArEngineAction.SelectObject(null)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            ControlDeckCard(
                state = engineState,
                onSelectPure3DoF = { dispatch(ArEngineAction.SelectPure3DoF) },
                onSelectArCoreHybrid = { dispatch(ArEngineAction.SelectArCoreLive) },
                onOpacityChanged = { updated -> dispatch(ArEngineAction.SetOpacity(Opacity.clamped(updated))) },
                onLoadPngClick = { pngPickerLauncher.launch(arrayOf("image/png")) },
                onResetSampleClick = {
                    coroutineScope.launch {
                        SphereTextureLoader.loadBundledSample(context)
                            .onSuccess { loaded ->
                                viewModel.setCustomTextureUri(null)
                                renderer.queueTextureBitmap(loaded.bitmap)
                                dispatch(ArEngineAction.TextureLoaded(label = loaded.displayName, isCustom = false))
                            }
                    }
                },
                onResetYawClick = { rotationTracker.resetYawNudge() },
                onToggleRecordingClick = {
                    handleRecordingToggle(
                        state = engineState,
                        controller = arCoreController,
                        dispatch = dispatch,
                    )
                },
                onReplayMp4Click = { replayPickerLauncher.launch(arrayOf("video/mp4")) },
                onExitReplayClick = { dispatch(ArEngineAction.ExitReplayRequested) },
                onToggleCaptureClick = {
                    CaptureFlowActions.toggleCapture(
                        stopCtx =
                            CaptureStopContext(
                                context = context,
                                state = engineState,
                                yawNudge = orientationSample.yawNudge,
                                landmarkCount = landmarkCount,
                                arCoreController = arCoreController,
                                telemetryRecorder = telemetryRecorder,
                                coroutineScope = coroutineScope,
                            ),
                        onArchiveReady = { archive ->
                            viewModel.setCaptureNote("")
                            viewModel.setPendingArchive(archive)
                        },
                        dispatch = dispatch,
                    )
                },
                onOpenSettingsClick = { showSettingsDialog = true },
                onOpenScenesClick = {
                    currentGeoOrigin = locationProvider.lastKnownGeoOrigin()
                    dispatch(ArEngineAction.ScenesLoaded(sceneRepository.listAll()))
                    showScenesDialog = true
                },
                onAddObjectClick = {
                    if (engineState.sceneEditor.activeScene == null) {
                        showScenesDialog = true
                    } else {
                        showAssetPickerDialog = true
                    }
                },
                onToggleAlignSceneClick = {
                    SceneViewportInteractions.toggleAlignTool(engineState.sceneEditor.activeTool, dispatch)
                },
                spotActions =
                    SceneSpotActions(
                        onMove = { direction ->
                            SceneViewportInteractions.moveScene(direction, renderer.viewportCamera, dispatch)
                        },
                        onLocateAgain = { withPreciseLocation { dispatch(ArEngineAction.LocateScene) } },
                        onSaveSpot = { withPreciseLocation { dispatch(ArEngineAction.SaveSceneSpot) } },
                    ),
                onToggleDeckClick = { dispatch(ArEngineAction.ToggleControlDeck) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    SceneEditorModalHost(
        dialogState =
            SceneDialogState(
                showScenesDialog = showScenesDialog,
                showAssetPickerDialog = showAssetPickerDialog,
                currentGeoOrigin = currentGeoOrigin,
            ),
        editorState = engineState.sceneEditor,
        sceneRepository = sceneRepository,
        withPreciseLocation = withPreciseLocation,
        onDismissScenes = { showScenesDialog = false },
        onDismissAssetPicker = { showAssetPickerDialog = false },
        dispatch = dispatch,
    )

    CaptureModalHost(
        readyCapture = engineState.capturePhase as? CapturePhase.Ready,
        showSettingsDialog = showSettingsDialog,
        uploadConfig = uploadConfig,
        captureNote = captureNote,
        onNoteChanged = { viewModel.setCaptureNote(it) },
        onShareClick = {
            val archive = pendingArchive ?: return@CaptureModalHost
            CaptureFlowActions.shareArchive(
                context = context,
                archive = archive,
                note = captureNote,
                coroutineScope = coroutineScope,
                onArchiveUpdated = { viewModel.setPendingArchive(it) },
                dispatch = dispatch,
            )
        },
        onUploadGitHubClick = {
            val archive = pendingArchive ?: return@CaptureModalHost
            CaptureFlowActions.uploadArchiveToGitHub(
                context = context,
                archive = archive,
                note = captureNote,
                uploadConfig = uploadConfig,
                coroutineScope = coroutineScope,
                onArchiveUpdated = { viewModel.setPendingArchive(it) },
                dispatch = dispatch,
            )
        },
        onOpenSettingsClick = { showSettingsDialog = true },
        onDismissCapture = {
            viewModel.setPendingArchive(null)
            dispatch(ArEngineAction.DismissCaptureSheet)
        },
        onSaveSettings = { repoSlug, pat ->
            tokenStore.saveConfig(repoSlug = repoSlug, pat = pat)
            uploadConfig = tokenStore.loadConfig()
            showSettingsDialog = false
        },
        onClearPat = {
            tokenStore.clearPat()
            uploadConfig = tokenStore.loadConfig()
        },
        onDismissSettings = { showSettingsDialog = false },
    )
}

private suspend fun restoreActiveSphereTexture(
    context: Context,
    viewModel: OutdoorArViewModel,
    renderer: TransparentSphereRenderer,
    dispatch: (ArEngineAction) -> Unit,
) {
    val customUri = viewModel.customTextureUriString
    if (customUri != null) {
        val loaded = SphereTextureLoader.loadFromDocumentUri(context, Uri.parse(customUri)).getOrNull()
        if (loaded != null) {
            renderer.queueTextureBitmap(loaded.bitmap)
            val current = viewModel.stateRef.get()
            if (current.textureLabel != loaded.displayName || !current.isCustomTexture) {
                dispatch(ArEngineAction.TextureLoaded(label = loaded.displayName, isCustom = true))
            }
            return
        }
        viewModel.setCustomTextureUri(null)
    }
    SphereTextureLoader.loadBundledSample(context)
        .onSuccess { loaded ->
            renderer.queueTextureBitmap(loaded.bitmap)
            val current = viewModel.stateRef.get()
            if (current.textureLabel != loaded.displayName || current.isCustomTexture) {
                dispatch(ArEngineAction.TextureLoaded(label = loaded.displayName, isCustom = false))
            }
        }
        .onFailure { exc ->
            dispatch(ArEngineAction.TextureLoadFailed(exc.message ?: "Unable to load sample 360 overlay"))
        }
}

@Composable
private fun CollectGyroTelemetryEffect(
    context: Context,
    orientationSample: OrientationSample,
    active: Boolean,
    telemetryRecorder: TelemetryRecorder,
) {
    var startNanos by remember { mutableStateOf(0L) }
    var lastSampleNanos by remember { mutableStateOf(0L) }

    LaunchedEffect(orientationSample.timestampNanos, active) {
        if (!active) {
            startNanos = 0L
            lastSampleNanos = 0L
            return@LaunchedEffect
        }
        val nowNs = orientationSample.timestampNanos
        if (nowNs <= 0L) return@LaunchedEffect
        if (startNanos == 0L || nowNs < startNanos) {
            startNanos = nowNs
        }
        val dtMs =
            if (lastSampleNanos > 0L && nowNs > lastSampleNanos) {
                ((nowNs - lastSampleNanos) / 1_000_000f).coerceIn(1f, 250f)
            } else {
                16.67f
            }
        lastSampleNanos = nowNs
        val elapsed =
            Seconds.clamped(
                value = (nowNs - startNanos) / 1_000_000_000f,
                min = 0.0001f,
                max = 3600f,
            )
        telemetryRecorder.record(
            CaptureFrameSample(
                elapsedSeconds = elapsed,
                timestampNanos = nowNs,
                sessionModeName = "pure_3dof",
                trackingLabel = "GYRO_3DOF",
                yaw = orientationSample.yaw,
                pitch = orientationSample.pitch,
                frameDeltaMs = dtMs,
                rawImuOrientation = orientationSample.rawAlignedOrientation,
                arCoreOrientation = orientationSample.alignedOrientation,
                displayRotation = DisplayRotation.fromSurfaceRotation(currentSurfaceRotation(context)),
                yawNudge = orientationSample.yawNudge,
            ),
        )
    }
}

private fun handleRecordingToggle(
    state: ArEngineState,
    controller: ArCoreHybridController,
    dispatch: (ArEngineAction) -> Unit,
) {
    if (state.isRecording) {
        controller.stopRecording()
            .onSuccess { saved -> dispatch(ArEngineAction.RecordingStopped(saved?.name)) }
            .onFailure { exc -> dispatch(ArEngineAction.RecordingFailed(exc.message ?: "Unable to stop recording")) }
    } else {
        controller.startRecording()
            .onSuccess { name -> dispatch(ArEngineAction.RecordingStarted(name)) }
            .onFailure { exc -> dispatch(ArEngineAction.RecordingFailed(exc.message ?: "Unable to start recording")) }
    }
}

@Composable
private fun BindArLifecycleEffect(
    context: Context,
    lifecycleOwner: LifecycleOwner,
    rotationTracker: GameRotationTracker,
    arCoreController: ArCoreHybridController,
    telemetryRecorder: TelemetryRecorder,
    surveyor: SceneSurveyor,
    dispatch: (ArEngineAction) -> Unit,
) {
    DisposableEffect(lifecycleOwner, rotationTracker, arCoreController, telemetryRecorder, surveyor) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> {
                        rotationTracker.start(currentSurfaceRotation(context))
                        dispatch(ArEngineAction.LifecycleResumed)
                    }
                    Lifecycle.Event.ON_PAUSE -> {
                        surveyor.stop()
                        telemetryRecorder.reset()
                        arCoreController.pauseSession()
                        rotationTracker.stop()
                        dispatch(ArEngineAction.LifecyclePaused)
                    }
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            rotationTracker.start(currentSurfaceRotation(context))
            dispatch(ArEngineAction.LifecycleResumed)
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            surveyor.stop()
            arCoreController.close()
            rotationTracker.stop()
        }
    }

    DisposableEffect(context, rotationTracker) {
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val listener =
            object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) = Unit

                override fun onDisplayRemoved(displayId: Int) = Unit

                override fun onDisplayChanged(displayId: Int) {
                    rotationTracker.updateDisplayRotation(currentSurfaceRotation(context))
                }
            }
        displayManager?.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        onDispose {
            displayManager?.unregisterDisplayListener(listener)
        }
    }
}

@Composable
private fun SyncArSessionEffect(
    sessionMode: ArSessionMode,
    isLifecycleResumed: Boolean,
    renderer: TransparentSphereRenderer,
    arCoreController: ArCoreHybridController,
    dispatch: (ArEngineAction) -> Unit,
) {
    val acquisitionKey = sessionAcquisitionKey(sessionMode)

    LaunchedEffect(acquisitionKey, isLifecycleResumed) {
        if (!isLifecycleResumed || sessionMode is ArSessionMode.Pure3DoF) {
            renderer.setArBackgroundEnabled(false)
            arCoreController.pauseSession()
            return@LaunchedEffect
        }

        runArCoreAcquisition(
            sessionMode = sessionMode,
            renderer = renderer,
            arCoreController = arCoreController,
            dispatch = dispatch,
        )
    }
}

private fun sessionAcquisitionKey(sessionMode: ArSessionMode): String =
    when (sessionMode) {
        is ArSessionMode.Pure3DoF -> "pure3dof"
        is ArSessionMode.ArCoreLive ->
            when (sessionMode.hardware) {
                is ArCoreHardwarePhase.Acquiring -> "arcore_live:acquire"
                is ArCoreHardwarePhase.Active -> "arcore_live:active"
                is ArCoreHardwarePhase.FallbackToCameraX -> "arcore_live:fallback"
            }
        is ArSessionMode.ArCoreReplay ->
            when (sessionMode.playback) {
                is PlaybackPhase.Starting -> "arcore_replay:start:${sessionMode.datasetUri}"
                is PlaybackPhase.Playing,
                is PlaybackPhase.Finished,
                -> "arcore_replay:running:${sessionMode.datasetUri}"
            }
    }

private suspend fun runArCoreAcquisition(
    sessionMode: ArSessionMode,
    renderer: TransparentSphereRenderer,
    arCoreController: ArCoreHybridController,
    dispatch: (ArEngineAction) -> Unit,
) {
    when (sessionMode) {
        is ArSessionMode.ArCoreLive ->
            if (sessionMode.hardware is ArCoreHardwarePhase.Acquiring) {
                // CameraOwner is NONE during Acquiring; wait briefly for CameraX unbind before ARCore opens camera.
                delay(CAMERA_HANDOFF_DELAY_MS)
                arCoreController.resetFilter()
                arCoreController.resumeLiveSession()
                    .onSuccess {
                        renderer.setArBackgroundEnabled(true)
                        dispatch(ArEngineAction.ArCoreSessionResumed)
                    }
                    .onFailure { exc ->
                        renderer.setArBackgroundEnabled(false)
                        dispatch(
                            ArEngineAction.ArCoreSessionFailed(
                                exc.message ?: DeviceCapability.WALK_AROUND_AR.notice,
                            ),
                        )
                    }
            }
        is ArSessionMode.ArCoreReplay ->
            if (sessionMode.playback is PlaybackPhase.Starting) {
                delay(CAMERA_HANDOFF_DELAY_MS)
                arCoreController.startPlayback(Uri.parse(sessionMode.datasetUri))
                    .onSuccess { label ->
                        renderer.setArBackgroundEnabled(true)
                        dispatch(ArEngineAction.ReplayStarted(label))
                    }
                    .onFailure { exc ->
                        renderer.setArBackgroundEnabled(false)
                        dispatch(ArEngineAction.ReplayFailed(exc.message ?: "Replay failed"))
                    }
            }
        is ArSessionMode.Pure3DoF -> Unit
    }
}

private data class TrackingBadge(
    val label: String,
    val dotColor: Color,
)

private fun resolveTrackingBadge(
    state: ArEngineState,
    sensorAvailable: Boolean,
    telemetrySource: TrackingSource,
): TrackingBadge {
    val capturePhase = state.capturePhase
    if (capturePhase is CapturePhase.Capturing) {
        val suffix = if (capturePhase.includesArCoreMp4) "MP4 + IMU" else "3DoF IMU"
        return TrackingBadge("CAPTURE | $suffix", Color(0xFFEF5350))
    }
    if (capturePhase is CapturePhase.Packing) {
        return TrackingBadge("PACKING ZIP", Color(0xFFFFB74D))
    }
    return when (val mode = state.sessionMode) {
        is ArSessionMode.Pure3DoF ->
            if (sensorAvailable) {
                TrackingBadge("Gyro 3DoF", Color(0xFF56D8C2))
            } else {
                TrackingBadge("No Gyro Sensor", Color(0xFFFF7043))
            }
        is ArSessionMode.ArCoreLive ->
            when {
                mode.recording is RecordingPhase.Recording -> TrackingBadge("REC | ARCore", Color(0xFFEF5350))
                mode.hardware is ArCoreHardwarePhase.Active && telemetrySource == TrackingSource.ARCORE_TRACKING ->
                    TrackingBadge("ARCore Tracking", Color(0xFF66BB6A))
                else -> TrackingBadge("IMU Fallback", Color(0xFFFFB74D))
            }
        is ArSessionMode.ArCoreReplay ->
            when {
                mode.playback is PlaybackPhase.Finished -> TrackingBadge("REPLAY | Finished", Color(0xFF64B5F6))
                telemetrySource == TrackingSource.ARCORE_TRACKING ->
                    TrackingBadge("REPLAY | ARCore", Color(0xFF64B5F6))
                else -> TrackingBadge("REPLAY | Paused", Color(0xFFFFB74D))
            }
    }
}

@Composable
private fun StatusHudCard(
    badge: TrackingBadge,
    modeLabel: String,
    yaw: Degrees,
    pitch: Degrees,
    yawNudge: Degrees,
    textureLabel: String,
    bannerMessage: String?,
    sceneStatus: String?,
    modifier: Modifier = Modifier,
) {
    ComposeSurface(
        color = Color(0xB80B161C),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(badge.dotColor),
                    )
                    Text(
                        text = badge.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }

                Text(
                    text = "$modeLabel | $textureLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFB8CDD4),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text(
                text =
                    String.format(
                        Locale.US,
                        "Yaw %+6.1f deg  Pitch %+5.1f deg  Nudge %+5.1f deg",
                        yaw.value,
                        pitch.value,
                        yawNudge.value,
                    ),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = Color(0xFFE0F4F1),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.GIT_SHA})",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = Color(0xFF90B8C4),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (sceneStatus != null) {
                Text(
                    text = sceneStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                )
            }

            if (!bannerMessage.isNullOrBlank()) {
                Text(
                    text = bannerMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFFCC80),
                )
            }
        }
    }
}

@Composable
private fun ControlDeckCard(
    state: ArEngineState,
    onSelectPure3DoF: () -> Unit,
    onSelectArCoreHybrid: () -> Unit,
    onOpacityChanged: (Float) -> Unit,
    onLoadPngClick: () -> Unit,
    onResetSampleClick: () -> Unit,
    onResetYawClick: () -> Unit,
    onToggleRecordingClick: () -> Unit,
    onReplayMp4Click: () -> Unit,
    onExitReplayClick: () -> Unit,
    onToggleCaptureClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    onOpenScenesClick: () -> Unit,
    onAddObjectClick: () -> Unit,
    onToggleAlignSceneClick: () -> Unit,
    spotActions: SceneSpotActions,
    onToggleDeckClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val expanded = state.controlDeck == ControlDeckMode.EXPANDED
    ComposeSurface(
        color = Color(0xC80B161C),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (expanded) {
                ModeSwitcherRow(
                    isHybridSelected = state.isHybridSelected,
                    enabled = !state.isFieldCapturing && state.capturePhase !is CapturePhase.Packing,
                    onSelectPure3DoF = onSelectPure3DoF,
                    onSelectArCoreHybrid = onSelectArCoreHybrid,
                )

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Sphere Opacity (drag screen horizontally to nudge yaw)",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFB8CDD4),
                        )
                        Text(
                            text = "${state.opacity.percentInt()}%",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = Color.White,
                        )
                    }
                    Slider(
                        value = state.opacity.value,
                        onValueChange = onOpacityChanged,
                        valueRange = 0f..1f,
                        colors =
                            SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                            ),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onLoadPngClick,
                        modifier = Modifier.weight(1.2f),
                    ) {
                        Text(text = "Load 360 PNG", maxLines = 1)
                    }

                    if (state.isCustomTexture) {
                        OutlinedButton(
                            onClick = onResetSampleClick,
                            modifier = Modifier.weight(0.9f),
                        ) {
                            Text(text = "Sample", maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = onResetYawClick,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = "Reset Yaw", maxLines = 1)
                    }
                }
            }

            SceneActionsRow(
                sceneEditor = state.sceneEditor,
                deckExpanded = expanded,
                onOpenScenesClick = onOpenScenesClick,
                onAddObjectClick = onAddObjectClick,
                onToggleAlignSceneClick = onToggleAlignSceneClick,
                onToggleDeckClick = onToggleDeckClick,
            )

            SceneSpotControls(state = state, actions = spotActions)

            if (expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onToggleCaptureClick,
                        enabled = !state.isReplaying && state.capturePhase !is CapturePhase.Packing,
                        modifier = Modifier.weight(1.4f),
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor =
                                    if (state.isFieldCapturing) {
                                        Color(0xFFD32F2F)
                                    } else {
                                        Color(0xFF1B5E20)
                                    },
                                contentColor = Color.White,
                            ),
                    ) {
                        val captureLabel =
                            when (state.capturePhase) {
                                is CapturePhase.Capturing -> "Stop Capture"
                                is CapturePhase.Packing -> "Packing..."
                                else -> "Field Capture"
                            }
                        Text(text = captureLabel, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onOpenSettingsClick,
                        modifier = Modifier.weight(0.8f),
                    ) {
                        Text(text = "Settings", maxLines = 1)
                    }
                }

                if (state.isHybridSelected) {
                    HybridDatasetRow(
                        state = state,
                        onToggleRecordingClick = onToggleRecordingClick,
                        onReplayMp4Click = onReplayMp4Click,
                        onExitReplayClick = onExitReplayClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun SceneActionsRow(
    sceneEditor: SceneEditorState,
    deckExpanded: Boolean,
    onOpenScenesClick: () -> Unit,
    onAddObjectClick: () -> Unit,
    onToggleAlignSceneClick: () -> Unit,
    onToggleDeckClick: () -> Unit,
) {
    val activeScene = sceneEditor.activeScene
    val canEdit = sceneEditor.placement !is ScenePlacement.Locating
    val buttonPadding = PaddingValues(horizontal = 8.dp)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = onOpenScenesClick,
            contentPadding = buttonPadding,
            modifier = Modifier.weight(1.2f),
        ) {
            Text(
                text = if (activeScene != null) "Scenes (${activeScene.objects.size})" else "Scenes",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Button(
            onClick = onAddObjectClick,
            enabled = canEdit,
            contentPadding = buttonPadding,
            modifier = Modifier.weight(1.1f),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1565C0),
                    contentColor = Color.White,
                ),
        ) {
            Text(text = "+ Object", maxLines = 1)
        }

        if (activeScene != null) {
            val aligning = sceneEditor.activeTool is SceneTool.AlignOrigin
            OutlinedButton(
                onClick = onToggleAlignSceneClick,
                enabled = canEdit,
                contentPadding = buttonPadding,
                modifier = Modifier.weight(0.9f),
            ) {
                Text(text = if (aligning) "Lock" else "Align", maxLines = 1)
            }
        }

        OutlinedButton(
            onClick = onToggleDeckClick,
            contentPadding = buttonPadding,
            modifier = Modifier.weight(0.9f),
        ) {
            Text(text = if (deckExpanded) "Less" else "More", maxLines = 1)
        }
    }
}

@Composable
private fun ModeSwitcherRow(
    isHybridSelected: Boolean,
    enabled: Boolean,
    onSelectPure3DoF: () -> Unit,
    onSelectArCoreHybrid: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ModeButton(
            label = "3DoF Sphere",
            selected = !isHybridSelected,
            enabled = enabled,
            onClick = onSelectPure3DoF,
            modifier = Modifier.weight(1f),
        )
        ModeButton(
            label = "ARCore Hybrid",
            selected = isHybridSelected,
            enabled = enabled,
            onClick = onSelectArCoreHybrid,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ModeButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF1D313B),
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else Color(0xFFD0E3EA),
            ),
    ) {
        Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HybridDatasetRow(
    state: ArEngineState,
    onToggleRecordingClick: () -> Unit,
    onReplayMp4Click: () -> Unit,
    onExitReplayClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            onClick = onToggleRecordingClick,
            enabled = state.canRecord || state.isRecording,
            modifier = Modifier.weight(1f),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = if (state.isRecording) Color(0xFFD32F2F) else Color(0xFF1D313B),
                    contentColor = Color.White,
                ),
        ) {
            Text(text = if (state.isRecording) "Stop Rec" else "Rec", maxLines = 1)
        }

        if (state.isReplaying) {
            OutlinedButton(
                onClick = onExitReplayClick,
                modifier = Modifier.weight(1f),
            ) {
                Text(text = "Exit Replay", maxLines = 1)
            }
        } else {
            OutlinedButton(
                onClick = onReplayMp4Click,
                enabled = !state.isRecording,
                modifier = Modifier.weight(1f),
            ) {
                Text(text = "Replay MP4", maxLines = 1)
            }
        }
    }
}

@Composable
private fun CameraPermissionGate(onRequestPermission: () -> Unit) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Camera Access Required",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text =
                    "Outdoor AR PoC composites a transparent 360-degree sphere over the live rear camera " +
                        "entirely on device. No camera frames leave your phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFB8CDD4),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = onRequestPermission) {
                Text(text = "Grant Camera Permission")
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun currentSurfaceRotation(context: Context): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        context.display?.rotation ?: Surface.ROTATION_0
    } else {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager.defaultDisplay?.rotation ?: Surface.ROTATION_0
    }

private const val CAMERA_HANDOFF_DELAY_MS = 120L
