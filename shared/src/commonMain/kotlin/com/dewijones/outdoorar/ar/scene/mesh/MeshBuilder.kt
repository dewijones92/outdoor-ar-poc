package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class Surface(
    val r: Float,
    val g: Float,
    val b: Float,
    val material: Material = Material.PLAIN,
) {
    fun shaded(factor: Float): Surface =
        copy(
            r = (r * factor).coerceIn(0f, 1f),
            g = (g * factor).coerceIn(0f, 1f),
            b = (b * factor).coerceIn(0f, 1f),
        )
}

data class Footprint(
    val centerX: Float,
    val centerZ: Float,
    val halfX: Float,
    val halfZ: Float,
)

data class MeshData(
    val positions: FloatArray,
    val normals: FloatArray,
    val colors: FloatArray,
    val surfaces: FloatArray,
    val vertexCount: Int,
    val shadowDiscVertices: Int,
    val footprints: List<Footprint>,
    val boundingRadius: Float,
    val boundingCenterY: Float,
) {
    // Too big to hold in a ball or a ring: people stand inside it, among other objects.
    val canBeEntered: Boolean
        get() = boundingRadius > LARGEST_THING_TO_WALK_AROUND

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MeshData) return false
        return vertexCount == other.vertexCount &&
            shadowDiscVertices == other.shadowDiscVertices &&
            footprints == other.footprints &&
            boundingRadius == other.boundingRadius &&
            boundingCenterY == other.boundingCenterY &&
            positions.contentEquals(other.positions) &&
            normals.contentEquals(other.normals) &&
            colors.contentEquals(other.colors) &&
            surfaces.contentEquals(other.surfaces)
    }

    override fun hashCode(): Int {
        var result = positions.contentHashCode()
        result = 31 * result + normals.contentHashCode()
        result = 31 * result + colors.contentHashCode()
        result = 31 * result + surfaces.contentHashCode()
        result = 31 * result + vertexCount
        return result
    }

    private companion object {
        const val LARGEST_THING_TO_WALK_AROUND = 8f
    }
}

private class FloatRow {
    private var values = FloatArray(1_536)
    private var size = 0

    fun add(value: Float) {
        if (size == values.size) values = values.copyOf(values.size * 2)
        values[size++] = value
    }

    fun add(value: Vec3) {
        add(value.x)
        add(value.y)
        add(value.z)
    }

    fun toFloatArray(): FloatArray = values.copyOf(size)
}

private class VertexRows {
    val positions = FloatRow()
    val normals = FloatRow()
    val colors = FloatRow()
    val surfaces = FloatRow()
}

private class Part(
    val at: Vec3 = Vec3.ZERO,
    val turn: Degrees = Degrees.ZERO,
) {
    fun place(point: Vec3): Vec3 = turned(point) + at

    fun turned(direction: Vec3): Vec3 = if (turn == Degrees.ZERO) direction else direction.turnedClockwise(turn)
}

class MeshBuilder {
    private val body = VertexRows()
    private val shadowDisc = VertexRows()
    private val footprints = mutableListOf<Footprint>()
    private var rows = body
    private var part = Part()
    private var alongGrain = UP

    fun addPart(
        at: Vec3,
        turn: Degrees = Degrees.ZERO,
        addThings: MeshBuilder.() -> Unit,
    ) {
        val outer = part
        part = Part(outer.place(at), outer.turn + turn)
        addThings()
        part = outer
    }

    fun addTriangle(
        a: Vec3,
        b: Vec3,
        c: Vec3,
        color: Surface,
    ) {
        val normal = (b - a).cross(c - a)
        val length = normal.length()
        if (length < 1e-6f) return
        val unit = normal * (1f / length)
        for (corner in listOf(a, b, c)) emitVertex(corner, unit, unit, color)
    }

    private fun addSmoothQuad(
        corners: List<Vec3>,
        normals: List<Vec3>,
        color: Surface,
    ) {
        val across = (corners[1] - corners[0]).cross(corners[2] - corners[0])
        val face = across * (1f / max(across.length(), 1e-6f))
        for (corner in listOf(0, 1, 2, 0, 2, 3)) emitVertex(corners[corner], normals[corner], face, color)
    }

    fun addQuad(
        a: Vec3,
        b: Vec3,
        c: Vec3,
        d: Vec3,
        color: Surface,
    ) {
        addTriangle(a, b, c, color)
        addTriangle(a, c, d, color)
    }

    fun addBox(
        center: Vec3,
        size: Vec3,
        color: Surface,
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

        alongGrain = longestSide(size)
        addQuad(p001, p101, p111, p011, color)
        addQuad(p100, p000, p010, p110, color)
        addQuad(p000, p001, p011, p010, color)
        addQuad(p101, p100, p110, p111, color)
        addQuad(p011, p111, p110, p010, color)
        addQuad(p000, p100, p101, p001, color)
        alongGrain = UP
    }

    fun addBeam(
        from: Vec3,
        to: Vec3,
        width: Float,
        color: Surface,
        height: Float = width,
    ) {
        val along = (to - from) * (1f / max((to - from).length(), 1e-6f))
        val sideways = if (abs(along.y) > 0.99f) Vec3(1f, 0f, 0f) else UP.cross(along)
        val side = sideways * (width * 0.5f / sideways.length())
        val up = along.cross(side * (2f / width)) * (height * 0.5f)
        val near = listOf(from - side - up, from + side - up, from + side + up, from - side + up)
        val far = near.map { it + (to - from) }
        alongGrain = along
        for (i in 0 until 4) {
            val next = (i + 1) % 4
            addQuad(near[i], near[next], far[next], far[i], color)
        }
        addQuad(near[0], near[3], near[2], near[1], color)
        addQuad(far[0], far[1], far[2], far[3], color)
        alongGrain = UP
    }

    fun addHipRoof(
        center: Vec3,
        halfX: Float,
        halfZ: Float,
        height: Float,
        color: Surface,
        halfRidge: Float = 0f,
    ) {
        val (x, y, z) = center
        val frontLeft = Vec3(x - halfX, y, z + halfZ)
        val frontRight = Vec3(x + halfX, y, z + halfZ)
        val backRight = Vec3(x + halfX, y, z - halfZ)
        val backLeft = Vec3(x - halfX, y, z - halfZ)
        val ridgeLeft = Vec3(x - halfRidge, y + height, z)
        val ridgeRight = Vec3(x + halfRidge, y + height, z)
        addQuad(frontLeft, frontRight, ridgeRight, ridgeLeft, color)
        addQuad(backRight, backLeft, ridgeLeft, ridgeRight, color)
        addTriangle(frontRight, backRight, ridgeRight, color)
        addTriangle(backLeft, frontLeft, ridgeLeft, color)
        addQuad(backLeft, backRight, frontRight, frontLeft, color)
    }

    fun addCylinder(
        baseCenter: Vec3,
        bottomRadius: Float,
        topRadius: Float,
        height: Float,
        color: Surface,
        segments: Int = 8,
        hasEnds: Boolean = true,
    ) {
        val y0 = baseCenter.y
        val y1 = baseCenter.y + height
        val bottomCenter = Vec3(baseCenter.x, y0, baseCenter.z)
        val topCenter = Vec3(baseCenter.x, y1, baseCenter.z)
        val slant = 1f / hypot(height, bottomRadius - topRadius)

        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val c0 = cos(a0)
            val s0 = sin(a0)
            val c1 = cos(a1)
            val s1 = sin(a1)
            val n0 = Vec3(c0 * height, bottomRadius - topRadius, s0 * height) * slant
            val n1 = Vec3(c1 * height, bottomRadius - topRadius, s1 * height) * slant

            val b0 = Vec3(baseCenter.x + bottomRadius * c0, y0, baseCenter.z + bottomRadius * s0)
            val b1 = Vec3(baseCenter.x + bottomRadius * c1, y0, baseCenter.z + bottomRadius * s1)
            val t0 = Vec3(baseCenter.x + topRadius * c0, y1, baseCenter.z + topRadius * s0)
            val t1 = Vec3(baseCenter.x + topRadius * c1, y1, baseCenter.z + topRadius * s1)

            if (bottomRadius > 1e-4f && topRadius > 1e-4f) {
                addSmoothQuad(listOf(b1, b0, t0, t1), listOf(n1, n0, n0, n1), color)
            } else if (bottomRadius > 1e-4f) {
                addTriangle(b1, b0, topCenter, color)
            }
            if (hasEnds && bottomRadius > 1e-4f) {
                addTriangle(bottomCenter, b0, b1, color)
            }
            if (hasEnds && topRadius > 1e-4f) {
                addTriangle(topCenter, t1, t0, color)
            }
        }
    }

    fun addOctahedron(
        center: Vec3,
        radius: Float,
        color: Surface,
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
        color: Surface,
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

    // Only for apps that draw no real shadows. It comes first in the mesh, so that an app that does can leave it out.
    fun addGroundShadowDisc(
        radius: Float,
        yOffset: Float = 0.006f,
    ) {
        rows = shadowDisc
        val shadowColor = Surface(0.08f, 0.10f, 0.11f)
        val segments = 12
        val center = Vec3(0f, yOffset, 0f)
        for (i in 0 until segments) {
            val a0 = (2.0 * PI * i / segments).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segments).toFloat()
            val p0 = Vec3(radius * cos(a0), yOffset, radius * sin(a0))
            val p1 = Vec3(radius * cos(a1), yOffset, radius * sin(a1))
            addTriangle(center, p1, p0, shadowColor)
        }
        rows = body
    }

    fun addFootprint(footprint: Footprint) {
        val radians = part.turn.toRadians().value
        val along = abs(cos(radians))
        val across = abs(sin(radians))
        val middle = part.place(Vec3(footprint.centerX, 0f, footprint.centerZ))
        footprints +=
            Footprint(
                centerX = middle.x,
                centerZ = middle.z,
                halfX = footprint.halfX * along + footprint.halfZ * across,
                halfZ = footprint.halfX * across + footprint.halfZ * along,
            )
    }

    fun build(): MeshData {
        val disc = shadowDisc.positions.toFloatArray()
        val positions = disc + body.positions.toFloatArray()
        val vertexCount = positions.size / 3
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (i in 0 until vertexCount) {
            val y = positions[i * 3 + 1]
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        val centerY = if (vertexCount > 0) (minY + maxY) * 0.5f else 0f
        var maxDistSq = 0.04f
        for (i in 0 until vertexCount) {
            val x = positions[i * 3]
            val y = positions[i * 3 + 1] - centerY
            val z = positions[i * 3 + 2]
            maxDistSq = max(maxDistSq, x * x + y * y + z * z)
        }
        return MeshData(
            positions = positions,
            normals = shadowDisc.normals.toFloatArray() + body.normals.toFloatArray(),
            colors = shadowDisc.colors.toFloatArray() + body.colors.toFloatArray(),
            surfaces = shadowDisc.surfaces.toFloatArray() + body.surfaces.toFloatArray(),
            vertexCount = vertexCount,
            shadowDiscVertices = disc.size / 3,
            footprints = footprints.ifEmpty { listOfNotNull(footprintOf(body.positions.toFloatArray())) },
            boundingRadius = sqrt(maxDistSq),
            boundingCenterY = centerY,
        )
    }

    private fun footprintOf(positions: FloatArray): Footprint? {
        val low = (positions.indices step 3).filter { positions[it + 1] < TOUCHES_GROUND_BELOW }
        if (low.isEmpty()) return null
        val left = low.minOf { positions[it] }
        val right = low.maxOf { positions[it] }
        val back = low.minOf { positions[it + 2] }
        val front = low.maxOf { positions[it + 2] }
        return Footprint(
            centerX = (left + right) * 0.5f,
            centerZ = (back + front) * 0.5f,
            halfX = (right - left) * 0.5f,
            halfZ = (front - back) * 0.5f,
        )
    }

    private fun emitVertex(
        point: Vec3,
        normal: Vec3,
        faceNormal: Vec3,
        color: Surface,
    ) {
        val grain = if (color.material == Material.WOOD) grainOfWood(point) else grainOfFace(point, faceNormal)
        rows.positions.add(part.place(point))
        rows.normals.add(part.turned(normal))
        rows.colors.add(color.r)
        rows.colors.add(color.g)
        rows.colors.add(color.b)
        rows.surfaces.add(grain)
        rows.surfaces.add(color.material.code.toFloat())
    }

    private fun grainOfWood(point: Vec3): Vec3 {
        val across = if (abs(alongGrain.x) > 0.9f) UP else alongGrain.cross(Vec3(1f, 0f, 0f))
        val side = across * (1f / across.length())
        return Vec3(point.dot(alongGrain.cross(side)), point.dot(alongGrain), point.dot(side))
    }

    // Across a face runs level, and up it follows the slope. A face that lies flat has no up, so it takes x and z.
    private fun grainOfFace(
        point: Vec3,
        faceNormal: Vec3,
    ): Vec3 {
        val level = hypot(faceNormal.x, faceNormal.z)
        if (level < 0.2f) return Vec3(point.x, point.z, 0f)
        return Vec3((point.z * faceNormal.x - point.x * faceNormal.z) / level, point.y / level, 0f)
    }

    private fun longestSide(size: Vec3): Vec3 =
        when (max(size.x, max(size.y, size.z))) {
            size.y -> UP
            size.x -> Vec3(1f, 0f, 0f)
            else -> Vec3(0f, 0f, 1f)
        }

    private companion object {
        const val TOUCHES_GROUND_BELOW = 0.3f
        val UP = Vec3(0f, 1f, 0f)
    }
}
