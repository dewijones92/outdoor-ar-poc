package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.Vec3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val WELL_SEGMENTS = 14
private const val WELL_COURSES = 4
private const val WELL_OUTER_RADIUS = 0.75f
private const val WELL_INNER_RADIUS = 0.55f
private const val WELL_WALL_HEIGHT = 0.84f
private const val WELL_WATER_HEIGHT = 0.45f
private const val FISH_SEGMENTS = 12

internal fun buildRomanWellMesh(): MeshData =
    MeshBuilder().apply {
        val timber = RgbColor(0.46f, 0.30f, 0.17f)
        val roof = RgbColor(0.70f, 0.30f, 0.19f)
        val rope = RgbColor(0.80f, 0.70f, 0.48f)
        val bucket = RgbColor(0.58f, 0.40f, 0.22f)
        addGroundShadowDisc(1.0f)
        addWellWall()
        for (side in listOf(-1f, 1f)) {
            addBox(Vec3(side * 0.65f, 1.42f, 0f), Vec3(0.12f, 1.16f, 0.12f), timber)
        }
        addBox(Vec3(0f, 1.78f, 0f), Vec3(1.42f, 0.11f, 0.11f), timber)
        addGabledRoof(halfWidth = 0.92f, halfDepth = 0.62f, eavesHeight = 1.98f, ridgeHeight = 2.42f, color = roof)
        addBox(Vec3(0f, 1.50f, 0f), Vec3(0.035f, 0.56f, 0.035f), rope)
        addCylinder(Vec3(0f, 0.96f, 0f), 0.13f, 0.17f, 0.26f, bucket, 10)
    }.build()

internal fun buildFishMesh(): MeshData =
    MeshBuilder().apply {
        val fin = RgbColor(0.86f, 0.46f, 0.32f)
        val white = RgbColor(0.97f, 0.97f, 0.94f)
        val pupil = RgbColor(0.08f, 0.09f, 0.10f)
        addGroundShadowDisc(0.24f)
        addFishBody()
        addTriangle(Vec3(0.20f, 0.30f, 0f), Vec3(0.40f, 0.45f, 0f), Vec3(0.33f, 0.30f, 0f), fin)
        addTriangle(Vec3(0.20f, 0.30f, 0f), Vec3(0.40f, 0.15f, 0f), Vec3(0.33f, 0.30f, 0f), fin)
        addTriangle(Vec3(-0.10f, 0.41f, 0f), Vec3(0.04f, 0.52f, 0f), Vec3(0.09f, 0.38f, 0f), fin)
        addTriangle(Vec3(0.02f, 0.20f, 0f), Vec3(0.13f, 0.10f, 0f), Vec3(0.12f, 0.23f, 0f), fin)
        for (side in listOf(-1f, 1f)) {
            addTriangle(
                Vec3(-0.12f, 0.26f, -side * 0.07f),
                Vec3(0.01f, 0.18f, -side * 0.15f),
                Vec3(-0.03f, 0.24f, -side * 0.07f),
                fin,
            )
            addOctahedron(Vec3(-0.22f, 0.335f, -side * 0.052f), 0.030f, white)
            addOctahedron(Vec3(-0.225f, 0.335f, -side * 0.071f), 0.018f, pupil)
        }
    }.build()

private fun MeshBuilder.addWellWall() {
    val stone = RgbColor(0.66f, 0.63f, 0.57f)
    val darkStone = RgbColor(0.53f, 0.51f, 0.47f)
    val water = RgbColor(0.06f, 0.17f, 0.22f)
    val middle = Vec3(0f, WELL_WATER_HEIGHT, 0f)
    for (segment in 0 until WELL_SEGMENTS) {
        for (course in 0 until WELL_COURSES) {
            val low = WELL_WALL_HEIGHT * course / WELL_COURSES
            val high = WELL_WALL_HEIGHT * (course + 1) / WELL_COURSES
            addQuad(
                onWell(segment + 1, WELL_OUTER_RADIUS, low),
                onWell(segment, WELL_OUTER_RADIUS, low),
                onWell(segment, WELL_OUTER_RADIUS, high),
                onWell(segment + 1, WELL_OUTER_RADIUS, high),
                if ((segment + course) % 2 == 0) stone else darkStone,
            )
        }
        addQuad(
            onWell(segment, WELL_INNER_RADIUS, WELL_WATER_HEIGHT),
            onWell(segment + 1, WELL_INNER_RADIUS, WELL_WATER_HEIGHT),
            onWell(segment + 1, WELL_INNER_RADIUS, WELL_WALL_HEIGHT),
            onWell(segment, WELL_INNER_RADIUS, WELL_WALL_HEIGHT),
            darkStone,
        )
        addQuad(
            onWell(segment + 1, WELL_OUTER_RADIUS, WELL_WALL_HEIGHT),
            onWell(segment, WELL_OUTER_RADIUS, WELL_WALL_HEIGHT),
            onWell(segment, WELL_INNER_RADIUS, WELL_WALL_HEIGHT),
            onWell(segment + 1, WELL_INNER_RADIUS, WELL_WALL_HEIGHT),
            stone,
        )
        addTriangle(
            middle,
            onWell(segment + 1, WELL_INNER_RADIUS, WELL_WATER_HEIGHT),
            onWell(segment, WELL_INNER_RADIUS, WELL_WATER_HEIGHT),
            water,
        )
    }
}

private fun onWell(
    segment: Int,
    radius: Float,
    height: Float,
): Vec3 {
    val angle = (2.0 * PI * segment / WELL_SEGMENTS).toFloat()
    return Vec3(radius * cos(angle), height, radius * sin(angle))
}

private fun MeshBuilder.addGabledRoof(
    halfWidth: Float,
    halfDepth: Float,
    eavesHeight: Float,
    ridgeHeight: Float,
    color: RgbColor,
) {
    val frontLeft = Vec3(-halfWidth, eavesHeight, halfDepth)
    val frontRight = Vec3(halfWidth, eavesHeight, halfDepth)
    val backLeft = Vec3(-halfWidth, eavesHeight, -halfDepth)
    val backRight = Vec3(halfWidth, eavesHeight, -halfDepth)
    val ridgeLeft = Vec3(-halfWidth, ridgeHeight, 0f)
    val ridgeRight = Vec3(halfWidth, ridgeHeight, 0f)
    addQuad(frontLeft, frontRight, ridgeRight, ridgeLeft, color)
    addQuad(backRight, backLeft, ridgeLeft, ridgeRight, color)
    addTriangle(frontRight, backRight, ridgeRight, color)
    addTriangle(backLeft, frontLeft, ridgeLeft, color)
    addQuad(backLeft, backRight, frontRight, frontLeft, color)
}

private class FishSlice(
    val x: Float,
    val halfWidth: Float,
    val halfHeight: Float,
) {
    fun edge(segment: Int): Vec3 {
        val angle = (2.0 * PI * (segment - 0.5) / FISH_SEGMENTS).toFloat()
        return Vec3(x, 0.30f + halfHeight * sin(angle), -halfWidth * cos(angle))
    }
}

private fun MeshBuilder.addFishBody() {
    val slices =
        listOf(
            FishSlice(-0.33f, 0f, 0f),
            FishSlice(-0.30f, 0.030f, 0.040f),
            FishSlice(-0.22f, 0.065f, 0.085f),
            FishSlice(-0.10f, 0.085f, 0.120f),
            FishSlice(0.02f, 0.075f, 0.105f),
            FishSlice(0.14f, 0.045f, 0.060f),
            FishSlice(0.23f, 0.018f, 0.032f),
            FishSlice(0.25f, 0f, 0f),
        )
    for ((front, back) in slices.zipWithNext()) {
        for (segment in 0 until FISH_SEGMENTS) {
            addQuad(
                front.edge(segment),
                front.edge(segment + 1),
                back.edge(segment + 1),
                back.edge(segment),
                fishColor(segment),
            )
        }
    }
}

private fun fishColor(segment: Int): RgbColor {
    val height = sin(2.0 * PI * segment / FISH_SEGMENTS)
    return when {
        height > 0.4 -> RgbColor(0.40f, 0.50f, 0.36f)
        height > -0.1 -> RgbColor(0.90f, 0.55f, 0.50f)
        else -> RgbColor(0.92f, 0.90f, 0.82f)
    }
}
