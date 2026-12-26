package com.dewijones.outdoorar.ar.photo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PhotoReducerTest {
    private var phase: PhotoPhase = PhotoPhase.Closed

    @Test
    fun aPhotoIsMadeShownSentAndForgotten() {
        ask(isWalking = false, hasCameraPicture = true)
        assertEquals(PhotoPhase.WaitingForPicture, phase)
        dispatch(PhotoAction.Made)
        assertEquals(PhotoPhase.Open(hasPhoto = true, message = null), phase)
        dispatch(PhotoAction.Sent(PhotoSending.SHARED))
        assertEquals(PhotoPhase.Open(hasPhoto = true, message = "Shared."), phase)
        dispatch(PhotoAction.SheetClosed)
        assertEquals(PhotoPhase.Closed, phase)
    }

    @Test
    fun withoutACameraPictureTheSheetSaysSo() {
        ask(isWalking = false, hasCameraPicture = false)
        assertEquals(PhotoPhase.Open(hasPhoto = false, message = PhotoText.CAMERA_IS_OFF), phase)
    }

    @Test
    fun aPhotoThatCouldNotBeMadeSaysSo() {
        ask(isWalking = false, hasCameraPicture = true)
        dispatch(PhotoAction.Failed)
        assertEquals(PhotoPhase.Open(hasPhoto = false, message = PhotoText.NOT_MADE), phase)
    }

    @Test
    fun whileWalkingTheControlsGoAfterTheSentenceAndComeBack() {
        ask(isWalking = true, hasCameraPicture = false)
        assertEquals(PhotoPhase.TellingAboutScreenshot(untilMs = 6_000.0), phase)
        dispatch(PhotoAction.TimePassed(5_999.0))
        assertIs<PhotoPhase.TellingAboutScreenshot>(phase)
        dispatch(PhotoAction.TimePassed(6_010.0))
        assertEquals(PhotoPhase.ControlsHidden(untilMs = 13_010.0), phase)
        dispatch(PhotoAction.TimePassed(13_000.0))
        assertIs<PhotoPhase.ControlsHidden>(phase)
        dispatch(PhotoAction.TimePassed(13_010.0))
        assertEquals(PhotoPhase.Closed, phase)
        assertTrue(PhotoText.TAKE_A_SCREENSHOT.contains("${(PhotoReducer.HIDDEN_MS / 1_000).toInt()} seconds"))
    }

    @Test
    fun aTouchOrAnInterruptionBringsTheControlsBackAtOnce() {
        for (action in listOf(PhotoAction.ScreenTouched, PhotoAction.Interrupted)) {
            phase = PhotoPhase.ControlsHidden(untilMs = 9_000.0)
            dispatch(action)
            assertEquals(PhotoPhase.Closed, phase, "$action")
        }
    }

    @Test
    fun hidingTheAppKeepsAPhotoThatIsShownAndGivesUpOneThatIsNotMadeYet() {
        phase = PhotoPhase.Open(hasPhoto = true, message = null)
        dispatch(PhotoAction.Interrupted)
        assertIs<PhotoPhase.Open>(phase)

        phase = PhotoPhase.WaitingForPicture
        dispatch(PhotoAction.Interrupted)
        dispatch(PhotoAction.Made)
        assertEquals(PhotoPhase.Closed, phase)
    }

    @Test
    fun askingTwiceStartsOnlyOnce() {
        ask(isWalking = true, hasCameraPicture = false)
        val first = phase
        dispatch(PhotoAction.Asked(isWalking = true, hasCameraPicture = false, atMs = 3_000.0))
        assertEquals(first, phase)
    }

    private fun ask(
        isWalking: Boolean,
        hasCameraPicture: Boolean,
    ) = dispatch(PhotoAction.Asked(isWalking, hasCameraPicture, atMs = 1_000.0))

    private fun dispatch(action: PhotoAction) {
        phase = PhotoReducer.reduce(phase, action)
    }
}
