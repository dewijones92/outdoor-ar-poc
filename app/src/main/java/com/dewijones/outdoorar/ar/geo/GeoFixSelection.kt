package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.GeoOrigin

data class GeoFix(
    val position: GeoOrigin,
    val cameraPosition: Vec3,
    val ageMillis: Long,
)

sealed interface FixChoice {
    data class Usable(
        val fix: GeoFix,
        val isGoodEnoughToStop: Boolean,
    ) : FixChoice

    data class Rejected(val problem: SurveyProblem) : FixChoice
}

object GeoFixSelection {
    private const val MAX_AGE_MILLIS = 10_000L
    private val GOOD_ACCURACY = PositiveMeters.require(5f)
    private val WORST_ACCURACY = PositiveMeters.require(25f)

    fun choose(fixes: List<GeoFix>): FixChoice {
        val (accuracy, best) =
            fixes
                .filter { it.ageMillis <= MAX_AGE_MILLIS }
                .mapNotNull { fix -> fix.position.accuracyMeters?.let { it to fix } }
                .minByOrNull { (accuracy, _) -> accuracy }
                ?: return FixChoice.Rejected(SurveyProblem.NoFix)
        return if (accuracy > WORST_ACCURACY) {
            FixChoice.Rejected(SurveyProblem.PoorFix(accuracy))
        } else {
            FixChoice.Usable(fix = best, isGoodEnoughToStop = accuracy <= GOOD_ACCURACY)
        }
    }
}
