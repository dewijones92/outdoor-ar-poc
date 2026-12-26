package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.Vec3

internal fun buildCatMesh(): MeshData =
    MeshBuilder().apply {
        val ginger = Surface(0.86f, 0.50f, 0.22f)
        val cream = Surface(0.95f, 0.85f, 0.72f)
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
        val brown = Surface(0.55f, 0.36f, 0.20f)
        val dark = Surface(0.30f, 0.18f, 0.10f)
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
        val blue = Surface(0.22f, 0.62f, 0.88f)
        val breast = Surface(0.92f, 0.52f, 0.24f)
        val beak = Surface(0.95f, 0.78f, 0.20f)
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
        val bay = Surface(0.48f, 0.26f, 0.14f)
        val mane = Surface(0.16f, 0.10f, 0.08f)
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
        val wool = Surface(0.93f, 0.92f, 0.86f)
        val face = Surface(0.20f, 0.20f, 0.22f)
        addGroundShadowDisc(0.55f)
        addOctahedron(Vec3(0f, 0.58f, 0f), 0.42f, wool, 0.78f)
        addBox(Vec3(0f, 0.56f, 0f), Vec3(0.56f, 0.44f, 0.76f), wool)
        addBox(Vec3(0f, 0.64f, -0.46f), Vec3(0.24f, 0.24f, 0.26f), face)
        addFourLegs(0.16f, 0.26f, 0.36f, 0.08f, face)
    }.build()

internal fun buildCrowMesh(): MeshData =
    MeshBuilder().apply {
        val black = Surface(0.14f, 0.15f, 0.18f)
        val wing = Surface(0.22f, 0.24f, 0.30f)
        addOctahedron(Vec3(0f, 0.22f, 0f), 0.18f, black, 0.75f)
        addOctahedron(Vec3(0f, 0.32f, -0.20f), 0.11f, black)
        addBox(Vec3(0f, 0.30f, -0.34f), Vec3(0.05f, 0.05f, 0.16f), wing)
        addBox(Vec3(-0.34f, 0.28f, 0f), Vec3(0.48f, 0.04f, 0.22f), wing)
        addBox(Vec3(0.34f, 0.28f, 0f), Vec3(0.48f, 0.04f, 0.22f), wing)
        addBox(Vec3(0f, 0.22f, 0.26f), Vec3(0.18f, 0.04f, 0.22f), black)
    }.build()

private fun MeshBuilder.addFourLegs(
    halfX: Float,
    halfZ: Float,
    height: Float,
    thickness: Float,
    color: Surface,
) {
    val cy = height * 0.5f
    addBox(Vec3(-halfX, cy, -halfZ), Vec3(thickness, height, thickness), color)
    addBox(Vec3(halfX, cy, -halfZ), Vec3(thickness, height, thickness), color)
    addBox(Vec3(-halfX, cy, halfZ), Vec3(thickness, height, thickness), color)
    addBox(Vec3(halfX, cy, halfZ), Vec3(thickness, height, thickness), color)
}
