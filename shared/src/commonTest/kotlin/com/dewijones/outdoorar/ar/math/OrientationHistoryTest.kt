package com.dewijones.outdoorar.ar.math

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class OrientationHistoryTest {
    private val history = OrientationHistory(keepNanos = 100L)

    @Test
    fun anEmptyHistoryHasNoAnswer() {
        assertNull(history.at(0L))
    }

    @Test
    fun betweenTwoReadingsTheAnswerIsBetweenThem() {
        add(yaw = 0f, atNanos = 10L)
        add(yaw = 20f, atNanos = 30L)

        assertYaw(5f, atNanos = 15L)
        assertYaw(10f, atNanos = 20L)
        assertYaw(20f, atNanos = 30L)
    }

    @Test
    fun aTimeAfterTheNewestReadingGetsTheNewestAndNeverAGuess() {
        add(yaw = 0f, atNanos = 10L)
        add(yaw = 20f, atNanos = 30L)

        assertYaw(20f, atNanos = 500L)
    }

    @Test
    fun aTimeBeforeTheOldestReadingHasNoAnswer() {
        add(yaw = 0f, atNanos = 10L)

        assertNull(history.at(9L))
    }

    @Test
    fun oldReadingsAreDropped() {
        add(yaw = 0f, atNanos = 10L)
        add(yaw = 5f, atNanos = 60L)
        add(yaw = 10f, atNanos = 150L)

        assertNull(history.at(20L))
        assertYaw(5f, atNanos = 60L)
    }

    @Test
    fun aTurnedScreenOrAClockThatJumpsBackStartsAgain() {
        add(yaw = 0f, atNanos = 10L)
        history.add(facing(40f), DisplayRotation.ROTATION_90, 20L)
        assertNull(history.at(15L))

        history.add(facing(50f), DisplayRotation.ROTATION_90, 5L)
        assertYaw(50f, atNanos = 6L)
    }

    @Test
    fun aSecondReadingAtTheSameMomentReplacesTheFirst() {
        add(yaw = 0f, atNanos = 10L)
        add(yaw = 10f, atNanos = 20L)
        add(yaw = 30f, atNanos = 20L)

        assertYaw(30f, atNanos = 20L)
        assertYaw(15f, atNanos = 15L)
    }

    @Test
    fun clearingForgetsEverything() {
        add(yaw = 0f, atNanos = 10L)
        history.clear()

        assertNull(history.at(10L))
    }

    private fun add(
        yaw: Float,
        atNanos: Long,
    ) = history.add(facing(yaw), DisplayRotation.ROTATION_0, atNanos)

    private fun facing(yaw: Float): DisplayAlignedRotation =
        SensorTraceCodec.yawPitchToAlignedRotation(Degrees(yaw), Degrees.ZERO)

    private fun assertYaw(
        expected: Float,
        atNanos: Long,
    ) {
        val found = assertNotNull(history.at(atNanos))
        assertEquals(0f, found.angularDistanceTo(facing(expected)).value, 0.1f)
    }
}
