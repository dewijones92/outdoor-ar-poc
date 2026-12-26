package com.dewijones.outdoorar.ar.access

import com.dewijones.outdoorar.ar.access.PhoneAccessReducer.STEADY_AFTER_MS
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PhoneAccessTest {
    @Test
    fun aRefusedCameraSaysHowToAllowItUntilItIsTriedAgain() {
        val refused = opening().then(PhoneAccessAction.CameraFailed(CameraProblem.ofErrorName("NotAllowedError")))

        val card = assertNotNull(PhoneAccessText.card(refused))
        assertEquals("The camera isn't allowed", card.title)
        assertContains(card.words, "Tap Try again and choose Allow.")
        assertNull(PhoneAccessText.card(refused.then(PhoneAccessAction.CameraOpening)))
    }

    @Test
    fun eachWayTheCameraFailsHasItsOwnWords() {
        val expected =
            mapOf(
                "NotAllowedError" to CameraProblem.NOT_ALLOWED,
                "SecurityError" to CameraProblem.NOT_ALLOWED,
                "NotFoundError" to CameraProblem.NOT_FOUND,
                "OverconstrainedError" to CameraProblem.NOT_FOUND,
                "NotOffered" to CameraProblem.NOT_OFFERED,
                "NotReadableError" to CameraProblem.BUSY,
                "AbortError" to CameraProblem.BUSY,
                "" to CameraProblem.BUSY,
            )

        expected.forEach { (name, problem) -> assertEquals(problem, CameraProblem.ofErrorName(name), name) }
        val titles = CameraProblem.entries.map { PhoneAccessText.card(PhoneAccess(CameraPicture.Missing(it)))?.title }
        assertEquals(CameraProblem.entries.size, titles.filterNotNull().toSet().size)
    }

    @Test
    fun aCameraTakenByAnotherAppIsOpenedAgainByItself() {
        val showing = opening().then(PhoneAccessAction.CameraShown(1_000.0))

        val taken = showing.then(PhoneAccessAction.CameraTaken(1_000.0 + STEADY_AFTER_MS))

        assertEquals(CameraPicture.Opening, taken.camera)
    }

    @Test
    fun aCameraThatKeepsStoppingIsNotOpenedOverAndOver() {
        val showing = opening().then(PhoneAccessAction.CameraShown(1_000.0))

        val taken = showing.then(PhoneAccessAction.CameraTaken(999.0 + STEADY_AFTER_MS))

        assertEquals(CameraPicture.Missing(CameraProblem.STOPPED), taken.camera)
        assertEquals("The camera stopped", PhoneAccessText.card(taken)?.title)
    }

    @Test
    fun refusedMotionSensorsAreExplainedOnceTheCameraIsSorted() {
        val refused = opening().then(PhoneAccessAction.MotionAnswered(isRefused = true))
        val cameraToo = refused.then(PhoneAccessAction.CameraFailed(CameraProblem.BUSY))

        assertEquals("The view can't follow your phone", PhoneAccessText.card(refused)?.title)
        assertEquals("The camera didn't start", PhoneAccessText.card(cameraToo)?.title)
        assertNull(PhoneAccessText.card(refused.then(PhoneAccessAction.MotionAnswered(isRefused = false))))
    }

    @Test
    fun carryingOnWithoutPutsTheCardAwayAndKeepsAWorkingCamera() {
        val noCamera = PhoneAccess(CameraPicture.Missing(CameraProblem.NOT_FOUND), isMotionRefused = true)
        val showing = PhoneAccess(CameraPicture.Showing(1_000.0), isMotionRefused = true)

        assertNull(PhoneAccessText.card(noCamera.then(PhoneAccessAction.CarryOnWithout)))
        assertEquals(PhoneAccess(showing.camera), showing.then(PhoneAccessAction.CarryOnWithout))
    }

    @Test
    fun nothingIsAskedWhileTheCameraIsPutAway() {
        val away = opening().then(PhoneAccessAction.MotionAnswered(true)).then(PhoneAccessAction.CameraPutAway)

        assertNull(PhoneAccessText.card(away))
    }

    private fun opening(): PhoneAccess = PhoneAccess().then(PhoneAccessAction.CameraOpening)

    private fun PhoneAccess.then(action: PhoneAccessAction): PhoneAccess = PhoneAccessReducer.reduce(this, action)
}
