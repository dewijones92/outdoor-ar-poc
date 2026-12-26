package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.SkyDomeMath
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportRays
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneTransform

object SceneObjectPlacer {
    // A phone held upright shows about 8 m from side to side here, which is a gateway with its two towers.
    val NEAREST_GATE = PositiveMeters.require(10f)

    private val gates = mapOf(AssetId.SMALL_ROMAN_FORT to SMALL_ROMAN_FORT_GATE)

    fun hasGate(assetId: AssetId): Boolean = assetId in gates

    // A thing with a gate stands with that gate, which is on its +z side, at the tapped place and faces the person.
    // They would otherwise find themselves in the middle of it.
    fun placed(
        id: PlacedObjectId,
        assetId: AssetId,
        rays: ViewportRays,
        transform: SceneTransform = SceneTransform(),
        ground: GroundReference = GroundReference.BelowCamera,
    ): PlacedObject {
        val anchorKind = assetId.defaultAnchorKind
        val tapped = SceneRayPicker.computePlacementPosition(rays, anchorKind, transform, ground)
        val gate = gates[assetId] ?: return PlacedObject(id, assetId, tapped)
        val camera = rays.world.origin
        val spot = transform.toWorld(tapped, anchorKind)
        val away = UnitVec3.fromOrNull(spot.x - camera.x, 0f, spot.z - camera.z) ?: UnitVec3.FORWARD_NEG_Z
        val gateDistance = maxOf(SceneRayPicker.horizontalDistance(camera, spot), NEAREST_GATE.toMeters())
        val middle = Vec3(camera.x, spot.y, camera.z) + away * (gateDistance + gate.toMeters()).value
        val bearing = SkyDomeMath.unitSphereToAzimuthElevation(away).azimuth
        return PlacedObject(
            id = id,
            assetId = assetId,
            position = transform.toLocal(middle, anchorKind),
            yaw = (bearing - transform.headingFor(anchorKind)).normalizedSigned(),
        )
    }
}
