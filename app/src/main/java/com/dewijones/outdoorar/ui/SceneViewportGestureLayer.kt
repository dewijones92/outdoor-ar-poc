package com.dewijones.outdoorar.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import com.dewijones.outdoorar.ar.math.ViewportPoint
import com.dewijones.outdoorar.ar.math.ViewportRays
import com.dewijones.outdoorar.ar.scene.mesh.SceneObjectDrag
import com.dewijones.outdoorar.ar.sensor.GameRotationTracker
import com.dewijones.outdoorar.ar.sphere.TransparentSphereRenderer
import com.dewijones.outdoorar.ar.state.ArEngineAction
import com.dewijones.outdoorar.ar.state.ArEngineState
import com.dewijones.outdoorar.ar.state.SceneViewportInteractions
import java.util.concurrent.atomic.AtomicReference

@Composable
fun SceneViewportGestureLayer(
    stateRef: AtomicReference<ArEngineState>,
    renderer: TransparentSphereRenderer,
    rotationTracker: GameRotationTracker,
    dispatch: (ArEngineAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .pointerInput(stateRef, renderer, rotationTracker, dispatch) {
                    detectSceneDragGestures(
                        onGrab = { position ->
                            raysThrough(renderer, position)?.let { rays ->
                                SceneViewportInteractions.grabObject(stateRef.get().sceneEditor, rays)
                            }
                        },
                        onObjectDragStart = { drag -> dispatch(ArEngineAction.SelectObject(drag.objectId)) },
                        onObjectDrag = { drag, position ->
                            raysThrough(renderer, position)?.let { rays ->
                                SceneViewportInteractions.handleObjectDrag(
                                    editor = stateRef.get().sceneEditor,
                                    drag = drag,
                                    rays = rays,
                                    nowEpochMs = System.currentTimeMillis(),
                                    dispatch = dispatch,
                                )
                            } ?: drag
                        },
                        onHorizontalDrag = { dragAmount ->
                            SceneViewportInteractions.handleHorizontalDrag(
                                dragAmountPx = dragAmount,
                                degreesPerPixel = SceneViewportInteractions.YAW_NUDGE_DEGREES_PER_PIXEL,
                                activeTool = stateRef.get().sceneEditor.activeTool,
                                nowEpochMs = System.currentTimeMillis(),
                                onYawNudge = { rotationTracker.addYawNudge(it) },
                                dispatch = dispatch,
                            )
                        },
                    )
                }
                .pointerInput(stateRef, renderer, dispatch) {
                    detectTapGestures { position ->
                        val rays = raysThrough(renderer, position) ?: return@detectTapGestures
                        SceneViewportInteractions.handleViewportTap(
                            editor = stateRef.get().sceneEditor,
                            rays = rays,
                            nowEpochMs = System.currentTimeMillis(),
                            dispatch = dispatch,
                        )
                    }
                },
    )
}

private fun PointerInputScope.raysThrough(
    renderer: TransparentSphereRenderer,
    position: Offset,
): ViewportRays? =
    renderer.viewportCamera?.raysThrough(
        ViewportPoint(
            xPx = position.x,
            yPx = position.y,
            widthPx = size.width,
            heightPx = size.height,
        ),
    )

private suspend fun PointerInputScope.detectSceneDragGestures(
    onGrab: (Offset) -> SceneObjectDrag?,
    onObjectDragStart: (SceneObjectDrag) -> Unit,
    onObjectDrag: (SceneObjectDrag, Offset) -> SceneObjectDrag,
    onHorizontalDrag: (Float) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val grabbed = onGrab(down.position)
        if (grabbed != null) {
            trackObjectDrag(down.id, grabbed, onObjectDragStart, onObjectDrag)
        } else {
            trackHorizontalDrag(down.id, onHorizontalDrag)
        }
    }
}

private suspend fun AwaitPointerEventScope.trackObjectDrag(
    pointerId: PointerId,
    grabbed: SceneObjectDrag,
    onObjectDragStart: (SceneObjectDrag) -> Unit,
    onObjectDrag: (SceneObjectDrag, Offset) -> SceneObjectDrag,
) {
    val dragStart = awaitTouchSlopOrCancellation(pointerId) { change, _ -> change.consume() } ?: return
    onObjectDragStart(grabbed)
    var current = onObjectDrag(grabbed, dragStart.position)
    drag(dragStart.id) { change ->
        current = onObjectDrag(current, change.position)
        change.consume()
    }
}

private suspend fun AwaitPointerEventScope.trackHorizontalDrag(
    pointerId: PointerId,
    onHorizontalDrag: (Float) -> Unit,
) {
    var overSlop = 0f
    val dragStart =
        awaitHorizontalTouchSlopOrCancellation(pointerId) { change, over ->
            change.consume()
            overSlop = over
        } ?: return
    onHorizontalDrag(overSlop)
    horizontalDrag(dragStart.id) { change ->
        onHorizontalDrag(change.positionChange().x)
        change.consume()
    }
}
