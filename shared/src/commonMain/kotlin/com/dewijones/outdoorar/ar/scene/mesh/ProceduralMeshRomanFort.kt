package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.Vec3

private const val WALL_LINE = 14f
private const val BANK_ENDS_AT_GATE = 4f
private const val OUTER_BANK_ENDS_AT_GATE = 2.6f
private const val BANK_TOP = 1.2f
private const val STAKES = 0.1f
private const val WALKWAY_ENDS = 12.2f
private const val GATE_TOWER_X = 2.9f
private const val GATE_DECK = 3.4f

internal val SMALL_ROMAN_FORT_GATE = PositiveMeters.require(WALL_LINE)

private class ProfilePoint(
    val outwards: Float,
    val height: Float,
)

// Cuts through the turf bank and the low bank outside it, from the outside inwards. Outwards counts from the line of
// the wall. The camera's own ground cannot be dug out, so the ditch is the hollow that stays between the two banks.
private val BANK =
    listOf(
        ProfilePoint(0.9f, 0f),
        ProfilePoint(0.35f, BANK_TOP),
        ProfilePoint(-2.0f, BANK_TOP),
        ProfilePoint(-3.4f, 0f),
    )
private val OUTER_BANK =
    listOf(
        ProfilePoint(3.0f, 0f),
        ProfilePoint(2.3f, 0.45f),
        ProfilePoint(1.7f, 0f),
    )

// The gate is on the +z side.
internal fun buildSmallRomanFortMesh(): MeshData =
    MeshBuilder().apply {
        for (side in 0 until 4) {
            addPart(Vec3.ZERO, Degrees(90f * side)) {
                if (side == 0) addGateSide() else addClosedSide()
                addCornerTower()
            }
        }
        addGateway()
        addInside()
    }.build()

private fun MeshBuilder.addClosedSide() {
    addBank(BANK, gapHalf = 0f, RomanSurfaces.GRASS)
    addBank(OUTER_BANK, gapHalf = 0f, RomanSurfaces.GRASS.shaded(0.92f))
    addPart(Vec3(0f, BANK_TOP - 0.08f, WALL_LINE + STAKES)) {
        addPalisade(halfLength = WALL_LINE, height = 1.75f, logRadius = 0.12f, segments = 6)
    }
    addWalkway(-WALKWAY_ENDS, WALKWAY_ENDS)
}

private fun MeshBuilder.addGateSide() {
    addBank(BANK, BANK_ENDS_AT_GATE, RomanSurfaces.GRASS)
    addBank(OUTER_BANK, OUTER_BANK_ENDS_AT_GATE, RomanSurfaces.GRASS.shaded(0.92f))
    val halfLength = (WALL_LINE - BANK_ENDS_AT_GATE) * 0.5f
    for (side in listOf(-1f, 1f)) {
        val middle = side * (BANK_ENDS_AT_GATE + halfLength)
        addPart(Vec3(middle, BANK_TOP - 0.08f, WALL_LINE + STAKES)) {
            addPalisade(halfLength, height = 1.75f, logRadius = 0.12f, segments = 6)
        }
        addPart(Vec3(side * 5.4f, 0f, WALL_LINE - 3.4f)) { addSteps() }
    }
    addWalkway(-WALKWAY_ENDS, -BANK_ENDS_AT_GATE)
    addWalkway(BANK_ENDS_AT_GATE, WALKWAY_ENDS)
}

private fun MeshBuilder.addBank(
    profile: List<ProfilePoint>,
    gapHalf: Float,
    color: Surface,
) {
    val sides = if (gapHalf > 0f) listOf(-1f, 1f) else listOf(0f)
    for ((outer, inner) in profile.zipWithNext()) {
        val outerEnd = WALL_LINE + outer.outwards
        val innerEnd = WALL_LINE + inner.outwards
        for (side in sides) {
            val outerFrom = if (side > 0f) gapHalf else -outerEnd
            val outerTo = if (side < 0f) -gapHalf else outerEnd
            val innerFrom = if (side > 0f) gapHalf else -innerEnd
            val innerTo = if (side < 0f) -gapHalf else innerEnd
            addQuad(
                Vec3(outerFrom, outer.height, outerEnd),
                Vec3(outerTo, outer.height, outerEnd),
                Vec3(innerTo, inner.height, innerEnd),
                Vec3(innerFrom, inner.height, innerEnd),
                color,
            )
        }
    }
    if (gapHalf > 0f) {
        addBankEnd(profile, -gapHalf, facesRight = true, color)
        addBankEnd(profile, gapHalf, facesRight = false, color)
    }
    addBankFootprints(profile, gapHalf)
}

private fun MeshBuilder.addBankEnd(
    profile: List<ProfilePoint>,
    x: Float,
    facesRight: Boolean,
    color: Surface,
) {
    val corners = profile.map { Vec3(x, it.height, WALL_LINE + it.outwards) }
    for ((outer, inner) in corners.drop(1).zipWithNext()) {
        if (facesRight) addTriangle(corners[0], inner, outer, color) else addTriangle(corners[0], outer, inner, color)
    }
}

private fun MeshBuilder.addBankFootprints(
    profile: List<ProfilePoint>,
    gapHalf: Float,
) {
    val outer = WALL_LINE + profile.first().outwards
    val inner = WALL_LINE + profile.last().outwards
    val centerZ = (outer + inner) * 0.5f
    val halfZ = (outer - inner) * 0.5f
    if (gapHalf == 0f) {
        addFootprint(Footprint(centerX = 0f, centerZ = centerZ, halfX = outer, halfZ = halfZ))
        return
    }
    val halfX = (outer - gapHalf) * 0.5f
    for (side in listOf(-1f, 1f)) {
        addFootprint(Footprint(centerX = side * (gapHalf + halfX), centerZ = centerZ, halfX = halfX, halfZ = halfZ))
    }
}

private fun MeshBuilder.addWalkway(
    from: Float,
    to: Float,
) {
    for (board in 0 until 3) {
        addBox(
            Vec3((from + to) * 0.5f, BANK_TOP + 0.03f, WALL_LINE - 0.45f - 0.54f * board),
            Vec3(to - from, 0.06f, 0.5f),
            RomanSurfaces.PLANK.shaded(1f + 0.08f * unevenness(board)),
        )
    }
}

// They lead up the bank from the inside, so they climb towards +z.
private fun MeshBuilder.addSteps() {
    val steps = 6
    for (step in 0 until steps) {
        val height = BANK_TOP * (step + 1) / steps
        addBox(
            Vec3(0f, height * 0.5f, -0.2f + 0.27f * step),
            Vec3(1.3f, height, 0.3f),
            RomanSurfaces.PLANK.shaded(1f + 0.08f * unevenness(step)),
        )
    }
}

private fun MeshBuilder.addCornerTower() {
    val half = 1.3f
    val deck = 3.9f
    addPart(Vec3(WALL_LINE - 0.9f, 0f, WALL_LINE - 0.9f)) {
        addTimberTower(
            TowerSize(half, deck, parapet = 1.0f, headroom = 2.2f, roof = 1.1f, post = 0.22f),
            RomanSurfaces.PLANK.shaded(0.72f),
        )
        addLadder(Vec3(0f, BANK_TOP, -half - 0.85f), Vec3(0f, deck + 0.3f, -half - 0.25f), rungs = 9)
        addFootprint(Footprint(centerX = 0f, centerZ = 0f, halfX = half, halfZ = half))
    }
}

private fun MeshBuilder.addGateway() {
    val half = 1.1f
    val middle = WALL_LINE - 0.4f
    val tower = TowerSize(half, GATE_DECK, parapet = 1.0f, headroom = 2.3f, roof = 1.0f, post = 0.24f)
    for (side in listOf(-1f, 1f)) {
        addPart(Vec3(side * GATE_TOWER_X, 0f, middle)) {
            addTimberTower(tower, RomanSurfaces.PLANK.shaded(0.72f))
            addPart(Vec3(0f, 0f, 0.5f)) {
                addPalisade(halfLength = half, height = GATE_DECK - 0.1f, logRadius = 0.12f, segments = 6)
            }
            addFootprint(Footprint(centerX = 0f, centerZ = 0f, halfX = half + 0.1f, halfZ = half + 0.1f))
        }
        addPart(Vec3(side * 1.64f, 0f, WALL_LINE - 0.6f), Degrees(side * 86f)) {
            addGateLeaf(Vec3(-side * 1.6f, 2.9f, 0.06f))
        }
    }
    val inner = 2f * (GATE_TOWER_X - half) - 0.1f
    for (z in listOf(-half, half)) {
        addBox(Vec3(0f, GATE_DECK - 0.17f, middle + z), Vec3(inner, 0.22f, 0.2f), RomanSurfaces.DARK_TIMBER)
        for (row in 0 until 3) {
            addBox(
                Vec3(0f, GATE_DECK + 0.24f + 0.33f * row, middle + z),
                Vec3(inner, 0.3f, 0.08f),
                RomanSurfaces.PLANK.shaded(1f + 0.08f * unevenness(row)),
            )
        }
    }
    addBox(Vec3(0f, GATE_DECK, middle), Vec3(inner, 0.12f, 2f * half + 0.3f), RomanSurfaces.PLANK)
}

private fun MeshBuilder.addInside() {
    addPart(Vec3(0f, 0f, -0.6f)) {
        addStandard()
        addFootprint(Footprint(centerX = 0f, centerZ = 0f, halfX = 0.06f, halfZ = 0.06f))
    }
    addTentAt(Vec3(0f, 0f, -6.4f), Degrees.ZERO, halfWidth = 2.2f, halfLength = 2.6f, wall = 1.3f, ridge = 3.1f)
    for (z in listOf(-5.6f, -1.2f, 3.2f)) {
        addTentAt(Vec3(7.4f, 0f, z), Degrees(90f), halfWidth = 1.5f, halfLength = 1.6f, wall = 0.7f, ridge = 2.3f)
    }
    addPart(Vec3(-7.6f, 0f, -0.6f), Degrees(-90f)) { addBarracks(halfLength = 6.4f, halfDepth = 2.0f) }
    addPart(Vec3(3.4f, 0f, 6.4f), Degrees(-20f)) {
        addWell()
        addFootprint(Footprint(centerX = 0f, centerZ = 0f, halfX = 0.7f, halfZ = 0.7f))
    }
    addPart(Vec3(3.4f, 0f, 1.0f)) {
        addCampfire()
        addFootprint(Footprint(centerX = 0f, centerZ = 0f, halfX = 0.45f, halfZ = 0.45f))
    }
    addPart(Vec3(-3.4f, 0f, 8.3f), Degrees(14f)) {
        addCrate()
        addPart(Vec3(0.02f, 0.79f, -0.03f), Degrees(21f)) { addCrate() }
        addPart(Vec3(-0.95f, 0f, 0.1f)) { addCrate() }
        addPart(Vec3(0.2f, 0f, -0.95f)) { addBarrel() }
        addPart(Vec3(-0.62f, 0f, -0.9f)) { addBarrel() }
        addFootprint(Footprint(centerX = -0.35f, centerZ = -0.4f, halfX = 0.9f, halfZ = 0.85f))
    }
}

private fun MeshBuilder.addTentAt(
    place: Vec3,
    turn: Degrees,
    halfWidth: Float,
    halfLength: Float,
    wall: Float,
    ridge: Float,
) {
    addPart(place, turn) {
        addLeatherTent(halfWidth, halfLength, wall, ridge)
        addFootprint(Footprint(centerX = 0f, centerZ = 0f, halfX = halfWidth * 0.94f, halfZ = halfLength))
    }
}

// A long low house with a door for each room, on the +z side.
private fun MeshBuilder.addBarracks(
    halfLength: Float,
    halfDepth: Float,
) {
    val eaves = 2.3f
    val rooms = 4
    val room = 2f * halfLength / rooms
    addBox(
        Vec3(0f, eaves * 0.5f, 0f),
        Vec3(2f * halfLength, eaves, 2f * halfDepth),
        RomanSurfaces.PLASTER,
    )
    for (z in listOf(-halfDepth, halfDepth)) {
        for (height in listOf(0.1f, eaves - 0.1f)) {
            addBox(Vec3(0f, height, z), Vec3(2f * halfLength + 0.12f, 0.2f, 0.1f), RomanSurfaces.DARK_TIMBER)
        }
        for (post in 0..rooms) {
            val x = -halfLength + post * room
            addBox(Vec3(x, eaves * 0.5f, z), Vec3(0.18f, eaves, 0.12f), RomanSurfaces.DARK_TIMBER)
        }
    }
    for (index in 0 until rooms) {
        val x = -halfLength + (index + 0.5f) * room
        addBox(Vec3(x - 0.5f, 0.95f, halfDepth), Vec3(1.0f, 1.9f, 0.08f), RomanSurfaces.DARK_TIMBER)
        addBox(Vec3(x - 0.5f, 0.93f, halfDepth + 0.03f), Vec3(0.84f, 1.78f, 0.06f), RomanSurfaces.PLANK)
        addBox(Vec3(x + 0.75f, 1.5f, halfDepth), Vec3(0.62f, 0.52f, 0.08f), RomanSurfaces.DARK_TIMBER)
        addBox(Vec3(x + 0.75f, 1.5f, halfDepth + 0.02f), Vec3(0.48f, 0.38f, 0.06f), RomanSurfaces.DARKNESS)
    }
    addHipRoof(
        center = Vec3(0f, eaves - 0.12f, 0f),
        halfX = halfLength + 0.45f,
        halfZ = halfDepth + 0.55f,
        height = 1.8f,
        color = RomanSurfaces.STRAW,
        halfRidge = halfLength - 1.2f,
    )
    addFootprint(Footprint(centerX = 0f, centerZ = 0f, halfX = halfLength, halfZ = halfDepth))
}
