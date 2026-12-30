package app.oneos.e2e

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

@RunWith(AndroidJUnit4::class)
class SignInProbe {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val code = By.text(Pattern.compile("[A-Z0-9]{4}-[A-Z0-9]{4,6}"))

    private fun find(selector: BySelector, timeout: Long = 60_000) = checkNotNull(device.wait(Until.findObject(selector), timeout)) { "$selector" }

    private fun launch() = instrumentation.context.startActivity(
        checkNotNull(instrumentation.context.packageManager.getLaunchIntentForPackage("app.oneos")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    private fun shot(name: String) {
        device.waitForIdle()
        device.executeShellCommand("screencap -p /data/local/tmp/$name.png")
    }

    @Test
    fun codeAppearsAndSurvivesBackground() {
        launch()
        find(By.text("Get started")).click()
        find(By.text("ChatGPT")).click()
        find(By.text("Sign in with ChatGPT")).click()
        val first = find(code).text
        shot("1-code")
        val service = device.executeShellCommand("dumpsys activity services app.oneos").lines().filter { "SignInService" in it || "isForeground" in it }.take(4)
        device.pressHome()
        Thread.sleep(25_000)
        shot("2-home")
        launch()
        val second = find(code).text
        shot("3-zurueck")
        find(By.text("Cancel")).click()
        find(By.text("Sign in with ChatGPT"))
        shot("4-abgebrochen")
        Thread.sleep(3_000)
        val after = device.executeShellCommand("dumpsys activity services app.oneos").lines().count { "SignInService" in it }
        println("x")
        instrumentation.sendStatus(7, android.os.Bundle().apply { putString("ergebnis", "gleich=${first == second} laenge=${first.length} dienst=$service danach=$after") })
    }
}
