package com.srijamalhar.thattu

import android.content.Context
import android.content.res.Configuration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.io.File
import java.util.Locale
import java.util.regex.Pattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Opens every screen from the home list, presses its main button, and goes back, the way a
 * first-time user would. Fails if the app crashes or leaves the foreground at any step.
 *
 * Each screen's screenshot and visible text are saved under the app's files/smoke folder so
 * the CI job can attach them. Permissions are granted at install time (adb install -g).
 *
 * The CI emulator runs under a software renderer, where the launcher is slow enough to raise an
 * "isn't responding" ANR, and a recomposition can retire a node between finding it and using it
 * (a StaleObjectException). Both used to turn into false failures. The job now suppresses system
 * error dialogs at the OS level (hide_error_dialogs) so the ANR never appears; this test adds a
 * watcher as a backstop and re-tries any node action that hits a stale node.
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
        registerAnrWatcher()
        walkOnboarding()
        launchHome()
        capture("00-home")

        SCREENS.forEachIndexed { i, (titleRes, buttonRes) ->
            val title = english.getString(titleRes)
            val button = buttonRes?.let { english.getString(it) }
            launchHome()
            assertNotNull("'$title' is missing from the home screen", findOnHome(title))
            val opened = retryStale { findOnHome(title)?.takeIf { it.isEnabled }?.let { it.click(); true } }
            assertTrue("could not open '$title'", opened == true)
            settle()
            assertInApp("opening '$title'")

            if (button != null) {
                retryStale { device.findObject(By.text(button))?.takeIf { it.isEnabled }?.let { it.click(); true } }
                settle()
                assertInApp("pressing '$button' on '$title'")
            }

            capture("%02d-%s".format(i + 1, title.lowercase().replace(' ', '-')))
            device.pressBack()
            settle()
            assertInApp("leaving '$title'")
        }

        openHiddenRecorder()
        switchLanguages()
    }

    /**
     * The tap recorder is a team tool, so it is not on the home list. It must stay reachable by a
     * long-press on the version label, and must not come back as a home entry.
     */
    private fun openHiddenRecorder() {
        launchHome()
        val recorder = english.getString(R.string.title_record_taps)
        val versionPattern = Pattern.compile(Pattern.quote(english.getString(R.string.home_version, "")) + ".+")
        var label: UiObject2? = null
        for (attempt in 1..8) {
            label = retryStale { device.findObject(By.text(versionPattern)) }
            if (label != null) break
            retryStale { device.findObject(By.scrollable(true))?.scroll(Direction.DOWN, 0.5f) }
        }
        assertNotNull("version label is missing from the home screen", label)
        assertEquals("'$recorder' should not be a home entry", null, device.findObject(By.text(recorder)))
        val pressed = retryStale { device.findObject(By.text(versionPattern))?.let { it.longClick(); true } }
        assertTrue("could not long-press the version label", pressed == true)
        val opened = device.wait(Until.findObject(By.text(recorder)), 10_000)
        settle()
        assertInApp("opening the hidden tap recorder")
        capture("10-record-taps-hidden")
        assertNotNull("long-pressing the version label did not open '$recorder'", opened)
        device.pressBack()
        settle()
        assertInApp("leaving the tap recorder")
    }

    /**
     * A fresh install opens on the three onboarding screens. Walk them with Next, check each page has
     * its title, and leave through "Go to home", which must not show onboarding again.
     */
    private fun walkOnboarding() {
        context.getSharedPreferences("thattu_onboarding", Context.MODE_PRIVATE).edit().clear().commit()
        device.wakeUp()
        device.executeShellCommand("wm dismiss-keyguard")
        dismissSystemDialogs()
        device.executeShellCommand("am start -W --activity-clear-task -n $pkg/.MainActivity")
        for ((i, titleRes) in listOf(R.string.onb_1_title, R.string.onb_2_title, R.string.onb_3_title).withIndex()) {
            val title = english.getString(titleRes)
            assertNotNull("onboarding page ${i + 1} ('$title') did not appear", device.wait(Until.findObject(By.text(title)), 20_000))
            capture("onboarding-${i + 1}")
            if (i < 2) {
                val next = retryStale { device.findObject(By.text(english.getString(R.string.onb_next)))?.let { it.click(); true } }
                assertTrue("could not press Next on onboarding page ${i + 1}", next == true)
                settle()
                assertInApp("onboarding page ${i + 1}")
            }
        }
        val home = retryStale { device.findObject(By.text(english.getString(R.string.onb_home)))?.let { it.click(); true } }
        assertTrue("could not leave onboarding", home == true)
        settle()
        assertInApp("leaving onboarding")
    }

    /** Taps ಕನ್ನಡ, then हिन्दी, checks the home screen really changed language each time, then goes back to English. */
    private fun switchLanguages() {
        launchHome()
        for ((tag, button) in listOf("kn" to "ಕನ್ನಡ", "hi" to "हिन्दी", "en" to "English")) {
            val expected = inLanguage(tag).getString(R.string.title_tile)
            assertNotNull("language button '$button' is missing from the home screen", device.findObject(By.text(button)))
            val tapped = retryStale { device.findObject(By.text(button))?.let { it.click(); true } }
            assertTrue("could not tap '$button'", tapped == true)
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

    /**
     * Registers a watcher that answers a system "isn't responding" ANR dialog whenever UiAutomator
     * finds the UI blocked. It runs automatically on every wait timeout, and is a backstop in case
     * the OS-level hide_error_dialogs setting ever lets one through.
     */
    private fun registerAnrWatcher() {
        device.registerWatcher("anr") {
            retryStale {
                val button = device.findObject(By.res("android", "aerr_wait"))
                    ?: device.findObject(By.res("android", "aerr_close"))
                button?.click()
                button != null
            } == true
        }
        device.runWatchers()
    }

    /**
     * Answers "Wait" or "Close app" on a system ANR dialog that belongs to another app, so it can't
     * cover ours. The dialog can vanish between finding the button and pressing it, which is fine.
     */
    private fun dismissSystemDialogs() {
        repeat(3) {
            try {
                val button = device.findObject(By.res("android", "aerr_wait"))
                    ?: device.findObject(By.res("android", "aerr_close"))
                    ?: device.findObject(By.text("Wait"))?.takeIf { it.applicationPackage == "android" }
                    ?: return
                button.click()
            } catch (e: StaleObjectException) {
                // The dialog went away by itself.
            }
            device.waitForIdle(1_000)
        }
    }

    private fun findOnHome(title: String): UiObject2? {
        repeat(8) {
            try {
                device.findObject(By.text(title))?.let { return it }
                device.findObject(By.scrollable(true))?.scroll(Direction.DOWN, 0.5f)
            } catch (e: StaleObjectException) {
                device.waitForIdle(1_000)
            }
        }
        return null
    }

    /**
     * Re-runs a UiAutomator action when the node under it is retired mid-flight (a recomposition,
     * or a dialog appearing and leaving). Returns null if every attempt hit a stale node.
     */
    private fun <T> retryStale(times: Int = 4, block: () -> T?): T? {
        repeat(times) {
            try {
                return block()
            } catch (e: StaleObjectException) {
                device.waitForIdle(1_000)
            }
        }
        return null
    }

    private fun settle() {
        device.waitForIdle(2_000)
        Thread.sleep(2_500)
        device.runWatchers()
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
            .mapNotNull { obj ->
                try {
                    obj.text?.replace('\n', ' ')?.trim()
                } catch (e: StaleObjectException) {
                    null
                }
            }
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
            R.string.title_inspect to R.string.room_bathroom,
            R.string.title_device to R.string.device_live_run,
        )
    }
}
