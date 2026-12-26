package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.AzimuthElevation
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.SkyDomeMath
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportRays
import com.dewijones.outdoorar.ar.scene.AnchorKind
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneOffsetMeters
import com.dewijones.outdoorar.ar.scene.SceneTransform
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

data class GroundGrip(
    val bearingOffset: Degrees,
    val pitchOffset: Degrees,
    val grabDistance: Meters,
)

data class SceneObjectDrag(
    val objectId: PlacedObjectId,
    val groundGrip: GroundGrip? = null,
)

data class SceneDragStep(
    val drag: SceneObjectDrag,
    val position: SceneOffsetMeters?,
)

object SceneObjectDragger {
    private val MAX_TOUCH_PITCH = Degrees(85f)
    private val MIN_CAMERA_HEIGHT_FOR_PITCH = PositiveMeters.require(0.3f)

    fun grab(
        rays: ViewportRays,
        objects: List<PlacedObject>,
        transform: SceneTransform,
    ): SceneObjectDrag? {
        val pickedId = SceneRayPicker.pickObject(rays, objects, transform) ?: return null
        val picked = objects.first { it.id == pickedId }
        return step(SceneObjectDrag(pickedId), picked, rays, transform).drag
    }

    fun step(
        drag: SceneObjectDrag,
        placedObject: PlacedObject,
        rays: ViewportRays,
        transform: SceneTransform,
        ground: GroundReference = GroundReference.BelowCamera,
    ): SceneDragStep =
        when (placedObject.anchorKind) {
            AnchorKind.GROUND_6DOF -> stepGround(drag, placedObject, rays, transform, ground)
            AnchorKind.SKY_DOME_3DOF -> {
                val target = rays.sky.direction * placedObject.position.toVec3().length()
                SceneDragStep(drag, transform.toLocal(target, placedObject.anchorKind))
            }
        }

    private fun stepGround(
        drag: SceneObjectDrag,
        placedObject: PlacedObject,
        rays: ViewportRays,
        transform: SceneTransform,
        ground: GroundReference,
    ): SceneDragStep {
        val ignored = SceneDragStep(drag, position = null)
        val touch = SkyDomeMath.unitSphereToAzimuthElevation(rays.world.direction)
        if (touch.elevation.abs() > MAX_TOUCH_PITCH) return ignored

        val camera = rays.world.origin
        val base = transform.toWorld(placedObject.position, placedObject.anchorKind)
        val grip = drag.groundGrip ?: gripAt(touch, camera, base) ?: return ignored

        val cameraHeight = Meters(camera.y - base.y)
        val distance =
            if (cameraHeight < MIN_CAMERA_HEIGHT_FOR_PITCH.toMeters()) {
                SceneRayPicker.horizontalDistance(camera, base)
            } else {
                distanceFromPitch(touch.elevation + grip.pitchOffset, cameraHeight, grip.grabDistance, ground)
            }
        val bearing = (touch.azimuth + grip.bearingOffset).toRadians().value
        val target =
            Vec3(
                x = camera.x + sin(bearing) * distance.value,
                y = base.y,
                z = camera.z - cos(bearing) * distance.value,
            )
        return SceneDragStep(
            drag = drag.copy(groundGrip = grip),
            position = transform.toLocal(target, placedObject.anchorKind).copy(y = placedObject.position.y),
        )
    }

    private fun gripAt(
        touch: AzimuthElevation,
        camera: Vec3,
        base: Vec3,
    ): GroundGrip? {
        val baseDirection = (base - camera).toUnitOrNull() ?: return null
        val baseAngles = SkyDomeMath.unitSphereToAzimuthElevation(baseDirection)
        return GroundGrip(
            bearingOffset = (baseAngles.azimuth - touch.azimuth).normalizedSigned(),
            pitchOffset = baseAngles.elevation - touch.elevation,
            grabDistance = SceneRayPicker.horizontalDistance(camera, base),
        )
    }

    private fun distanceFromPitch(
        basePitch: Degrees,
        cameraHeight: Meters,
        grabDistance: Meters,
        ground: GroundReference,
    ): Meters {
        val nearest = minOf(ground.nearest.toMeters(), grabDistance)
        val farthest = maxOf(SceneRayPicker.MAX_GROUND_DISTANCE.toMeters(), grabDistance)
        if (basePitch >= Degrees.ZERO) return farthest
        return Meters(cameraHeight.value / tan((-basePitch).toRadians().value)).coerceIn(nearest, farthest)
    }
}
