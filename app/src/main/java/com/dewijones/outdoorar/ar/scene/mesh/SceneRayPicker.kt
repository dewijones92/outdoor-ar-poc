package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.CameraRay
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportRays
import com.dewijones.outdoorar.ar.scene.AnchorKind
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneOffsetMeters
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object SceneRayPicker {
    val MIN_GROUND_DISTANCE = PositiveMeters.require(1f)
    val MAX_GROUND_DISTANCE = PositiveMeters.require(15f)

    private val DEFAULT_GROUND_DISTANCE = PositiveMeters.require(3.5f)
    private val CAMERA_HEIGHT_ABOVE_GROUND = PositiveMeters.require(1.2f)
    private val SKY_DISTANCE = PositiveMeters.require(12f)
    private const val PARALLEL_EPSILON = 1e-6f

    fun pickObject(
        rays: ViewportRays,
        objects: List<PlacedObject>,
        calibrationHeading: Degrees = Degrees.ZERO,
        meshProvider: AssetMeshProvider = ProceduralMeshCatalog,
        hitPaddingMeters: Float = 0.25f,
    ): PlacedObjectId? {
        var bestId: PlacedObjectId? = null
        var bestT = Float.POSITIVE_INFINITY

        for (obj in objects) {
            val ray =
                when (obj.anchorKind) {
                    AnchorKind.GROUND_6DOF -> rays.world
                    AnchorKind.SKY_DOME_3DOF -> rays.sky
                }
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
        rays: ViewportRays,
        anchorKind: AnchorKind,
        calibrationHeading: Degrees = Degrees.ZERO,
    ): SceneOffsetMeters {
        val worldTarget =
            when (anchorKind) {
                AnchorKind.GROUND_6DOF -> groundTarget(rays.world)
                AnchorKind.SKY_DOME_3DOF -> rays.sky.direction * SKY_DISTANCE.value
            }
        return worldToSceneLocal(worldTarget, calibrationHeading)
    }

    fun horizontalDistance(
        from: Vec3,
        to: Vec3,
    ): Meters = Meters(Vec3(to.x - from.x, 0f, to.z - from.z).length())

    fun worldToSceneLocal(
        worldPoint: Vec3,
        calibrationHeading: Degrees,
    ): SceneOffsetMeters {
        val local = rotateAroundY(worldPoint, -calibrationHeading)
        return SceneOffsetMeters(local.x, local.y, local.z)
    }

    fun sceneLocalToWorld(
        position: SceneOffsetMeters,
        calibrationHeading: Degrees,
    ): Vec3 = rotateAroundY(position.toVec3(), calibrationHeading)

    private fun intersectHorizontalPlane(
        ray: CameraRay,
        planeHeight: Meters,
    ): Vec3? {
        val direction = ray.direction
        if (abs(direction.y) < PARALLEL_EPSILON) return null
        val t = (planeHeight.value - ray.origin.y) / direction.y
        return if (t > 0f) ray.origin + direction * t else null
    }

    private fun groundTarget(ray: CameraRay): Vec3 {
        val origin = ray.origin
        val bearing = UnitVec3.fromOrNull(ray.direction.x, 0f, ray.direction.z) ?: UnitVec3.FORWARD_NEG_Z
        val groundHeight = Meters(origin.y) - CAMERA_HEIGHT_ABOVE_GROUND.toMeters()
        val hit = intersectHorizontalPlane(ray, groundHeight)
        val distance =
            if (hit == null) {
                DEFAULT_GROUND_DISTANCE.toMeters()
            } else {
                horizontalDistance(origin, hit)
                    .coerceIn(MIN_GROUND_DISTANCE.toMeters(), MAX_GROUND_DISTANCE.toMeters())
            }
        return Vec3(
            x = origin.x + bearing.x * distance.value,
            y = groundHeight.value,
            z = origin.z + bearing.z * distance.value,
        )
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
