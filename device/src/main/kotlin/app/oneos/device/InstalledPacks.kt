package app.oneos.device

import android.content.Context
import android.content.pm.PackageManager
import java.security.MessageDigest

/** Verhältnis zwischen dem installierten Pack und dem Schlüssel dieser App. */
sealed interface InstalledPackState {
    data object NotInstalled : InstalledPackState

    /** Ein neuer Bau aktualisiert das installierte Pack. */
    data class Updatable(val versionCode: Long) : InstalledPackState

    /** Das Pack stammt von einem anderen Schlüssel und muss vor der Installation entfernt werden. */
    data class ForeignKey(val versionCode: Long) : InstalledPackState
}

class InstalledPacks(private val context: Context, private val keys: PackKeyStore) {
    fun state(packageName: String): InstalledPackState {
        val packageManager = context.packageManager
        val versionCode = try {
            packageManager.getPackageInfo(packageName, 0).longVersionCode
        } catch (_: PackageManager.NameNotFoundException) {
            return InstalledPackState.NotInstalled
        }
        val certificate = keys.load()?.certificate ?: return InstalledPackState.ForeignKey(versionCode)
        val digest = MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
        val sameKey = packageManager.hasSigningCertificate(packageName, digest, PackageManager.CERT_INPUT_SHA256)
        return if (sameKey) InstalledPackState.Updatable(versionCode) else InstalledPackState.ForeignKey(versionCode)
    }
}
