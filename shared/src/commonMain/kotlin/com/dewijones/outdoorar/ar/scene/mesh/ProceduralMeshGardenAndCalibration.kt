package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.Vec3

internal fun buildOakTreeMesh(): MeshData =
    MeshBuilder().apply {
        val trunk = RgbColor(0.42f, 0.27f, 0.15f)
        val foliage = RgbColor(0.20f, 0.52f, 0.24f)
        val highlight = RgbColor(0.30f, 0.64f, 0.28f)
        addGroundShadowDisc(1.25f)
        addCylinder(Vec3(0f, 0f, 0f), 0.26f, 0.18f, 1.65f, trunk, 7)
        addOctahedron(Vec3(0f, 2.25f, 0f), 1.10f, foliage, 0.85f)
        addOctahedron(Vec3(0.45f, 2.05f, 0.28f), 0.68f, highlight, 0.85f)
        addOctahedron(Vec3(-0.42f, 2.10f, -0.25f), 0.72f, foliage, 0.85f)
    }.build()

internal fun buildLaurelBushMesh(): MeshData =
    MeshBuilder().apply {
        val darkLeaf = RgbColor(0.16f, 0.44f, 0.20f)
        val lightLeaf = RgbColor(0.26f, 0.58f, 0.26f)
        addGroundShadowDisc(0.70f)
        addOctahedron(Vec3(0f, 0.46f, 0f), 0.56f, darkLeaf, 0.82f)
        addOctahedron(Vec3(0.32f, 0.36f, 0.20f), 0.38f, lightLeaf, 0.85f)
        addOctahedron(Vec3(-0.30f, 0.38f, -0.18f), 0.40f, lightLeaf, 0.85f)
    }.build()

internal fun buildFencePostMesh(): MeshData =
    MeshBuilder().apply {
        val wood = RgbColor(0.56f, 0.40f, 0.24f)
        val darkWood = RgbColor(0.42f, 0.28f, 0.16f)
        addGroundShadowDisc(0.35f)
        addBox(Vec3(0f, 0.65f, 0f), Vec3(0.16f, 1.30f, 0.16f), wood)
        addCylinder(Vec3(0f, 1.30f, 0f), 0.12f, 0f, 0.16f, darkWood, 4)
        addBox(Vec3(0f, 0.42f, 0.10f), Vec3(1.10f, 0.10f, 0.06f), darkWood)
        addBox(Vec3(0f, 0.94f, 0.10f), Vec3(1.10f, 0.10f, 0.06f), darkWood)
    }.build()

internal fun buildGardenBenchMesh(): MeshData =
    MeshBuilder().apply {
        val wood = RgbColor(0.58f, 0.38f, 0.20f)
        val iron = RgbColor(0.22f, 0.24f, 0.26f)
        addGroundShadowDisc(0.95f)
        addBox(Vec3(0f, 0.46f, 0f), Vec3(1.50f, 0.08f, 0.52f), wood)
        addBox(Vec3(0f, 0.80f, 0.22f), Vec3(1.50f, 0.34f, 0.08f), wood)
        addBox(Vec3(-0.62f, 0.23f, 0f), Vec3(0.10f, 0.46f, 0.48f), iron)
        addBox(Vec3(0.62f, 0.23f, 0f), Vec3(0.10f, 0.46f, 0.48f), iron)
    }.build()

internal fun buildLanternPostMesh(): MeshData =
    MeshBuilder().apply {
        val iron = RgbColor(0.18f, 0.20f, 0.24f)
        val glow = RgbColor(0.98f, 0.86f, 0.42f)
        addGroundShadowDisc(0.35f)
        addCylinder(Vec3(0f, 0f, 0f), 0.18f, 0.10f, 0.24f, iron, 6)
        addCylinder(Vec3(0f, 0.24f, 0f), 0.06f, 0.05f, 1.90f, iron, 6)
        addBox(Vec3(0f, 2.28f, 0f), Vec3(0.28f, 0.30f, 0.28f), glow)
        addCylinder(Vec3(0f, 2.43f, 0f), 0.24f, 0f, 0.18f, iron, 4)
    }.build()

internal fun buildWoodenCrateMesh(): MeshData =
    MeshBuilder().apply {
        val plank = RgbColor(0.64f, 0.46f, 0.24f)
        val frame = RgbColor(0.46f, 0.30f, 0.14f)
        addGroundShadowDisc(0.55f)
        addBox(Vec3(0f, 0.40f, 0f), Vec3(0.76f, 0.76f, 0.76f), plank)
        addBox(Vec3(0f, 0.06f, 0f), Vec3(0.82f, 0.10f, 0.82f), frame)
        addBox(Vec3(0f, 0.74f, 0f), Vec3(0.82f, 0.10f, 0.82f), frame)
    }.build()

internal fun buildBarrelMesh(): MeshData =
    MeshBuilder().apply {
        val stave = RgbColor(0.54f, 0.34f, 0.18f)
        val hoop = RgbColor(0.24f, 0.26f, 0.28f)
        addGroundShadowDisc(0.42f)
        addCylinder(Vec3(0f, 0f, 0f), 0.30f, 0.36f, 0.46f, stave, 10)
        addCylinder(Vec3(0f, 0.46f, 0f), 0.36f, 0.30f, 0.46f, stave, 10)
        addRing(Vec3(0f, 0.22f, 0f), 0.32f, 0.36f, 0.06f, hoop, 10)
        addRing(Vec3(0f, 0.70f, 0f), 0.32f, 0.36f, 0.06f, hoop, 10)
    }.build()

internal fun buildSignpostMesh(): MeshData =
    MeshBuilder().apply {
        val post = RgbColor(0.44f, 0.28f, 0.16f)
        val board = RgbColor(0.82f, 0.72f, 0.50f)
        addGroundShadowDisc(0.32f)
        addCylinder(Vec3(0f, 0f, 0f), 0.07f, 0.06f, 1.85f, post, 6)
        addBox(Vec3(0.24f, 1.56f, 0.04f), Vec3(0.72f, 0.22f, 0.06f), board)
        addBox(Vec3(-0.20f, 1.24f, -0.04f), Vec3(0.64f, 0.20f, 0.06f), board)
    }.build()

internal fun buildMeterCubeMesh(): MeshData =
    MeshBuilder().apply {
        val teal = RgbColor(0.20f, 0.72f, 0.66f)
        val accent = RgbColor(0.94f, 0.96f, 0.96f)
        addGroundShadowDisc(0.78f)
        addBox(Vec3(0f, 0.50f, 0f), Vec3(1.0f, 1.0f, 1.0f), teal)
        addBox(Vec3(0f, 0.50f, 0f), Vec3(1.04f, 0.10f, 1.04f), accent)
    }.build()

internal fun buildBullseyeTargetMesh(): MeshData =
    MeshBuilder().apply {
        val red = RgbColor(0.88f, 0.20f, 0.20f)
        val white = RgbColor(0.96f, 0.96f, 0.96f)
        val stand = RgbColor(0.34f, 0.36f, 0.38f)
        addGroundShadowDisc(0.55f)
        addCylinder(Vec3(0f, 0f, 0f), 0.05f, 0.05f, 1.25f, stand, 6)
        addBox(Vec3(0f, 1.25f, 0f), Vec3(0.90f, 0.90f, 0.08f), red)
        addBox(Vec3(0f, 1.25f, -0.05f), Vec3(0.60f, 0.60f, 0.04f), white)
        addBox(Vec3(0f, 1.25f, -0.08f), Vec3(0.28f, 0.28f, 0.04f), red)
    }.build()

internal fun buildDistancePoleMesh(): MeshData =
    MeshBuilder().apply {
        val red = RgbColor(0.90f, 0.20f, 0.18f)
        val white = RgbColor(0.95f, 0.95f, 0.95f)
        addGroundShadowDisc(0.24f)
        for (i in 0 until 4) {
            val c = if (i % 2 == 0) red else white
            addCylinder(Vec3(0f, i * 0.5f, 0f), 0.055f, 0.055f, 0.5f, c, 8)
        }
    }.build()

internal fun buildAxisGizmoMesh(): MeshData =
    MeshBuilder().apply {
        val red = RgbColor(0.94f, 0.22f, 0.22f)
        val green = RgbColor(0.22f, 0.86f, 0.34f)
        val blue = RgbColor(0.24f, 0.52f, 0.96f)
        val hub = RgbColor(0.92f, 0.92f, 0.92f)
        addOctahedron(Vec3(0f, 0.12f, 0f), 0.12f, hub)
        addBox(Vec3(0.45f, 0.12f, 0f), Vec3(0.90f, 0.08f, 0.08f), red)
        addBox(Vec3(0f, 0.57f, 0f), Vec3(0.08f, 0.90f, 0.08f), green)
        addBox(Vec3(0f, 0.12f, -0.45f), Vec3(0.08f, 0.08f, 0.90f), blue)
    }.build()

internal fun buildTrafficConeMesh(): MeshData =
    MeshBuilder().apply {
        val orange = RgbColor(0.96f, 0.42f, 0.10f)
        val stripe = RgbColor(0.96f, 0.96f, 0.96f)
        val base = RgbColor(0.16f, 0.16f, 0.18f)
        addGroundShadowDisc(0.32f)
        addBox(Vec3(0f, 0.03f, 0f), Vec3(0.42f, 0.06f, 0.42f), base)
        addCylinder(Vec3(0f, 0.06f, 0f), 0.18f, 0.11f, 0.26f, orange, 8)
        addCylinder(Vec3(0f, 0.32f, 0f), 0.11f, 0.08f, 0.14f, stripe, 8)
        addCylinder(Vec3(0f, 0.46f, 0f), 0.08f, 0.02f, 0.24f, orange, 8)
    }.build()

internal fun buildStonePillarMesh(): MeshData =
    MeshBuilder().apply {
        val stone = RgbColor(0.72f, 0.70f, 0.64f)
        val trim = RgbColor(0.56f, 0.54f, 0.50f)
        addGroundShadowDisc(0.45f)
        addBox(Vec3(0f, 0.12f, 0f), Vec3(0.62f, 0.24f, 0.62f), trim)
        addCylinder(Vec3(0f, 0.24f, 0f), 0.22f, 0.20f, 1.80f, stone, 10)
        addBox(Vec3(0f, 2.14f, 0f), Vec3(0.62f, 0.20f, 0.62f), trim)
    }.build()

internal fun buildFloatingRingMesh(): MeshData =
    MeshBuilder().apply {
        val cyan = RgbColor(0.24f, 0.86f, 0.92f)
        val gold = RgbColor(0.96f, 0.78f, 0.24f)
        addRing(Vec3(0f, 0.45f, 0f), 0.46f, 0.62f, 0.14f, cyan, 16)
        addOctahedron(Vec3(0f, 0.45f, 0f), 0.18f, gold)
    }.build()

internal fun buildCalibrationMatMesh(): MeshData =
    MeshBuilder().apply {
        val dark = RgbColor(0.14f, 0.16f, 0.18f)
        val light = RgbColor(0.92f, 0.94f, 0.92f)
        val border = RgbColor(0.94f, 0.68f, 0.14f)
        val tileSize = Vec3(0.50f, 0.01f, 0.50f)
        addBox(Vec3(0f, 0.015f, 0f), Vec3(1.12f, 0.03f, 1.12f), border)
        addBox(Vec3(-0.25f, 0.032f, -0.25f), tileSize, light)
        addBox(Vec3(0.25f, 0.032f, -0.25f), tileSize, dark)
        addBox(Vec3(-0.25f, 0.032f, 0.25f), tileSize, dark)
        addBox(Vec3(0.25f, 0.032f, 0.25f), tileSize, light)
    }.build()
