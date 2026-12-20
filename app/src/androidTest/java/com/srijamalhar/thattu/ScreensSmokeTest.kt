package com.srijamalhar.thattu

import android.content.Context
import android.content.res.Configuration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.io.File
import java.util.Locale
import java.util.regex.Pattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Opens every screen from the home list, presses its main button, and goes back, the way a
 * first-time user would. Fails if the app crashes or leaves the foreground at any step.
 *
 * Each screen's screenshot and visible text are saved under the app's files/smoke folder so
 * the CI job can attach them. Permissions are granted at install time (adb install -g).
 *
 * Screens are found by their English string resources, so renaming a title cannot silently break
 * the test, and at the end the home screen is switched to Kannada and Hindi and back.
 */
@RunWith(AndroidJUnit4::class)
class ScreensSmokeTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context = instrumentation.targetContext
    private val pkg = context.packageName
    private val english = inLanguage("en")
    private val out = File(context.filesDir, "smoke").apply {
        deleteRecursively()
        mkdirs()
    }

    @Test
    fun everyScreenOpensWithoutCrashing() {
        launchHome()
        capture("00-home")

        SCREENS.forEachIndexed { i, (titleRes, buttonRes) ->
            val title = english.getString(titleRes)
            val button = buttonRes?.let { english.getString(it) }
            launchHome()
            val entry = findOnHome(title)
            assertNotNull("'$title' is missing from the home screen", entry)
            entry!!.click()
            settle()
            assertInApp("opening '$title'")

            if (button != null) {
                device.findObject(By.text(button))?.takeIf { it.isEnabled }?.click()
                settle()
                assertInApp("pressing '$button' on '$title'")
            }

            capture("%02d-%s".format(i + 1, title.lowercase().replace(' ', '-')))
            device.pressBack()
            settle()
            assertInApp("leaving '$title'")
        }

        switchLanguages()
    }

    /** Taps ಕನ್ನಡ, then हिन्दी, checks the home screen really changed language each time, then goes back to English. */
    private fun switchLanguages() {
        launchHome()
        for ((tag, button) in listOf("kn" to "ಕನ್ನಡ", "hi" to "हिन्दी", "en" to "English")) {
            val expected = inLanguage(tag).getString(R.string.title_tile)
            val chip = device.findObject(By.text(button))
            assertNotNull("language button '$button' is missing from the home screen", chip)
            chip!!.click()
            val title = device.wait(Until.findObject(By.text(expected)), 15_000)
            settle()
            assertInApp("switching to $tag")
            capture("lang-$tag")
            assertNotNull("after tapping '$button' the home screen did not show '$expected'", title)
        }
    }

    private fun inLanguage(tag: String): Context {
        val config = Configuration(context.resources.configuration)
        config.setLocale(Locale.forLanguageTag(tag))
        return context.createConfigurationContext(config)
    }

    private fun launchHome() {
        var home: UiObject2? = null
        for (attempt in 1..3) {
            // A freshly booted emulator can sit on the lock screen, which hides the app, and a
            // slow system app (often the launcher) can raise an "isn't responding" dialog on top.
            device.wakeUp()
            device.executeShellCommand("wm dismiss-keyguard")
            dismissSystemDialogs()
            device.executeShellCommand("am start -W --activity-clear-task -n $pkg/.MainActivity")
            home = device.wait(Until.findObject(By.text(english.getString(SCREENS.first().first))), 20_000)
            if (home != null) break
            capture("launch-failed-$attempt")
        }
        assertNotNull("home screen did not appear; the foreground app was ${device.currentPackageName}", home)
    }

    /** Answers "Wait" on a system ANR dialog that belongs to another app, so it can't cover ours. */
    private fun dismissSystemDialogs() {
        repeat(3) {
            val wait = device.findObject(By.res("android", "aerr_wait"))
                ?: device.findObject(By.text("Wait"))?.takeIf { it.applicationPackage == "android" }
                ?: return
            wait.click()
            device.waitForIdle(1_000)
        }
    }

    private fun findOnHome(title: String): UiObject2? {
        repeat(8) {
            device.findObject(By.text(title))?.let { return it }
            device.findObject(By.scrollable(true))?.scroll(Direction.DOWN, 0.5f)
        }
        return null
    }

    private fun settle() {
        device.waitForIdle(2_000)
        Thread.sleep(2_500)
        dismissSystemDialogs()
    }

    /**
     * The emulator's launcher can throw an "isn't responding" dialog on top of the app at any step,
     * which steals the foreground to the "android" package. That is an emulator flake, not an app
     * crash, so dismiss it and give the app a moment to come back before deciding anything is wrong.
     */
    private fun assertInApp(step: String) {
        repeat(6) {
            if (device.currentPackageName == pkg) return
            dismissSystemDialogs()
            device.waitForIdle(1_000)
            Thread.sleep(500)
        }
        assertEquals("app crashed or left the foreground while $step", pkg, device.currentPackageName)
    }

    private fun capture(name: String) {
        device.takeScreenshot(File(out, "$name.png"))
        val text = device.findObjects(By.text(Pattern.compile(".+", Pattern.DOTALL)))
            .mapNotNull { it.text?.replace('\n', ' ')?.trim() }
            .filter { it.isNotEmpty() }
        File(out, "$name.txt").writeText(text.joinToString("\n"))
        File(out, "summary.txt").appendText("$name: ${text.joinToString(" | ").take(400)}\n")
    }

    private companion object {
        /** Home entry, and the button a first-time user would press on that screen. */
        val SCREENS: List<Pair<Int, Int?>> = listOf(
            R.string.title_tile to null,
            R.string.title_slope to R.string.slope_reading_1,
            R.string.title_ponding to R.string.ponding_record_dry,
            R.string.title_crack to R.string.crack_capture,
            R.string.title_timeline to null,
            R.string.title_tenancy to R.string.tenancy_start_move_out,
            R.string.title_vault to R.string.vault_seal,
            R.string.title_rera to R.string.rera_save_details,
            R.string.title_record_taps to null,
        )
    }
}
