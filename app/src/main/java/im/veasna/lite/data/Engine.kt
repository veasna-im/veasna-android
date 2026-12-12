package im.veasna.lite.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import im.veasna.core.AppStatus
import im.veasna.core.Listener
import im.veasna.core.Messenger
import im.veasna.core.UiEvent
import im.veasna.core.VeasnaException
import im.veasna.lite.BuildConfig
import im.veasna.lite.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * The one engine of the app (veasna-core's `Messenger`), and the events it sends. The UI reads
 * from here and calls its methods; it holds no protocol logic of its own.
 */
class Engine(private val context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val messenger: Messenger = Messenger(
        File(context.filesDir, "account").path,
        "veasna-android/${BuildConfig.VERSION_NAME}",
        "Veasna Lite on ${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
        BuildConfig.RELAY_LIST_URLS,
    )

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 64)

    /** Every change the engine reports. Screens reload what they show for that contact. */
    val events: SharedFlow<UiEvent> = _events

    private val _status = MutableStateFlow<AppStatus?>(null)

    /** Whether there is an account and whether it is open. Null until first checked. */
    val status: StateFlow<AppStatus?> = _status

    /** The chat on screen, so its messages don't also make a notification. */
    @Volatile var openChat: String? = null

    /** The app is on screen. */
    @Volatile var foreground = false

    init {
        messenger.setListener(object : Listener {
            override fun onEvent(event: UiEvent) {
                _events.tryEmit(event)
                Notifier.onEvent(context, this@Engine, event)
            }
        })
    }

    suspend fun refreshStatus(): AppStatus = messenger.status().also { _status.value = it }

    /** Opens the account with the key kept on this phone, if there is one. */
    suspend fun openIfPossible(): AppStatus {
        val s = refreshStatus()
        if (s.account && !s.open) {
            val key = DbKey.load(context)
            if (key != null) {
                try {
                    messenger.openAccount(key)
                } finally {
                    key.fill(0)
                }
            }
        }
        return refreshStatus().also { if (it.open) updateLeaseRank() }
    }

    /**
     * The phone's rank for the account's reputation tasks (PROTOCOL §2.7.5): 3 on Wi-Fi and
     * charging, else 4, so a computer or a charging phone does them first.
     */
    suspend fun updateLeaseRank() {
        val battery = context.getSystemService(BatteryManager::class.java)
        val net = context.getSystemService(ConnectivityManager::class.java)
        val caps = net?.getNetworkCapabilities(net.activeNetwork)
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val rank: UByte = if (battery?.isCharging == true && wifi) 3u else 4u
        runCatching { messenger.setLeaseRank(rank) }
    }

    fun launch(block: suspend CoroutineScope.() -> Unit) = scope.launch(block = block)
}

/** The message of an engine error, in the plain words the engine chose. */
val Throwable.plain: String
    get() = (this as? VeasnaException)?.message ?: message ?: "Something went wrong."
