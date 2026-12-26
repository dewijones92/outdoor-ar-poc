package com.dewijones.outdoorar.ar.walk

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.TrackedPose
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportCamera

class DeviceCamera(
    val pose: TrackedPose,
    val projection: FloatArray,
    val isPositionKnown: Boolean,
)

class WalkFrame(
    val camera: DeviceCamera?,
    val lookAround: DisplayAlignedRotation,
    val gyro: DisplayAlignedRotation?,
    val atMs: Double,
)

class WalkView(
    val pose: TrackedPose,
    val projection: FloatArray,
    val isTracked: Boolean,
) {
    val camera =
        ViewportCamera(
            projection = projection,
            worldView = RotationMath.toOpenGlViewMatrix(pose),
            skyView = RotationMath.toOpenGlViewMatrix(pose.orientation),
        )
}

class WalkAround {
    private val follower = WalkPoseFollower()
    private var alignment: WalkAlignment? = null
    private var lastTracked: WalkFrame? = null

    val diary = WalkDiary()

    var phase: WalkPhase = WalkPhase.Off()
        private set

    var source: WalkSource = WalkSource.WebXr
        private set

    var view: WalkView? = null
        private set

    var lookAroundTurn: Degrees? = null
        private set

    fun dispatch(action: WalkAction) {
        val before = phase
        if (action is WalkAction.StartRequested && before is WalkPhase.Off) source = action.source
        phase = WalkReducer.reduce(before, action)
        if (action is WalkAction.SpaceMoved) forgetSpace()
        if (phase is WalkPhase.Off && before !is WalkPhase.Off) forgetWalk()
        diary.notePhase(before, phase, source)
    }

    fun putAway() {
        dispatch(WalkAction.StopRequested(WalkEnding.INTERRUPTED))
        forgetWalk()
    }

    fun frame(frame: WalkFrame) {
        if (phase is WalkPhase.Off || phase is WalkPhase.Ending) return
        val camera = frame.camera
        if (camera != null && camera.isPositionKnown) tracked(camera, frame) else lost(frame)
    }

    fun groundHit(
        point: Vec3,
        normal: UnitVec3,
        atMs: Double,
    ) {
        if (phase !is WalkPhase.FindingGround) return
        val frame = lastTracked ?: return
        val camera = frame.camera ?: return
        val sighting = GroundSighting.ofOrNull(point, normal, camera.pose.position, atMs) ?: return
        dispatch(WalkAction.GroundSeen(sighting))
        val found = phase as? WalkPhase.Walking ?: return
        alignment = alignment?.withGroundAt(found.ground.height)
        tracked(camera, frame)
    }

    private fun tracked(
        camera: DeviceCamera,
        frame: WalkFrame,
    ) {
        val current = alignment ?: startingFrom(camera, frame)
        dispatch(WalkAction.PoseFound)
        val world = current.toWorld(camera.pose)
        view = WalkView(follower.tracked(world, frame.gyro, frame.atMs), camera.projection, isTracked = true)
        lastTracked = frame
        frame.gyro?.let { lookAroundTurn = RotationMath.headingBetween(reference = world.orientation, tracked = it) }
    }

    private fun startingFrom(
        camera: DeviceCamera,
        frame: WalkFrame,
    ): WalkAlignment {
        val shown = view?.pose ?: TrackedPose(orientation = frame.lookAround, position = Vec3.ZERO)
        return WalkAlignment.pairing(device = camera.pose, world = shown).also {
            alignment = it
            diary.noteAlignment(it)
        }
    }

    private fun lost(frame: WalkFrame) {
        dispatch(WalkAction.PoseLost)
        val held = view ?: return
        val orientation = frame.camera?.let { camera -> alignment?.toWorld(camera.pose.orientation) }
        val pose = follower.lost(orientation, frame.gyro, frame.atMs) ?: return
        view = WalkView(pose, frame.camera?.projection ?: held.projection, isTracked = false)
    }

    private fun forgetSpace() {
        alignment = null
        lastTracked = null
    }

    private fun forgetWalk() {
        forgetSpace()
        follower.reset()
        view = null
        lookAroundTurn = null
    }
}
