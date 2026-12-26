package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Mat4
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.mesh.ProceduralMeshCatalog
import com.dewijones.outdoorar.ar.scene.mesh.SceneDrawPlan
import com.dewijones.outdoorar.ar.scene.mesh.SceneMeshKey
import com.dewijones.outdoorar.ar.scene.mesh.SceneRenderSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals

class SceneDrawPlanTest {
    private val transform =
        SceneTransform(heading = Degrees(30f), shiftX = Meters(2f), shiftZ = Meters(-1f), skyTurn = Degrees(10f))
    private val cube =
        PlacedObject(
            id = PlacedObjectId("cube"),
            assetId = AssetId.METER_CUBE,
            position = SceneOffsetMeters(1f, 0f, -4f),
            yaw = Degrees(20f),
            scale = PositiveScale.clamped(2f),
        )
    private val bird =
        PlacedObject(
            id = PlacedObjectId("bird"),
            assetId = AssetId.BIRD,
            position = SceneOffsetMeters(0f, 4f, -10f),
        )

    @Test
    fun eachObjectIsDrawnWhereTheSceneTransformPutsIt() {
        val draws = SceneDrawPlan.draws(SceneRenderSnapshot(objects = listOf(cube, bird), transform = transform))

        assertEquals(
            listOf(SceneMeshKey.Asset(AssetId.METER_CUBE), SceneMeshKey.Asset(AssetId.BIRD)),
            draws.map { it.mesh },
        )
        assertEquals(listOf(AnchorKind.GROUND_6DOF, AnchorKind.SKY_DOME_3DOF), draws.map { it.anchorKind })
        assertEquals(listOf(0f, 0f), draws.map { it.highlight })
        assertClose(transform.toWorld(cube.position, cube.anchorKind), origin(draws[0].modelMatrix))
        assertClose(transform.toWorld(bird.position, bird.anchorKind), origin(draws[1].modelMatrix))
    }

    @Test
    fun theModelTurnsWithTheSceneAndTheObjectYawAndScales() {
        val draw = SceneDrawPlan.draws(SceneRenderSnapshot(objects = listOf(cube), transform = transform)).single()
        val tip = Vec3(0.5f, 0.5f, 0f)

        val expected =
            transform.toWorld(cube.position, cube.anchorKind) + (tip * 2f).turnedClockwise(Degrees(30f + 20f))
        assertClose(expected, Mat4.transformPoint(draw.modelMatrix, tip))
    }

    @Test
    fun theSelectedObjectIsHighlightedAndGetsARingSizedToItsMesh() {
        val snapshot =
            SceneRenderSnapshot(objects = listOf(cube, bird), selectedObjectId = cube.id, transform = transform)
        val draws = SceneDrawPlan.draws(snapshot)

        assertEquals(
            listOf(
                SceneMeshKey.Asset(AssetId.METER_CUBE),
                SceneMeshKey.SelectionRing,
                SceneMeshKey.Asset(AssetId.BIRD),
            ),
            draws.map { it.mesh },
        )
        assertEquals(SceneDrawPlan.SELECTED_HIGHLIGHT, draws[0].highlight)
        assertEquals(SceneDrawPlan.RING_HIGHLIGHT, draws[1].highlight)

        val ringScale = (ProceduralMeshCatalog.meshFor(AssetId.METER_CUBE).boundingRadius * 2f).coerceIn(0.4f, 4f)
        val ring = draws[1].modelMatrix
        assertClose(transform.toWorld(cube.position, cube.anchorKind), origin(ring))
        assertEquals(ringScale, Vec3(ring[0], ring[1], ring[2]).length(), 1e-4f)
        assertEquals(1f, ring[5], 1e-6f)
    }

    @Test
    fun theFortIsHighlightedWithoutARingBecauseThatWouldLieInItsYard() {
        val fort = PlacedObject(id = PlacedObjectId("fort"), assetId = AssetId.SMALL_ROMAN_FORT)
        val draw = SceneDrawPlan.draws(SceneRenderSnapshot(objects = listOf(fort), selectedObjectId = fort.id)).single()

        assertEquals(SceneMeshKey.Asset(AssetId.SMALL_ROMAN_FORT), draw.mesh)
        assertEquals(SceneDrawPlan.SELECTED_HIGHLIGHT, draw.highlight)
    }

    private fun origin(model: FloatArray): Vec3 = Mat4.transformPoint(model, Vec3.ZERO)

    private fun assertClose(
        expected: Vec3,
        actual: Vec3,
    ) {
        assertEquals(expected.x, actual.x, 1e-4f, "x of $actual")
        assertEquals(expected.y, actual.y, 1e-4f, "y of $actual")
        assertEquals(expected.z, actual.z, 1e-4f, "z of $actual")
    }
}
