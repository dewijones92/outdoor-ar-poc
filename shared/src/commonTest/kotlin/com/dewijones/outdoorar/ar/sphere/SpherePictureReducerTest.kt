package com.dewijones.outdoorar.ar.sphere

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Mat4
import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.math.PixelSize
import com.dewijones.outdoorar.ar.math.SkyDomeMath
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.state.ControlDeckMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpherePictureReducerTest {
    @Test
    fun aBuiltInPictureOpensInFrontOfThePersonWithItsControls() {
        val state = SpherePictureState().openGarden(facing = Degrees(30f))

        val showing = state.showing()
        assertEquals(SpherePictureSource.BuiltIn(BuiltInSpherePicture.GARDEN_SAMPLE), showing.source)
        assertEquals(Opacity.DEFAULT, showing.opacity)
        assertEquals(SphereMiddle.Guessed(Degrees(30f)), showing.middle)
        assertEquals(ControlDeckMode.EXPANDED, showing.controls)
        assertIs<SpherePictureKeeping.NothingKept>(state.keeping)
    }

    @Test
    fun theRomanFortIsOfferedFirstAndOpensWithItsGateStraightAhead() {
        val fort = BuiltInSpherePicture.entries.first()
        assertEquals("Roman fort", fort.displayName)
        assertEquals(BuiltInSpherePicture.OFFERED_FIRST, fort)

        val opening = SpherePictureState().then(SpherePictureAction.OpenBuiltIn(fort))
        val opened = opening.finishOpening(opening.requests, facing = Degrees(170f))
        assertEquals(-163f, opened.showing().middle.azimuth.value, 1e-3f)
        assertGateIsAt(Degrees(170f), opened)

        val put = opened.then(SpherePictureAction.PutMiddle(Degrees(40f)))
        assertGateIsAt(Degrees(40f), put)
    }

    @Test
    fun aPictureThatCannotBeFetchedSaysToCheckTheInternet() {
        val opening = SpherePictureState().then(SpherePictureAction.OpenBuiltIn(BuiltInSpherePicture.ROMAN_FORT))
        assertEquals(SpherePictureText.OPENING, SpherePictureText.message(opening))

        val failed = opening.then(SpherePictureAction.Failed(opening.requests, SpherePictureProblem.NotFetched))

        assertIs<SpherePicturePhase.Off>(failed.phase)
        assertTrue(SpherePictureText.message(failed).orEmpty().contains("internet connection"))
    }

    @Test
    fun onlyTheNewestRequestCanOpenAPicture() {
        val first = SpherePictureState().then(SpherePictureAction.OpenFile(SMALL_FILE)).then(measured(1))
        val second = first.then(SpherePictureAction.OpenBuiltIn(BuiltInSpherePicture.GARDEN_SAMPLE))

        val late = second.then(SpherePictureAction.Opened(1, Degrees.ZERO)).then(failed(1))

        assertEquals(second, late)
        assertEquals(second, second.then(SpherePictureAction.Opened(2, Degrees.ZERO)), "It was never measured")
        assertIs<SpherePictureSource.BuiltIn>(second.finishOpening(2).showing().source)
    }

    @Test
    fun aRefusedPictureLeavesTheOneOnScreenAlone() {
        val showing = SpherePictureState().openGarden()

        val opening = showing.then(SpherePictureAction.OpenFile(SMALL_FILE))
        assertEquals(showing.phase.resting, opening.phase.resting)
        val wrongShape = opening.then(measured(2, PixelSize(4_032, 3_024)))
        val tooBig = showing.then(SpherePictureAction.OpenFile(500_000_000.0))
        val unreadable = opening.then(failed(2))

        assertEquals(showing.phase, wrongShape.phase)
        assertEquals(SpherePictureProblem.WrongShape(PixelSize(4_032, 3_024)), wrongShape.problem)
        assertEquals(showing.phase, tooBig.phase)
        assertIs<SpherePictureProblem.TooBig>(tooBig.problem)
        assertEquals(showing.phase, unreadable.phase)
        assertIs<SpherePictureProblem.Unreadable>(unreadable.problem)
        assertNull(unreadable.then(SpherePictureAction.ProblemSeen).problem)
    }

    @Test
    fun nothingIsClaimedToBeOnScreenWhenTheBrowserCannotShowIt() {
        val state =
            SpherePictureState()
                .openGarden()
                .then(SpherePictureAction.OpenFile(SMALL_FILE))
                .then(measured(2))
                .then(SpherePictureAction.Failed(2, SpherePictureProblem.CannotShow))

        assertIs<SpherePicturePhase.Off>(state.phase)
        assertIs<SpherePictureProblem.CannotShow>(state.problem)
    }

    @Test
    fun turningStepsMoveThePictureAndWrapRound() {
        val state = SpherePictureState().openGarden(facing = Degrees(179f))

        val right = state.then(SpherePictureAction.Turn(SphereTurn.RIGHT))
        assertEquals(-179f, right.showing().middle.azimuth.value, 1e-3f)
        val back = right.then(SpherePictureAction.Turn(SphereTurn.LEFT))
        assertEquals(179f, back.showing().middle.azimuth.value, 1e-3f)
        assertIs<SphereMiddle.Guessed>(back.showing().middle)
    }

    @Test
    fun theMiddleIsSureOnlyUntilThePhoneLosesItsDirection() {
        val put = SpherePictureState().openGarden().then(SpherePictureAction.PutMiddle(Degrees(-90f)))
        assertEquals(SphereMiddle.PutByPerson(Degrees(-90f)), put.showing().middle)
        assertIs<SphereMiddle.PutByPerson>(put.then(SpherePictureAction.Turn(SphereTurn.LEFT)).showing().middle)

        val lost = put.then(SpherePictureAction.DirectionLost)

        assertEquals(SphereMiddle.Guessed(Degrees(-90f)), lost.showing().middle)
    }

    @Test
    fun theMiddleOfThePictureAppearsWhereItWasPut() {
        val heading = Degrees(72f)
        val showing = SpherePictureState().openGarden().then(SpherePictureAction.PutMiddle(heading)).showing()

        val middle = Mat4.transformPoint(showing.modelMatrix(), Vec3(0f, 0f, -1f))
        val threeQuarters = Mat4.transformPoint(showing.modelMatrix(), Vec3(1f, 0f, 0f))

        assertPointsToward(heading, middle)
        assertPointsToward(heading + Degrees(90f), threeQuarters)
    }

    @Test
    fun aChosenPictureIsRememberedWithItsOpacityAndOfferedNextTime() {
        val chosen = SpherePictureState().openFile()
        assertEquals(SpherePictureKeeping.Keeping(1, Opacity.DEFAULT), chosen.keeping)

        val half = Opacity.clamped(0.5f)
        val kept = chosen.then(SpherePictureAction.SetOpacity(half)).then(SpherePictureAction.KeepFinished(1, true))
        assertEquals(SpherePictureKeeping.Kept(half), kept.keeping)
        assertFalse(kept.offersKept, "It is already on the screen")

        val nextTime = SpherePictureState().then(SpherePictureAction.KeptFound(half))
        assertTrue(nextTime.offersKept)
        val again = nextTime.then(SpherePictureAction.OpenKept).finishOpening(1)
        assertEquals(half, again.showing().opacity)
        assertIs<SpherePictureSource.FromLastTime>(again.showing().source)
        assertEquals(SpherePictureKeeping.Kept(half), again.keeping)
    }

    @Test
    fun aBuiltInPictureLeavesTheRememberedOneInPeace() {
        val half = Opacity.clamped(0.5f)
        val remembered = SpherePictureState().then(SpherePictureAction.KeptFound(half))

        val garden = remembered.openGarden().then(SpherePictureAction.SetOpacity(Opacity.OPAQUE))
        assertTrue(garden.offersKept)
        val removed = garden.then(SpherePictureAction.Remove)

        assertIs<SpherePicturePhase.Off>(removed.phase)
        assertEquals(SpherePictureKeeping.Kept(half), removed.keeping)
    }

    @Test
    fun removingAChosenPictureForgetsItToo() {
        val kept = SpherePictureState().openFile().then(SpherePictureAction.KeepFinished(1, true))

        val removed = kept.then(SpherePictureAction.Remove)
        assertIs<SpherePicturePhase.Off>(removed.phase)
        assertFalse(removed.offersKept)
        val gone = removed.then(SpherePictureAction.ForgetFinished(true))
        assertIs<SpherePictureKeeping.NothingKept>(gone.keeping)

        val stillThere = removed.then(SpherePictureAction.ForgetFinished(false))
        assertTrue(stillThere.offersKept, "A picture that is still stored must not be hidden")
        assertIs<SpherePictureProblem.NotDeleted>(stillThere.problem)
    }

    @Test
    fun aPictureRemovedWhileItWasBeingStoredStaysRemoved() {
        val removed = SpherePictureState().openFile().then(SpherePictureAction.Remove)

        val late = removed.then(SpherePictureAction.KeepFinished(1, true))

        assertEquals(removed, late)
        val gone = late.then(SpherePictureAction.ForgetFinished(true))
        assertIs<SpherePictureKeeping.NothingKept>(gone.keeping)
    }

    @Test
    fun anOlderCopyThatCannotBeDeletedIsNotHiddenAfterARefusal() {
        val older = SpherePictureState().then(SpherePictureAction.KeptFound(Opacity.DEFAULT))
        val refused = older.openFile().then(SpherePictureAction.KeepFinished(1, false))

        val removed = refused.then(SpherePictureAction.Remove)
        val stillThere = removed.then(SpherePictureAction.ForgetFinished(false))

        assertTrue(stillThere.offersKept)
        assertIs<SpherePictureProblem.NotDeleted>(stillThere.problem)
        assertIs<SpherePictureKeeping.NothingKept>(removed.then(SpherePictureAction.ForgetFinished(true)).keeping)
    }

    @Test
    fun removingAPictureThatWasNeverStoredSaysNothing() {
        val refused = SpherePictureState().openFile().then(SpherePictureAction.KeepFinished(1, false))

        val removed = refused.then(SpherePictureAction.Remove).then(SpherePictureAction.ForgetFinished(false))

        assertNull(removed.problem)
        assertFalse(removed.offersKept)
    }

    @Test
    fun aPictureThatVanishesIsNotClaimedToBeOnScreen() {
        val kept = SpherePictureState().openFile().then(SpherePictureAction.KeepFinished(1, true))

        val vanished = kept.then(SpherePictureAction.Vanished)
        assertIs<SpherePicturePhase.Off>(vanished.phase)
        assertIs<SpherePictureProblem.CannotShow>(vanished.problem)
        assertTrue(vanished.offersKept)

        val openingAnother = kept.then(SpherePictureAction.OpenFile(SMALL_FILE)).then(SpherePictureAction.Vanished)
        assertNull(openingAnother.phase.resting)
        assertNull(openingAnother.problem)
        assertIs<SpherePicturePhase.Showing>(openingAnother.finishOpening(2).phase)
    }

    @Test
    fun aRememberedPictureThatHasGoneIsNotOfferedAgain() {
        val opening =
            SpherePictureState()
                .then(SpherePictureAction.KeptFound(Opacity.DEFAULT))
                .then(SpherePictureAction.OpenKept)

        val gone = opening.then(SpherePictureAction.Failed(1, SpherePictureProblem.KeptGone))

        assertFalse(gone.offersKept)
        assertIs<SpherePictureProblem.KeptGone>(gone.problem)
        assertIs<SpherePictureProblem.KeptGone>(gone.then(SpherePictureAction.OpenKept).problem)
    }

    @Test
    fun adjustingWithoutAPictureChangesNothing() {
        val off = SpherePictureState()

        assertEquals(off, off.then(SpherePictureAction.SetOpacity(Opacity.OPAQUE)))
        assertEquals(off, off.then(SpherePictureAction.PutMiddle(Degrees(20f))))
        assertEquals(off, off.then(SpherePictureAction.DirectionLost))
    }

    @Test
    fun thePersonIsToldWhatToDoAndWhatWentWrong() {
        assertNull(SpherePictureText.message(SpherePictureState()))
        val opening = SpherePictureState().then(SpherePictureAction.OpenFile(SMALL_FILE))
        assertEquals(SpherePictureText.OPENING, SpherePictureText.message(opening))
        val photo = SpherePictureText.message(opening.then(measured(1, PixelSize(4_032, 3_024))))
        assertTrue(assertNotNull(photo).contains("4032 by 3024"), photo)

        val chosen = opening.finishOpening(1)
        assertEquals(SpherePictureText.POINT_AND_TAP, SpherePictureText.hint(chosen))
        val put = chosen.then(SpherePictureAction.PutMiddle(Degrees.ZERO))
        assertEquals("", SpherePictureText.hint(put))
        val notKept = put.then(SpherePictureAction.KeepFinished(1, false))
        assertEquals(SpherePictureText.NOT_KEPT, SpherePictureText.hint(notKept))
        val garden = notKept.openGarden().then(SpherePictureAction.PutMiddle(Degrees.ZERO))
        assertEquals("", SpherePictureText.hint(garden))
        val stretched =
            opening
                .then(measured(1, PixelSize(2_000, 970)))
                .then(SpherePictureAction.Opened(1, Degrees.ZERO))
        assertTrue(SpherePictureText.hint(stretched).endsWith(SpherePictureText.NEARLY_THE_RIGHT_SHAPE))
    }

    @Test
    fun aRecordingNotesOnlyTheKindSizeOpacityAndTurn() {
        assertEquals("off", SpherePictureText.forRecording(SpherePictureState()))
        assertEquals(
            "on source=built-in garden-sample size=2048x1024 opacity=85% turn_deg=30",
            SpherePictureText.forRecording(SpherePictureState().openGarden(facing = Degrees(30f))),
        )
        assertEquals(
            "on source=chosen size=2048x1024 opacity=85% turn_deg=0",
            SpherePictureText.forRecording(SpherePictureState().openFile()),
        )
    }

    private fun assertGateIsAt(
        heading: Degrees,
        state: SpherePictureState,
    ) {
        val gate = state.showing().middle.azimuth + BuiltInSpherePicture.ROMAN_FORT.front
        assertEquals(0f, (gate - heading).normalizedSigned().value, 1e-3f)
    }

    private fun assertPointsToward(
        heading: Degrees,
        point: Vec3,
    ) {
        val expected = SkyDomeMath.azimuthElevationToUnitSphere(heading, Degrees.ZERO).toVec3()
        assertTrue((point - expected).length() < 1e-4f, "Expected $expected, was $point")
    }

    private fun SpherePictureState.then(action: SpherePictureAction): SpherePictureState =
        SpherePictureReducer.reduce(this, action)

    private fun SpherePictureState.openGarden(facing: Degrees = Degrees.ZERO): SpherePictureState {
        val opening = then(SpherePictureAction.OpenBuiltIn(BuiltInSpherePicture.GARDEN_SAMPLE))
        return opening.finishOpening(opening.requests, facing)
    }

    private fun SpherePictureState.openFile(): SpherePictureState {
        val opening = then(SpherePictureAction.OpenFile(SMALL_FILE))
        return opening.finishOpening(opening.requests)
    }

    private fun SpherePictureState.finishOpening(
        request: Int,
        facing: Degrees = Degrees.ZERO,
    ): SpherePictureState = then(measured(request)).then(SpherePictureAction.Opened(request, facing))

    private fun SpherePictureState.showing(): SpherePicturePhase.Showing = assertIs<SpherePicturePhase.Showing>(phase)

    private fun measured(
        request: Int,
        size: PixelSize = PixelSize(2_048, 1_024),
    ): SpherePictureAction = SpherePictureAction.Measured(request, size, deviceMaxSide = 4_096)

    private fun failed(request: Int): SpherePictureAction =
        SpherePictureAction.Failed(request, SpherePictureProblem.Unreadable)

    private companion object {
        const val SMALL_FILE = 60_000.0
    }
}
