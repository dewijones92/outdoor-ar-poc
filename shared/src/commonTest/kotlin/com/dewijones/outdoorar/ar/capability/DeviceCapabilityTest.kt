package com.dewijones.outdoorar.ar.capability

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
        val walkAround = DeviceCapability.WALK_AROUND_AR

        assertEquals(walkAround.meaning, DeviceCapability.lookAroundModeText(browserOffersWalkAround = false))
        assertEquals(
            "${DeviceCapability.BROWSER_OFFERS_WALK_AROUND} ${walkAround.meaning}",
            DeviceCapability.lookAroundModeText(browserOffersWalkAround = true),
        )
    }

    @Test
    fun theWalkAroundAdvicePointsAtTheAndroidAppNotAnotherBrowser() {
        val advice = DeviceCapability.WALK_AROUND_AR.whatToDo

        assertTrue(advice.contains("Android app"), advice)
        assertTrue(!advice.contains("use Chrome"), advice)
        assertTrue(DeviceCapability.WALK_AROUND_AR.details.contains("is coming"))
    }
}
