package im.veasna.lite

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit

/**
 * Keeps the app running in the background so contacts can reach this phone directly. Veasna Lite
 * uses no push service: without this, messages arrive when the app is next opened (they wait in
 * the offline-message relay meanwhile). It can be turned off in Settings.
 */
class ConnectionService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = NotificationCompat.Builder(this, Notifier.CONNECTION)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("Veasna Lite is connected")
            .setContentText("New messages arrive while the app is closed.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(
                android.app.PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    android.app.PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0
        ServiceCompat.startForeground(this, 1, n, type)
        val engine = (application as VeasnaApp).engine
        engine.launch { engine.openIfPossible() }
        return START_STICKY
    }

    companion object {
        private const val PREFS = "app"
        private const val KEY = "stay_connected"

        fun wanted(context: Context): Boolean =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)

        fun setWanted(context: Context, on: Boolean) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY, on) }
            if (on) start(context) else context.stopService(Intent(context, ConnectionService::class.java))
        }

        fun start(context: Context) {
            if (!wanted(context)) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, ConnectionService::class.java))
            } catch (_: Exception) {
                // Android may refuse a start from the background; the app starts it when opened.
            }
        }
    }
}
