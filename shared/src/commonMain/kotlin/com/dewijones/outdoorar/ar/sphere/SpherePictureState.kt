package com.dewijones.outdoorar.ar.sphere

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Mat4
import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.math.PixelSize
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.state.ControlDeckMode

sealed interface SpherePictureSource {
    data class BuiltIn(val picture: BuiltInSpherePicture) : SpherePictureSource

    sealed interface Chosen : SpherePictureSource

    data object JustPicked : Chosen

    data object FromLastTime : Chosen
}

sealed interface SpherePictureProblem {
    data class WrongShape(val size: PixelSize) : SpherePictureProblem

    data object TooBig : SpherePictureProblem

    data object Unreadable : SpherePictureProblem

    data object CannotShow : SpherePictureProblem

    data object KeptGone : SpherePictureProblem

    data object NotDeleted : SpherePictureProblem
}

sealed interface SphereMiddle {
    val azimuth: Degrees

    data class Guessed(override val azimuth: Degrees) : SphereMiddle

    data class PutByPerson(override val azimuth: Degrees) : SphereMiddle

    fun turnedBy(step: Degrees): SphereMiddle {
        val turned = (azimuth + step).normalizedSigned()
        return when (this) {
            is Guessed -> Guessed(turned)
            is PutByPerson -> PutByPerson(turned)
        }
    }
}

sealed interface SpherePicturePhase {
    val resting: Showing?

    data object Off : SpherePicturePhase {
        override val resting: Showing? = null
    }

    data class Opening(
        val request: Int,
        val source: SpherePictureSource,
        val opacity: Opacity,
        val measured: FittedSpherePicture? = null,
        val before: Showing? = null,
    ) : SpherePicturePhase {
        override val resting: Showing?
            get() = before
    }

    data class Showing(
        val source: SpherePictureSource,
        val picture: FittedSpherePicture,
        val opacity: Opacity,
        val middle: SphereMiddle,
        val controls: ControlDeckMode = ControlDeckMode.EXPANDED,
    ) : SpherePicturePhase {
        override val resting: Showing
            get() = this

        fun modelMatrix(): FloatArray =
            Mat4.turnScaleTranslate(
                turnClockwise = middle.azimuth,
                scale = Vec3(1f, 1f, 1f),
                translation = Vec3.ZERO,
            )
    }
}

sealed interface SpherePictureKeeping {
    data object NothingKept : SpherePictureKeeping

    data class Keeping(
        val request: Int,
        val opacity: Opacity,
    ) : SpherePictureKeeping

    data class Kept(val opacity: Opacity) : SpherePictureKeeping

    data class Forgetting(val opacity: Opacity) : SpherePictureKeeping

    data object RefusedByBrowser : SpherePictureKeeping
}

data class SpherePictureState(
    val phase: SpherePicturePhase = SpherePicturePhase.Off,
    val keeping: SpherePictureKeeping = SpherePictureKeeping.NothingKept,
    val problem: SpherePictureProblem? = null,
    val requests: Int = 0,
) {
    val offersKept: Boolean
        get() = keeping is SpherePictureKeeping.Kept && !showsChosen

    val showsChosen: Boolean
        get() = phase.resting?.source is SpherePictureSource.Chosen
}
