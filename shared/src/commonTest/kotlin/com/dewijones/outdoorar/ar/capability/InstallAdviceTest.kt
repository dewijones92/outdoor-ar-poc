package com.dewijones.outdoorar.ar.capability

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InstallAdviceTest {
    @Test
    fun aBrowserThatCanInstallGetsTheButton() {
        assertEquals(InstallAdvice.OFFER, advice(canOffer = true))
        assertEquals(InstallAdvice.OFFER, advice(canOffer = true, isApplePhone = true))
    }

    @Test
    fun anApplePhoneGetsTheSteps() {
        val advice = advice(isApplePhone = true)

        assertEquals(InstallAdvice.APPLE_STEPS, advice)
        assertTrue(advice.text.contains("Share"), advice.text)
        assertTrue(advice.text.contains("Add to Home Screen"), advice.text)
    }

    @Test
    fun nobodyIsAskedTwiceOrAfterInstalling() {
        assertEquals(InstallAdvice.NONE, advice(canOffer = true, wasDismissed = true))
        assertEquals(InstallAdvice.NONE, advice(isApplePhone = true, isInstalled = true))
        assertEquals(InstallAdvice.NONE, advice())
    }

    private fun advice(
        canOffer: Boolean = false,
        isInstalled: Boolean = false,
        isApplePhone: Boolean = false,
        wasDismissed: Boolean = false,
    ): InstallAdvice = InstallAdvice.forBrowser(canOffer, isInstalled, isApplePhone, wasDismissed)
}
