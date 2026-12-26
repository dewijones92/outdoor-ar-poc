package com.dewijones.outdoorar.ar.walk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WalkOfferTest {
    private val iPhone =
        WalkBrowser(
            hasWebXrAr = false,
            isApplePhone = true,
            hasCamera = true,
            hasMotionSensors = true,
            hasWebGl2 = true,
            hasWasmSimd = true,
        )

    @Test
    fun theExperimentIsOffUntilItWasTurnedOnAndAnythingUnknownMeansOff() {
        listOf(null, "", "off", "ON", "yes", "true", "{}").forEach { stored ->
            assertEquals(WalkExperiment.OFF, WalkExperiment.ofRemembered(stored), "stored=$stored")
        }
        WalkExperiment.entries.forEach { assertEquals(it, WalkExperiment.ofRemembered(it.remembered)) }
        assertNull(WalkExperiment.OFF.remembered, "Off leaves nothing behind on the phone")
        assertEquals(WalkExperiment.ON, WalkExperiment.of(isOn = true))
    }

    @Test
    fun anIphoneWalksOnlyWithTheExperimentOn() {
        assertNull(WalkOffer.of(iPhone, WalkExperiment.OFF).source)
        assertEquals(WalkSource.EighthWall, WalkOffer.of(iPhone, WalkExperiment.ON).source)
    }

    @Test
    fun aBrowserThatCanWalkByItselfNeverGetsTheExperiment() {
        val android = iPhone.copy(hasWebXrAr = true, isApplePhone = false)

        WalkExperiment.entries.forEach { choice ->
            assertEquals(WalkOffer.Browser, WalkOffer.of(android, choice))
            assertEquals(WalkOffer.Browser, WalkOffer.of(iPhone.copy(hasWebXrAr = true), choice))
        }
        assertEquals(WalkSource.WebXr, WalkOffer.Browser.source)
    }

    @Test
    fun nothingIsOfferedWhereTheExtraPartCannotWork() {
        val tooLittle =
            listOf(
                iPhone.copy(isApplePhone = false),
                iPhone.copy(hasCamera = false),
                iPhone.copy(hasMotionSensors = false),
                iPhone.copy(hasWebGl2 = false),
                iPhone.copy(hasWasmSimd = false),
                iPhone.copy(hasWebXrAr = true, hasWebGl2 = false),
            )

        tooLittle.forEach { assertEquals(WalkOffer.None, WalkOffer.of(it, WalkExperiment.ON), "$it") }
        assertNull(WalkOffer.None.source)
    }

    @Test
    fun theExplanationSaysWhatThePersonShouldKnowBeforeTurningItOn() {
        val words = WalkExperimentText.explanation(downloadBytes = 6_574_702.0).joinToString(" ")

        listOf("experiment", "wobble", "about 7 MB", "turn it off again", "stays on this phone").forEach { part ->
            assertTrue(words.contains(part), "Missing: $part")
        }
    }

    @Test
    fun theAttributionHoldsEverythingTheLicenceAsksFor() {
        val shown = "${WalkExperimentText.NOTICE} ${WalkExperimentText.TERMS} ${WalkExperimentText.LICENSE_ADDRESS}"

        listOf(
            "XR Engine software developed by Niantic Spatial, Inc.",
            "Copyright © 2026 Niantic Spatial, Inc. All rights reserved.",
            "XR Engine License Agreement",
            "without any warranty",
            "has not approved it",
            "https://github.com/8thwall/engine/blob/main/LICENSE",
        ).forEach { part -> assertTrue(shown.contains(part), "Missing: $part") }
    }
}
