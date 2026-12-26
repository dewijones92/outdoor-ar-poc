package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.CameraRay
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportRays
import com.dewijones.outdoorar.ar.scene.AnchorKind
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneOffsetMeters
import com.dewijones.outdoorar.ar.scene.SceneTransform
import kotlin.math.abs
import kotlin.math.sqrt

sealed interface GroundReference {
    val nearest: PositiveMeters

    data object BelowCamera : GroundReference {
        override val nearest: PositiveMeters
            get() = SceneRayPicker.MIN_GROUND_DISTANCE
    }

    data class Fixed(val height: Meters) : GroundReference {
        override val nearest: PositiveMeters
            get() = SceneRayPicker.MIN_WALKING_DISTANCE
    }
}

data class PickedObject(
    val id: PlacedObjectId,
    val distance: Meters,
)

object SceneRayPicker {
    val MIN_GROUND_DISTANCE = PositiveMeters.require(1f)
    val MIN_WALKING_DISTANCE = PositiveMeters.require(0.3f)
    val MAX_GROUND_DISTANCE = PositiveMeters.require(15f)
    val CAMERA_HEIGHT_ABOVE_GROUND = PositiveMeters.require(1.2f)

    private val DEFAULT_GROUND_DISTANCE = PositiveMeters.require(3.5f)
    private val SKY_DISTANCE = PositiveMeters.require(12f)
    private const val PARALLEL_EPSILON = 1e-6f
    private const val HIT_PADDING_METERS = 0.25f

    fun pickObject(
        rays: ViewportRays,
        objects: List<PlacedObject>,
        transform: SceneTransform = SceneTransform(),
        meshProvider: AssetMeshProvider = ProceduralMeshCatalog,
    ): PlacedObjectId? = pick(rays, objects, transform, meshProvider)?.id

    fun pick(
        rays: ViewportRays,
        objects: List<PlacedObject>,
        transform: SceneTransform = SceneTransform(),
        meshProvider: AssetMeshProvider = ProceduralMeshCatalog,
    ): PickedObject? =
        objects
            .mapNotNull { obj ->
                distanceTo(obj, rays, transform, meshProvider.meshFor(obj.assetId))
                    ?.let { PickedObject(obj.id, Meters(it)) }
            }.minByOrNull { it.distance }

    private fun distanceTo(
        obj: PlacedObject,
        rays: ViewportRays,
        transform: SceneTransform,
        mesh: MeshData,
    ): Float? {
        val ray =
            when (obj.anchorKind) {
                AnchorKind.GROUND_6DOF -> rays.world
                AnchorKind.SKY_DOME_3DOF -> rays.sky
            }
        val scale = obj.scale.value
        if (mesh.canBeEntered) {
            val base = transform.toWorld(obj.position, obj.anchorKind)
            val turnBack = -(transform.headingFor(obj.anchorKind) + obj.yaw)
            return MeshRay(
                origin = (ray.origin - base).turnedClockwise(turnBack) * (1f / scale),
                direction = ray.direction.toVec3().turnedClockwise(turnBack) * (1f / scale),
            ).distanceTo(mesh)
        }
        val localCenter = obj.position.translated(dy = mesh.boundingCenterY * scale)
        val worldCenter = transform.toWorld(localCenter, obj.anchorKind)
        val radius = (mesh.boundingRadius * scale + HIT_PADDING_METERS).coerceAtLeast(0.35f)
        return raySphereIntersect(ray, worldCenter, radius)
    }

    fun computePlacementPosition(
        rays: ViewportRays,
        anchorKind: AnchorKind,
        transform: SceneTransform = SceneTransform(),
        ground: GroundReference = GroundReference.BelowCamera,
    ): SceneOffsetMeters {
        val worldTarget =
            when (anchorKind) {
                AnchorKind.GROUND_6DOF -> groundTarget(rays.world, ground)
                AnchorKind.SKY_DOME_3DOF -> rays.sky.direction * SKY_DISTANCE.value
            }
        return transform.toLocal(worldTarget, anchorKind)
    }

    fun horizontalDistance(
        from: Vec3,
        to: Vec3,
    ): Meters = Meters(Vec3(to.x - from.x, 0f, to.z - from.z).length())

    private fun intersectHorizontalPlane(
        ray: CameraRay,
        planeHeight: Meters,
    ): Vec3? {
        val direction = ray.direction
        if (abs(direction.y) < PARALLEL_EPSILON) return null
        val t = (planeHeight.value - ray.origin.y) / direction.y
        return if (t > 0f) ray.origin + direction * t else null
    }

    private fun groundTarget(
        ray: CameraRay,
        ground: GroundReference,
    ): Vec3 {
        val origin = ray.origin
        val bearing = UnitVec3.fromOrNull(ray.direction.x, 0f, ray.direction.z) ?: UnitVec3.FORWARD_NEG_Z
        val groundHeight =
            when (ground) {
                is GroundReference.BelowCamera -> Meters(origin.y) - CAMERA_HEIGHT_ABOVE_GROUND.toMeters()
                is GroundReference.Fixed -> ground.height
            }
        val hit = intersectHorizontalPlane(ray, groundHeight)
        val distance =
            if (hit == null) {
                DEFAULT_GROUND_DISTANCE.toMeters()
            } else {
                horizontalDistance(origin, hit)
                    .coerceIn(ground.nearest.toMeters(), MAX_GROUND_DISTANCE.toMeters())
            }
        return Vec3(
            x = origin.x + bearing.x * distance.value,
            y = groundHeight.value,
            z = origin.z + bearing.z * distance.value,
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
