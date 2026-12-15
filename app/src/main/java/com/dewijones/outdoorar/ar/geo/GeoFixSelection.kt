package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.GeoOrigin

data class GeoFix(
    val position: GeoOrigin,
    val cameraPosition: Vec3,
    val measuredAtMillis: Long,
    val ageMillis: Long,
)

sealed interface FixChoice {
    data class Usable(
        val fix: GeoFix,
        val isConfirmed: Boolean,
        val isGoodEnoughToStop: Boolean,
    ) : FixChoice

    data class Rejected(val problem: SurveyProblem) : FixChoice
}

object GeoFixSelection {
    private const val MAX_AGE_MILLIS = 10_000L
    private const val SAME_MOMENT_MILLIS = 500L
    private val GOOD_ACCURACY = PositiveMeters.require(5f)
    private val WORST_ACCURACY = PositiveMeters.require(25f)

    private data class RatedFix(
        val fix: GeoFix,
        val accuracy: PositiveMeters,
    ) {
        fun agreesWith(other: RatedFix): Boolean =
            fix.position.distanceTo(other.fix.position) <= accuracy.toMeters() + other.accuracy.toMeters()
    }

    private val MOST_ACCURATE_THEN_NEWEST =
        compareBy<RatedFix> { it.accuracy }.thenByDescending { it.fix.measuredAtMillis }

    fun choose(fixes: List<GeoFix>): FixChoice {
        val fresh =
            fixes
                .filter { it.ageMillis <= MAX_AGE_MILLIS }
                .mapNotNull { fix -> fix.position.accuracyMeters?.let { RatedFix(fix, it) } }
        val bestAccuracy = fresh.minOfOrNull { it.accuracy } ?: return FixChoice.Rejected(SurveyProblem.NoFix)
        if (bestAccuracy > WORST_ACCURACY) return FixChoice.Rejected(SurveyProblem.PoorFix(bestAccuracy))

        val agreeing = largestAgreement(onePerMoment(fresh.filter { it.accuracy <= WORST_ACCURACY }))
        val best = agreeing.minWith(MOST_ACCURATE_THEN_NEWEST)
        val isConfirmed = agreeing.size > 1
        return FixChoice.Usable(
            fix = best.fix,
            isConfirmed = isConfirmed,
            isGoodEnoughToStop = isConfirmed && best.accuracy <= GOOD_ACCURACY,
        )
    }

    private fun onePerMoment(fixes: List<RatedFix>): List<RatedFix> {
        val moments = mutableListOf<MutableList<RatedFix>>()
        for (rated in fixes.sortedBy { it.fix.measuredAtMillis }) {
            val current = moments.lastOrNull()
            if (current != null && isSameMoment(current.first(), rated)) {
                current += rated
            } else {
                moments += mutableListOf(rated)
            }
        }
        return moments.map { it.minWith(MOST_ACCURATE_THEN_NEWEST) }
    }

    private fun isSameMoment(
        earlier: RatedFix,
        later: RatedFix,
    ): Boolean = later.fix.measuredAtMillis - earlier.fix.measuredAtMillis < SAME_MOMENT_MILLIS

    private fun largestAgreement(fixes: List<RatedFix>): List<RatedFix> =
        fixes
            .sortedByDescending { it.fix.measuredAtMillis }
            .map { candidate -> fixes.filter { it.agreesWith(candidate) } }
            .maxBy { it.size }
}
