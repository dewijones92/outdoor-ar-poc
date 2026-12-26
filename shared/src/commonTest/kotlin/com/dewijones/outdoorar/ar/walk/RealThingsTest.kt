package com.dewijones.outdoorar.ar.walk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RealThingsTest {
    @Test
    fun realThingsHideObjectsAsSoonAsThePhoneMeasuresThem() {
        val before = RealThings.NotMeasured()
        assertFalse(before.hideObjects)
        assertTrue(before.shouldBeMeasured)

        val measured = before.then(RealThingsAction.DEPTH_SEEN)

        assertTrue(measured.hideObjects)
        assertEquals("Hide behind real things: on", RealThingsText.switchLabel(measured))
    }

    @Test
    fun theSwitchTurnsItOffAndTheNextWalkRemembers() {
        val off = RealThings.NotMeasured().then(RealThingsAction.DEPTH_SEEN).then(RealThingsAction.SWITCHED)
        assertFalse(off.hideObjects)
        assertFalse(off.shouldBeMeasured, "nothing is measured for nothing")
        assertEquals("Hide behind real things: off", RealThingsText.switchLabel(off))

        val nextWalk = off.then(RealThingsAction.WALK_STARTED)
        assertIs<RealThings.NotMeasured>(nextWalk)
        assertFalse(nextWalk.then(RealThingsAction.DEPTH_SEEN).hideObjects)
        assertTrue(off.then(RealThingsAction.SWITCHED).hideObjects)
    }

    @Test
    fun theSwitchDoesNothingWhereThePhoneCannotMeasure() {
        val before = RealThings.NotMeasured()

        assertEquals(before, before.then(RealThingsAction.SWITCHED))
    }

    private fun RealThings.then(action: RealThingsAction): RealThings = RealThingsReducer.reduce(this, action)
}
