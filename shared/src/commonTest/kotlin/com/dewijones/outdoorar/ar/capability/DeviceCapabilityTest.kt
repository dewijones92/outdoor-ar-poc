package com.dewijones.outdoorar.ar.capability

import com.dewijones.outdoorar.ar.walk.WalkExperiment
import com.dewijones.outdoorar.ar.walk.WalkExperimentText
import com.dewijones.outdoorar.ar.walk.WalkOffer
import com.dewijones.outdoorar.ar.walk.WalkText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeviceCapabilityTest {
    @Test
    fun everyCapabilityHasAUniqueAnchorFriendlyId() {
        val ids = DeviceCapability.entries.map { it.id }

        assertEquals(ids.toSet().size, ids.size)
        ids.forEach { id -> assertTrue(Regex("[a-z0-9]+(-[a-z0-9]+)*").matches(id), "Bad id $id") }
        assertEquals(
            setOf("secure-context", "webgl2", "camera", "motion-sensors", "compass", "location", "walk-around-ar"),
            ids.toSet(),
        )
    }

    @Test
    fun everyTextIsAFullSentence() {
        DeviceCapability.entries.forEach { capability ->
            assertTrue(capability.title.isNotBlank(), "${capability.id} has no title")
            listOf(capability.missing, capability.meaning, capability.details, capability.whatToDo).forEach { text ->
                assertTrue(text.isNotBlank() && text.first().isUpperCase(), "${capability.id}: '$text'")
                assertTrue(text.endsWith("."), "${capability.id}: '$text' does not end with a full stop")
            }
        }
    }

    @Test
    fun theNoticeSaysWhatIsMissingThenWhatItMeans() {
        val walkAround = DeviceCapability.WALK_AROUND_AR

        assertEquals("${walkAround.missing} ${walkAround.meaning}", walkAround.notice)
        assertEquals(walkAround, DeviceCapability.byIdOrNull("walk-around-ar"))
        assertNull(DeviceCapability.byIdOrNull("teleporter"))
    }

    @Test
    fun theStartTextSaysLookAroundAndOnlyMentionsWalkAroundWhenTheBrowserOffersIt() {
        val simpler = DeviceCapability.WALK_AROUND_AR.meaning
        val texts =
            mapOf(
                WalkOffer.None to simpler,
                WalkOffer.Browser to DeviceCapability.BROWSER_OFFERS_WALK_AROUND,
                WalkOffer.Experiment(WalkExperiment.OFF) to simpler,
                WalkOffer.Experiment(WalkExperiment.ON) to DeviceCapability.EXPERIMENT_IS_ON,
            )

        texts.forEach { (offer, text) -> assertEquals(text, DeviceCapability.lookAroundModeText(offer), "$offer") }
    }

    @Test
    fun theWalkAroundAdviceSaysTruthfullyWhereItWorks() {
        val walkAround = DeviceCapability.WALK_AROUND_AR

        assertTrue(walkAround.whatToDo.contains("Android phone, open the web version in Chrome"), walkAround.whatToDo)
        assertTrue(walkAround.whatToDo.contains("Android app"), walkAround.whatToDo)
        assertTrue(walkAround.whatToDo.contains("iPhone browsers don't offer walk-around AR"), walkAround.whatToDo)
        val howToTry = "tap ${WalkExperimentText.openLabel(WalkExperiment.OFF)}."
        assertTrue(walkAround.whatToDo.endsWith(howToTry), walkAround.whatToDo)
        assertTrue(walkAround.details.contains("Google Play Services for AR"), walkAround.details)
        assertTrue(!walkAround.details.contains("is coming"), walkAround.details)
        assertTrue(DeviceCapability.BROWSER_OFFERS_WALK_AROUND.contains(WalkText.START))
        assertTrue(DeviceCapability.EXPERIMENT_IS_ON.contains(WalkText.START))
    }
}
