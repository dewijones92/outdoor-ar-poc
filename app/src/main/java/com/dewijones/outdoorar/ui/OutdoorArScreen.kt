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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dewijones.outdoorar.ar.arcore.ArCoreHybridController
import com.dewijones.outdoorar.ar.math.TrackingSource
import com.dewijones.outdoorar.ar.sensor.GameRotationTracker
import com.dewijones.outdoorar.ar.sphere.TransparentSphereRenderer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt
import androidx.compose.material3.Surface as ComposeSurface

@Composable
fun OutdoorArScreen() {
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
        OutdoorArViewport()
    }
}

@Composable
private fun OutdoorArViewport() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    var mode by remember { mutableStateOf(ArViewMode.SPHERE_3DOF) }
    val activeModeRef = remember { AtomicReference(ArViewMode.SPHERE_3DOF) }
    var arCoreFallbackToCameraX by remember { mutableStateOf(false) }
    var opacity by remember { mutableFloatStateOf(0.85f) }
    var textureLabel by remember { mutableStateOf("Garden Sample 360") }
    var isCustomTexture by remember { mutableStateOf(false) }
    var bannerMessage by remember { mutableStateOf<String?>(null) }
    var isLifecycleResumed by remember { mutableStateOf(false) }

    val rotationTracker = remember(context) { GameRotationTracker(context) }
    val arCoreController =
        remember(context, rotationTracker) {
            ArCoreHybridController(context = context, rotationTracker = rotationTracker)
        }

    val orientationSample by rotationTracker.orientation.collectAsState()
    val hybridState by arCoreController.state.collectAsState()

    val renderer =
        remember(rotationTracker, arCoreController, activeModeRef) {
            TransparentSphereRenderer(
                orientationProvider = {
                    if (activeModeRef.get() == ArViewMode.ARCORE_HYBRID && arCoreController.state.value.sessionActive) {
                        arCoreController.currentOrientation()
                    } else {
                        rotationTracker.orientation.value.worldFromCamera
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
            )
        }

    LaunchedEffect(opacity) {
        renderer.setOpacity(opacity)
    }

    LaunchedEffect(Unit) {
        arCoreController.checkAvailability()
        SphereTextureLoader.loadBundledSample(context)
            .onSuccess { loaded ->
                renderer.queueTextureBitmap(loaded.bitmap)
                textureLabel = loaded.displayName
                isCustomTexture = false
            }
            .onFailure { exc ->
                bannerMessage = exc.message ?: "Unable to load sample 360 overlay"
            }
    }

    BindArLifecycleEffect(
        context = context,
        lifecycleOwner = lifecycleOwner,
        rotationTracker = rotationTracker,
        arCoreController = arCoreController,
        onResumedChanged = { resumed -> isLifecycleResumed = resumed },
    )

    SyncArModeEffect(
        mode = mode,
        isLifecycleResumed = isLifecycleResumed,
        activeModeRef = activeModeRef,
        renderer = renderer,
        arCoreController = arCoreController,
        onFallbackChanged = { fallback -> arCoreFallbackToCameraX = fallback },
        onBannerChanged = { message -> bannerMessage = message },
    )

    val pngPickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            coroutineScope.launch {
                SphereTextureLoader.loadFromDocumentUri(context, uri)
                    .onSuccess { loaded ->
                        renderer.queueTextureBitmap(loaded.bitmap)
                        textureLabel = loaded.displayName
                        isCustomTexture = true
                        bannerMessage = null
                    }
                    .onFailure { exc ->
                        bannerMessage = exc.message ?: "Failed to decode selected PNG"
                    }
            }
        }

    var pendingReplayUri by remember { mutableStateOf<Uri?>(null) }
    val replayPickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                mode = ArViewMode.ARCORE_HYBRID
                pendingReplayUri = uri
            }
        }

    LaunchReplayEffect(
        pendingReplayUri = pendingReplayUri,
        isLifecycleResumed = isLifecycleResumed,
        renderer = renderer,
        arCoreController = arCoreController,
        onConsumed = { pendingReplayUri = null },
        onFallbackChanged = { fallback -> arCoreFallbackToCameraX = fallback },
        onBannerChanged = { message -> bannerMessage = message },
    )

    val useCameraX = mode == ArViewMode.SPHERE_3DOF || arCoreFallbackToCameraX
    val isArCoreActive = mode == ArViewMode.ARCORE_HYBRID && hybridState.sessionActive
    val displayedYaw = if (isArCoreActive) hybridState.yawDegrees else orientationSample.yawDegrees
    val displayedPitch = if (isArCoreActive) hybridState.pitchDegrees else orientationSample.pitchDegrees
    val trackingBadge =
        resolveTrackingBadge(
            mode = mode,
            sensorAvailable = orientationSample.sensorAvailable,
            hybridSessionActive = hybridState.sessionActive,
            hybridSource = hybridState.source,
            isRecording = hybridState.isRecording,
            isReplaying = hybridState.isReplaying,
        )

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(rotationTracker) {
                    detectHorizontalDragGestures { _, dragAmount ->
                        rotationTracker.addYawNudge(dragAmount * YAW_NUDGE_DEGREES_PER_PIXEL)
                    }
                },
    ) {
        CameraPreviewLayer(
            active = useCameraX && isLifecycleResumed,
            modifier = Modifier.fillMaxSize(),
        )

        SphereOverlayLayer(
            renderer = renderer,
            modifier = Modifier.fillMaxSize(),
        )

        StatusHudCard(
            badge = trackingBadge,
            mode = mode,
            yawDegrees = displayedYaw,
            pitchDegrees = displayedPitch,
            yawNudgeDegrees = orientationSample.yawNudgeDegrees,
            textureLabel = textureLabel,
            bannerMessage = bannerMessage ?: hybridState.datasetLabel?.let { hybridState.statusDetail },
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .fillMaxWidth(),
        )

        ControlDeckCard(
            selectedMode = mode,
            opacity = opacity,
            isCustomTexture = isCustomTexture,
            isRecording = hybridState.isRecording,
            isReplaying = hybridState.isReplaying,
            canRecord = isArCoreActive && !hybridState.isReplaying,
            onModeSelected = { selected -> mode = selected },
            onOpacityChanged = { updated -> opacity = updated },
            onLoadPngClick = { pngPickerLauncher.launch(arrayOf("image/png")) },
            onResetSampleClick = {
                coroutineScope.launch {
                    SphereTextureLoader.loadBundledSample(context)
                        .onSuccess { loaded ->
                            renderer.queueTextureBitmap(loaded.bitmap)
                            textureLabel = loaded.displayName
                            isCustomTexture = false
                            bannerMessage = null
                        }
                }
            },
            onResetYawClick = { rotationTracker.resetYawNudge() },
            onToggleRecordingClick = {
                bannerMessage = toggleArCoreRecording(arCoreController, hybridState.isRecording)
            },
            onReplayMp4Click = { replayPickerLauncher.launch(arrayOf("video/mp4")) },
            onExitReplayClick = {
                val resumedLive = arCoreController.exitPlayback()
                renderer.setArBackgroundEnabled(resumedLive)
                arCoreFallbackToCameraX = !resumedLive
                bannerMessage =
                    if (resumedLive) {
                        "Returned to live ARCore camera"
                    } else {
                        arCoreController.state.value.statusDetail
                    }
            },
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .fillMaxWidth(),
        )
    }
}

@Composable
private fun BindArLifecycleEffect(
    context: Context,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    rotationTracker: GameRotationTracker,
    arCoreController: ArCoreHybridController,
    onResumedChanged: (Boolean) -> Unit,
) {
    DisposableEffect(lifecycleOwner, rotationTracker, arCoreController) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> {
                        onResumedChanged(true)
                        rotationTracker.start(currentSurfaceRotation(context))
                    }
                    Lifecycle.Event.ON_PAUSE -> {
                        onResumedChanged(false)
                        arCoreController.pauseSession()
                        rotationTracker.stop()
                    }
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            onResumedChanged(true)
            rotationTracker.start(currentSurfaceRotation(context))
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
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
private fun LaunchReplayEffect(
    pendingReplayUri: Uri?,
    isLifecycleResumed: Boolean,
    renderer: TransparentSphereRenderer,
    arCoreController: ArCoreHybridController,
    onConsumed: () -> Unit,
    onFallbackChanged: (Boolean) -> Unit,
    onBannerChanged: (String?) -> Unit,
) {
    LaunchedEffect(pendingReplayUri, isLifecycleResumed) {
        val uri = pendingReplayUri ?: return@LaunchedEffect
        if (!isLifecycleResumed) return@LaunchedEffect
        onConsumed()
        onFallbackChanged(false)
        delay(CAMERA_HANDOFF_DELAY_MS)
        val started = arCoreController.startPlayback(uri)
        renderer.setArBackgroundEnabled(started)
        onFallbackChanged(!started)
        onBannerChanged(arCoreController.state.value.statusDetail)
    }
}

@Composable
private fun SyncArModeEffect(
    mode: ArViewMode,
    isLifecycleResumed: Boolean,
    activeModeRef: AtomicReference<ArViewMode>,
    renderer: TransparentSphereRenderer,
    arCoreController: ArCoreHybridController,
    onFallbackChanged: (Boolean) -> Unit,
    onBannerChanged: (String?) -> Unit,
) {
    LaunchedEffect(mode, isLifecycleResumed) {
        activeModeRef.set(mode)
        if (!isLifecycleResumed) {
            renderer.setArBackgroundEnabled(false)
            arCoreController.pauseSession()
            onFallbackChanged(false)
            return@LaunchedEffect
        }

        if (mode == ArViewMode.ARCORE_HYBRID) {
            onFallbackChanged(false)
            // Allow CameraX unbind to release the rear camera before ARCore acquires it.
            delay(CAMERA_HANDOFF_DELAY_MS)
            arCoreController.resetFilter()
            val resumed = arCoreController.resumeSession()
            renderer.setArBackgroundEnabled(resumed)
            onFallbackChanged(!resumed)
            onBannerChanged(if (resumed) null else arCoreController.state.value.statusDetail)
        } else {
            renderer.setArBackgroundEnabled(false)
            arCoreController.pauseSession()
            onFallbackChanged(false)
            onBannerChanged(null)
        }
    }
}

private fun toggleArCoreRecording(
    controller: ArCoreHybridController,
    currentlyRecording: Boolean,
): String =
    if (currentlyRecording) {
        controller.stopRecording()
            .fold(
                onSuccess = { saved ->
                    if (saved != null) "Saved dataset $saved" else "Recording stopped"
                },
                onFailure = { exc -> exc.message ?: "Unable to stop recording" },
            )
    } else {
        controller.startRecording()
            .fold(
                onSuccess = { name -> "Recording $name" },
                onFailure = { exc -> exc.message ?: "Unable to start recording" },
            )
    }

private data class TrackingBadge(
    val label: String,
    val dotColor: Color,
)

private fun resolveTrackingBadge(
    mode: ArViewMode,
    sensorAvailable: Boolean,
    hybridSessionActive: Boolean,
    hybridSource: TrackingSource,
    isRecording: Boolean,
    isReplaying: Boolean,
): TrackingBadge =
    when {
        mode == ArViewMode.SPHERE_3DOF && sensorAvailable -> TrackingBadge("Gyro 3DoF", Color(0xFF56D8C2))
        mode == ArViewMode.SPHERE_3DOF -> TrackingBadge("No Gyro Sensor", Color(0xFFFF7043))
        isRecording -> TrackingBadge("REC | ARCore", Color(0xFFEF5350))
        isReplaying && hybridSource == TrackingSource.ARCORE_TRACKING ->
            TrackingBadge("REPLAY | ARCore", Color(0xFF64B5F6))
        isReplaying -> TrackingBadge("REPLAY | IMU Fallback", Color(0xFFFFB74D))
        hybridSessionActive && hybridSource == TrackingSource.ARCORE_TRACKING ->
            TrackingBadge("ARCore Tracking", Color(0xFF66BB6A))
        else -> TrackingBadge("IMU Fallback", Color(0xFFFFB74D))
    }

@Composable
private fun StatusHudCard(
    badge: TrackingBadge,
    mode: ArViewMode,
    yawDegrees: Float,
    pitchDegrees: Float,
    yawNudgeDegrees: Float,
    textureLabel: String,
    bannerMessage: String?,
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
                    text = "${mode.label} | $textureLabel",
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
                        "Yaw %+6.1f deg   Pitch %+5.1f deg   Nudge %+5.1f deg",
                        yawDegrees,
                        pitchDegrees,
                        yawNudgeDegrees,
                    ),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = Color(0xFFE0F4F1),
            )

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
    selectedMode: ArViewMode,
    opacity: Float,
    isCustomTexture: Boolean,
    isRecording: Boolean,
    isReplaying: Boolean,
    canRecord: Boolean,
    onModeSelected: (ArViewMode) -> Unit,
    onOpacityChanged: (Float) -> Unit,
    onLoadPngClick: () -> Unit,
    onResetSampleClick: () -> Unit,
    onResetYawClick: () -> Unit,
    onToggleRecordingClick: () -> Unit,
    onReplayMp4Click: () -> Unit,
    onExitReplayClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ComposeSurface(
        color = Color(0xC80B161C),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ArViewMode.entries.forEach { modeOption ->
                    val isSelected = modeOption == selectedMode
                    Button(
                        onClick = { onModeSelected(modeOption) },
                        modifier = Modifier.weight(1f),
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor =
                                    if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        Color(0xFF1D313B)
                                    },
                                contentColor =
                                    if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        Color(0xFFD0E3EA)
                                    },
                            ),
                    ) {
                        Text(
                            text = modeOption.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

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
                        text = "${(opacity * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = Color.White,
                    )
                }
                Slider(
                    value = opacity,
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

                if (isCustomTexture) {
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

            if (selectedMode == ArViewMode.ARCORE_HYBRID) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onToggleRecordingClick,
                        enabled = canRecord || isRecording,
                        modifier = Modifier.weight(1f),
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = if (isRecording) Color(0xFFD32F2F) else Color(0xFF1D313B),
                                contentColor = Color.White,
                            ),
                    ) {
                        Text(text = if (isRecording) "Stop Rec" else "Rec", maxLines = 1)
                    }

                    if (isReplaying) {
                        OutlinedButton(
                            onClick = onExitReplayClick,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(text = "Exit Replay", maxLines = 1)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onReplayMp4Click,
                            enabled = !isRecording,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(text = "Replay MP4", maxLines = 1)
                        }
                    }
                }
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

private const val YAW_NUDGE_DEGREES_PER_PIXEL = 0.18f
private const val CAMERA_HANDOFF_DELAY_MS = 120L
