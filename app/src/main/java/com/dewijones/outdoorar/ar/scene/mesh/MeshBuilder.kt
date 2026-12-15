package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.Vec3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class RgbColor(
    val r: Float,
    val g: Float,
    val b: Float,
)

data class MeshData(
    val positions: FloatArray,
    val normals: FloatArray,
    val colors: FloatArray,
    val vertexCount: Int,
    val boundingRadius: Float,
    val boundingCenterY: Float,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MeshData) return false
        return vertexCount == other.vertexCount &&
            boundingRadius == other.boundingRadius &&
            boundingCenterY == other.boundingCenterY &&
            positions.contentEquals(other.positions) &&
            normals.contentEquals(other.normals) &&
            colors.contentEquals(other.colors)
    }

    override fun hashCode(): Int {
        var result = positions.contentHashCode()
        result = 31 * result + normals.contentHashCode()
        result = 31 * result + colors.contentHashCode()
        result = 31 * result + vertexCount
        return result
    }
}

class MeshBuilder {
    private val pos = ArrayList<Float>(512)
    private val norm = ArrayList<Float>(512)
    private val col = ArrayList<Float>(512)

    fun addTriangle(
        a: Vec3,
        b: Vec3,
        c: Vec3,
        color: RgbColor,
    ) {
        val ab = b - a
        val ac = c - a
        val nx = ab.y * ac.z - ab.z * ac.y
        val ny = ab.z * ac.x - ab.x * ac.z
        val nz = ab.x * ac.y - ab.y * ac.x
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        if (len < 1e-6f) return
        val ux = nx / len
        val uy = ny / len
        val uz = nz / len
        emitVertex(a, ux, uy, uz, color)
        emitVertex(b, ux, uy, uz, color)
        emitVertex(c, ux, uy, uz, color)
    }

    fun addQuad(
        a: Vec3,
        b: Vec3,
        c: Vec3,
        d: Vec3,
        color: RgbColor,
    ) {
        addTriangle(a, b, c, color)
        addTriangle(a, c, d, color)
    }

    fun addBox(
        center: Vec3,
        size: Vec3,
        color: RgbColor,
    ) {
        val hx = size.x * 0.5f
        val hy = size.y * 0.5f
        val hz = size.z * 0.5f
        val x0 = center.x - hx
        val x1 = center.x + hx
        val y0 = center.y - hy
        val y1 = center.y + hy
        val z0 = center.z - hz
        val z1 = center.z + hz

        val p000 = Vec3(x0, y0, z0)
        val p100 = Vec3(x1, y0, z0)
        val p110 = Vec3(x1, y1, z0)
        val p010 = Vec3(x0, y1, z0)
        val p001 = Vec3(x0, y0, z1)
        val p101 = Vec3(x1, y0, z1)
        val p111 = Vec3(x1, y1, z1)
        val p011 = Vec3(x0, y1, z1)

        addQuad(p001, p101, p111, p011, color)
        addQuad(p100, p000, p010, p110, color)
        addQuad(p000, p001, p011, p010, color)
        addQuad(p101, p100, p110, p111, color)
        addQuad(p011, p111, p110, p010, color)
        addQuad(p000, p100, p101, p001, color)
    }

    fun addCylinder(
        baseCenter: Vec3,
        bottomRadius: Float,
        topRadius: Float,
        height: Float,
        color: RgbColor,
        segments: Int = 8,
    ) {
        val y0 = baseCenter.y
        val y1 = baseCenter.y + height
        val bottomCenter = Vec3(baseCenter.x, y0, baseCenter.z)
        val topCenter = Vec3(baseCenter.x, y1, baseCenter.z)

        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val c0 = cos(a0)
            val s0 = sin(a0)
            val c1 = cos(a1)
            val s1 = sin(a1)

            val b0 = Vec3(baseCenter.x + bottomRadius * c0, y0, baseCenter.z + bottomRadius * s0)
            val b1 = Vec3(baseCenter.x + bottomRadius * c1, y0, baseCenter.z + bottomRadius * s1)
            val t0 = Vec3(baseCenter.x + topRadius * c0, y1, baseCenter.z + topRadius * s0)
            val t1 = Vec3(baseCenter.x + topRadius * c1, y1, baseCenter.z + topRadius * s1)

            if (bottomRadius > 1e-4f && topRadius > 1e-4f) {
                addQuad(b1, b0, t0, t1, color)
            } else if (bottomRadius > 1e-4f) {
                addTriangle(b1, b0, topCenter, color)
            }
            if (bottomRadius > 1e-4f) {
                addTriangle(bottomCenter, b0, b1, color)
            }
            if (topRadius > 1e-4f) {
                addTriangle(topCenter, t1, t0, color)
            }
        }
    }

    fun addOctahedron(
        center: Vec3,
        radius: Float,
        color: RgbColor,
        scaleY: Float = 1f,
    ) {
        val top = Vec3(center.x, center.y + radius * scaleY, center.z)
        val bot = Vec3(center.x, center.y - radius * scaleY, center.z)
        val px = Vec3(center.x + radius, center.y, center.z)
        val nx = Vec3(center.x - radius, center.y, center.z)
        val pz = Vec3(center.x, center.y, center.z + radius)
        val nz = Vec3(center.x, center.y, center.z - radius)

        addTriangle(pz, px, top, color)
        addTriangle(px, nz, top, color)
        addTriangle(nz, nx, top, color)
        addTriangle(nx, pz, top, color)
        addTriangle(px, pz, bot, color)
        addTriangle(nz, px, bot, color)
        addTriangle(nx, nz, bot, color)
        addTriangle(pz, nx, bot, color)
    }

    fun addRing(
        center: Vec3,
        innerRadius: Float,
        outerRadius: Float,
        thickness: Float,
        color: RgbColor,
        segments: Int = 16,
    ) {
        val y0 = center.y - thickness * 0.5f
        val y1 = center.y + thickness * 0.5f
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val c0 = cos(a0)
            val s0 = sin(a0)
            val c1 = cos(a1)
            val s1 = sin(a1)

            val ob0 = Vec3(center.x + outerRadius * c0, y0, center.z + outerRadius * s0)
            val ob1 = Vec3(center.x + outerRadius * c1, y0, center.z + outerRadius * s1)
            val ot0 = Vec3(center.x + outerRadius * c0, y1, center.z + outerRadius * s0)
            val ot1 = Vec3(center.x + outerRadius * c1, y1, center.z + outerRadius * s1)
            val it0 = Vec3(center.x + innerRadius * c0, y1, center.z + innerRadius * s0)
            val it1 = Vec3(center.x + innerRadius * c1, y1, center.z + innerRadius * s1)

            addQuad(ob1, ob0, ot0, ot1, color)
            addQuad(ot1, ot0, it0, it1, color)
        }
    }

    fun addGroundShadowDisc(
        radius: Float,
        yOffset: Float = 0.006f,
    ) {
        val shadowColor = RgbColor(0.08f, 0.10f, 0.11f)
        val segments = 12
        val center = Vec3(0f, yOffset, 0f)
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val p0 = Vec3(radius * cos(a0), yOffset, radius * sin(a0))
            val p1 = Vec3(radius * cos(a1), yOffset, radius * sin(a1))
            addTriangle(center, p1, p0, shadowColor)
        }
    }

    fun build(): MeshData {
        val vertexCount = pos.size / 3
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (i in 0 until vertexCount) {
            val y = pos[i * 3 + 1]
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        val centerY = if (vertexCount > 0) (minY + maxY) * 0.5f else 0f
        var maxDistSq = 0.04f
        for (i in 0 until vertexCount) {
            val x = pos[i * 3]
            val y = pos[i * 3 + 1] - centerY
            val z = pos[i * 3 + 2]
            maxDistSq = max(maxDistSq, x * x + y * y + z * z)
        }
        return MeshData(
            positions = pos.toFloatArray(),
            normals = norm.toFloatArray(),
            colors = col.toFloatArray(),
            vertexCount = vertexCount,
            boundingRadius = sqrt(maxDistSq),
            boundingCenterY = centerY,
        )
    }

    private fun emitVertex(
        p: Vec3,
        nx: Float,
        ny: Float,
        nz: Float,
        color: RgbColor,
    ) {
        pos.add(p.x)
        pos.add(p.y)
        pos.add(p.z)
        norm.add(nx)
        norm.add(ny)
        norm.add(nz)
        col.add(color.r)
        col.add(color.g)
        col.add(color.b)
    }
}
