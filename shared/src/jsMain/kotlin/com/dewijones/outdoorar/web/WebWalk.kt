@file:OptIn(ExperimentalJsExport::class)

package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.TrackedPose
import com.dewijones.outdoorar.ar.math.UnitQuaternion
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.walk.DeviceCamera
import com.dewijones.outdoorar.ar.walk.WalkAction
import com.dewijones.outdoorar.ar.walk.WalkEnding
import com.dewijones.outdoorar.ar.walk.WalkPhase
import com.dewijones.outdoorar.ar.walk.WalkProblem
import com.dewijones.outdoorar.ar.walk.WalkText

@JsExport
class WebPose(
    x: Double,
    y: Double,
    z: Double,
    qx: Double,
    qy: Double,
    qz: Double,
    qw: Double,
) {
    internal val position = Vec3(x.toFloat(), y.toFloat(), z.toFloat())
    internal val rotation =
        UnitQuaternion.fromComponentsOrNull(qx.toFloat(), qy.toFloat(), qz.toFloat(), qw.toFloat())
}

@JsExport
class WebWalkView(
    val phase: String,
    val message: String?,
    val startLabel: String,
    val isOff: Boolean,
    val mayStop: Boolean,
    val mayFindGroundAgain: Boolean,
    val mayStartAgain: Boolean,
)

@JsExport
class WebWalkTexts {
    val stop: String = WalkText.STOP
    val groundAgain: String = WalkText.GROUND_AGAIN
    val startAgain: String = WalkText.START_AGAIN
    val videoPaused: String = WalkText.VIDEO_PAUSED
}

@JsExport
class WebWalk(private val engine: WebEngine) {
    val coversThePhone: Boolean
        get() = engine.walk.source.coversThePhone

    fun requestStart(offer: WebWalkOffer): Boolean {
        val source = offer.offer.source
        if (source == null || engine.walk.phase !is WalkPhase.Off) return false
        dispatch(WalkAction.StartRequested(source))
        return true
    }

    fun failed(errorName: String) = dispatch(WalkAction.Failed(WalkProblem.of(errorName)))

    fun requestStop() = dispatch(WalkAction.StopRequested(WalkEnding.ASKED))

    fun requestStopForOtherApp() = dispatch(WalkAction.StopRequested(WalkEnding.OTHER_APP))

    fun interrupted() = dispatch(WalkAction.StopRequested(WalkEnding.INTERRUPTED))

    fun ended() = dispatch(WalkAction.SessionEnded)

    fun messageSeen() = dispatch(WalkAction.MessageSeen)

    fun findGroundAgain() = dispatch(WalkAction.FindGroundAgain)

    fun spaceMoved() = dispatch(WalkAction.SpaceMoved)

    fun isStarting(): Boolean = engine.walk.phase is WalkPhase.Starting

    fun wantsGround(): Boolean = engine.walk.phase is WalkPhase.FindingGround

    fun frame(
        pose: WebPose,
        projection: FloatArray,
        isPositionKnown: Boolean,
        nowMs: Double,
    ) {
        val rotation = pose.rotation ?: return frameWithoutPose(nowMs)
        val tracked =
            TrackedPose(
                orientation = DisplayAlignedRotation(rotation),
                position = pose.position,
                sensorTimestampNanos = engine.toNanos(nowMs),
            )
        engine.walkFrame(DeviceCamera(tracked, projection.copyOf(), isPositionKnown), nowMs)
    }

    fun frameWithoutPose(nowMs: Double) = engine.walkFrame(camera = null, nowMs = nowMs)

    fun groundHit(
        pose: WebPose,
        nowMs: Double,
    ) {
        val normal = pose.rotation?.rotate(UnitVec3.UNIT_Y) ?: return
        engine.changeWalk { engine.walk.groundHit(pose.position, normal, nowMs) }
    }

    fun note(nowMs: Double): String? {
        val pose = engine.walk.view?.takeIf { it.isTracked }?.pose
        return engine.walk.diary.take(nowMs, pose)
    }

    fun lastNote(): String? = engine.walk.diary.takeAll()

    fun view(): WebWalkView {
        val phase = engine.walk.phase
        val source = engine.walk.source
        val isOver = phase is WalkPhase.Off || phase is WalkPhase.Ending
        val isWalking = phase is WalkPhase.Walking
        return WebWalkView(
            phase = WalkText.nameOf(phase),
            message = WalkText.messageFor(phase, source),
            startLabel = WalkText.startLabel(phase),
            isOff = phase is WalkPhase.Off,
            mayStop = !isOver,
            mayFindGroundAgain = isWalking && !source.restartsItself,
            mayStartAgain = source.restartsItself && (isWalking || phase is WalkPhase.TrackingLost),
        )
    }

    private fun dispatch(action: WalkAction) = engine.changeWalk { engine.walk.dispatch(action) }
}
