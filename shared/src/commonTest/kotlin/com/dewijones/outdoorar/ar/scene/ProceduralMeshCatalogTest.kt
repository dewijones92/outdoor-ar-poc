package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.scene.mesh.Material
import com.dewijones.outdoorar.ar.scene.mesh.MeshData
import com.dewijones.outdoorar.ar.scene.mesh.ProceduralMeshCatalog
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProceduralMeshCatalogTest {
    @Test
    fun catalogDefinesExactlyThirtyThreeAssetsWithExpectedCategoryDistribution() {
        assertEquals(33, AssetId.entries.size)
        assertEquals(7, AssetId.byCategory(AssetCategory.ANIMALS).size)
        assertEquals(10, AssetId.byCategory(AssetCategory.ROMAN_FORT).size)
        assertEquals(8, AssetId.byCategory(AssetCategory.GARDEN).size)
        assertEquals(8, AssetId.byCategory(AssetCategory.CALIBRATION).size)
    }

    @Test
    fun theWellIsAsTallAsAPersonCanReachAndHasDarkWaterInsideItsWall() {
        val well = ProceduralMeshCatalog.meshFor(AssetId.ROMAN_WELL)

        assertEquals(2.42f, well.highest(), 1e-3f)
        val water =
            (0 until well.vertexCount).filter { vertex ->
                val red = well.colors[vertex * 3]
                val green = well.colors[vertex * 3 + 1]
                val blue = well.colors[vertex * 3 + 2]
                blue > red * 2f && blue > green && green < 0.2f
            }
        assertTrue(water.isNotEmpty(), "no water")
        assertTrue(water.all { abs(well.positions[it * 3 + 1] - 0.45f) < 1e-4f }, "the water is level, below the rim")
        assertTrue(water.all { hypot(well.positions[it * 3], well.positions[it * 3 + 2]) < 0.56f })
    }

    @Test
    fun theFishIsLongAndThinSeenFromItsSideAndFloatsJustAboveTheGround() {
        val fish = ProceduralMeshCatalog.meshFor(AssetId.FISH)
        val aboveTheShadow = (0 until fish.vertexCount).filter { fish.positions[it * 3 + 1] > 0.01f }
        val sideways = aboveTheShadow.map { abs(fish.positions[it * 3 + 2]) }
        val along = aboveTheShadow.map { fish.positions[it * 3] }

        assertEquals(0.10f, aboveTheShadow.minOf { fish.positions[it * 3 + 1] }, 1e-3f)
        assertEquals(0.73f, along.max() - along.min(), 1e-3f)
        assertTrue(sideways.max() * 2f < 0.31f, "it is as wide as ${sideways.max() * 2f}")
    }

    @Test
    fun everyProceduralAssetProducesValidUnitNormalShadedTriangles() {
        for (assetId in AssetId.entries) {
            val mesh = ProceduralMeshCatalog.meshFor(assetId)
            assertTrue(mesh.vertexCount >= 12, "${assetId.name} must have >= 12 vertices")
            assertEquals(0, mesh.vertexCount % 3)
            assertEquals(mesh.vertexCount * 3, mesh.positions.size)
            assertEquals(mesh.vertexCount * 3, mesh.normals.size)
            assertEquals(mesh.vertexCount * 3, mesh.colors.size)
            assertEquals(mesh.vertexCount * 4, mesh.surfaces.size)
            assertTrue(mesh.surfaces.all { it.isFinite() }, "${assetId.name} grain must be finite")
            assertTrue(mesh.boundingRadius > 0.1f, "${assetId.name} boundingRadius must be positive")
            val largest = if (assetId == AssetId.SMALL_ROMAN_FORT) 27f else 6f
            assertTrue(mesh.boundingRadius < largest, "${assetId.name} boundingRadius must be reasonable")

            for (i in 0 until mesh.vertexCount) {
                val base = i * 3
                val px = mesh.positions[base]
                val py = mesh.positions[base + 1]
                val pz = mesh.positions[base + 2]
                assertTrue(px.isFinite() && py.isFinite() && pz.isFinite(), "${assetId.name} pos must be finite")

                val nx = mesh.normals[base]
                val ny = mesh.normals[base + 1]
                val nz = mesh.normals[base + 2]
                val nLen = sqrt(nx * nx + ny * ny + nz * nz)
                assertEquals(1.0f, nLen, 1e-3f, "${assetId.name} normal must be unit length")

                val r = mesh.colors[base]
                val g = mesh.colors[base + 1]
                val b = mesh.colors[base + 2]
                assertTrue(r in 0f..1f && g in 0f..1f && b in 0f..1f, "${assetId.name} RGB must be in [0,1]")
            }
        }

        val ring = ProceduralMeshCatalog.buildSelectionRingMesh()
        assertTrue(ring.vertexCount >= 60)
        assertTrue(ring.boundingRadius > 0.8f)
    }

    @Test
    fun theRomanThingsAreMadeOfWhatTheyWereMadeOf() {
        val expected =
            mapOf(
                AssetId.WATCHTOWER to setOf(Material.WOOD, Material.MASONRY, Material.TILE),
                AssetId.PALISADE_WALL to setOf(Material.WOOD),
                AssetId.FORT_GATEHOUSE to setOf(Material.WOOD, Material.MASONRY, Material.TILE, Material.METAL),
                AssetId.ROMAN_TENT to setOf(Material.LEATHER, Material.WOOD),
                AssetId.ROMAN_STANDARD to setOf(Material.CLOTH, Material.METAL, Material.WOOD),
                AssetId.STONE_ARCHWAY to setOf(Material.MASONRY),
            )

        for ((asset, materials) in expected) {
            val mesh = ProceduralMeshCatalog.meshFor(asset)
            val codes = (0 until mesh.vertexCount).map { mesh.surfaces[it * 4 + 3] }.toSet()
            assertTrue(codes.containsAll(materials.map { it.code.toFloat() }), "$asset has only $codes")
        }
    }

    private fun MeshData.highest(): Float = (0 until vertexCount).maxOf { positions[it * 3 + 1] }
}
