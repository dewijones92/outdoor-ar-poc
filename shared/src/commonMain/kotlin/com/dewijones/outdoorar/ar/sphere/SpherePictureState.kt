package com.dewijones.outdoorar.ar.sphere

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Mat4
import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.math.PixelSize
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.state.ControlDeckMode

sealed interface SpherePictureSource {
    val front: Degrees

    data class BuiltIn(val picture: BuiltInSpherePicture) : SpherePictureSource {
        override val front: Degrees
            get() = picture.front
    }

    sealed interface Chosen : SpherePictureSource {
        override val front: Degrees
            get() = Degrees.ZERO
    }

    data object JustPicked : Chosen

    data object FromLastTime : Chosen
}

sealed interface SpherePictureProblem {
    data class WrongShape(val size: PixelSize) : SpherePictureProblem

    data object TooBig : SpherePictureProblem

    data object Unreadable : SpherePictureProblem

    data object NotFetched : SpherePictureProblem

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
    val mayBeStored: Kept?

    data object NothingKept : SpherePictureKeeping {
        override val mayBeStored: Kept? = null
    }

    data class Keeping(
        val request: Int,
        val opacity: Opacity,
        val olderCopy: Kept? = null,
    ) : SpherePictureKeeping {
        override val mayBeStored: Kept
            get() = Kept(opacity)
    }

    data class Kept(val opacity: Opacity) : SpherePictureKeeping {
        override val mayBeStored: Kept
            get() = this
    }

    data class Forgetting(val remaining: Kept) : SpherePictureKeeping {
        override val mayBeStored: Kept
            get() = remaining
    }

    data class RefusedByBrowser(val olderCopy: Kept?) : SpherePictureKeeping {
        override val mayBeStored: Kept?
            get() = olderCopy
    }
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
