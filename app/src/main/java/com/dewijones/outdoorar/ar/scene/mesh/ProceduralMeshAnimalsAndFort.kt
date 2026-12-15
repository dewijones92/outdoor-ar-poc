package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.Vec3

internal fun buildCatMesh(): MeshData =
    MeshBuilder().apply {
        val ginger = RgbColor(0.86f, 0.50f, 0.22f)
        val cream = RgbColor(0.95f, 0.85f, 0.72f)
        addGroundShadowDisc(0.32f)
        addBox(Vec3(0f, 0.24f, 0f), Vec3(0.24f, 0.20f, 0.46f), ginger)
        addBox(Vec3(0f, 0.38f, -0.24f), Vec3(0.22f, 0.20f, 0.22f), ginger)
        addBox(Vec3(0f, 0.34f, -0.35f), Vec3(0.11f, 0.08f, 0.06f), cream)
        addCylinder(Vec3(-0.07f, 0.48f, -0.24f), 0.045f, 0f, 0.09f, ginger, 4)
        addCylinder(Vec3(0.07f, 0.48f, -0.24f), 0.045f, 0f, 0.09f, ginger, 4)
        addBox(Vec3(0f, 0.38f, 0.28f), Vec3(0.06f, 0.28f, 0.06f), ginger)
        addFourLegs(0.08f, 0.16f, 0.14f, 0.06f, cream)
    }.build()

internal fun buildDogMesh(): MeshData =
    MeshBuilder().apply {
        val brown = RgbColor(0.55f, 0.36f, 0.20f)
        val dark = RgbColor(0.30f, 0.18f, 0.10f)
        addGroundShadowDisc(0.45f)
        addBox(Vec3(0f, 0.40f, 0f), Vec3(0.32f, 0.28f, 0.68f), brown)
        addBox(Vec3(0f, 0.58f, -0.34f), Vec3(0.26f, 0.24f, 0.28f), brown)
        addBox(Vec3(0f, 0.52f, -0.50f), Vec3(0.16f, 0.12f, 0.14f), dark)
        addBox(Vec3(-0.14f, 0.56f, -0.32f), Vec3(0.05f, 0.16f, 0.10f), dark)
        addBox(Vec3(0.14f, 0.56f, -0.32f), Vec3(0.05f, 0.16f, 0.10f), dark)
        addBox(Vec3(0f, 0.54f, 0.38f), Vec3(0.07f, 0.22f, 0.07f), brown)
        addFourLegs(0.11f, 0.24f, 0.26f, 0.08f, dark)
    }.build()

internal fun buildBirdMesh(): MeshData =
    MeshBuilder().apply {
        val blue = RgbColor(0.22f, 0.62f, 0.88f)
        val breast = RgbColor(0.92f, 0.52f, 0.24f)
        val beak = RgbColor(0.95f, 0.78f, 0.20f)
        addOctahedron(Vec3(0f, 0.20f, 0f), 0.16f, blue, 0.85f)
        addBox(Vec3(0f, 0.16f, -0.08f), Vec3(0.16f, 0.12f, 0.16f), breast)
        addOctahedron(Vec3(0f, 0.30f, -0.18f), 0.10f, blue)
        addCylinder(Vec3(0f, 0.28f, -0.28f), 0.04f, 0f, 0.09f, beak, 4)
        addBox(Vec3(-0.26f, 0.24f, 0.02f), Vec3(0.36f, 0.04f, 0.18f), blue)
        addBox(Vec3(0.26f, 0.24f, 0.02f), Vec3(0.36f, 0.04f, 0.18f), blue)
        addBox(Vec3(0f, 0.22f, 0.22f), Vec3(0.16f, 0.04f, 0.18f), blue)
    }.build()

internal fun buildHorseMesh(): MeshData =
    MeshBuilder().apply {
        val bay = RgbColor(0.48f, 0.26f, 0.14f)
        val mane = RgbColor(0.16f, 0.10f, 0.08f)
        addGroundShadowDisc(0.85f)
        addBox(Vec3(0f, 1.05f, 0f), Vec3(0.56f, 0.52f, 1.35f), bay)
        addBox(Vec3(0f, 1.48f, -0.62f), Vec3(0.26f, 0.56f, 0.32f), bay)
        addBox(Vec3(0f, 1.72f, -0.84f), Vec3(0.24f, 0.26f, 0.44f), bay)
        addBox(Vec3(0f, 1.56f, -0.44f), Vec3(0.10f, 0.44f, 0.14f), mane)
        addBox(Vec3(0f, 0.90f, 0.74f), Vec3(0.12f, 0.52f, 0.14f), mane)
        addFourLegs(0.20f, 0.52f, 0.80f, 0.13f, mane)
    }.build()

internal fun buildSheepMesh(): MeshData =
    MeshBuilder().apply {
        val wool = RgbColor(0.93f, 0.92f, 0.86f)
        val face = RgbColor(0.20f, 0.20f, 0.22f)
        addGroundShadowDisc(0.55f)
        addOctahedron(Vec3(0f, 0.58f, 0f), 0.42f, wool, 0.78f)
        addBox(Vec3(0f, 0.56f, 0f), Vec3(0.56f, 0.44f, 0.76f), wool)
        addBox(Vec3(0f, 0.64f, -0.46f), Vec3(0.24f, 0.24f, 0.26f), face)
        addFourLegs(0.16f, 0.26f, 0.36f, 0.08f, face)
    }.build()

internal fun buildCrowMesh(): MeshData =
    MeshBuilder().apply {
        val black = RgbColor(0.14f, 0.15f, 0.18f)
        val wing = RgbColor(0.22f, 0.24f, 0.30f)
        addOctahedron(Vec3(0f, 0.22f, 0f), 0.18f, black, 0.75f)
        addOctahedron(Vec3(0f, 0.32f, -0.20f), 0.11f, black)
        addBox(Vec3(0f, 0.30f, -0.34f), Vec3(0.05f, 0.05f, 0.16f), wing)
        addBox(Vec3(-0.34f, 0.28f, 0f), Vec3(0.48f, 0.04f, 0.22f), wing)
        addBox(Vec3(0.34f, 0.28f, 0f), Vec3(0.48f, 0.04f, 0.22f), wing)
        addBox(Vec3(0f, 0.22f, 0.26f), Vec3(0.18f, 0.04f, 0.22f), black)
    }.build()

internal fun buildWatchtowerMesh(): MeshData =
    MeshBuilder().apply {
        val stone = RgbColor(0.62f, 0.60f, 0.56f)
        val timber = RgbColor(0.50f, 0.33f, 0.18f)
        val roof = RgbColor(0.70f, 0.28f, 0.18f)
        addGroundShadowDisc(1.25f)
        addBox(Vec3(0f, 0.50f, 0f), Vec3(1.6f, 1.0f, 1.6f), stone)
        for (sx in listOf(-0.65f, 0.65f)) {
            for (sz in listOf(-0.65f, 0.65f)) {
                addBox(Vec3(sx, 2.0f, sz), Vec3(0.18f, 2.0f, 0.18f), timber)
            }
        }
        addBox(Vec3(0f, 2.4f, 0f), Vec3(1.85f, 0.18f, 1.85f), timber)
        addBox(Vec3(0f, 2.85f, 0f), Vec3(1.80f, 0.62f, 1.80f), timber)
        addCylinder(Vec3(0f, 3.16f, 0f), 1.45f, 0f, 0.95f, roof, 4)
    }.build()

internal fun buildPalisadeWallMesh(): MeshData =
    MeshBuilder().apply {
        val log = RgbColor(0.48f, 0.31f, 0.17f)
        val rail = RgbColor(0.36f, 0.22f, 0.11f)
        addGroundShadowDisc(1.4f)
        for (i in -4..4) {
            val x = i * 0.28f
            addCylinder(Vec3(x, 0f, 0f), 0.12f, 0.11f, 1.85f, log, 6)
            addCylinder(Vec3(x, 1.85f, 0f), 0.11f, 0f, 0.32f, log, 6)
        }
        addBox(Vec3(0f, 0.65f, 0.14f), Vec3(2.6f, 0.14f, 0.08f), rail)
        addBox(Vec3(0f, 1.40f, 0.14f), Vec3(2.6f, 0.14f, 0.08f), rail)
    }.build()

internal fun buildFortGatehouseMesh(): MeshData =
    MeshBuilder().apply {
        val stone = RgbColor(0.66f, 0.63f, 0.57f)
        val darkStone = RgbColor(0.48f, 0.45f, 0.40f)
        val roof = RgbColor(0.72f, 0.27f, 0.18f)
        addGroundShadowDisc(2.0f)
        addBox(Vec3(-1.25f, 1.45f, 0f), Vec3(1.1f, 2.9f, 1.1f), stone)
        addBox(Vec3(1.25f, 1.45f, 0f), Vec3(1.1f, 2.9f, 1.1f), stone)
        addBox(Vec3(0f, 2.35f, 0f), Vec3(1.6f, 0.8f, 0.9f), darkStone)
        addCylinder(Vec3(-1.25f, 2.9f, 0f), 0.85f, 0f, 0.7f, roof, 4)
        addCylinder(Vec3(1.25f, 2.9f, 0f), 0.85f, 0f, 0.7f, roof, 4)
    }.build()

internal fun buildRomanTentMesh(): MeshData =
    MeshBuilder().apply {
        val leather = RgbColor(0.68f, 0.52f, 0.34f)
        val trim = RgbColor(0.65f, 0.18f, 0.16f)
        addGroundShadowDisc(1.35f)
        addBox(Vec3(0f, 0.45f, 0f), Vec3(1.8f, 0.9f, 2.0f), leather)
        addCylinder(Vec3(0f, 0.90f, 0f), 1.38f, 0f, 0.95f, leather, 4)
        addBox(Vec3(0f, 0.90f, 0f), Vec3(1.88f, 0.12f, 2.08f), trim)
    }.build()

internal fun buildCampfireMesh(): MeshData =
    MeshBuilder().apply {
        val stone = RgbColor(0.46f, 0.45f, 0.44f)
        val wood = RgbColor(0.36f, 0.21f, 0.10f)
        val flame = RgbColor(0.96f, 0.48f, 0.12f)
        val core = RgbColor(0.99f, 0.86f, 0.24f)
        addGroundShadowDisc(0.55f)
        addRing(Vec3(0f, 0.08f, 0f), 0.34f, 0.48f, 0.14f, stone, 10)
        addBox(Vec3(0f, 0.12f, 0f), Vec3(0.56f, 0.10f, 0.12f), wood)
        addBox(Vec3(0f, 0.14f, 0f), Vec3(0.12f, 0.10f, 0.56f), wood)
        addCylinder(Vec3(0f, 0.18f, 0f), 0.22f, 0f, 0.54f, flame, 6)
        addCylinder(Vec3(0f, 0.20f, 0f), 0.11f, 0f, 0.36f, core, 6)
    }.build()

internal fun buildRomanStandardMesh(): MeshData =
    MeshBuilder().apply {
        val pole = RgbColor(0.46f, 0.30f, 0.16f)
        val banner = RgbColor(0.74f, 0.14f, 0.16f)
        val gold = RgbColor(0.92f, 0.76f, 0.24f)
        addGroundShadowDisc(0.35f)
        addCylinder(Vec3(0f, 0f, 0f), 0.04f, 0.035f, 2.3f, pole, 6)
        addBox(Vec3(0f, 2.02f, 0f), Vec3(0.76f, 0.06f, 0.06f), gold)
        addBox(Vec3(0f, 1.56f, 0.04f), Vec3(0.64f, 0.84f, 0.04f), banner)
        addOctahedron(Vec3(0f, 2.42f, 0f), 0.14f, gold, 1.1f)
    }.build()

internal fun buildStoneCairnMesh(): MeshData =
    MeshBuilder().apply {
        val s1 = RgbColor(0.52f, 0.52f, 0.50f)
        val s2 = RgbColor(0.64f, 0.62f, 0.58f)
        addGroundShadowDisc(0.60f)
        addCylinder(Vec3(0f, 0f, 0f), 0.52f, 0.44f, 0.24f, s1, 7)
        addCylinder(Vec3(0.03f, 0.24f, -0.02f), 0.40f, 0.32f, 0.22f, s2, 7)
        addCylinder(Vec3(-0.02f, 0.46f, 0.02f), 0.28f, 0.20f, 0.20f, s1, 6)
        addOctahedron(Vec3(0f, 0.76f, 0f), 0.16f, s2, 0.75f)
    }.build()

internal fun buildStoneArchwayMesh(): MeshData =
    MeshBuilder().apply {
        val stone = RgbColor(0.64f, 0.62f, 0.58f)
        val cap = RgbColor(0.50f, 0.48f, 0.44f)
        addGroundShadowDisc(1.4f)
        addBox(Vec3(-0.95f, 1.15f, 0f), Vec3(0.52f, 2.3f, 0.58f), stone)
        addBox(Vec3(0.95f, 1.15f, 0f), Vec3(0.52f, 2.3f, 0.58f), stone)
        addBox(Vec3(0f, 2.45f, 0f), Vec3(2.6f, 0.42f, 0.64f), cap)
        addBox(Vec3(0f, 2.75f, 0f), Vec3(2.8f, 0.18f, 0.72f), stone)
    }.build()

private fun MeshBuilder.addFourLegs(
    halfX: Float,
    halfZ: Float,
    height: Float,
    thickness: Float,
    color: RgbColor,
) {
    val cy = height * 0.5f
    addBox(Vec3(-halfX, cy, -halfZ), Vec3(thickness, height, thickness), color)
    addBox(Vec3(halfX, cy, -halfZ), Vec3(thickness, height, thickness), color)
    addBox(Vec3(-halfX, cy, halfZ), Vec3(thickness, height, thickness), color)
    addBox(Vec3(halfX, cy, halfZ), Vec3(thickness, height, thickness), color)
}
