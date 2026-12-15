package com.dewijones.outdoorar.ui

import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun CameraPreviewLayer(
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    val previewView =
        remember(context) {
            PreviewView(context).apply {
                // COMPATIBLE (TextureView) allows the translucent GLSurfaceView media overlay to alpha-blend cleanly.
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
        }

    DisposableEffect(context) {
        val future = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { provider -> cameraProvider = provider }
                    .onFailure { exc -> Log.w(TAG, "Failed to obtain CameraX provider", exc) }
            },
            executor,
        )

        onDispose {
            runCatching { cameraProvider?.unbindAll() }
        }
    }

    LaunchedEffect(active, cameraProvider, lifecycleOwner) {
        val provider = cameraProvider ?: return@LaunchedEffect
        provider.unbindAll()
        if (!active) return@LaunchedEffect

        val preview =
            Preview.Builder().build().apply {
                surfaceProvider = previewView.surfaceProvider
            }
        runCatching {
            provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
            )
        }.onFailure { exc ->
            Log.w(TAG, "Failed to bind CameraX rear preview", exc)
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier,
    )
}

private const val TAG = "CameraPreviewLayer"
