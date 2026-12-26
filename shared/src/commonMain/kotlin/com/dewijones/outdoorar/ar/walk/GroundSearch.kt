package com.dewijones.outdoorar.ar.walk

import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.mesh.SceneRayPicker

data class GroundSighting(
    val height: Meters,
    val atMs: Double,
) {
    companion object {
        private const val LEVEL_NORMAL_Y = 0.966f
        private const val LEAST_DROP_METERS = 0.4f
        private const val MOST_DROP_METERS = 3f
        private val FARTHEST = Meters(5f)

        fun ofOrNull(
            point: Vec3,
            normal: UnitVec3,
            camera: Vec3,
            atMs: Double,
        ): GroundSighting? {
            val isLevel = normal.y >= LEVEL_NORMAL_Y
            val isBelow = camera.y - point.y in LEAST_DROP_METERS..MOST_DROP_METERS
            val isNear = SceneRayPicker.horizontalDistance(camera, point) <= FARTHEST
            return if (isLevel && isBelow && isNear) GroundSighting(Meters(point.y), atMs) else null
        }
    }
}

data class GroundLock(
    val height: Meters,
    val sightings: Int,
)

data class GroundSearch(private val sightings: List<GroundSighting> = emptyList()) {
    val lock: GroundLock?
        get() {
            if (sightings.size < LEAST_SIGHTINGS) return null
            if (sightings.last().atMs - sightings.first().atMs < LEAST_SPAN_MS) return null
            val heights = sightings.map { it.height }.sorted()
            if (heights.last() - heights.first() > MOST_SPREAD) return null
            return GroundLock(height = heights[heights.size / 2], sightings = heights.size)
        }

    fun with(sighting: GroundSighting): GroundSearch =
        GroundSearch((sightings + sighting).filter { sighting.atMs - it.atMs <= MEMORY_MS })

    private companion object {
        const val LEAST_SIGHTINGS = 8
        const val LEAST_SPAN_MS = 400.0
        const val MEMORY_MS = 1_000.0
        val MOST_SPREAD = Meters(0.05f)
    }
}
