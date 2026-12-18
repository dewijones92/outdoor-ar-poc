package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.PreciseDegrees
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.GeoOrigin

enum class TrackingWorld(
    val canBeSurveyed: Boolean,
    val yawNudgeTurnsGround: Boolean,
) {
    NONE(canBeSurveyed = false, yawNudgeTurnsGround = true),
    GYRO(canBeSurveyed = true, yawNudgeTurnsGround = true),
    ARCORE(canBeSurveyed = true, yawNudgeTurnsGround = false),
    REPLAY(canBeSurveyed = false, yawNudgeTurnsGround = false),
}

enum class SurveyPurpose {
    FIND_SCENE,
    SAVE_NEW_SCENE,
    SAVE_SPOT,
}

enum class CompassTrust {
    GOOD,
    LOW,
    UNRELIABLE,
    ;

    companion object {
        private val GOOD_HEADING_ACCURACY = PreciseDegrees(15.0)
        private val ZERO_ACCURACY = PreciseDegrees(0.0)

        fun fromHeadingAccuracy(accuracy: PreciseDegrees?): CompassTrust =
            when {
                accuracy == null || accuracy.value.isNaN() -> GOOD
                accuracy < ZERO_ACCURACY -> UNRELIABLE
                accuracy <= GOOD_HEADING_ACCURACY -> GOOD
                else -> LOW
            }
    }
}

data class SurveyRequest(
    val id: Int,
    val purpose: SurveyPurpose,
    val world: TrackingWorld,
)

data class WorldSurvey(
    val phone: GeoOrigin,
    val cameraPosition: Vec3,
    val trueNorth: Degrees,
    val northSpread: Degrees,
    val compassTrust: CompassTrust,
    val isPositionConfirmed: Boolean,
    val isNorthSettled: Boolean,
)

sealed interface SurveyProblem {
    data object PermissionMissing : SurveyProblem

    data object LocationOff : SurveyProblem

    data object NoCompass : SurveyProblem

    data object NotTracking : SurveyProblem

    data object NoFix : SurveyProblem

    data class PoorFix(val accuracy: PositiveMeters) : SurveyProblem

    data object CompassSilent : SurveyProblem

    data object CompassUnreliable : SurveyProblem

    data class CompassUnsteady(val spread: Degrees) : SurveyProblem

    data object PhoneTurning : SurveyProblem

    data object ViewReset : SurveyProblem

    data object Replaying : SurveyProblem
}

sealed interface SurveyOutcome {
    data class Measured(val survey: WorldSurvey) : SurveyOutcome

    data class Failed(val problem: SurveyProblem) : SurveyOutcome

    companion object {
        fun from(
            fix: FixChoice,
            north: NorthReading,
            declinationAt: (GeoOrigin) -> Degrees,
        ): SurveyOutcome =
            when (fix) {
                is FixChoice.Rejected -> Failed(fix.problem)
                is FixChoice.Usable ->
                    when (north) {
                        is NorthReading.NotReady -> Failed(north.problem)
                        is NorthReading.Ready ->
                            Measured(
                                WorldSurvey(
                                    phone = fix.fix.position,
                                    cameraPosition = fix.fix.cameraPosition,
                                    trueNorth =
                                        (north.magneticNorth + declinationAt(fix.fix.position)).normalizedSigned(),
                                    northSpread = north.spread,
                                    compassTrust = north.trust,
                                    isPositionConfirmed = fix.isConfirmed,
                                    isNorthSettled = north.isSettled,
                                ),
                            )
                    }
            }
    }
}
