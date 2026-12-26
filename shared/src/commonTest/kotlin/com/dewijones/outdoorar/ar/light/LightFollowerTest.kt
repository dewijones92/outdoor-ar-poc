package com.dewijones.outdoorar.ar.light

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LightFollowerTest {
    private val dim = LightEstimate.clamped(brightness = 0.75f, warmth = 0.6f)

    @Test
    fun aMiddleGreyPictureIsANeutralDay() {
        val estimate = assertNotNull(PictureLight.estimate(picture(107, 107, 107)))

        assertEquals(1f, estimate.brightness, 0.02f)
        assertEquals(0f, estimate.warmth, 0.01f)
    }

    @Test
    fun aDarkPictureDimsTheLightOnlySoFar() {
        assertEquals(0.7f, assertNotNull(PictureLight.estimate(picture(0, 0, 0))).brightness)
        assertEquals(1.1f, assertNotNull(PictureLight.estimate(picture(255, 255, 255))).brightness)
    }

    @Test
    fun aGreyWallUnderALampIsWarmAndInTheShadeItIsCool() {
        assertTrue(assertNotNull(PictureLight.estimate(picture(130, 115, 105))).warmth > 0.4f)
        assertTrue(assertNotNull(PictureLight.estimate(picture(105, 115, 130))).warmth < -0.4f)
    }

    @Test
    fun grassAndABlueSkySayNothingAboutTheColourOfTheLight() {
        assertEquals(0f, assertNotNull(PictureLight.estimate(picture(60, 140, 30))).warmth)
        assertEquals(0f, assertNotNull(PictureLight.estimate(picture(80, 130, 230))).warmth)
    }

    @Test
    fun noPictureGivesNoEstimate() {
        assertNull(PictureLight.estimate(ByteArray(0)))
    }

    @Test
    fun thePhonesOwnMeasurementIsKeptWithinTheSameBounds() {
        val usual = assertNotNull(PhoneLight.estimate(LinearColor(1f, 1f, 1f), LinearColor(1f, 1f, 1f)))
        val glare = assertNotNull(PhoneLight.estimate(LinearColor(90f, 80f, 10f), LinearColor(900f, 800f, 100f)))

        assertEquals(1f, usual.brightness, 0.05f)
        assertEquals(0f, usual.warmth, 1e-3f)
        assertEquals(LightEstimate.clamped(brightness = 1.1f, warmth = 1f), glare)
    }

    @Test
    fun aPhoneThatMeasuresNothingGivesNoEstimate() {
        val none = LinearColor(0f, 0f, 0f)

        assertNull(PhoneLight.estimate(none, none))
        assertNull(PhoneLight.estimate(LinearColor(Float.NaN, 1f, 1f), none))
    }

    @Test
    fun theLightGlidesInsteadOfJumping() {
        val follower = LightFollower()
        follower.timePassed(0.0)
        follower.estimated(LightSource.CAMERA, dim, 0.0)
        var before = follower.state.shown
        for (step in 1..1_200) {
            follower.timePassed(step * FRAME_MS)
            val change = before.brightness - follower.state.shown.brightness
            assertTrue(change in 0f..0.003f, "Step $step changed the brightness by $change")
            before = follower.state.shown
        }

        assertEquals(dim.brightness, before.brightness, 0.005f)
        assertEquals(dim.warmth, before.warmth, 0.005f)
    }

    @Test
    fun aTinyChangeIsLeftAlone() {
        val follower = LightFollower()
        follower.estimated(LightSource.CAMERA, dim, 0.0)
        follower.estimated(LightSource.CAMERA, LightEstimate.clamped(0.77f, 0.55f), 3_000.0)

        assertEquals(dim, follower.state.target)
    }

    @Test
    fun doubtAndACameraThatStopsBothLeadBackToANeutralDay() {
        val follower = LightFollower()
        follower.estimated(LightSource.CAMERA, dim, 0.0)
        follower.estimated(LightSource.CAMERA, null, 3_000.0)
        assertEquals(LightEstimate.NEUTRAL, follower.state.target)

        follower.estimated(LightSource.CAMERA, dim, 6_000.0)
        follower.sourceGone()
        assertEquals(LightEstimate.NEUTRAL, follower.state.target)
        assertEquals(LightSource.NEUTRAL, follower.state.source)
    }

    @Test
    fun aPictureIsOnlyLookedAtEveryFewSeconds() {
        val follower = LightFollower()
        assertTrue(follower.wantsPicture(0.0))
        follower.estimated(LightSource.CAMERA, dim, 0.0)

        assertFalse(follower.wantsPicture(2_900.0))
        assertTrue(follower.wantsPicture(3_000.0))
    }

    @Test
    fun onlyAClearChangeIsWorthALineInTheLog() {
        val follower = LightFollower()
        follower.estimated(LightSource.CAMERA, dim, 0.0)
        follower.estimated(LightSource.CAMERA, LightEstimate.clamped(0.8f, 0.6f), 3_000.0)

        assertEquals(listOf("dewidebug [light] source=camera brightness=0.75 warmth=0.60"), follower.drainNews())
        assertEquals(emptyList(), follower.drainNews())
    }

    private fun picture(
        red: Int,
        green: Int,
        blue: Int,
    ): ByteArray {
        val colour = byteArrayOf(red.toByte(), green.toByte(), blue.toByte(), 255.toByte())
        return ByteArray(160 * 90 * 4) { colour[it % 4] }
    }

    private companion object {
        const val FRAME_MS = 16.0
    }
}
