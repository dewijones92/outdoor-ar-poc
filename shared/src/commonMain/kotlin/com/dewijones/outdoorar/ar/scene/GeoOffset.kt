package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.Radians
import com.dewijones.outdoorar.ar.math.Vec3
import kotlin.math.atan2
import kotlin.math.roundToInt

enum class CompassDirection(val displayName: String) {
    NORTH("north"),
    NORTH_EAST("north-east"),
    EAST("east"),
    SOUTH_EAST("south-east"),
    SOUTH("south"),
    SOUTH_WEST("south-west"),
    WEST("west"),
    NORTH_WEST("north-west"),
    ;

    companion object {
        private const val DEGREES_PER_DIRECTION = 45f

        fun nearestTo(bearing: Degrees): CompassDirection =
            entries[Math.floorMod((bearing.value / DEGREES_PER_DIRECTION).roundToInt(), entries.size)]
    }
}

data class GeoOffset(
    val east: Meters,
    val north: Meters,
) {
    val direction: CompassDirection
        get() = CompassDirection.nearestTo(Radians(atan2(east.value, north.value)).toDegrees())

    fun toWorld(worldNorth: Degrees): Vec3 = Vec3(east.value, 0f, -north.value).turnedClockwise(-worldNorth)

    companion object {
        fun fromWorld(
            worldOffset: Vec3,
            worldNorth: Degrees,
        ): GeoOffset {
            val northUp = worldOffset.turnedClockwise(worldNorth)
            return GeoOffset(east = Meters(northUp.x), north = Meters(-northUp.z))
        }
    }
}
