package com.dewijones.outdoorar.ui

import android.opengl.GLSurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dewijones.outdoorar.ar.sphere.TransparentSphereRenderer

@Composable
fun SphereOverlayLayer(
    renderer: TransparentSphereRenderer,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val glSurfaceView =
        remember(context, renderer) {
            GLSurfaceView(context).apply {
                TransparentSphereRenderer.configureTranslucentSurface(this, renderer)
            }
        }

    DisposableEffect(lifecycleOwner, glSurfaceView, renderer) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> glSurfaceView.onResume()
                    Lifecycle.Event.ON_PAUSE -> glSurfaceView.onPause()
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            glSurfaceView.onResume()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glSurfaceView.queueEvent { renderer.releaseOnGlThread() }
            glSurfaceView.onPause()
        }
    }

    AndroidView(
        factory = { glSurfaceView },
        modifier = modifier,
    )
}
