package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.CameraRay
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.AnchorKind
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneOffsetMeters
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object SceneRayPicker {
    fun pickObject(
        ray: CameraRay,
        objects: List<PlacedObject>,
        calibrationHeading: Degrees = Degrees.ZERO,
        meshProvider: AssetMeshProvider = ProceduralMeshCatalog,
        hitPaddingMeters: Float = 0.25f,
    ): PlacedObjectId? {
        var bestId: PlacedObjectId? = null
        var bestT = Float.POSITIVE_INFINITY

        for (obj in objects) {
            val mesh = meshProvider.meshFor(obj.assetId)
            val localCenter =
                Vec3(
                    x = obj.position.x,
                    y = obj.position.y + mesh.boundingCenterY * obj.scale.value,
                    z = obj.position.z,
                )
            val worldCenter = rotateAroundY(localCenter, calibrationHeading)
            val radius = (mesh.boundingRadius * obj.scale.value + hitPaddingMeters).coerceAtLeast(0.35f)
            val hitT = raySphereIntersect(ray, worldCenter, radius)
            if (hitT != null && hitT < bestT) {
                bestT = hitT
                bestId = obj.id
            }
        }
        return bestId
    }

    fun computePlacementPosition(
        cameraOrigin: Vec3,
        cameraOrientation: DisplayAlignedRotation,
        anchorKind: AnchorKind,
        calibrationHeading: Degrees = Degrees.ZERO,
        defaultGroundDistanceMeters: Float = 3.5f,
        defaultSkyDistanceMeters: Float = 12.0f,
    ): SceneOffsetMeters {
        val forward = cameraOrientation.quaternion.rotate(UnitVec3.FORWARD_NEG_Z).toVec3()
        val worldTarget =
            when (anchorKind) {
                AnchorKind.SKY_DOME_3DOF ->
                    Vec3(
                        x = cameraOrigin.x + forward.x * defaultSkyDistanceMeters,
                        y = (cameraOrigin.y + forward.y * defaultSkyDistanceMeters).coerceAtLeast(1.5f),
                        z = cameraOrigin.z + forward.z * defaultSkyDistanceMeters,
                    )
                AnchorKind.GROUND_6DOF -> {
                    val flatForward = Vec3(forward.x, 0f, forward.z)
                    val flatLen = flatForward.length()
                    val dir =
                        if (flatLen > 1e-4f) {
                            Vec3(flatForward.x / flatLen, 0f, flatForward.z / flatLen)
                        } else {
                            Vec3(0f, 0f, -1f)
                        }
                    Vec3(
                        x = cameraOrigin.x + dir.x * defaultGroundDistanceMeters,
                        y = cameraOrigin.y - 1.2f,
                        z = cameraOrigin.z + dir.z * defaultGroundDistanceMeters,
                    )
                }
            }
        val sceneLocal = rotateAroundY(worldTarget, -calibrationHeading)
        return SceneOffsetMeters(sceneLocal.x, sceneLocal.y, sceneLocal.z)
    }

    fun worldToSceneLocal(
        worldPoint: Vec3,
        calibrationHeading: Degrees,
    ): SceneOffsetMeters {
        val local = rotateAroundY(worldPoint, -calibrationHeading)
        return SceneOffsetMeters(local.x, local.y, local.z)
    }

    private fun rotateAroundY(
        v: Vec3,
        heading: Degrees,
    ): Vec3 {
        val rad = (-heading).toRadians().value
        val c = cos(rad)
        val s = sin(rad)
        return Vec3(
            x = v.x * c + v.z * s,
            y = v.y,
            z = -v.x * s + v.z * c,
        )
    }

    private fun raySphereIntersect(
        ray: CameraRay,
        center: Vec3,
        radius: Float,
    ): Float? {
        val oc = ray.origin - center
        val d = ray.direction.toVec3()
        val b = oc.dot(d)
        val c = oc.dot(oc) - radius * radius
        val discriminant = b * b - c
        if (discriminant < 0f) return null
        val sqrtD = sqrt(discriminant)
        val tNear = -b - sqrtD
        if (tNear > 0.05f) return tNear
        val tFar = -b + sqrtD
        return if (tFar > 0.05f) tFar else null
    }
}
