package com.dewijones.outdoorar.ar.walk

import com.dewijones.outdoorar.ar.math.TrackedPose
import com.dewijones.outdoorar.ar.text.FixedDecimal

class WalkDiary {
    private val waiting = ArrayDeque<String>()
    private var lastAtMs = Double.NEGATIVE_INFINITY
    private var lastTracking: String? = null

    fun notePhase(
        before: WalkPhase,
        after: WalkPhase,
        source: WalkSource,
    ) {
        if (WalkText.nameOf(before) == WalkText.nameOf(after)) return
        val ground = (after as? WalkPhase.Walking)?.ground?.takeIf { before is WalkPhase.FindingGround }
        if (after is WalkPhase.Starting) lastTracking = null
        add(
            listOfNotNull(
                "phase=${WalkText.nameOf(after)}",
                "source=${source.id}".takeIf { after is WalkPhase.Starting },
                ground?.let { "ground_height_m=${fixed(it.height.value)} hits=${it.sightings}" },
            ).joinToString(" "),
        )
    }

    fun noteTracking(
        status: String,
        reason: String,
    ) {
        val tracking = "tracking=$status reason=$reason"
        if (tracking == lastTracking) return
        lastTracking = tracking
        add(tracking)
    }

    fun noteAlignment(alignment: WalkAlignment) = add("aligned turn_deg=${fixed(alignment.turn.value)}")

    fun take(
        nowMs: Double,
        pose: TrackedPose?,
    ): String? {
        if (nowMs - lastAtMs < EVERY_MS) return null
        pose?.let { add(placeOf(it)) }
        return takeAll()?.also { lastAtMs = nowMs }
    }

    fun takeAll(): String? = waiting.joinToString("; ").ifEmpty { null }.also { waiting.clear() }

    private fun placeOf(pose: TrackedPose): String =
        "right_m=${fixed(pose.position.x)} up_m=${fixed(pose.position.y)} ahead_m=${fixed(0f - pose.position.z)}"

    private fun add(note: String) {
        waiting.addLast(note)
        while (waiting.size > MOST_WAITING) waiting.removeFirst()
    }

    private fun fixed(value: Float): String = FixedDecimal.format(value, 2)

    private companion object {
        const val EVERY_MS = 1_000.0
        const val MOST_WAITING = 12
    }
}
