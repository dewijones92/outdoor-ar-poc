package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.scene.mesh.ProceduralMeshCatalog
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProceduralMeshCatalogTest {
    @Test
    fun catalogDefinesExactlyThirtyAssetsWithExpectedCategoryDistribution() {
        assertEquals(30, AssetId.entries.size)
        assertEquals(6, AssetId.byCategory(AssetCategory.ANIMALS).size)
        assertEquals(8, AssetId.byCategory(AssetCategory.ROMAN_FORT).size)
        assertEquals(8, AssetId.byCategory(AssetCategory.GARDEN).size)
        assertEquals(8, AssetId.byCategory(AssetCategory.CALIBRATION).size)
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
            assertTrue(mesh.boundingRadius > 0.1f, "${assetId.name} boundingRadius must be positive")
            assertTrue(mesh.boundingRadius < 6.0f, "${assetId.name} boundingRadius must be reasonable")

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
}
