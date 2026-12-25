package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.math.Mat4
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.mesh.AssetPicture
import com.dewijones.outdoorar.ar.scene.mesh.ProceduralMeshCatalog
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AssetPictureTest {
    @Test
    fun everyObjectFitsInsideItsPicture() {
        AssetId.entries.forEach { asset ->
            val mesh = ProceduralMeshCatalog.meshFor(asset)
            val matrix = AssetPicture.of(mesh).mvpMatrix

            val doesNotFit =
                (0 until mesh.vertexCount).any { vertex ->
                    val point =
                        Vec3(
                            x = mesh.positions[vertex * 3],
                            y = mesh.positions[vertex * 3 + 1],
                            z = mesh.positions[vertex * 3 + 2],
                        )
                    val clip = Mat4.transformPoint(matrix, point)
                    val limit = clipW(matrix, point) * 1.001f
                    limit <= 0f || abs(clip.x) > limit || abs(clip.y) > limit || abs(clip.z) > limit
                }

            assertTrue(!doesNotFit, "$asset reaches outside its picture")
        }
    }

    @Test
    fun theMiddleOfTheObjectIsTheMiddleOfThePicture() {
        val mesh = ProceduralMeshCatalog.meshFor(AssetId.METER_CUBE)
        val middle = Vec3(0f, mesh.boundingCenterY, 0f)

        val clip = Mat4.transformPoint(AssetPicture.of(mesh).mvpMatrix, middle)

        assertEquals(0f, clip.x, 1e-3f)
        assertEquals(0f, clip.y, 1e-3f)
    }

    private fun clipW(
        matrix: FloatArray,
        point: Vec3,
    ): Float = matrix[3] * point.x + matrix[7] * point.y + matrix[11] * point.z + matrix[15]
}
