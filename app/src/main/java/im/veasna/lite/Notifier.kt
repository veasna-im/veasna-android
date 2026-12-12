package im.veasna.lite

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import im.veasna.core.UiEvent
import im.veasna.lite.data.Engine

/** Notifications for new messages and contact requests. The text is left out unless allowed. */
object Notifier {
    const val MESSAGES = "messages"
    const val CONNECTION = "connection"

    fun channels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "New messages and contact requests"
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CONNECTION, "Staying connected", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Shown while Veasna Lite stays reachable in the background"
                setShowBadge(false)
            },
        )
    }

    private fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun openChatIntent(context: Context, contactHex: String): PendingIntent {
        val i = Intent(context, MainActivity::class.java)
            .setAction(MainActivity.OPEN_CHAT)
            .putExtra(MainActivity.CONTACT, contactHex)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            contactHex.hashCode(),
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun onEvent(context: Context, engine: Engine, event: UiEvent) {
        if (!allowed(context)) return
        val settings = engine.messenger.getSettings()
        if (!settings.notify) return
        when (event.kind) {
            "message" -> {
                if (engine.foreground && engine.openChat == event.contactHex) return
                engine.launch {
                    val alert = engine.messenger.alertFor(event.contactHex, event.id, settings.notifyText) ?: return@launch
                    post(context, event.contactHex, alert.title, alert.body)
                }
            }
            "request" -> {
                val who = event.name.ifBlank { "Someone" }
                post(context, event.contactHex, "Contact request", "$who wants to chat with you.")
            }
            "drop_offer" -> {
                if (engine.foreground) return
                val from = event.name.ifBlank { "A contact's device" }
                post(context, DROP_TAG, "Files for you", "$from wants to send you files. Open Veasna Lite within a minute to take them.", openDropIntent(context))
            }
        }
    }

    private const val DROP_TAG = "quick-drop"

    private fun openDropIntent(context: Context): PendingIntent {
        val i = Intent(context, MainActivity::class.java)
            .setAction(MainActivity.OPEN_DROP)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, DROP_TAG.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    @Suppress("MissingPermission")
    private fun post(context: Context, contactHex: String, title: String, body: String, open: PendingIntent? = null) {
        if (!allowed(context)) return
        val n = NotificationCompat.Builder(context, MESSAGES)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open ?: openChatIntent(context, contactHex))
            .build()
        NotificationManagerCompat.from(context).notify(contactHex.hashCode(), n)
    }

    fun clearDrop(context: Context) {
        NotificationManagerCompat.from(context).cancel(DROP_TAG.hashCode())
    }

    fun clear(context: Context, contactHex: String) {
        NotificationManagerCompat.from(context).cancel(contactHex.hashCode())
    }
}
