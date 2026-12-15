package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportRays
import com.dewijones.outdoorar.ar.scene.AnchorKind
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneOffsetMeters

data class SceneObjectDrag(
    val objectId: PlacedObjectId,
    val groundGrabOffset: Vec3? = null,
)

data class SceneDragStep(
    val drag: SceneObjectDrag,
    val position: SceneOffsetMeters?,
)

object SceneObjectDragger {
    fun grab(
        rays: ViewportRays,
        objects: List<PlacedObject>,
        calibrationHeading: Degrees,
    ): SceneObjectDrag? {
        val pickedId = SceneRayPicker.pickObject(rays, objects, calibrationHeading) ?: return null
        val picked = objects.first { it.id == pickedId }
        return step(SceneObjectDrag(pickedId), picked, rays, calibrationHeading).drag
    }

    fun step(
        drag: SceneObjectDrag,
        placedObject: PlacedObject,
        rays: ViewportRays,
        calibrationHeading: Degrees,
    ): SceneDragStep =
        when (placedObject.anchorKind) {
            AnchorKind.GROUND_6DOF -> stepGround(drag, placedObject, rays, calibrationHeading)
            AnchorKind.SKY_DOME_3DOF -> {
                val target = rays.sky.direction * placedObject.position.toVec3().length()
                SceneDragStep(drag, SceneRayPicker.worldToSceneLocal(target, calibrationHeading))
            }
        }

    private fun stepGround(
        drag: SceneObjectDrag,
        placedObject: PlacedObject,
        rays: ViewportRays,
        calibrationHeading: Degrees,
    ): SceneDragStep {
        val ignored = SceneDragStep(drag, position = null)
        val height = placedObject.position.y
        val hit = SceneRayPicker.intersectHorizontalPlane(rays.world, Meters(height)) ?: return ignored
        val reach = SceneRayPicker.horizontalDistance(rays.world.origin, hit)
        if (reach > SceneRayPicker.MAX_GROUND_DISTANCE.toMeters()) return ignored

        val localHit = SceneRayPicker.worldToSceneLocal(hit, calibrationHeading).toVec3()
        val grabOffset = drag.groundGrabOffset ?: (placedObject.position.toVec3() - localHit)
        val target = localHit + grabOffset
        return SceneDragStep(
            drag = drag.copy(groundGrabOffset = grabOffset),
            position = SceneOffsetMeters(target.x, height, target.z),
        )
    }
}
