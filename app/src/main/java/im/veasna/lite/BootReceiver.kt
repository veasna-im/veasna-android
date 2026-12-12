package im.veasna.lite

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Starts staying connected after the phone restarts, if the person wants that. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) ConnectionService.start(context)
    }
}
