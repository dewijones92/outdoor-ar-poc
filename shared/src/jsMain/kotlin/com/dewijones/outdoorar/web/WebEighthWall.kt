@file:OptIn(ExperimentalJsExport::class)

package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.TrackedPose
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.walk.DeviceCamera
import com.dewijones.outdoorar.ar.walk.EighthWallCamera
import com.dewijones.outdoorar.ar.walk.EighthWallTracking
import com.dewijones.outdoorar.ar.walk.WalkAction
import com.dewijones.outdoorar.ar.walk.WalkPhase
import com.dewijones.outdoorar.ar.walk.WalkProblem
import com.dewijones.outdoorar.ar.walk.WalkStartStep

@JsExport
class WebEighthWall(private val engine: WebEngine) {
    val startHeight: Double = EighthWallCamera.START_HEIGHT.value.toDouble()
    val nearClip: Double = EighthWallCamera.NEAR_CLIP.value.toDouble()
    val farClip: Double = EighthWallCamera.FAR_CLIP.value.toDouble()
    val notDownloaded: String = WalkProblem.NOT_DOWNLOADED_NAME
    val cameraRefused: String = WalkProblem.CAMERA_NAME
    val motionRefused: String = WalkProblem.MOTION_NAME
    val broken: String = WalkProblem.ENGINE_NAME

    fun downloading(
        doneBytes: Double,
        allBytes: Double,
    ) = reached(WalkStartStep.Downloading.of(doneBytes, allBytes))

    fun opening() = reached(WalkStartStep.Opening)

    fun frame(
        pose: WebPose,
        projection: FloatArray,
        status: String,
        reason: String,
        nowMs: Double,
    ) {
        engine.walk.diary.noteTracking(status, reason)
        val camera = cameraOrNull(pose, projection, status, nowMs)
        engine.walkFrame(camera, nowMs)
        if (camera == null || !camera.isPositionKnown || engine.walk.phase !is WalkPhase.FindingGround) return
        val ground = EighthWallCamera.groundAheadOrNull(camera.pose) ?: return
        engine.changeWalk { engine.walk.groundHit(ground, UnitVec3.UNIT_Y, nowMs) }
    }

    private fun cameraOrNull(
        pose: WebPose,
        projection: FloatArray,
        status: String,
        nowMs: Double,
    ): DeviceCamera? {
        val rotation = pose.rotation ?: return null
        return EighthWallCamera.ofOrNull(
            pose = TrackedPose(DisplayAlignedRotation(rotation), pose.position, engine.toNanos(nowMs)),
            projection = projection.copyOf(),
            tracking = EighthWallTracking.of(status),
        )
    }

    private fun reached(step: WalkStartStep) = engine.changeWalk { engine.walk.dispatch(WalkAction.StepReached(step)) }
}
