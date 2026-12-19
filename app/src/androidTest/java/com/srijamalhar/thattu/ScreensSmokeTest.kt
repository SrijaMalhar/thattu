package com.srijamalhar.thattu

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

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
 */
@RunWith(AndroidJUnit4::class)
class ScreensSmokeTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context = instrumentation.targetContext
    private val pkg = context.packageName
    private val out = File(context.filesDir, "smoke").apply {
        deleteRecursively()
        mkdirs()
    }

    @Test
    fun everyScreenOpensWithoutCrashing() {
        registerAnrWatcher()
        launchHome()
        capture("00-home")

        SCREENS.forEachIndexed { i, (title, button) ->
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
            home = device.wait(Until.findObject(By.text(SCREENS.first().first)), 20_000)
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
            val button = device.findObject(By.res("android", "aerr_wait"))
                ?: device.findObject(By.res("android", "aerr_close"))
            button?.click()
            button != null
        }
        device.runWatchers()
    }

    /** Answers "Wait" or "Close app" on a system ANR dialog that belongs to another app, so it can't cover ours. */
    private fun dismissSystemDialogs() {
        repeat(3) {
            val button = device.findObject(By.res("android", "aerr_wait"))
                ?: device.findObject(By.res("android", "aerr_close"))
                ?: device.findObject(By.text("Wait"))?.takeIf { it.applicationPackage == "android" }
                ?: return
            button.click()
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
        val SCREENS = listOf(
            "Tap test" to null,
            "Floor slope" to "Reading 1",
            "Ponding test" to "Record dry floor",
            "Crack width" to "Capture",
            "Property health" to null,
            "Move-in vs move-out" to "Start move-out scan",
            "Evidence vault" to "Seal report",
            "RERA clock" to "Save details",
            "Record taps" to null,
        )
    }
}
