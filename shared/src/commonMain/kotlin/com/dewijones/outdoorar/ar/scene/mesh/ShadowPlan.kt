package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.light.SceneLight
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Mat4
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.AnchorKind
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class ShadowCaster(
    val mesh: SceneMeshKey,
    val clipFromMesh: FloatArray,
)

data class GroundContact(
    val centerX: Float,
    val centerZ: Float,
    val cosine: Float,
    val sine: Float,
    val halfX: Float,
    val halfZ: Float,
    val softness: Float,
)

class ShadowedGround(
    val modelMatrix: FloatArray,
    val contacts: List<GroundContact>,
)

class ShadowPlan(
    val mapSize: Int,
    val metersPerTexel: Float,
    val casters: List<ShadowCaster>,
    val textureFromWorld: FloatArray,
    val grounds: List<ShadowedGround>,
)

// One picture of the scene as the light sees it, with only the distances kept: the shadow map. A place is in shadow
// when something else was nearer to the light there. The ground itself is see-through, so the map is read once more on
// a rectangle that lies on the ground and shows nothing but the shadow.
object ShadowPlanner {
    const val SUN_MAP_SIZE = 2_048
    const val SOFT_MAP_SIZE = 512
    const val MOST_CONTACTS = 48
    private const val SMALLEST_HALF_WIDTH = 10f
    private const val SAME_GROUND = 0.05f
    private const val ABOVE_GROUND = 0.003f
    private const val WIDEST_CONTACT_SOFTNESS = 0.3f

    fun plan(
        draws: List<SceneDraw>,
        light: SceneLight,
        meshProvider: AssetMeshProvider = ProceduralMeshCatalog,
    ): ShadowPlan? {
        val bodies = bodiesOf(draws, meshProvider)
        if (bodies.isEmpty()) return null
        val mapSize = if (light.isSunny) SUN_MAP_SIZE else SOFT_MAP_SIZE
        val view = LightView.around(bodies, light.towardsLight)
        return ShadowPlan(
            mapSize = mapSize,
            metersPerTexel = 2f * view.halfWidth / mapSize,
            casters =
                bodies.map { body ->
                    ShadowCaster(body.draw.mesh, Mat4.multiply(view.clipFromWorld, body.draw.modelMatrix))
                },
            textureFromWorld = Mat4.multiply(TEXTURE_FROM_CLIP, view.clipFromWorld),
            grounds = groundHeights(bodies).map { height -> groundAt(height, bodies, light.towardsLight) },
        )
    }

    private fun bodiesOf(
        draws: List<SceneDraw>,
        meshProvider: AssetMeshProvider,
    ): List<Body> =
        draws.mapNotNull { draw ->
            (draw.mesh as? SceneMeshKey.Asset)
                ?.takeIf { draw.anchorKind == AnchorKind.GROUND_6DOF }
                ?.let { Body(draw, meshProvider.meshFor(it.assetId)) }
        }

    private fun groundHeights(bodies: List<Body>): List<Float> =
        bodies
            .map { it.baseHeight }
            .sortedDescending()
            .fold(emptyList<Float>()) { heights, height ->
                if (heights.isNotEmpty() && heights.last() - height < SAME_GROUND) heights else heights + height
            }

    private fun groundAt(
        height: Float,
        bodies: List<Body>,
        towardsLight: UnitVec3,
    ): ShadowedGround {
        val patches = bodies.map { it.shadowOn(height, towardsLight) }
        val left = patches.minOf { it.x - it.halfX }
        val right = patches.maxOf { it.x + it.halfX }
        val back = patches.minOf { it.z - it.halfZ }
        val front = patches.maxOf { it.z + it.halfZ }
        return ShadowedGround(
            modelMatrix =
                Mat4.turnScaleTranslate(
                    turnClockwise = Degrees.ZERO,
                    scale = Vec3((right - left) * 0.5f, 1f, (front - back) * 0.5f),
                    translation = Vec3((left + right) * 0.5f, height + ABOVE_GROUND, (back + front) * 0.5f),
                ),
            contacts =
                bodies
                    .filter { it.baseHeight <= height && height - it.baseHeight < SAME_GROUND }
                    .flatMap { it.contacts() }
                    .sortedByDescending { it.halfX * it.halfZ }
                    .take(MOST_CONTACTS),
        )
    }

    private class Patch(
        val x: Float,
        val z: Float,
        val halfX: Float,
        val halfZ: Float,
    )

    private class Body(
        val draw: SceneDraw,
        private val mesh: MeshData,
    ) {
        private val matrix = draw.modelMatrix
        private val scale = Vec3(matrix[4], matrix[5], matrix[6]).length()
        val baseHeight = matrix[13]
        val center = Mat4.transformPoint(matrix, Vec3(0f, mesh.boundingCenterY, 0f))
        val radius = mesh.boundingRadius * scale

        // A ball throws an ellipse on the ground: as wide as the ball, and longer the lower the light stands.
        fun shadowOn(
            height: Float,
            towardsLight: UnitVec3,
        ): Patch {
            val drop = max(center.y - height, 0f) / towardsLight.y
            val across = max(hypot(towardsLight.x, towardsLight.z), 1e-6f)
            val alongX = towardsLight.x / across
            val alongZ = towardsLight.z / across
            val reach = radius + WIDEST_CONTACT_SOFTNESS
            val length = reach / towardsLight.y
            return Patch(
                x = center.x - towardsLight.x * drop,
                z = center.z - towardsLight.z * drop,
                halfX = hypot(length * alongX, reach * alongZ) + across * drop,
                halfZ = hypot(length * alongZ, reach * alongX) + across * drop,
            )
        }

        fun contacts(): List<GroundContact> =
            mesh.footprints.map { footprint ->
                val middle = Mat4.transformPoint(matrix, Vec3(footprint.centerX, 0f, footprint.centerZ))
                val halfX = footprint.halfX * scale
                val halfZ = footprint.halfZ * scale
                GroundContact(
                    centerX = middle.x,
                    centerZ = middle.z,
                    cosine = matrix[0] / scale,
                    sine = matrix[2] / scale,
                    halfX = halfX,
                    halfZ = halfZ,
                    softness = (0.05f + 0.35f * min(halfX, halfZ)).coerceAtMost(WIDEST_CONTACT_SOFTNESS),
                )
            }
    }

    private class LightView(
        val halfWidth: Float,
        val clipFromWorld: FloatArray,
    ) {
        companion object {
            fun around(
                bodies: List<Body>,
                towardsLight: UnitVec3,
            ): LightView {
                val upwards = if (abs(towardsLight.y) > 0.99f) UnitVec3.UNIT_Z else UnitVec3.UNIT_Y
                val right = UnitVec3.require(upwards.cross(towardsLight))
                val up = UnitVec3.require(towardsLight.cross(right))
                val acrossRange = rangeAlong(right, bodies)
                val upRange = rangeAlong(up, bodies)
                val awayRange = rangeAlong(-towardsLight, bodies)
                val halfWidth =
                    max(SMALLEST_HALF_WIDTH, max(acrossRange.half, upRange.half) + WIDEST_CONTACT_SOFTNESS)
                return LightView(
                    halfWidth = halfWidth,
                    clipFromWorld =
                        fromRows(
                            row(right, acrossRange.middle, halfWidth),
                            row(up, upRange.middle, halfWidth),
                            row(-towardsLight, awayRange.middle, awayRange.half),
                        ),
                )
            }

            private fun rangeAlong(
                direction: UnitVec3,
                bodies: List<Body>,
            ): Range {
                val low = bodies.minOf { direction.dot(it.center) - it.radius }
                val high = bodies.maxOf { direction.dot(it.center) + it.radius }
                return Range(middle = (low + high) * 0.5f, half = (high - low) * 0.5f)
            }

            private fun row(
                direction: UnitVec3,
                middle: Float,
                half: Float,
            ): FloatArray =
                floatArrayOf(direction.x / half, direction.y / half, direction.z / half, -middle / half)

            private fun fromRows(
                x: FloatArray,
                y: FloatArray,
                z: FloatArray,
            ): FloatArray =
                FloatArray(Mat4.SIZE) { index ->
                    val column = index / 4
                    when (index % 4) {
                        0 -> x[column]
                        1 -> y[column]
                        2 -> z[column]
                        else -> if (column == 3) 1f else 0f
                    }
                }
        }
    }

    private class Range(
        val middle: Float,
        val half: Float,
    )

    private val TEXTURE_FROM_CLIP =
        Mat4.turnScaleTranslate(Degrees.ZERO, scale = Vec3(0.5f, 0.5f, 0.5f), translation = Vec3(0.5f, 0.5f, 0.5f))
}

class ShadowFollower {
    var version = 0
        private set

    private var plan: ShadowPlan? = null
    private var asked: List<SceneDraw> = emptyList()
    private var askedFrom: UnitVec3? = null
    private var askedSunny = false

    fun planFor(
        draws: List<SceneDraw>,
        light: SceneLight,
    ): ShadowPlan? {
        val isTheSame =
            askedFrom == light.towardsLight &&
                askedSunny == light.isSunny &&
                asked.size == draws.size &&
                asked.indices.all { asked[it].castsLike(draws[it]) }
        if (isTheSame) return plan
        asked = draws
        askedFrom = light.towardsLight
        askedSunny = light.isSunny
        plan = ShadowPlanner.plan(draws, light)
        version++
        return plan
    }

    private fun SceneDraw.castsLike(other: SceneDraw): Boolean =
        mesh == other.mesh && anchorKind == other.anchorKind && modelMatrix.contentEquals(other.modelMatrix)
}
