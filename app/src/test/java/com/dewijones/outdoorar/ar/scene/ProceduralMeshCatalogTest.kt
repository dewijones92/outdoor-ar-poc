package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.scene.mesh.ProceduralMeshCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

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
            assertTrue("${assetId.name} must have >= 12 vertices", mesh.vertexCount >= 12)
            assertEquals(0, mesh.vertexCount % 3)
            assertEquals(mesh.vertexCount * 3, mesh.positions.size)
            assertEquals(mesh.vertexCount * 3, mesh.normals.size)
            assertEquals(mesh.vertexCount * 3, mesh.colors.size)
            assertTrue("${assetId.name} boundingRadius must be positive", mesh.boundingRadius > 0.1f)
            assertTrue("${assetId.name} boundingRadius must be reasonable", mesh.boundingRadius < 6.0f)

            for (i in 0 until mesh.vertexCount) {
                val base = i * 3
                val px = mesh.positions[base]
                val py = mesh.positions[base + 1]
                val pz = mesh.positions[base + 2]
                assertTrue("${assetId.name} pos must be finite", px.isFinite() && py.isFinite() && pz.isFinite())

                val nx = mesh.normals[base]
                val ny = mesh.normals[base + 1]
                val nz = mesh.normals[base + 2]
                val nLen = sqrt(nx * nx + ny * ny + nz * nz)
                assertEquals("${assetId.name} normal must be unit length", 1.0f, nLen, 1e-3f)

                val r = mesh.colors[base]
                val g = mesh.colors[base + 1]
                val b = mesh.colors[base + 2]
                assertTrue("${assetId.name} RGB must be in [0,1]", r in 0f..1f && g in 0f..1f && b in 0f..1f)
            }
        }

        val ring = ProceduralMeshCatalog.buildSelectionRingMesh()
        assertTrue(ring.vertexCount >= 60)
        assertTrue(ring.boundingRadius > 0.8f)
    }
}
