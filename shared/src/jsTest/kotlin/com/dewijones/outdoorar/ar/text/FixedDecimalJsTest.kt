package com.dewijones.outdoorar.ar.text

import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.state.ScenePlacementText
import kotlin.test.Test
import kotlin.test.assertEquals

class FixedDecimalJsTest {
    @Test
    fun literalsAndTiesPrintAsOnTheJvm() {
        assertEquals("1.2", FixedDecimal.format(1.15f, 1))
        assertEquals("1.2 km", ScenePlacementText.distance(Meters(1150f)))
    }

    @Test
    fun aRuntimeFloatKeepsDoublePrecisionSoItCanFallOnTheOtherSideOfATie() {
        val nearATie = "1149.99997".toDouble().toFloat()

        assertEquals("1.1 km", ScenePlacementText.distance(Meters(nearATie)))
    }
}
