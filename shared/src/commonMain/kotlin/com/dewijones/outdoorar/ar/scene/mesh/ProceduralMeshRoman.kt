package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Vec3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun onCircle(
    index: Int,
    count: Int,
    radius: Float,
    height: Float,
): Vec3 {
    val angle = (2.0 * PI * index / count).toFloat()
    return Vec3(radius * cos(angle), height, radius * sin(angle))
}

internal fun buildWatchtowerMesh(): MeshData =
    MeshBuilder().apply {
        addGroundShadowDisc(1.25f)
        addBox(Vec3(0f, 0.25f, 0f), Vec3(1.75f, 0.5f, 1.75f), RomanSurfaces.WALL_STONE)
        addBox(Vec3(0f, 0.53f, 0f), Vec3(1.85f, 0.08f, 1.85f), RomanSurfaces.EDGE_STONE)
        addTimberTower(
            TowerSize(half = 0.72f, deck = 2.3f, parapet = 0.55f, headroom = 1.2f, roof = 0.65f, post = 0.16f),
            RomanSurfaces.TILES,
        )
        for (side in listOf(-0.2f, 0.2f)) {
            addBeam(Vec3(side, 0.57f, 0.98f), Vec3(side, 2.55f, 0.84f), 0.05f, RomanSurfaces.LOG)
        }
        for (rung in 0 until 7) {
            val share = (rung + 0.5f) / 7f
            val middle = Vec3(0f, 0.57f, 0.98f).lerp(Vec3(0f, 2.55f, 0.84f), share)
            addBox(middle, Vec3(0.40f, 0.035f, 0.035f), RomanSurfaces.PLANK)
        }
    }.build()

internal fun buildPalisadeWallMesh(): MeshData =
    MeshBuilder().apply {
        addGroundShadowDisc(1.4f)
        addPalisade(halfLength = 1.3f, height = 2.17f, logRadius = 0.105f, segments = 8)
    }.build()

internal fun buildFortGatehouseMesh(): MeshData =
    MeshBuilder().apply {
        addGroundShadowDisc(2.0f)
        for (side in listOf(-1f, 1f)) {
            val x = side * 1.27f
            addBox(Vec3(x, 1.45f, 0f), Vec3(1.08f, 2.9f, 1.1f), RomanSurfaces.WALL_STONE)
            addBox(Vec3(x, 0.10f, 0f), Vec3(1.18f, 0.20f, 1.2f), RomanSurfaces.EDGE_STONE)
            addBox(Vec3(x, 2.02f, 0f), Vec3(1.16f, 0.09f, 1.18f), RomanSurfaces.EDGE_STONE)
            addHipRoof(Vec3(x, 2.9f, 0f), 0.68f, 0.70f, 0.62f, RomanSurfaces.TILES)
            for (z in listOf(-0.555f, 0.555f)) {
                addBox(Vec3(x, 2.48f, z), Vec3(0.24f, 0.42f, 0.03f), RomanSurfaces.DARKNESS)
            }
            addPart(Vec3(side * 0.70f, 0f, -0.45f), Degrees(-side * 72f)) { addGateLeaf(-side * 0.32f) }
        }
        addBox(Vec3(0f, 2.22f, 0f), Vec3(1.5f, 0.22f, 0.8f), RomanSurfaces.DARK_TIMBER)
        for (z in listOf(-0.36f, 0.36f)) {
            addBox(Vec3(0f, 2.52f, z), Vec3(1.5f, 0.42f, 0.07f), RomanSurfaces.PLANK)
        }
        addFootprint(Footprint(centerX = -1.27f, centerZ = 0f, halfX = 0.59f, halfZ = 0.6f))
        addFootprint(Footprint(centerX = 1.27f, centerZ = 0f, halfX = 0.59f, halfZ = 0.6f))
    }.build()

private fun MeshBuilder.addGateLeaf(middle: Float) {
    addBox(Vec3(middle, 1.03f, 0f), Vec3(0.64f, 2.0f, 0.06f), RomanSurfaces.PLANK)
    for (height in listOf(0.45f, 1.65f)) {
        addBox(Vec3(middle, height, 0f), Vec3(0.62f, 0.07f, 0.09f), RomanSurfaces.IRON)
    }
}

internal fun buildRomanTentMesh(): MeshData =
    MeshBuilder().apply {
        addGroundShadowDisc(1.35f)
        addLeatherTent(halfWidth = 0.95f, halfLength = 1.1f, wall = 0.42f, ridge = 1.75f)
        addFootprint(Footprint(centerX = 0f, centerZ = 0f, halfX = 0.9f, halfZ = 1.08f))
    }.build()

internal fun buildCampfireMesh(): MeshData =
    MeshBuilder().apply {
        addGroundShadowDisc(0.55f)
        addCampfire()
    }.build()

internal fun buildRomanStandardMesh(): MeshData =
    MeshBuilder().apply {
        addGroundShadowDisc(0.35f)
        addStandard()
    }.build()

internal fun buildStoneCairnMesh(): MeshData =
    MeshBuilder().apply {
        addGroundShadowDisc(0.60f)
        val rows = listOf(7 to 0.36f, 5 to 0.25f, 3 to 0.13f, 1 to 0f)
        for ((row, stones) in rows.withIndex()) {
            val (count, radius) = stones
            for (index in 0 until count) {
                val uneven = unevenness(index * 3 + row)
                val place = onCircle(index, count, radius, 0.11f + 0.19f * row)
                addPart(place, Degrees(47f * index + 31f * row)) {
                    addOctahedron(
                        Vec3.ZERO,
                        0.21f + 0.02f * uneven,
                        RomanSurfaces.ROCK.shaded(1f + 0.12f * uneven),
                        0.62f,
                    )
                }
            }
        }
        addCylinder(Vec3(0f, 0f, 0f), 0.40f, 0.10f, 0.62f, RomanSurfaces.EDGE_STONE.shaded(0.8f), 9)
    }.build()

internal fun buildStoneArchwayMesh(): MeshData =
    MeshBuilder().apply {
        val stone = RomanSurfaces.WALL_STONE
        val edge = RomanSurfaces.EDGE_STONE
        addGroundShadowDisc(1.4f)
        for (side in listOf(-0.95f, 0.95f)) {
            addBox(Vec3(side, 0.72f, 0f), Vec3(0.52f, 1.44f, 0.58f), stone)
            addBox(Vec3(side, 0.09f, 0f), Vec3(0.60f, 0.18f, 0.66f), edge)
            addBox(Vec3(side, 1.47f, 0f), Vec3(0.60f, 0.08f, 0.66f), edge)
        }
        addArchedWall(opening = 0.69f, halfWidth = 1.21f, springing = 1.51f, top = 2.60f, halfDepth = 0.29f)
        addBox(Vec3(0f, 2.65f, 0f), Vec3(2.62f, 0.10f, 0.70f), edge)
        addBox(Vec3(0f, 2.77f, 0f), Vec3(2.50f, 0.14f, 0.62f), stone)
        addFootprint(Footprint(centerX = -0.95f, centerZ = 0f, halfX = 0.3f, halfZ = 0.33f))
        addFootprint(Footprint(centerX = 0.95f, centerZ = 0f, halfX = 0.3f, halfZ = 0.33f))
    }.build()

private fun MeshBuilder.addArchedWall(
    opening: Float,
    halfWidth: Float,
    springing: Float,
    top: Float,
    halfDepth: Float,
) {
    val stone = RomanSurfaces.WALL_STONE
    val steps = 14
    val arch =
        (0..steps).map { step ->
            val angle = (PI * step / steps).toFloat()
            Vec3(opening * cos(angle), springing + opening * sin(angle), 0f)
        }
    for ((right, left) in arch.zipWithNext()) {
        addWallAbove(left, right, top, halfDepth, stone)
    }
    addWallAbove(Vec3(-halfWidth, springing, 0f), Vec3(-opening, springing, 0f), top, halfDepth, stone)
    addWallAbove(Vec3(opening, springing, 0f), Vec3(halfWidth, springing, 0f), top, halfDepth, stone)
    for (side in listOf(-halfWidth, halfWidth)) {
        addBox(Vec3(side, (springing + top) * 0.5f, 0f), Vec3(0.02f, top - springing, 2f * halfDepth), stone)
    }
    val wedges = 10
    for (wedge in 0 until wedges) {
        val angle = (PI * (wedge + 0.5) / wedges).toFloat()
        val outwards = Vec3(cos(angle), sin(angle), 0f)
        val middle = Vec3(0f, springing, 0f)
        addBeam(
            from = middle + outwards * opening,
            to = middle + outwards * (opening + 0.26f),
            width = 2f * halfDepth + 0.05f,
            color = RomanSurfaces.EDGE_STONE.shaded(1f + 0.08f * unevenness(wedge)),
            height = 0.27f,
        )
    }
}

private fun MeshBuilder.addWallAbove(
    left: Vec3,
    right: Vec3,
    top: Float,
    halfDepth: Float,
    color: Surface,
) {
    val front = Vec3(0f, 0f, halfDepth)
    val highLeft = left.copy(y = top)
    val highRight = right.copy(y = top)
    addQuad(left + front, right + front, highRight + front, highLeft + front, color)
    addQuad(right - front, left - front, highLeft - front, highRight - front, color)
    addQuad(left - front, right - front, right + front, left + front, color)
}
