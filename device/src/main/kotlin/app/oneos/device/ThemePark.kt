package app.oneos.device

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** Wege zu Samsungs Theme Park, in dem das Pack ausgewählt wird. */
class ThemePark(private val context: Context) {
    enum class Availability { INSTALLED, GOOD_LOCK_ONLY, MISSING }

    fun availability(): Availability = when {
        launchIntent(THEME_PARK) != null -> Availability.INSTALLED
        launchIntent(GOOD_LOCK) != null -> Availability.GOOD_LOCK_ONLY
        else -> Availability.MISSING
    }

    /** Öffnet Theme Park, sonst Good Lock. Liefert `false`, wenn beides fehlt. */
    fun open(): Boolean {
        val intent = launchIntent(THEME_PARK) ?: launchIntent(GOOD_LOCK) ?: return false
        return start(intent)
    }

    /** Öffnet die Seite von Good Lock im Galaxy Store, ersatzweise im Browser. */
    fun openStore(): Boolean =
        start(Intent(Intent.ACTION_VIEW, "samsungapps://ProductDetail/$GOOD_LOCK".toUri())) ||
            start(Intent(Intent.ACTION_VIEW, "https://galaxystore.samsung.com/detail/$GOOD_LOCK".toUri()))

    /** Good-Lock-Module haben nicht immer einen Eintrag im Launcher, aber eine Hauptansicht. */
    private fun launchIntent(packageName: String): Intent? {
        val packageManager = context.packageManager
        packageManager.getLaunchIntentForPackage(packageName)?.let { return it }
        val main = Intent(Intent.ACTION_MAIN).setPackage(packageName)
        val activity = packageManager.queryIntentActivities(main, 0).firstOrNull { it.activityInfo.exported } ?: return null
        return Intent(main).setClassName(packageName, activity.activityInfo.name)
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private companion object {
        const val THEME_PARK = "com.samsung.android.themedesigner"
        const val GOOD_LOCK = "com.samsung.android.goodlock"
    }
}
