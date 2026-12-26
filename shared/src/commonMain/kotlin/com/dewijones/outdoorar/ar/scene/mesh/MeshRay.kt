package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.Vec3
import kotlin.math.abs

// A ray in the mesh's own space. The direction is as long there as one metre is in the world, so that every distance
// comes out in metres of the world, whatever the scale of the object.
internal class MeshRay(
    private val origin: Vec3,
    private val direction: Vec3,
) {
    fun distanceTo(mesh: MeshData): Float? {
        var nearest = Float.POSITIVE_INFINITY
        for (first in mesh.shadowDiscVertices until mesh.vertexCount step 3) {
            val distance = distanceTo(mesh.cornerAt(first), mesh.cornerAt(first + 1), mesh.cornerAt(first + 2))
            if (distance != null && distance < nearest) nearest = distance
        }
        return nearest.takeIf { it.isFinite() }
    }

    // Möller and Trumbore: the place on the triangle is a + u * ab + v * ac, solved together with the distance.
    private fun distanceTo(
        a: Vec3,
        b: Vec3,
        c: Vec3,
    ): Float? {
        val ab = b - a
        val ac = c - a
        val across = direction.cross(ac)
        val determinant = ab.dot(across)
        if (abs(determinant) < EDGE_ON) return null
        val fromCorner = origin - a
        val u = fromCorner.dot(across) / determinant
        val around = fromCorner.cross(ab)
        val v = direction.dot(around) / determinant
        val distance = ac.dot(around) / determinant
        val isInside = u >= 0f && v >= 0f && u + v <= 1f
        return distance.takeIf { isInside && it > NEAREST }
    }

    private fun MeshData.cornerAt(vertex: Int): Vec3 =
        Vec3(positions[vertex * 3], positions[vertex * 3 + 1], positions[vertex * 3 + 2])

    private companion object {
        const val EDGE_ON = 1e-9f
        const val NEAREST = 0.05f
    }
}
