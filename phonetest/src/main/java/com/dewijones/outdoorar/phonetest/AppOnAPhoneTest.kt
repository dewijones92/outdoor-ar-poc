package com.dewijones.outdoorar.phonetest

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestName
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppOnAPhoneTest {
    @get:Rule
    val test = TestName()

    private val phone = Phone()

    @Before
    fun startWithoutTheApp() {
        phone.wake()
        phone.turnUpright()
        phone.uninstallApp()
    }

    @After
    fun showHowItEnded() {
        val name = test.methodName.replace(Regex("[A-Z]")) { "-${it.value.lowercase()}" }
        phone.takePicture("end-of-$name")
        phone.turnUpright()
    }

    @Test
    fun aSceneSurvivesTurningThePhoneAndEndingTheApp() {
        phone.install(NOW)
        phone.openApp()
        phone.deny()
        phone.see("Camera Access Required")
        phone.tap("Grant Camera Permission")
        phone.allowCamera()

        makeSceneWithABird()
        phone.takePicture("phone-scene-with-a-bird")
        phone.turnSideways()
        phone.see("Scenes (1)")
        phone.takePicture("phone-turned-sideways")
        phone.turnUpright()
        phone.see("Scenes (1)")
        phone.leaveAndEndApp()

        phone.openApp()
        openTheSavedScene()
        phone.takePicture("phone-scene-opened-again")
    }

    @Test
    fun anUpdateKeepsTheSceneMadeWithTheVersionBefore() {
        phone.install(BEFORE)
        phone.openApp()
        phone.allowCamera()
        makeSceneWithABird()
        phone.leaveAndEndApp()

        phone.install(NOW)
        phone.openApp()
        openTheSavedScene()
        placeBird(across = 0.3f)
        phone.see("Scenes (2)")
        phone.takePicture("phone-after-the-update")
    }

    private fun makeSceneWithABird() {
        phone.tap("Scenes")
        phone.tap("Create here")
        phone.deny()
        phone.see("Scenes (0)")
        placeBird(across = 0.6f)
        phone.see("Scenes (1)")
    }

    private fun placeBird(across: Float) {
        phone.tap("+ Object")
        phone.tap("Bird")
        phone.see("Tap where you want the Bird")
        phone.tapTheView(across)
    }

    private fun openTheSavedScene() {
        phone.tap("Scenes")
        phone.see("1 obj | no spot")
        phone.tap("Open")
        phone.see("Scenes (1)")
    }

    private companion object {
        const val BEFORE = "before.apk"
        const val NOW = "now.apk"
    }
}
