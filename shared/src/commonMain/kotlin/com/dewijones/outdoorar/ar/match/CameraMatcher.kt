package com.dewijones.outdoorar.ar.match

import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.LongSideFov
import com.dewijones.outdoorar.ar.math.OrientationHistory
import com.dewijones.outdoorar.ar.math.PictureClock
import com.dewijones.outdoorar.ar.math.PictureMoment
import com.dewijones.outdoorar.ar.math.UnitQuaternion
import kotlin.math.abs
import kotlin.math.min

// Watches the camera picture and the gyroscope while the person looks around, and works out the camera's lens angle
// and how far its picture runs behind. The pictures stay in memory for a few seconds and go nowhere.
class CameraMatcher {
    var state = CameraMatchState()
        private set

    private val orientations = OrientationHistory(KEEP_ORIENTATIONS_NANOS)
    private var newestTurn: Turn? = null
    private var lastPictureTurn: UnitQuaternion? = null
    private var lastPictureAtMs = Double.NEGATIVE_INFINITY
    private var pictureCostMs = 0.0

    private val pictures = ArrayDeque<TimedPicture>()
    private val matches = ArrayDeque<PictureMatch>()
    private var matchesSinceJudged = 0
    private var lastPairAtMs = Double.NEGATIVE_INFINITY
    private val problems = mutableMapOf<PairProblem, Int>()
    private val news = mutableListOf<String>()

    fun delayMs(clock: PictureClock): Double = state.inUse.delay.delayFor(clock)

    fun turned(
        orientation: DisplayAlignedRotation,
        display: DisplayRotation,
        atNanos: Long,
    ) {
        val before = newestTurn
        if (before != null && (before.display != display || atNanos < before.atNanos)) forgetPictures()
        orientations.add(orientation, display, atNanos)
        newestTurn = Turn(orientation.quaternion, display, atNanos)
    }

    fun directionLost() {
        orientations.clear()
        newestTurn = null
        forgetPictures()
    }

    fun pictureStarted() = dispatch(CameraMatchAction.PictureStarted)

    fun pictureStopped() {
        forgetPictures()
        matches.clear()
        dispatch(CameraMatchAction.PictureStopped)
    }

    fun matchedByHand(fov: LongSideFov) = dispatch(CameraMatchAction.MatchedByHand(fov))

    fun remember(memory: CameraMatchMemory) = dispatch(CameraMatchAction.Remembered(memory))

    fun putBack() {
        forgetPictures()
        matches.clear()
        dispatch(CameraMatchAction.PutBack)
    }

    fun timePassed(
        nowMs: Double,
        mayMove: Boolean,
    ) = dispatch(CameraMatchAction.TimePassed(nowMs, mayMove))

    fun wantsPicture(nowMs: Double): Boolean {
        val turn = newestTurn?.orientation ?: return false
        if (!state.isLooking) return false
        val waitedMs = nowMs - lastPictureAtMs
        val hasTurned = lastPictureTurn?.let { it.angularDistanceTo(turn).value >= SMALLEST_NEW_TURN } ?: true
        val waitWhenTurningMs = (pictureCostMs * COST_SHARE).coerceIn(SHORTEST_WAIT_MS, LONGEST_WAIT_WHEN_TURNING_MS)
        val waitMs = if (hasTurned) waitWhenTurningMs else WAIT_WHEN_STILL_MS
        return waitedMs >= waitMs
    }

    fun picture(
        picture: GreyPicture,
        moment: PictureMoment,
        costMs: Double,
        nowMs: Double,
    ) {
        if (!state.isLooking) return
        lastPictureTurn = newestTurn?.orientation
        lastPictureAtMs = nowMs
        pictureCostMs = costMs
        val newest = pictures.lastOrNull()
        if (newest != null && !newest.goesWith(picture, moment)) {
            forgetPictures()
            if (newest.moment.clock != moment.clock) matches.clear()
        }
        pictures.addLast(TimedPicture(picture, moment))
        while (pictures.size > MOST_PICTURES) pictures.removeFirst()
        if (matches.size >= CameraFit.FEWEST_PAIRS && matchesSinceJudged >= MATCHES_PER_JUDGEMENT) {
            judge(moment.clock)
        } else {
            tryPair()
        }
    }

    fun summary(): String = CameraMatchText.forRecording(state, matches.size, problems)

    fun drainNews(): List<String> = news.toList().also { news.clear() }

    private fun tryPair() {
        val newestTurnMs = (newestTurn ?: return).atNanos / NANOS_PER_MILLI
        pictures.forEach { it.findDirection(newestTurnMs) }
        val fromMs = lastPairAtMs + SHORTEST_WAIT_FOR_PAIR_MS
        val later = pictures.lastOrNull { it.direction != null && it.moment.atMs >= fromMs } ?: return
        val earlier = bestPartnerOf(later) ?: return
        lastPairAtMs = later.moment.atMs
        val pose = later.direction?.pose ?: return
        val turns = PictureTurns.between(orientations, earlier.moment.atMs, later.moment.atMs) ?: return
        val delayMs = delayMs(later.moment.clock)
        when (val outcome = PictureMatcher(earlier.picture, later.picture, pose, turns, delayMs).match()) {
            is PairOutcome.Refused -> problems[outcome.problem] = (problems[outcome.problem] ?: 0) + 1
            is PairOutcome.Matched -> {
                matches.addLast(outcome.match)
                while (matches.size > MOST_MATCHES) matches.removeFirst()
                matchesSinceJudged++
            }
        }
        dispatch(CameraMatchAction.PairTried)
    }

    private fun TimedPicture.findDirection(newestTurnMs: Double) {
        if (direction != null || moment.atMs - PictureTurns.SHORTEST_DELAY_MS > newestTurnMs) return
        val takenAtMs = moment.atMs - delayMs(moment.clock)
        val pose = orientations.at(toNanos(takenAtMs))?.quaternion ?: return
        val before = orientations.at(toNanos(takenAtMs - HALF_SPEED_WINDOW_MS))?.quaternion ?: return
        val after = orientations.at(toNanos(takenAtMs + HALF_SPEED_WINDOW_MS))?.quaternion ?: return
        direction =
            Direction(pose, degreesPerSecond = before.angularDistanceTo(after).value * MS_PER_SECOND / SPEED_WINDOW_MS)
    }

    // Steady turning cannot tell a late picture from a different lens, so pairs whose speed changed are worth more.
    private fun bestPartnerOf(later: TimedPicture): TimedPicture? {
        val target = later.direction ?: return null
        var best: TimedPicture? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (candidate in pictures) {
            val direction = candidate.direction ?: continue
            val turn = direction.pose.angularDistanceTo(target.pose).value.toDouble()
            val apartMs = later.moment.atMs - candidate.moment.atMs
            val changeOfSpeed = min(abs(target.degreesPerSecond - direction.degreesPerSecond), MOST_SPEED_COUNTED)
            val score = changeOfSpeed * SPEED_WEIGHT - abs(turn - BEST_TURN)
            if (turn in SMALLEST_TURN..LARGEST_TURN && apartMs <= LONGEST_APART_MS && score > bestScore) {
                best = candidate
                bestScore = score
            }
        }
        return best
    }

    private fun judge(clock: PictureClock) {
        matchesSinceJudged = 0
        dispatch(CameraMatchAction.Judged(CameraFit.judge(matches.toList()), clock))
        news += "dewidebug camera match ${summary()}"
    }

    private fun forgetPictures() {
        pictures.clear()
        lastPairAtMs = Double.NEGATIVE_INFINITY
    }

    private fun dispatch(action: CameraMatchAction) {
        val wasLooking = state.isLooking
        state = CameraMatchReducer.reduce(state, action)
        if (wasLooking && !state.isLooking) {
            forgetPictures()
            val pausedWithPartialMatches =
                action is CameraMatchAction.PairTried &&
                    state.phase is MatchPhase.Resting &&
                    matches.size < CameraFit.FEWEST_PAIRS
            if (!pausedWithPartialMatches) {
                matches.clear()
                matchesSinceJudged = 0
            }
            if (action is CameraMatchAction.PairTried && state.phase is MatchPhase.Resting) {
                news += "dewidebug camera match paused ${summary()}"
            }
        }
    }

    private class Turn(
        val orientation: UnitQuaternion,
        val display: DisplayRotation,
        val atNanos: Long,
    )

    private class Direction(
        val pose: UnitQuaternion,
        val degreesPerSecond: Double,
    )

    private class TimedPicture(
        val picture: GreyPicture,
        val moment: PictureMoment,
    ) {
        var direction: Direction? = null

        fun goesWith(
            next: GreyPicture,
            nextMoment: PictureMoment,
        ): Boolean = picture.size == next.size && moment.clock == nextMoment.clock && nextMoment.atMs > moment.atMs
    }

    private companion object {
        const val KEEP_ORIENTATIONS_NANOS = 3_500_000_000L
        const val NANOS_PER_MILLI = 1_000_000.0
        const val MS_PER_SECOND = 1_000.0
        const val MOST_PICTURES = 30
        const val MOST_MATCHES = 24
        const val MATCHES_PER_JUDGEMENT = 3
        const val SHORTEST_WAIT_MS = 75.0
        const val LONGEST_WAIT_WHEN_TURNING_MS = 600.0
        const val WAIT_WHEN_STILL_MS = 400.0
        const val COST_SHARE = 10.0
        const val SMALLEST_NEW_TURN = 0.4f
        const val SHORTEST_WAIT_FOR_PAIR_MS = 240.0
        const val HALF_SPEED_WINDOW_MS = 40.0
        const val SPEED_WINDOW_MS = 80.0
        const val SMALLEST_TURN = 6.0
        const val LARGEST_TURN = 18.0
        const val BEST_TURN = 10.5
        const val LONGEST_APART_MS = 2_500.0
        const val MOST_SPEED_COUNTED = 30.0
        const val SPEED_WEIGHT = 0.5
    }
}
