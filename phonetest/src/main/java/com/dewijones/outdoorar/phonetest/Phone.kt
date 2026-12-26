package com.dewijones.outdoorar.phonetest

import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import java.util.regex.Pattern

class Phone {
    private val device: UiDevice

    init {
        // The app redraws its numbers with every sensor reading, so UiAutomator would never see it at rest.
        Configurator.getInstance().setWaitForIdleTimeout(0L)
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    }

    fun wake() {
        device.wakeUp()
        shell("wm dismiss-keyguard")
        shell("mkdir -p $PICTURES")
    }

    fun uninstallApp() {
        shell("pm uninstall $APP")
    }

    fun install(apk: String) {
        val answer = shell("pm install -r -t $APKS/$apk")
        assertEquals("Installing $apk", "Success", answer)
    }

    fun openApp() {
        val answer = shell("am start -W -n $APP/.MainActivity")
        assertFalse("The app does not start: $answer", answer.contains("Error"))
    }

    fun leaveAndEndApp() {
        device.pressHome()
        assertTrue("The app is still on the screen", device.wait(Until.gone(By.pkg(APP)), PATIENCE_MS))
        shell("am force-stop $APP")
        assertEquals("The app still runs", "", shell("pidof $APP"))
    }

    fun turnSideways() {
        device.setOrientationLeft()
    }

    fun turnUpright() {
        device.setOrientationNatural()
    }

    fun see(words: String) {
        assertTrue("\"$words\" is not on the screen", device.wait(Until.hasObject(By.text(words)), PATIENCE_MS))
    }

    fun tap(words: String) {
        tapOn(By.text(words).enabled(true), "\"$words\"")
    }

    fun allowCamera() {
        tapOn(systemButton("permission_allow_foreground_only_button"), "Allow while using the app")
    }

    fun deny() {
        tapOn(systemButton("permission_deny_button"), "Don't allow")
    }

    fun tapTheView(across: Float) {
        device.click((device.displayWidth * across).toInt(), device.displayHeight * 2 / 5)
    }

    fun takePicture(id: String) {
        shell("screencap -p $PICTURES/$id.png")
    }

    private fun systemButton(id: String): BySelector = By.res(Pattern.compile(".*:id/$id"))

    private fun tapOn(
        wanted: BySelector,
        name: String,
    ) {
        val deadline = SystemClock.uptimeMillis() + PATIENCE_MS
        while (SystemClock.uptimeMillis() < deadline) {
            if (tapIfThere(wanted, name)) return
        }
        throw AssertionError("$name cannot be tapped, because it is not on the screen")
    }

    private fun tapIfThere(
        wanted: BySelector,
        name: String,
    ): Boolean {
        val found = device.wait(Until.findObject(wanted), LOOK_MS) ?: return false
        return try {
            found.click()
            Log.i(TAG, "dewidebug [phonetest] tapped $name")
            true
        } catch (expected: StaleObjectException) {
            Log.i(TAG, "dewidebug [phonetest] $name was drawn again before the tap: ${expected.message}")
            false
        }
    }

    private fun shell(command: String): String {
        val answer = device.executeShellCommand(command).trim()
        Log.i(TAG, "dewidebug [phonetest] $command -> $answer")
        return answer
    }

    private companion object {
        const val TAG = "PhoneTest"
        const val APP = "com.dewijones.outdoorar"
        const val APKS = "/data/local/tmp/apks"
        const val PICTURES = "/data/local/tmp/pictures"
        const val PATIENCE_MS = 60_000L
        const val LOOK_MS = 2_000L
    }
}
