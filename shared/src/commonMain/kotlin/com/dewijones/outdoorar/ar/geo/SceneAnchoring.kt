package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.AnchorKind
import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.GeoAnchor
import com.dewijones.outdoorar.ar.scene.GeoOffset
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.SceneOffsetMeters
import com.dewijones.outdoorar.ar.scene.SceneTransform

data class DrawnNorth(
    val ground: Degrees,
    val sky: Degrees,
) {
    companion object {
        fun from(
            trueNorth: Degrees,
            world: TrackingWorld,
            yawNudge: Degrees,
        ): DrawnNorth {
            val nudged = (trueNorth - yawNudge).normalizedSigned()
            return DrawnNorth(ground = if (world.yawNudgeTurnsGround) nudged else trueNorth, sky = nudged)
        }
    }
}

data class AnchoredScene(
    val scene: ArScene,
    val origin: GeoOrigin,
    val transform: SceneTransform,
)

object SceneAnchoring {
    val MAX_PLACING_DISTANCE = PositiveMeters.require(100f)

    private val SMALLEST_TURN = Degrees(0.01f)

    fun place(
        anchor: GeoAnchor,
        survey: WorldSurvey,
        north: DrawnNorth,
    ): SceneTransform {
        val sceneOrigin = survey.cameraPosition + survey.phone.offsetTo(anchor.origin).toWorld(north.ground)
        return SceneTransform(
            heading = (anchor.sceneNorth - north.ground).normalizedSigned(),
            shiftX = Meters(sceneOrigin.x),
            shiftZ = Meters(sceneOrigin.z),
            skyTurn = (north.ground - north.sky).normalizedSigned(),
        )
    }

    fun anchorAsDrawn(
        scene: ArScene,
        drawn: SceneTransform,
        survey: WorldSurvey,
        north: DrawnNorth,
    ): AnchoredScene {
        val sceneOrigin = Vec3(drawn.shiftX.value, 0f, drawn.shiftZ.value)
        val origin =
            survey.phone.displacedBy(
                GeoOffset.fromWorld(sceneOrigin - survey.cameraPosition, north.ground),
            )
        val trueSkyTurn = (north.ground - north.sky).normalizedSigned()
        val skyCorrection = (drawn.skyTurn - trueSkyTurn).normalizedSigned()
        return AnchoredScene(
            scene =
                scene.copy(
                    origin = origin,
                    sceneNorth = (drawn.heading + north.ground).normalizedSigned(),
                    objects = scene.objects.map { turnedIfSky(it, skyCorrection) },
                ),
            origin = origin,
            transform = drawn.copy(skyTurn = trueSkyTurn),
        )
    }

    private fun turnedIfSky(
        placedObject: PlacedObject,
        turn: Degrees,
    ): PlacedObject =
        when (placedObject.anchorKind) {
            AnchorKind.GROUND_6DOF -> placedObject
            AnchorKind.SKY_DOME_3DOF ->
                if (turn.abs() < SMALLEST_TURN) {
                    placedObject
                } else {
                    val turned = placedObject.position.toVec3().turnedClockwise(turn)
                    placedObject.copy(
                        position = SceneOffsetMeters(turned.x, turned.y, turned.z),
                        yaw = (placedObject.yaw + turn).normalizedSigned(),
                    )
                }
        }
}
