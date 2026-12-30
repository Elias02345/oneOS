package app.oneos.e2e

import android.content.Context
import android.content.Intent
import kotlin.math.abs
import android.os.SystemClock
import android.graphics.Color
import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.regex.Pattern

/** Der Weg eines neuen Nutzers vom ersten Start bis zum installierten Pack, ohne Netzwerk. */
@RunWith(AndroidJUnit4::class)
class FirstPackTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.context
    private val device = UiDevice.getInstance(instrumentation)
    private var shot = 0

    @Before
    fun prepare() {
        device.executeShellCommand("pm clear $APP")
        device.executeShellCommand("pm uninstall $PACK")
        device.executeShellCommand("appops set $APP REQUEST_INSTALL_PACKAGES allow")
        device.executeShellCommand("pm grant $APP android.permission.POST_NOTIFICATIONS")
    }

    @Test
    fun newUserGetsFromFirstStartToInstalledPack() {
        launch()
        tap("Get started")
        tap("Offline test")
        capture("anbieter")
        tap("Next")
        find(By.text("Choose a style"))
        capture("stil")
        tap("On to three samples")
        tap("Draw samples")
        find(By.text("Looks good"), BATCH_TIMEOUT)
        capture("proben")
        tap("Looks good")

        find(By.text("Your set"))
        find(By.text(Pattern.compile("Draw \\d+"))).click()
        capture("kosten")
        tap("Start drawing")
        find(By.text(Pattern.compile("(\\d+) of \\1 drawn, Original Glass")), BATCH_TIMEOUT)
        capture("set")

        redrawSingleIcon()

        tap("Build pack")
        tap("Build and install")
        find(By.res("android", "button1"), BATCH_TIMEOUT).click()
        find(By.text("Pack installed"), BATCH_TIMEOUT)
        capture("installiert")
        // Auf dem Emulator gibt es kein Theme Park, die App muss darauf hinweisen statt ins Leere zu führen.
        find(By.text("Theme Park is missing"))
        assertThat(launcherIcons()).isAtLeast(3)

        device.executeShellCommand("am force-stop $APP")
        launch()
        find(By.text("Your set"))
        find(By.text(Pattern.compile("(\\d+) of \\1 drawn, Original Glass")))
        capture("neustart")

        wallpaperLeavesNoTrails()
    }

    /**
     * Über dem echten Hintergrundbild muss jedes Bild frisch gezeichnet werden. Nach viel Bewegung darf der Schirm nicht anders
     * aussehen als nach einem Neuzeichnen, sonst sind Reste alter Bilder stehen geblieben.
     */
    private fun wallpaperLeavesNoTrails() {
        find(By.desc("Background")).click()
        tap("Your wallpaper")
        device.click(device.displayWidth / 2, device.displayHeight * 3 / 4)
        device.waitForIdle()
        repeat(2) {
            device.swipe(12, device.displayHeight / 2, device.displayWidth * 3 / 4, device.displayHeight / 2, 30)
            device.swipe(device.displayWidth * 3 / 4, device.displayHeight / 2, 0, device.displayHeight / 2, 30)
        }
        device.swipe(device.displayWidth / 2, device.displayHeight * 2 / 3, device.displayWidth / 2, device.displayHeight / 3, 20)
        SystemClock.sleep(1_500)
        capture("hintergrundbild")
        val moved = instrumentation.uiAutomation.takeScreenshot()
        device.pressHome()
        SystemClock.sleep(1_000)
        context.startActivity(checkNotNull(context.packageManager.getLaunchIntentForPackage(APP)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        find(By.text("Set"))
        SystemClock.sleep(1_500)
        val fresh = instrumentation.uiAutomation.takeScreenshot()
        capture("hintergrundbild-frisch")
        assertWithMessage("Anteil abweichender Bildpunkte").that(difference(moved, fresh)).isLessThan(0.02)
    }

    /** Vergleicht den mittleren Teil des Schirms, ohne Status- und Tab-Leiste. */
    private fun difference(first: Bitmap, second: Bitmap): Double {
        val a = first.copy(Bitmap.Config.ARGB_8888, false)
        val b = second.copy(Bitmap.Config.ARGB_8888, false)
        var total = 0
        var different = 0
        for (y in a.height / 8 until a.height * 3 / 4 step 5) for (x in 0 until a.width step 5) {
            val p = a.getPixel(x, y)
            val q = b.getPixel(x, y)
            total++
            if (maxOf(abs(Color.red(p) - Color.red(q)), abs(Color.green(p) - Color.green(q)), abs(Color.blue(p) - Color.blue(q))) > 28) different++
        }
        return different.toDouble() / total
    }

    private fun redrawSingleIcon() {
        find(By.text(Pattern.compile("Clock|Calendar|Contacts|Files|Gallery"))).click()
        tap("Draw again")
        find(By.text(Pattern.compile("Version 2 of 2.*")), BATCH_TIMEOUT)
        capture("detail")
        device.pressBack()
        find(By.text("Your set"))
    }

    private fun launch() {
        val intent = checkNotNull(context.packageManager.getLaunchIntentForPackage(APP))
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        find(By.pkg(APP).depth(0))
    }

    private fun tap(text: String) = find(By.text(text)).click()

    private fun find(selector: BySelector, timeout: Long = TIMEOUT): UiObject2 {
        val found = device.wait(Until.findObject(selector), timeout)
        if (found == null) capture("fehlt")
        assertWithMessage("$selector").that(found).isNotNull()
        return found
    }

    /** Liest das Pack über `appfilter.xml` und zählt die Icons, die sich wirklich laden lassen. */
    private fun launcherIcons(): Int {
        val resources = context.packageManager.getResourcesForApplication(PACK)
        val parser = resources.getXml(resources.getIdentifier("appfilter", "xml", PACK))
        var count = 0
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG || parser.name != "item") continue
            val id = resources.getIdentifier(parser.getAttributeValue(null, "drawable"), "drawable", PACK)
            if (resources.getDrawable(id, null).intrinsicWidth > 0) count++
        }
        return count
    }

    private fun capture(name: String) {
        device.waitForIdle()
        val directory = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
        device.takeScreenshot(File(directory, "%02d-%s.png".format(++shot, name)), 0.4f, 85)
    }

    private companion object {
        const val APP = "app.oneos"
        const val PACK = "app.oneos.iconpack"
        const val TIMEOUT = 30_000L
        const val BATCH_TIMEOUT = 180_000L
    }
}
