package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.scene.GeoOrigin

class SurveySession {
    private val estimator = NorthEstimator()
    private val fixes = mutableListOf<GeoFix>()
    private var hasSeenPose = false

    var north: NorthReading.Ready? = null
        private set

    val hasGoodEnoughFix: Boolean
        get() = (GeoFixSelection.choose(fixes) as? FixChoice.Usable)?.isGoodEnoughToStop == true

    val isComplete: Boolean
        get() = north != null && hasGoodEnoughFix

    fun poseSeen() {
        hasSeenPose = true
    }

    fun addCompass(
        compass: DisplayAlignedRotation,
        tracked: DisplayAlignedRotation,
        trust: CompassTrust?,
        timestampNanos: Long,
    ): Boolean {
        poseSeen()
        if (north != null || trust == null) return false
        estimator.add(compass = compass, tracked = tracked, trust = trust, timestampNanos = timestampNanos)
        north = estimator.finalReadingOrNull()
        return north != null
    }

    fun addFix(fix: GeoFix): Boolean {
        poseSeen()
        fixes += fix
        return hasGoodEnoughFix
    }

    fun outcome(declinationAt: (GeoOrigin) -> Degrees): SurveyOutcome =
        if (hasSeenPose) {
            SurveyOutcome.from(
                fix = GeoFixSelection.choose(fixes),
                north = north ?: estimator.reading(),
                declinationAt = declinationAt,
            )
        } else {
            SurveyOutcome.Failed(SurveyProblem.NotTracking)
        }
}
