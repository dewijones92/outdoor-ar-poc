package com.dewijones.outdoorar.ar.sphere

import com.dewijones.outdoorar.ar.math.SkyDomeMath
import com.dewijones.outdoorar.ar.math.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.util.zip.InflaterInputStream
import kotlin.math.abs

class SphereAssetRegressionTest {
    private data class LandmarkRay(
        val name: String,
        val azimuthDeg: Float,
        val elevationDeg: Float,
    )

    private data class RgbaPng(
        val width: Int,
        val height: Int,
        val rgbaBytes: ByteArray,
    ) {
        fun alphaAt(
            x: Int,
            y: Int,
        ): Int = rgbaBytes[(y * width + x) * 4 + 3].toInt() and 0xFF
    }

    @Test
    fun sampleGardenSpherePngIs2048x1024RgbaWithTransparentBackgroundAndOpaqueLandmarks() {
        val image = decodeRgbaPng(locateSampleAsset())
        assertEquals(EXPECTED_WIDTH, image.width)
        assertEquals(EXPECTED_HEIGHT, image.height)

        var transparentPixels = 0
        val totalPixels = image.width * image.height
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                if (image.alphaAt(x, y) == 0) {
                    transparentPixels++
                }
            }
        }
        val transparentRatio = transparentPixels.toDouble() / totalPixels.toDouble()
        assertTrue(
            "Expected >85% transparent background so live camera blends cleanly, got ${transparentRatio * 100.0}%",
            transparentRatio > 0.85,
        )

        val mesh = SphereMesh(latitudeBands = 32, longitudeBands = 64, radius = 1f)
        val landmarks =
            listOf(
                LandmarkRay("Cat (Tree)", azimuthDeg = 0f, elevationDeg = 22f),
                LandmarkRay("Dog (Fence)", azimuthDeg = 72f, elevationDeg = -15f),
                LandmarkRay("Bird (Sky Dome)", azimuthDeg = 300f, elevationDeg = 28f),
                LandmarkRay("Dinefwr Fort Gate", azimuthDeg = 145f, elevationDeg = 20f),
            )

        for (landmark in landmarks) {
            val rayDir = SkyDomeMath.azimuthElevationToUnitSphere(landmark.azimuthDeg, landmark.elevationDeg)
            val uv = SkyDomeMath.azimuthElevationToEquirectangularUv(landmark.azimuthDeg, landmark.elevationDeg)
            val meshUv = nearestMeshVertexUv(mesh, rayDir)
            assertTrue(
                "SphereMesh UV disagrees with SkyDomeMath for ${landmark.name}",
                abs(meshUv.first - uv.u) < 0.03f && abs(meshUv.second - uv.v) < 0.04f,
            )

            val maxAlpha = sampleNeighborhoodMaxAlpha(image, uv.u, uv.v, radiusPx = 4)
            assertTrue(
                "Expected opaque painted pixel (alpha >= 200) for ${landmark.name}, got $maxAlpha",
                maxAlpha >= 200,
            )
        }

        val openSkyUv = SkyDomeMath.azimuthElevationToEquirectangularUv(180f, 45f)
        val openSkyAlpha = samplePixelAlpha(image, openSkyUv.u, openSkyUv.v)
        assertEquals("Open sky (az=180, el=+45) must stay fully transparent", 0, openSkyAlpha)
    }

    private fun nearestMeshVertexUv(
        mesh: SphereMesh,
        rayDirection: Vec3,
    ): Pair<Float, Float> {
        val vertices = mesh.vertexArray
        var bestDot = -2f
        var bestU = 0f
        var bestV = 0f
        var offset = 0
        while (offset < vertices.size) {
            val pos = Vec3(vertices[offset], vertices[offset + 1], vertices[offset + 2])
            val dot = pos.dot(rayDirection)
            if (dot > bestDot) {
                bestDot = dot
                bestU = vertices[offset + 3]
                bestV = vertices[offset + 4]
            }
            offset += SphereMesh.FLOATS_PER_VERTEX
        }
        return bestU to bestV
    }

    private fun samplePixelAlpha(
        image: RgbaPng,
        u: Float,
        v: Float,
    ): Int {
        val x = (u * image.width).toInt().coerceIn(0, image.width - 1)
        val y = (v * image.height).toInt().coerceIn(0, image.height - 1)
        return image.alphaAt(x, y)
    }

    private fun sampleNeighborhoodMaxAlpha(
        image: RgbaPng,
        u: Float,
        v: Float,
        radiusPx: Int,
    ): Int {
        val cx = (u * image.width).toInt().coerceIn(0, image.width - 1)
        val cy = (v * image.height).toInt().coerceIn(0, image.height - 1)
        var maxAlpha = 0
        for (dy in -radiusPx..radiusPx) {
            val y = (cy + dy).coerceIn(0, image.height - 1)
            for (dx in -radiusPx..radiusPx) {
                val x = (cx + dx).coerceIn(0, image.width - 1)
                maxAlpha = maxOf(maxAlpha, image.alphaAt(x, y))
            }
        }
        return maxAlpha
    }

    private fun decodeRgbaPng(file: File): RgbaPng {
        val input = DataInputStream(ByteArrayInputStream(file.readBytes()))
        val signature = ByteArray(8)
        input.readFully(signature)
        assertTrue("Invalid PNG header signature", signature.contentEquals(PNG_SIGNATURE))

        var width = 0
        var height = 0
        var bitDepth = 0
        var colorType = 0
        val compressedIdat = ByteArrayOutputStream()

        while (input.available() > 0) {
            val length = input.readInt()
            val typeBytes = ByteArray(4)
            input.readFully(typeBytes)
            val chunkType = String(typeBytes, Charsets.US_ASCII)
            val data = ByteArray(length)
            input.readFully(data)
            input.readInt() // CRC

            when (chunkType) {
                "IHDR" -> {
                    val hdr = DataInputStream(ByteArrayInputStream(data))
                    width = hdr.readInt()
                    height = hdr.readInt()
                    bitDepth = hdr.readUnsignedByte()
                    colorType = hdr.readUnsignedByte()
                }
                "IDAT" -> compressedIdat.write(data)
                "IEND" -> break
            }
        }

        assertEquals("Sample 360 PNG must be 8-bit per channel", 8, bitDepth)
        assertEquals("Sample 360 PNG must be RGBA (PNG color type 6)", PNG_COLOR_TYPE_RGBA, colorType)

        val inflated = InflaterInputStream(ByteArrayInputStream(compressedIdat.toByteArray())).use { it.readBytes() }
        val stride = width * BYTES_PER_RGBA_PIXEL
        val rgba = ByteArray(stride * height)
        var srcOffset = 0
        for (row in 0 until height) {
            val filterType = inflated[srcOffset++].toInt() and 0xFF
            val rowStart = row * stride
            for (col in 0 until stride) {
                val raw = inflated[srcOffset++].toInt() and 0xFF
                val left =
                    if (col >= BYTES_PER_RGBA_PIXEL) {
                        rgba[rowStart + col - BYTES_PER_RGBA_PIXEL].toInt() and 0xFF
                    } else {
                        0
                    }
                val up = if (row > 0) rgba[rowStart - stride + col].toInt() and 0xFF else 0
                val upLeft =
                    if (row > 0 && col >= BYTES_PER_RGBA_PIXEL) {
                        rgba[rowStart - stride + col - BYTES_PER_RGBA_PIXEL].toInt() and 0xFF
                    } else {
                        0
                    }
                rgba[rowStart + col] = reconstructPngByte(filterType, raw, left, up, upLeft).toByte()
            }
        }

        return RgbaPng(width = width, height = height, rgbaBytes = rgba)
    }

    private fun reconstructPngByte(
        filterType: Int,
        raw: Int,
        left: Int,
        up: Int,
        upLeft: Int,
    ): Int =
        when (filterType) {
            0 -> raw
            1 -> (raw + left) and 0xFF
            2 -> (raw + up) and 0xFF
            3 -> (raw + ((left + up) ushr 1)) and 0xFF
            4 -> (raw + paethPredictor(left, up, upLeft)) and 0xFF
            else -> error("Unsupported PNG filter type $filterType")
        }

    private fun paethPredictor(
        a: Int,
        b: Int,
        c: Int,
    ): Int {
        val p = a + b - c
        val pa = abs(p - a)
        val pb = abs(p - b)
        val pc = abs(p - c)
        return when {
            pa <= pb && pa <= pc -> a
            pb <= pc -> b
            else -> c
        }
    }

    private fun locateSampleAsset(): File {
        val candidates =
            listOf(
                File("src/main/assets/sample_garden_sphere.png"),
                File("app/src/main/assets/sample_garden_sphere.png"),
            )
        return candidates.firstOrNull { it.isFile }
            ?: error("Unable to locate sample_garden_sphere.png from ${File(".").absolutePath}")
    }

    companion object {
        private const val EXPECTED_WIDTH = 2048
        private const val EXPECTED_HEIGHT = 1024
        private const val PNG_COLOR_TYPE_RGBA = 6
        private const val BYTES_PER_RGBA_PIXEL = 4
        private val PNG_SIGNATURE =
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    }
}
