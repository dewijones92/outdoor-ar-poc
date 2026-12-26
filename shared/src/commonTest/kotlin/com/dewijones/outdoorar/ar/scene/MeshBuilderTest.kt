package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.mesh.Footprint
import com.dewijones.outdoorar.ar.scene.mesh.Material
import com.dewijones.outdoorar.ar.scene.mesh.MeshBuilder
import com.dewijones.outdoorar.ar.scene.mesh.MeshData
import com.dewijones.outdoorar.ar.scene.mesh.Surface
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MeshBuilderTest {
    private val wood = Surface(0.5f, 0.4f, 0.3f, Material.WOOD)
    private val tiles = Surface(0.7f, 0.3f, 0.2f, Material.TILE)

    @Test
    fun theGrainOfABeamRunsAlongIt() {
        val lying = MeshBuilder().apply { addBox(Vec3(0f, 0.1f, 0f), Vec3(0.2f, 0.2f, 3f), wood) }.build()
        val leaning = MeshBuilder().apply { addBeam(Vec3.ZERO, Vec3(3f, 4f, 0f), 0.2f, wood) }.build()

        assertEquals(3f, lying.grainLength(), 1e-4f)
        assertEquals(5f, leaning.grainLength(), 1e-3f)
    }

    @Test
    fun aBeamReachesFromEndToEndAndIsAsThickAsAsked() {
        val beam = MeshBuilder().apply { addBeam(Vec3(0f, 1f, 0f), Vec3(2f, 1f, 0f), 0.2f, wood, 0.4f) }.build()

        val corners = (0 until beam.vertexCount).map { beam.position(it) }
        assertEquals(0f, corners.minOf { it.x }, 1e-5f)
        assertEquals(2f, corners.maxOf { it.x }, 1e-5f)
        assertEquals(0.8f, corners.minOf { it.y }, 1e-5f)
        assertEquals(1.2f, corners.maxOf { it.y }, 1e-5f)
        assertEquals(0.1f, corners.maxOf { it.z }, 1e-5f)
    }

    @Test
    fun everySideOfABeamAndOfARoofFacesOutwards() {
        val beam = MeshBuilder().apply { addBeam(Vec3(0f, -1f, 0f), Vec3(0f, 1f, 0.5f), 0.2f, wood) }.build()
        val roof = MeshBuilder().apply { addHipRoof(Vec3(0f, -0.3f, 0f), 2f, 1f, 1f, tiles, 0.5f) }.build()

        for ((mesh, middle) in listOf(beam to Vec3(0f, 0f, 0.25f), roof to Vec3.ZERO)) {
            for (vertex in 0 until mesh.vertexCount) {
                val outwards = mesh.normal(vertex).dot(mesh.position(vertex) - middle)
                assertTrue(outwards > 0f, "The normal at ${mesh.position(vertex)} points inwards")
            }
        }
    }

    @Test
    fun rowsOfTilesFollowTheSlopeOfTheRoof() {
        val roof = MeshBuilder().apply { addHipRoof(Vec3.ZERO, 4f, 3f, 4f, tiles, 4f) }.build()

        val front = (0 until roof.vertexCount).filter { roof.normal(it).z > 0.5f }
        val upTheSlope = front.map { roof.surfaces[it * 4 + 1] }
        assertEquals(5f, upTheSlope.max() - upTheSlope.min(), 1e-3f)
    }

    @Test
    fun aPartIsTurnedAndMovedWithItsNormalsAndItsFootprint() {
        val mesh =
            MeshBuilder().apply {
                addPart(at = Vec3(5f, 0f, 0f), turn = Degrees(90f)) {
                    addPart(at = Vec3(2f, 0f, 0f)) {
                        addTriangle(Vec3.ZERO, Vec3(0f, 1f, 0f), Vec3(0f, 0f, 1f), wood)
                        addFootprint(Footprint(centerX = 0f, centerZ = 0f, halfX = 3f, halfZ = 1f))
                    }
                }
            }.build()

        assertClose(Vec3(5f, 0f, 2f), mesh.position(0))
        assertClose(Vec3(0f, 0f, 1f), mesh.normal(0))
        val footprint = mesh.footprints.single()
        assertEquals(5f, footprint.centerX, 1e-4f)
        assertEquals(2f, footprint.centerZ, 1e-4f)
        assertEquals(1f, footprint.halfX, 1e-4f)
        assertEquals(3f, footprint.halfZ, 1e-4f)
    }

    @Test
    fun theFootprintIsWhatStandsLowAndLeavesOutWhatHangsOver() {
        val table =
            MeshBuilder().apply {
                addGroundShadowDisc(2f)
                addBox(Vec3(0f, 0.4f, 0f), Vec3(0.2f, 0.8f, 0.2f), wood)
                addBox(Vec3(0f, 0.9f, 0f), Vec3(3f, 0.1f, 3f), wood)
            }.build()

        val footprint = table.footprints.single()
        assertEquals(0.1f, footprint.halfX, 1e-4f)
        assertEquals(0.1f, footprint.halfZ, 1e-4f)
    }

    private fun MeshData.position(vertex: Int) =
        Vec3(positions[vertex * 3], positions[vertex * 3 + 1], positions[vertex * 3 + 2])

    private fun MeshData.normal(vertex: Int) =
        Vec3(normals[vertex * 3], normals[vertex * 3 + 1], normals[vertex * 3 + 2])

    private fun MeshData.grainLength(): Float {
        val along = (0 until vertexCount).map { surfaces[it * 4 + 1] }
        return along.max() - along.min()
    }

    private fun assertClose(
        expected: Vec3,
        actual: Vec3,
    ) {
        val farthest = maxOf(abs(expected.x - actual.x), abs(expected.y - actual.y), abs(expected.z - actual.z))
        assertTrue(farthest < 1e-4f, "Expected $expected but got $actual")
    }
}
