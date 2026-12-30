package app.oneos.settings

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.oneos.data.GraphOwner
import app.oneos.data.SignInState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import app.oneos.design.R as DesignR

/**
 * Hält die Anmeldung wach, während der Nutzer im Browser ist. Android friert Apps im Hintergrund sonst ein,
 * und die Bestätigung käme nie an. Die Benachrichtigung zeigt den Code, damit er dort zur Hand ist.
 */
class SignInService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(CHANNEL, getString(R.string.sign_in_channel), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val signIn = (application as GraphOwner).graph.chatGpt
        show(signIn.state.value)
        scope.launch {
            signIn.state.collect { state ->
                if (state is SignInState.Preparing || state is SignInState.Waiting) show(state) else stopSelf()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_NOT_STICKY

    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun show(state: SignInState) =
        ServiceCompat.startForeground(this, NOTIFICATION, notification(state), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

    private fun notification(state: SignInState): Notification {
        val text = if (state is SignInState.Waiting) getString(R.string.sign_in_notification_code, state.code) else getString(R.string.chatgpt_preparing)
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(DesignR.drawable.ic_notification)
            .setContentTitle(getString(R.string.sign_in_notification))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
    }

    companion object {
        private const val CHANNEL = "sign-in"
        private const val NOTIFICATION = 3

        fun start(context: Context) = context.startForegroundService(Intent(context, SignInService::class.java))
    }
}
