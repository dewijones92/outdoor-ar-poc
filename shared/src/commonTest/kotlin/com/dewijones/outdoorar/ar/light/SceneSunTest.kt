package com.dewijones.outdoorar.ar.light

import com.dewijones.outdoorar.ar.geo.GeoFixture
import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.geo.ShownHereReason
import com.dewijones.outdoorar.ar.geo.SurveyProblem
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.PreciseDegrees
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.scene.GeoAnchor
import com.dewijones.outdoorar.ar.scene.SceneTransform
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SceneSunTest {
    private val anchor = GeoAnchor(origin = GeoFixture.HOME, sceneNorth = Degrees(30f))

    @Test
    fun aSunInTheSouthShinesFromBehindSomebodyWhoFacesNorth() {
        val towardsSun = SceneSun.direction(sun(elevation = 30.0, azimuth = 180.0), worldNorth = Degrees.ZERO)

        assertDirection(x = 0f, y = 0.5f, z = 0.866f, towardsSun)
    }

    @Test
    fun aSunInTheEastStandsOnTheRightOfNorth() {
        val towardsSun = SceneSun.direction(sun(elevation = 0.0, azimuth = 90.0), worldNorth = Degrees.ZERO)

        assertDirection(x = 1f, y = 0f, z = 0f, towardsSun)
    }

    @Test
    fun aSunInTheEastIsStraightAheadInAWorldThatFacesEast() {
        val towardsSun = SceneSun.direction(sun(elevation = 0.0, azimuth = 90.0), worldNorth = Degrees(90f))

        assertDirection(x = 0f, y = 0f, z = -1f, towardsSun)
    }

    @Test
    fun theSceneKnowsNorthOnceItIsPutBackOnItsSpot() {
        val placed = ScenePlacement.Adjusted(SceneTransform(heading = Degrees(-20f)))

        assertEquals(50f, assertNotNull(SceneSun.worldNorth(anchor, placed)).value, 1e-4f)
    }

    @Test
    fun withoutASpotOrWithoutNorthThereIsNoSun() {
        val placements =
            listOf(
                ScenePlacement.NotAnchored(),
                ScenePlacement.Locating,
                ScenePlacement.ShownHere(reason = ShownHereReason.SurveyFailed(SurveyProblem.NoCompass)),
            )

        placements.forEach { assertNull(SceneSun().towardsSun(anchor, it, JUNE_21_NOON)) }
        assertNull(SceneSun().towardsSun(null, ScenePlacement.Adjusted(SceneTransform()), JUNE_21_NOON))
    }

    @Test
    fun theSunIsOnlyWorkedOutAgainAfterAMinute() {
        val sun = SceneSun()
        val placed = ScenePlacement.Adjusted(SceneTransform())
        val first = sun.towardsSun(anchor, placed, JUNE_21_NOON)

        assertEquals(first, sun.towardsSun(anchor, placed, JUNE_21_NOON + 59_000.0))
        assertTrue(first != sun.towardsSun(anchor, placed, JUNE_21_NOON + 61_000.0))
    }

    private fun sun(
        elevation: Double,
        azimuth: Double,
    ) = SunAngles(PreciseDegrees(elevation), PreciseDegrees(azimuth))

    private fun assertDirection(
        x: Float,
        y: Float,
        z: Float,
        actual: UnitVec3,
    ) {
        assertEquals(x, actual.x, 1e-3f)
        assertEquals(y, actual.y, 1e-3f)
        assertEquals(z, actual.z, 1e-3f)
    }

    private companion object {
        const val JUNE_21_NOON = 1_750_507_200_000.0
    }
}
