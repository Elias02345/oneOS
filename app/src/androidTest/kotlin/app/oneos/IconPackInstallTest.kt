package app.oneos

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import app.oneos.device.InstallResult
import app.oneos.device.InstalledPackState
import app.oneos.device.InstalledPacks
import app.oneos.device.PackInstaller
import app.oneos.device.PackKeyStore
import app.oneos.model.LauncherKey
import app.oneos.pack.PackBuilder
import app.oneos.pack.PackIcon
import app.oneos.pack.PackSigner
import app.oneos.pack.PackSpec
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore

/** Baut Packs auf dem Gerät, installiert sie über den Systemdialog und liest sie wie ein Launcher. */
@RunWith(AndroidJUnit4::class)
class IconPackInstallTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val keys = PackKeyStore(KEY_ALIAS)
    private val installed = InstalledPacks(context, keys)

    private val phone = LauncherKey("com.example.phone", "com.example.phone.Dialer")
    private val contacts = LauncherKey("com.example.phone", "com.example.phone.Contacts")

    @Before
    fun prepare() {
        device.executeShellCommand("appops set ${context.packageName} REQUEST_INSTALL_PACKAGES allow")
        clean()
        assertThat(installed.state(PACK)).isEqualTo(InstalledPackState.NotInstalled)
    }

    @After
    fun clean() {
        device.executeShellCommand("pm uninstall $PACK")
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(KEY_ALIAS)
    }

    @Test
    fun packIsInstallableAndReadableByLaunchers() {
        val result = install(build(versionCode = 1, phone to Color.RED, contacts to Color.GREEN))

        assertThat(result).isEqualTo(InstallResult.Installed)
        assertThat(launcherFindsPack("org.adw.launcher.THEMES")).isTrue()
        assertThat(launcherFindsPack("com.novalauncher.THEME")).isTrue()
        assertThat(iconColor(phone)).isEqualTo(Color.RED)
        assertThat(iconColor(contacts)).isEqualTo(Color.GREEN)
    }

    @Test
    fun newBuildUpdatesInstalledPack() {
        install(build(versionCode = 1, phone to Color.RED))
        val result = install(build(versionCode = 2, phone to Color.BLUE))

        assertThat(result).isEqualTo(InstallResult.Installed)
        assertThat(installed.state(PACK)).isEqualTo(InstalledPackState.Updatable(2))
        assertThat(iconColor(phone)).isEqualTo(Color.BLUE)
    }

    @Test
    fun lostKeyIsDetectedAndReported() {
        install(build(versionCode = 1, phone to Color.RED))
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(KEY_ALIAS)

        assertThat(installed.state(PACK)).isEqualTo(InstalledPackState.ForeignKey(1))
        val result = install(build(versionCode = 2, phone to Color.BLUE), awaitDialog = false)
        assertThat(result).isEqualTo(InstallResult.SignatureConflict)
    }

    @Test
    fun cancelledInstallationIsReported() {
        val result = install(build(versionCode = 1, phone to Color.RED), accept = false)

        assertThat(result).isEqualTo(InstallResult.Cancelled)
        assertThat(installed.state(PACK)).isEqualTo(InstalledPackState.NotInstalled)
    }

    private fun build(versionCode: Int, vararg icons: Pair<LauncherKey, Int>): File {
        val spec = PackSpec(
            packageName = PACK,
            label = "oneOS Test",
            versionCode = versionCode,
            versionName = "$versionCode",
            icons = icons.map { (key, color) -> PackIcon(key, key.activityName) { png(color) } },
            packIcon = png(Color.BLACK),
        )
        val unsigned = File(context.cacheDir, "unsigned.apk")
        PackBuilder().build(spec, unsigned)
        return File(context.cacheDir, "signed.apk").also { PackSigner().sign(unsigned, it, keys.loadOrCreate()) }
    }

    private fun install(apk: File, accept: Boolean = true, awaitDialog: Boolean = true): InstallResult = runBlocking {
        val result = async {
            PackInstaller(context).install(apk, PACK) {
                context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        val pressed = async(kotlinx.coroutines.Dispatchers.IO) {
            val button = if (accept) "button1" else "button2"
            val dialog = device.wait(Until.findObject(By.res("android", button)), DIALOG_TIMEOUT)
            dialog?.click()
            dialog != null
        }
        if (awaitDialog) assertThat(pressed.await()).isTrue()
        withTimeout(INSTALL_TIMEOUT) { result.await() }
    }

    private fun launcherFindsPack(action: String): Boolean =
        context.packageManager.queryIntentActivities(Intent(action), PackageManager.GET_META_DATA)
            .any { it.activityInfo.packageName == PACK }

    private fun iconColor(key: LauncherKey): Int {
        val resources = context.packageManager.getResourcesForApplication(PACK)
        val name = resources.drawableNameFor("ComponentInfo{${key.packageName}/${key.activityName}}")
        val id = resources.getIdentifier(name, "drawable", PACK)
        assertThat(id).isNotEqualTo(0)
        val bitmap = checkNotNull(resources.getDrawable(id, null)).toBitmap()
        assertThat(bitmap.width).isEqualTo(ICON_SIZE)
        return bitmap.getPixel(ICON_SIZE / 2, ICON_SIZE / 2)
    }

    private fun Resources.drawableNameFor(component: String): String {
        val parser = getXml(getIdentifier("appfilter", "xml", PACK))
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG || parser.name != "item") continue
            if (parser.getAttributeValue(null, "component") == component) {
                return parser.getAttributeValue(null, "drawable")
            }
        }
        error("Kein Eintrag für $component")
    }

    private fun png(color: Int): ByteArray = ByteArrayOutputStream().use { output ->
        createBitmap(ICON_SIZE, ICON_SIZE).apply { eraseColor(color) }.compress(Bitmap.CompressFormat.PNG, 100, output)
        output.toByteArray()
    }

    private companion object {
        const val PACK = "app.oneos.iconpack"
        const val KEY_ALIAS = "instrumentation-test"
        const val ICON_SIZE = 96
        const val DIALOG_TIMEOUT = 20_000L
        const val INSTALL_TIMEOUT = 60_000L
    }
}
