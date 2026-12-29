package app.oneos.device

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

sealed interface InstallResult {
    data object Installed : InstallResult
    data object Cancelled : InstallResult

    /** Das Gerät lässt Installationen aus dieser Quelle nicht zu, auf Galaxy-Geräten oft wegen Auto Blocker. */
    data object Blocked : InstallResult
    data object SignatureConflict : InstallResult
    data object NoSpace : InstallResult
    data class Failed(val code: Int) : InstallResult
}

/** Installiert ein APK über eine Sitzung des Systems. Die Bestätigung gibt immer der Nutzer. */
class PackInstaller(private val context: Context) {
    private val installer = context.packageManager.packageInstaller

    fun isAllowed(): Boolean = context.packageManager.canRequestPackageInstalls()

    /** [confirm] startet den Systemdialog aus einer sichtbaren Activity. */
    suspend fun install(apk: File, packageName: String, confirm: (Intent) -> Unit): InstallResult {
        val sessionId = try {
            withContext(Dispatchers.IO) { writeSession(apk, packageName) }
        } catch (_: IOException) {
            return InstallResult.NoSpace
        }
        val action = "${context.packageName}.PACK_INSTALL_$sessionId"
        val results = Channel<Intent>(Channel.UNLIMITED)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                results.trySend(intent)
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        try {
            installer.openSession(sessionId).use { it.commit(statusSender(action, sessionId)) }
            for (intent in results) {
                val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    intent.confirmation()?.let(confirm)
                } else {
                    return result(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty())
                }
            }
            return InstallResult.Failed(PackageInstaller.STATUS_FAILURE)
        } finally {
            context.unregisterReceiver(receiver)
        }
    }

    private fun writeSession(apk: File, packageName: String): Int {
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(packageName)
            setSize(apk.length())
        }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("pack.apk", 0, apk.length()).use { output ->
                    apk.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
            }
        } catch (error: IOException) {
            installer.abandonSession(sessionId)
            throw error
        }
        return sessionId
    }

    private fun statusSender(action: String, sessionId: Int) = PendingIntent.getBroadcast(
        context,
        sessionId,
        Intent(action).setPackage(context.packageName),
        // Das System trägt Status und Bestätigungsdialog in den Intent ein.
        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    ).intentSender

    @Suppress("DEPRECATION")
    private fun Intent.confirmation(): Intent? = getParcelableExtra(Intent.EXTRA_INTENT)

    private fun result(status: Int, message: String): InstallResult = when (status) {
        PackageInstaller.STATUS_SUCCESS -> InstallResult.Installed
        PackageInstaller.STATUS_FAILURE_ABORTED -> InstallResult.Cancelled
        PackageInstaller.STATUS_FAILURE_BLOCKED -> InstallResult.Blocked
        PackageInstaller.STATUS_FAILURE_CONFLICT -> InstallResult.SignatureConflict
        PackageInstaller.STATUS_FAILURE_STORAGE -> InstallResult.NoSpace
        else ->
            if ("UPDATE_INCOMPATIBLE" in message) InstallResult.SignatureConflict else InstallResult.Failed(status)
    }
}
