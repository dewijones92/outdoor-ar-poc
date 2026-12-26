package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.mesh.Material
import com.dewijones.outdoorar.ar.scene.mesh.MeshRay
import com.dewijones.outdoorar.ar.scene.mesh.ProceduralMeshCatalog
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SmallRomanFortTest {
    private val fort = ProceduralMeshCatalog.meshFor(AssetId.SMALL_ROMAN_FORT)

    @Test
    fun theFortIsAboutThirtyMetresAcrossAndStandsOnTheGround() {
        val xs = coordinates(0)
        val ys = coordinates(1)
        val zs = coordinates(2)

        assertEquals(34f, xs.max() - xs.min(), 0.5f)
        assertEquals(34f, zs.max() - zs.min(), 0.5f)
        assertTrue(ys.min() > -0.1f, "it reaches ${ys.min()} m, and nothing can be dug into the camera's ground")
        assertEquals(7.2f, ys.max(), 0.3f)
        assertTrue(fort.canBeEntered)
    }

    @Test
    fun theFortIsLightEnoughForAPhone() {
        assertTrue(fort.vertexCount / 3 in 5_000 until 60_000, "${fort.vertexCount / 3} triangles")
        assertTrue(fort.footprints.size <= 30, "${fort.footprints.size} soft spots leave none for other objects")
    }

    @Test
    fun aTallPersonWalksThroughTheGateWithoutTouchingAnything() {
        for (x in listOf(-1.4f, -1.05f, -0.7f, -0.35f, 0f, 0.35f, 0.7f, 1.05f, 1.4f)) {
            for (y in listOf(0.05f, 0.5f, 1f, 1.5f, 2f, 2.5f, 3f)) {
                val firstHit = distance(from = Vec3(x, y, 20f), towards = Vec3(0f, 0f, -1f))
                assertTrue(firstHit == null || firstHit > 15f, "something is $firstHit m along at x=$x y=$y")
            }
        }
        assertNotNull(distance(Vec3(0f, 0.5f, 14f), Vec3(0f, 1f, 0f)), "the gate has a bridge above it")
    }

    @Test
    fun everywhereElseTheWallIsClosed() {
        for (along in listOf(-10f, -6f, 6f, 10f)) {
            val lookingIn =
                listOf(
                    Vec3(along, 1f, 20f) to Vec3(0f, 0f, -1f),
                    Vec3(along, 1f, -20f) to Vec3(0f, 0f, 1f),
                    Vec3(20f, 1f, along) to Vec3(-1f, 0f, 0f),
                    Vec3(-20f, 1f, along) to Vec3(1f, 0f, 0f),
                )
            for ((from, towards) in lookingIn) {
                assertEquals(5.6f, requireNotNull(distance(from, towards)), 0.3f, "from $from")
            }
        }
    }

    @Test
    fun aPersonStandsFreelyInTheYardUnderTheOpenSky() {
        for ((x, z) in listOf(0f to 9f, 0f to 5f, 0f to 2f, -3f to -1f, 3.4f to 3.5f)) {
            assertNull(distance(Vec3(x, 0.01f, z), Vec3(0f, 1f, 0f)), "nothing is above x=$x z=$z")
        }
    }

    @Test
    fun itIsBuiltFromTimberTurfPlasterStrawAndLeather() {
        val codes = (0 until fort.vertexCount).map { fort.surfaces[it * 4 + 3] }.toSet()
        val expected =
            listOf(
                Material.WOOD,
                Material.TURF,
                Material.ROCK,
                Material.THATCH,
                Material.LEATHER,
                Material.CLOTH,
                Material.METAL,
            )
        assertTrue(codes.containsAll(expected.map { it.code.toFloat() }), "only $codes")
    }

    @Test
    fun theTurfBanksFaceOutwardsAndUp() {
        val turf = (0 until fort.vertexCount).filter { fort.surfaces[it * 4 + 3] == Material.TURF.code.toFloat() }
        assertTrue(turf.all { fort.normals[it * 3 + 1] > -1e-4f }, "no slope looks at the ground")
        val outerFace = turf.filter { fort.positions[it * 3 + 2] in 14.3f..15f && abs(fort.positions[it * 3]) < 13f }
        assertTrue(outerFace.any { fort.normals[it * 3 + 2] > 0.8f })
    }

    private fun distance(
        from: Vec3,
        towards: Vec3,
    ): Float? = MeshRay(from, towards).distanceTo(fort)

    private fun coordinates(axis: Int): List<Float> =
        (0 until fort.vertexCount).map { fort.positions[it * 3 + axis] }
}
