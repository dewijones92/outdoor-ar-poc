package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.Vec3
import kotlin.math.abs
import kotlin.math.ceil

internal object RomanSurfaces {
    val LOG = Surface(0.50f, 0.37f, 0.24f, Material.WOOD)
    val PLANK = Surface(0.60f, 0.45f, 0.29f, Material.WOOD)
    val DARK_TIMBER = Surface(0.37f, 0.26f, 0.16f, Material.WOOD)
    val WALL_STONE = Surface(0.70f, 0.67f, 0.60f, Material.MASONRY)
    val EDGE_STONE = Surface(0.56f, 0.53f, 0.47f, Material.ROCK)
    val ROCK = Surface(0.60f, 0.59f, 0.55f, Material.ROCK)
    val TILES = Surface(0.72f, 0.36f, 0.24f, Material.TILE)
    val STRAW = Surface(0.70f, 0.59f, 0.37f, Material.THATCH)
    val HIDE = Surface(0.70f, 0.54f, 0.36f, Material.LEATHER)
    val RED_CLOTH = Surface(0.68f, 0.14f, 0.13f, Material.CLOTH)
    val GOLD = Surface(0.92f, 0.75f, 0.30f, Material.METAL)
    val IRON = Surface(0.33f, 0.34f, 0.36f, Material.METAL)
    val PLASTER = Surface(0.84f, 0.79f, 0.68f, Material.ROCK)
    val GRASS = Surface(0.36f, 0.45f, 0.21f, Material.TURF)
    val ROPE = Surface(0.72f, 0.62f, 0.43f)
    val DARKNESS = Surface(0.10f, 0.08f, 0.06f)
}

internal class TowerSize(
    val half: Float,
    val deck: Float,
    val parapet: Float,
    val headroom: Float,
    val roof: Float,
    val post: Float,
)

// Neighbouring logs and stones differ a little, but always in the same way, so that a mesh is the same every time.
internal fun unevenness(index: Int): Float = ((index * 37).mod(11) - 5) / 5f

internal fun MeshBuilder.addPalisade(
    halfLength: Float,
    height: Float,
    logRadius: Float,
    segments: Int,
) {
    val narrowest = logRadius * 0.95f
    val count = ceil(halfLength / (narrowest * 0.99f)).toInt()
    val apart = 2f * halfLength / count
    val tip = logRadius * 2.4f
    for (index in 0 until count) {
        val uneven = unevenness(index)
        val x = -halfLength + (index + 0.5f) * apart
        val top = height - tip + uneven * 0.05f
        val color = RomanSurfaces.LOG.shaded(1f + 0.09f * uneven)
        val point = Vec3(x, top, 0f)
        addCylinder(Vec3(x, 0f, 0f), logRadius, narrowest, top, color, segments, hasEnds = false)
        addCylinder(point, narrowest, 0f, tip, color.shaded(1.18f), segments, hasEnds = false)
    }
    for (share in listOf(0.34f, 0.74f)) {
        addBox(
            Vec3(0f, height * share, -logRadius * 1.35f),
            Vec3(2f * halfLength, logRadius * 1.2f, logRadius * 0.8f),
            RomanSurfaces.DARK_TIMBER,
        )
    }
}

internal fun MeshBuilder.addTimberTower(
    size: TowerSize,
    roof: Surface,
) {
    val half = size.half
    val eaves = size.deck + size.headroom
    for (x in listOf(-half, half)) {
        for (z in listOf(-half, half)) {
            addBox(Vec3(x, eaves * 0.5f, z), Vec3(size.post, eaves, size.post), RomanSurfaces.LOG)
        }
    }
    addBox(
        Vec3(0f, size.deck, 0f),
        Vec3(2f * half + 0.3f, size.post * 0.6f, 2f * half + 0.3f),
        RomanSurfaces.PLANK,
    )
    val low = size.deck * 0.12f
    val high = size.deck * 0.9f
    for (side in listOf(-half, half)) {
        val brace = size.post * 0.55f
        addBeam(Vec3(-half, low, side), Vec3(half, high, side), brace, RomanSurfaces.DARK_TIMBER)
        addBeam(Vec3(half, low, side), Vec3(-half, high, side), brace, RomanSurfaces.DARK_TIMBER)
        addBeam(Vec3(side, low, -half), Vec3(side, high, half), brace, RomanSurfaces.DARK_TIMBER)
        addBeam(Vec3(side, low, half), Vec3(side, high, -half), brace, RomanSurfaces.DARK_TIMBER)
        addParapetSides(size, side)
    }
    addHipRoof(Vec3(0f, eaves, 0f), half * 1.35f, half * 1.35f, size.roof, roof)
}

private fun MeshBuilder.addParapetSides(
    size: TowerSize,
    side: Float,
) {
    val boards = 3
    val board = size.parapet / boards
    val length = 2f * size.half + size.post
    for (row in 0 until boards) {
        val y = size.deck + size.post * 0.3f + (row + 0.5f) * board
        val color = RomanSurfaces.PLANK.shaded(1f + 0.08f * unevenness(row))
        addBox(Vec3(0f, y, side), Vec3(length, board * 0.92f, size.post * 0.4f), color)
        addBox(Vec3(side, y, 0f), Vec3(size.post * 0.4f, board * 0.92f, length), color)
    }
}

internal fun MeshBuilder.addLadder(
    foot: Vec3,
    top: Vec3,
    rungs: Int,
) {
    for (side in listOf(-0.2f, 0.2f)) {
        val sideways = Vec3(side, 0f, 0f)
        addBeam(foot + sideways, top + sideways, 0.05f, RomanSurfaces.LOG)
    }
    for (rung in 0 until rungs) {
        addBox(foot.lerp(top, (rung + 0.5f) / rungs), Vec3(0.40f, 0.035f, 0.035f), RomanSurfaces.PLANK)
    }
}

// It hangs at x = 0 and reaches to size.x, which may be to either side.
internal fun MeshBuilder.addGateLeaf(size: Vec3) {
    val width = abs(size.x)
    val middle = size.x * 0.5f
    addBox(Vec3(middle, 0.03f + size.y * 0.5f, 0f), Vec3(width, size.y, size.z), RomanSurfaces.PLANK)
    for (share in listOf(0.225f, 0.825f)) {
        addBox(Vec3(middle, size.y * share, 0f), Vec3(width - 0.02f, 0.07f, size.z + 0.03f), RomanSurfaces.IRON)
    }
}

// The way in is on the +z side. The sheets are seen from both sides, so the open flaps show the inside.
internal fun MeshBuilder.addLeatherTent(
    halfWidth: Float,
    halfLength: Float,
    wall: Float,
    ridge: Float,
) {
    val hide = RomanSurfaces.HIDE
    val topBack = Vec3(0f, ridge, -halfLength)
    val topFront = Vec3(0f, ridge, halfLength)
    for (side in listOf(-1f, 1f)) {
        val eaves = side * halfWidth
        val foot = eaves * 0.94f
        val eavesFront = Vec3(eaves, wall, halfLength)
        val eavesBack = Vec3(eaves, wall, -halfLength)
        val footFront = Vec3(foot, 0f, halfLength * 0.98f)
        val footBack = Vec3(foot, 0f, -halfLength * 0.98f)
        addQuad(eavesFront, eavesBack, topBack, topFront, hide)
        addQuad(footFront, footBack, eavesBack, eavesFront, hide.shaded(0.88f))
        addQuad(Vec3(0f, 0f, -halfLength), footBack, eavesBack, topBack, hide.shaded(0.94f))
        val flap = Vec3(eaves * 0.42f, 0f, halfLength + halfWidth * 0.22f)
        addQuad(flap, footFront, eavesFront, topFront, hide.shaded(1.06f))
        for (z in listOf(-0.8f, 0f, 0.8f)) {
            val tied = Vec3(eaves, wall, z * halfLength)
            val peg = Vec3(eaves * 1.35f, 0f, z * halfLength)
            addBeam(tied, peg, 0.018f, RomanSurfaces.ROPE)
            addBox(peg + Vec3(0f, 0.05f, 0f), Vec3(0.04f, 0.10f, 0.04f), RomanSurfaces.DARK_TIMBER)
        }
    }
    val pole = 0.035f + 0.015f * halfWidth
    addBox(Vec3(0f, ridge, 0f), Vec3(pole, pole, 2f * halfLength + 0.24f), RomanSurfaces.LOG)
    for (z in listOf(-halfLength, halfLength)) {
        addCylinder(Vec3(0f, 0f, z), pole, pole * 0.9f, ridge + 0.1f, RomanSurfaces.LOG, 6)
    }
}

internal fun MeshBuilder.addStandard() {
    val pole = RomanSurfaces.LOG
    val gold = RomanSurfaces.GOLD
    addCylinder(Vec3.ZERO, 0.035f, 0.03f, 2.3f, pole, 8)
    addBox(Vec3(0f, 2.02f, 0.02f), Vec3(0.78f, 0.05f, 0.05f), gold)
    addBox(Vec3(0f, 1.62f, 0.05f), Vec3(0.64f, 0.76f, 0.02f), RomanSurfaces.RED_CLOTH)
    addBox(Vec3(0f, 1.25f, 0.05f), Vec3(0.66f, 0.05f, 0.03f), gold)
    for (index in -4..4) addBox(Vec3(index * 0.075f, 1.19f, 0.05f), Vec3(0.035f, 0.08f, 0.02f), gold)
    for (height in listOf(0.82f, 1.02f)) addOctahedron(Vec3(0f, height, 0.045f), 0.085f, gold, 1f)
    addBox(Vec3(0f, 2.32f, 0f), Vec3(0.22f, 0.05f, 0.12f), gold)
    addOctahedron(Vec3(0f, 2.43f, 0f), 0.07f, gold, 1.3f)
    addOctahedron(Vec3(0f, 2.54f, 0.04f), 0.035f, gold)
    for (side in listOf(-1f, 1f)) {
        addBeam(Vec3(side * 0.05f, 2.42f, 0f), Vec3(side * 0.25f, 2.60f, 0f), 0.02f, gold, height = 0.09f)
    }
}

internal fun MeshBuilder.addCampfire() {
    val flame = Surface(0.98f, 0.50f, 0.12f, Material.GLOW)
    val core = Surface(1f, 0.86f, 0.36f, Material.GLOW)
    val stones = 11
    for (index in 0 until stones) {
        val around = onCircle(index, stones, 0.42f, 0.055f)
        addOctahedron(around, 0.10f + 0.012f * unevenness(index), RomanSurfaces.ROCK.shaded(0.86f), 0.75f)
    }
    for (index in 0 until 6) {
        val foot = onCircle(index, 6, 0.27f, 0.05f)
        val top = onCircle(index + 3, 6, 0.05f, 0.36f + 0.03f * unevenness(index))
        addBeam(foot, top, 0.07f, RomanSurfaces.DARK_TIMBER.shaded(0.8f + 0.1f * unevenness(index)))
    }
    addCylinder(Vec3(0f, 0.10f, 0f), 0.17f, 0f, 0.60f, flame, 7)
    addCylinder(Vec3(0.08f, 0.10f, 0.05f), 0.11f, 0f, 0.42f, flame, 6)
    addCylinder(Vec3(-0.07f, 0.10f, -0.05f), 0.11f, 0f, 0.46f, flame, 6)
    addCylinder(Vec3(0f, 0.16f, 0.09f), 0.08f, 0f, 0.34f, core, 6)
}
