package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.light.LightEstimate
import com.dewijones.outdoorar.ar.light.SceneLight
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Mat4
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.mesh.ProceduralMeshCatalog
import com.dewijones.outdoorar.ar.scene.mesh.SceneDraw
import com.dewijones.outdoorar.ar.scene.mesh.SceneDrawPlan
import com.dewijones.outdoorar.ar.scene.mesh.SceneMeshKey
import com.dewijones.outdoorar.ar.scene.mesh.SceneRenderSnapshot
import com.dewijones.outdoorar.ar.scene.mesh.ShadowFollower
import com.dewijones.outdoorar.ar.scene.mesh.ShadowPlan
import com.dewijones.outdoorar.ar.scene.mesh.ShadowPlanner
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShadowPlanTest {
    private val sunInTheWest = SceneLight.of(UnitVec3.require(Vec3(-1f, 0.5f, 0f)), LightEstimate.NEUTRAL)
    private val cube = placed("cube", AssetId.METER_CUBE, x = 1f, z = -4f, yaw = 25f)
    private val well = placed("well", AssetId.ROMAN_WELL, x = -3f, z = -7f)
    private val bird = placed("bird", AssetId.BIRD, x = 0f, z = -9f, height = 4f)

    @Test
    fun aCornerAndItsShadowOnTheGroundAreOnePlaceInTheMapWithTheCornerNearerToTheSun() {
        val plan = plan(cube)
        val towardsSun = sunInTheWest.towardsLight
        val corner = Mat4.transformPoint(draws(cube).single().modelMatrix, Vec3(0.5f, 1f, 0.5f))
        val shadow = corner - towardsSun * ((corner.y - GROUND) / towardsSun.y)

        val cornerInMap = Mat4.transformPoint(plan.textureFromWorld, corner)
        val shadowInMap = Mat4.transformPoint(plan.textureFromWorld, shadow)

        assertTrue(shadow.x > corner.x + 1.9f, "a sun in the west throws the shadow east")
        assertEquals(cornerInMap.x, shadowInMap.x, 1e-4f)
        assertEquals(cornerInMap.y, shadowInMap.y, 1e-4f)
        assertTrue(cornerInMap.z < shadowInMap.z - 0.01f)
    }

    @Test
    fun everyCasterFitsInTheMap() {
        val plan = plan(cube, well)

        plan.casters.forEach { caster ->
            points(caster.mesh).forEach { point ->
                val clip = Mat4.transformPoint(caster.clipFromMesh, point)
                assertTrue(abs(clip.x) <= 1f && abs(clip.y) <= 1f && abs(clip.z) <= 1f, "$point is at $clip")
            }
        }
    }

    @Test
    fun theGroundThatIsDrawnHoldsTheWholeShadowOfEveryObject() {
        val plan = plan(cube, well)
        val ground = plan.grounds.single().modelMatrix
        val towardsSun = sunInTheWest.towardsLight

        for (draw in draws(cube, well)) {
            for (point in points(draw.mesh)) {
                val world = Mat4.transformPoint(draw.modelMatrix, point)
                val shadow = world - towardsSun * ((world.y - GROUND) / towardsSun.y)
                assertTrue(abs(shadow.x - ground[12]) <= hypot(ground[0], ground[2]), "$shadow is outside sideways")
                assertTrue(abs(shadow.z - ground[14]) <= hypot(ground[8], ground[10]), "$shadow is outside in depth")
            }
        }
    }

    @Test
    fun objectsOnOneGroundShareItSoTheirShadowsCannotAddUp() {
        val plan = plan(cube, well, placed("sunk", AssetId.BARREL, x = 0f, z = -5f, height = GROUND - 0.03f))

        assertEquals(1, plan.grounds.size)
        assertEquals(3, plan.casters.size)
        assertEquals(3, plan.grounds.single().contacts.size)
    }

    @Test
    fun groundsAtDifferentHeightsAreDrawnFromHighToLow() {
        val onAStep = placed("step", AssetId.BARREL, x = 0f, z = -5f, height = GROUND + 0.5f)

        val heights = plan(cube, onAStep).grounds.map { it.modelMatrix[13] }

        assertEquals(2, heights.size)
        assertEquals(0.5f, heights[0] - heights[1], 1e-4f)
    }

    @Test
    fun aContactLiesUnderTheObjectAndTurnsWithIt() {
        val contact = plan(cube).grounds.single().contacts.single()

        assertEquals(1f, contact.centerX, 1e-4f)
        assertEquals(-4f, contact.centerZ, 1e-4f)
        assertEquals(0.5f, contact.halfX, 1e-4f)
        assertEquals(0.5f, contact.halfZ, 1e-4f)
        val side = Vec3(1f, 0f, 0f).turnedClockwise(Degrees(25f))
        assertEquals(side.x, contact.cosine, 1e-4f)
        assertEquals(side.z, contact.sine, 1e-4f)
    }

    @Test
    fun flyingThingsAndTheSelectionRingThrowNoShadow() {
        assertNull(ShadowPlanner.plan(draws(bird), sunInTheWest))

        val selected = SceneRenderSnapshot(objects = listOf(cube, bird), selectedObjectId = cube.id)
        val plan = assertNotNull(ShadowPlanner.plan(SceneDrawPlan.draws(selected), sunInTheWest))
        assertEquals(listOf<SceneMeshKey>(SceneMeshKey.Asset(AssetId.METER_CUBE)), plan.casters.map { it.mesh })
    }

    @Test
    fun aSoftDayUsesTheCoarserMapBecauseItsShadowsHaveSofterEdges() {
        assertEquals(ShadowPlanner.SUN_MAP_SIZE, plan(cube).mapSize)
        val soft = assertNotNull(ShadowPlanner.plan(draws(cube), SceneLight.NEUTRAL))

        assertEquals(ShadowPlanner.SOFT_MAP_SIZE, soft.mapSize)
        assertTrue(soft.metersPerTexel > 3f * plan(cube).metersPerTexel)
    }

    @Test
    fun theMapIsOnlyDrawnAgainWhenSomethingMovesOrTheLightTurns() {
        val follower = ShadowFollower()
        follower.planFor(draws(cube, well), sunInTheWest)
        val first = follower.version
        follower.planFor(draws(cube, well), sunInTheWest)
        assertEquals(first, follower.version)

        follower.planFor(draws(cube.copy(yaw = Degrees(26f)), well), sunInTheWest)
        assertEquals(first + 1, follower.version)
        follower.planFor(draws(cube.copy(yaw = Degrees(26f)), well), SceneLight.NEUTRAL)
        assertEquals(first + 2, follower.version)
        assertNull(follower.planFor(emptyList(), SceneLight.NEUTRAL))
    }

    @Test
    fun anObjectInsideTheFortKeepsItsOwnSoftSpot() {
        val fort = placed("fort", AssetId.SMALL_ROMAN_FORT, x = 0f, z = -20f)
        val contacts = plan(fort, cube).grounds.single().contacts

        assertTrue(contacts.any { abs(it.centerX - 1f) < 1e-3f && abs(it.centerZ + 4f) < 1e-3f })
        assertTrue(contacts.size < ShadowPlanner.MOST_CONTACTS)
    }

    private fun plan(vararg objects: PlacedObject): ShadowPlan =
        assertNotNull(ShadowPlanner.plan(draws(*objects), sunInTheWest))

    private fun draws(vararg objects: PlacedObject): List<SceneDraw> =
        SceneDrawPlan.draws(SceneRenderSnapshot(objects = objects.toList()))

    private fun points(key: SceneMeshKey): List<Vec3> {
        val mesh = ProceduralMeshCatalog.meshFor((key as SceneMeshKey.Asset).assetId)
        return (mesh.shadowDiscVertices until mesh.vertexCount).map {
            Vec3(mesh.positions[it * 3], mesh.positions[it * 3 + 1], mesh.positions[it * 3 + 2])
        }
    }

    private fun placed(
        id: String,
        assetId: AssetId,
        x: Float,
        z: Float,
        height: Float = GROUND,
        yaw: Float = 0f,
    ) = PlacedObject(PlacedObjectId(id), assetId, SceneOffsetMeters(x, height, z), Degrees(yaw))

    private companion object {
        const val GROUND = -1.2f
    }
}
