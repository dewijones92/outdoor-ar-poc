package com.dewijones.outdoorar.ar.walk

import com.dewijones.outdoorar.ar.math.Meters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class WalkReducerTest {
    private val lock = GroundLock(Meters(-1.4f), sightings = 9)
    private val everyAction =
        listOf(
            WalkAction.StartRequested,
            WalkAction.StartRefused(WalkProblem.BROKEN),
            WalkAction.PoseFound,
            WalkAction.PoseLost,
            sightingAt(0.0),
            WalkAction.PlacedTooEarly,
            WalkAction.FindGroundAgain,
            WalkAction.SpaceMoved,
            WalkAction.StopRequested(WalkEnding.ASKED),
            WalkAction.SessionEnded,
            WalkAction.MessageSeen,
        )

    @Test
    fun aWholeWalkGoesFromOffToWalkingAndBack() {
        var phase: WalkPhase = WalkPhase.Off("From last time")
        phase = after(phase, WalkAction.StartRequested)
        assertEquals(WalkPhase.Starting, phase)
        phase = after(phase, WalkAction.PoseFound)
        assertIs<WalkPhase.FindingGround>(phase)
        phase = (0..8).fold<Int, WalkPhase>(phase) { current, index -> after(current, sightingAt(index * 60.0)) }
        assertEquals(-1.4f, assertIs<WalkPhase.Walking>(phase).ground.height.value)
        phase = after(phase, WalkAction.StopRequested(WalkEnding.ASKED))
        assertEquals(WalkPhase.Ending(WalkEnding.ASKED), phase)
        assertEquals(WalkPhase.Off(), after(phase, WalkAction.SessionEnded))
    }

    @Test
    fun losingTrackKeepsTheGroundAndFindingItAgainDoesNot() {
        val walking = WalkPhase.Walking(lock)
        val lost = after(walking, WalkAction.PoseLost)

        assertEquals(WalkPhase.TrackingLost(walking), lost)
        assertEquals(lost, after(lost, WalkAction.PoseLost))
        assertEquals(walking, after(lost, WalkAction.PoseFound))
        assertEquals(WalkPhase.FindingGround(), after(walking, WalkAction.FindGroundAgain))
        assertEquals(WalkPhase.FindingGround(), after(walking, WalkAction.SpaceMoved))
        assertEquals(
            WalkPhase.FindingGround(),
            after(after(lost, WalkAction.SpaceMoved), WalkAction.PoseFound),
        )
    }

    @Test
    fun aLockedGroundIsNeverRefinedByLaterSightings() {
        val walking = WalkPhase.Walking(lock)

        val later = (0..40).fold<Int, WalkPhase>(walking) { phase, index -> after(phase, sightingAt(index * 60.0)) }

        assertEquals(walking, later)
    }

    @Test
    fun losingTrackBeforeTheFirstPoseIsStillStarting() {
        assertEquals(WalkPhase.Starting, after(WalkPhase.Starting, WalkAction.PoseLost))
    }

    @Test
    fun theSystemEndingTheWalkSaysSoButStoppingItYourselfDoesNot() {
        for (phase in listOf(WalkPhase.Starting, WalkPhase.FindingGround(), WalkPhase.Walking(lock))) {
            val over = assertIs<WalkPhase.Off>(after(phase, WalkAction.SessionEnded))
            assertEquals(WalkEnding.INTERRUPTED.message, over.message)
        }
        assertEquals(
            WalkPhase.Off(WalkEnding.OTHER_APP.message),
            after(WalkPhase.Ending(WalkEnding.OTHER_APP), WalkAction.SessionEnded),
        )
    }

    @Test
    fun stoppingWhileStartingWinsOverWhateverTheBrowserAnswers() {
        val ending = after(WalkPhase.Starting, WalkAction.StopRequested(WalkEnding.ASKED))

        assertEquals(ending, after(ending, WalkAction.PoseFound))
        assertEquals(ending, after(ending, WalkAction.StartRequested))
        assertEquals(ending, after(ending, WalkAction.StopRequested(WalkEnding.INTERRUPTED)))
        assertEquals(WalkPhase.Off(), after(ending, WalkAction.StartRefused(WalkProblem.BUSY)))
        assertEquals(WalkPhase.Off(), after(ending, WalkAction.SessionEnded))
    }

    @Test
    fun aSecondTapDoesNotStartAgain() {
        for (phase in listOf(WalkPhase.Starting, WalkPhase.FindingGround(), WalkPhase.Walking(lock))) {
            assertEquals(phase, after(phase, WalkAction.StartRequested))
        }
    }

    @Test
    fun onlyAStartCanLeaveOffWhateverArrivesLate() {
        val off = WalkPhase.Off()

        everyAction.forEach { action ->
            val expected = if (action == WalkAction.StartRequested) WalkPhase.Starting else off
            assertEquals(expected, after(off, action), "$action")
        }
        assertEquals(off, after(WalkPhase.Off("Read me"), WalkAction.MessageSeen))
    }

    @Test
    fun placingBeforeTheGroundIsFoundExplainsWhy() {
        val finding = WalkPhase.FindingGround()
        val told = after(finding, WalkAction.PlacedTooEarly)

        assertNotEquals(WalkText.messageFor(finding), WalkText.messageFor(told))
        assertTrue(WalkText.messageFor(told).orEmpty().contains("ground has to be found first"))
        val stillTold = assertIs<WalkPhase.FindingGround>(after(told, sightingAt(0.0)))
        assertEquals(GroundHint.PLACE_AFTER_GROUND, stillTold.hint)
    }

    @Test
    fun everyRefusalHasItsOwnPlainMessage() {
        val names = listOf("NotAllowedError", "SecurityError", "NotSupportedError", "InvalidStateError", "TypeError")
        val messages =
            names.map { name ->
                val refused = after(WalkPhase.Starting, WalkAction.StartRefused(WalkProblem.of(name)))
                WalkText.messageFor(refused).orEmpty()
            }

        assertEquals(names.size, messages.toSet().size)
        messages.forEach { message ->
            assertTrue(message.endsWith("."), message)
            assertTrue(!message.contains("Error") && !message.contains("WebXR"), message)
        }
    }

    private fun after(
        phase: WalkPhase,
        action: WalkAction,
    ): WalkPhase = WalkReducer.reduce(phase, action)

    private fun sightingAt(atMs: Double): WalkAction = WalkAction.GroundSeen(GroundSighting(Meters(-1.4f), atMs))
}
