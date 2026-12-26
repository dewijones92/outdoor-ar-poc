package com.dewijones.outdoorar.ar.light

import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.GeoAnchor
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

class SceneSun {
    private var question: Question? = null
    private var answer: UnitVec3? = null

    fun towardsSun(
        anchor: GeoAnchor?,
        placement: ScenePlacement,
        epochMs: Double,
    ): UnitVec3? {
        val north = worldNorth(anchor, placement)
        if (anchor == null || north == null) return null
        val asked = Question(anchor, north, floor(epochMs / MS_PER_LOOK) * MS_PER_LOOK)
        if (asked != question) {
            question = asked
            answer = direction(SunPosition.at(anchor.origin, asked.epochMs), north)
        }
        return answer
    }

    private data class Question(
        val anchor: GeoAnchor,
        val worldNorth: Degrees,
        val epochMs: Double,
    )

    companion object {
        private const val MS_PER_LOOK = 60_000.0

        fun worldNorth(
            anchor: GeoAnchor?,
            placement: ScenePlacement,
        ): Degrees? =
            when (placement) {
                is ScenePlacement.Placed,
                is ScenePlacement.Adjusted,
                -> anchor?.let { (it.sceneNorth - placement.transform.heading).normalizedSigned() }
                is ScenePlacement.NotAnchored,
                is ScenePlacement.Locating,
                is ScenePlacement.ShownHere,
                -> null
            }

        fun direction(
            sun: SunAngles,
            worldNorth: Degrees,
        ): UnitVec3 {
            val elevation = sun.elevation.toRadians().value
            val azimuth = sun.azimuth.toRadians().value
            val northUp =
                Vec3(
                    x = (sin(azimuth) * cos(elevation)).toFloat(),
                    y = sin(elevation).toFloat(),
                    z = (-cos(azimuth) * cos(elevation)).toFloat(),
                )
            return UnitVec3.require(northUp.turnedClockwise(-worldNorth))
        }
    }
}
