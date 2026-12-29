package im.veasna.lite.data

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import im.veasna.core.AppStatus
import im.veasna.core.Listener
import im.veasna.core.Messenger
import im.veasna.core.UiEvent
import im.veasna.core.VeasnaException
import im.veasna.lite.BuildConfig
import im.veasna.lite.ConnectionService
import im.veasna.lite.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap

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
    val openChat = OpenChat()

    /** Text typed in a chat but not sent, by chat. */
    val drafts = Drafts(scope, { messenger.draft(it) }, { chat, text -> messenger.setDraft(chat, text) })

    /** Own devices that wait for older group messages (PROTOCOL §7.2.3). */
    val groupsQuestion = GroupsQuestion(object : OwnDevices {
        private val prefs = context.getSharedPreferences("devices", Context.MODE_PRIVATE)

        override suspend fun all() = messenger.ownDevices()
        override suspend fun waiting() = messenger.devicesWaitingForGroups()
        override suspend fun groupsWait() = messenger.groupsWait()
        override suspend fun approve(ids: List<String>) = messenger.approveDevicesForGroups(ids)
        override suspend fun notNow(ids: List<String>) = messenger.devicesNotNow(ids)
        override var checked: Boolean
            get() = prefs.getBoolean("checked", false)
            set(value) = prefs.edit { putBoolean("checked", value) }
    })

    /** The question before the first writing in a group from a device not known here (PROTOCOL §7.2.4). */
    val groupAnswers = object : GroupAnswers {
        override suspend fun question(group: String) = messenger.groupQuestion(group)
        override suspend fun answer(device: String, yes: Boolean) = messenger.answerGroupDevice(device, yes)
    }

    /** The app is on screen. */
    @Volatile var foreground = false

    /** Quick Drop: bytes moved so far, per drop that is running. */
    val dropProgress = MutableStateFlow<Map<String, Long>>(emptyMap())

    /** Quick Drop: the names moved to Downloads, per drop taken. */
    val dropPublished = MutableStateFlow<Map<String, List<String>>>(emptyMap())

    /** Quick Drop: the cache copies of each drop being sent, removed when it ends. */
    val dropStaged = ConcurrentHashMap<String, File>()

    init {
        Drops.clearOutbox(context)
        messenger.setListener(object : Listener {
            override fun onEvent(event: UiEvent) {
                onDrop(event)
                _events.tryEmit(event)
                if (event.kind == "removed") onRemoved()
                if (event.kind in GroupsQuestion.KINDS) launch { runCatching { groupsQuestion.changed() } }
                Notifier.onEvent(context, this@Engine, event)
            }
        })
    }

    /** Another device removed this phone (PROTOCOL §4.7.1): show it, and stop running in the back. */
    private fun onRemoved() {
        context.stopService(Intent(context, ConnectionService::class.java))
        launch { refreshStatus() }
    }

    private fun onDrop(event: UiEvent) {
        when (event.kind) {
            "drop_progress" -> dropProgress.update { it + (event.note to event.id) }
            "drop_done" -> {
                val id = event.note
                dropProgress.update { it - id }
                dropStaged.remove(id)?.deleteRecursively()
                launch {
                    val d = messenger.drops().find { it.id == id } ?: return@launch
                    val names = runCatching { Drops.publish(context, d) }.getOrDefault(emptyList())
                    if (names.isNotEmpty()) {
                        dropPublished.update { it + (id to names) }
                        Notifier.dropSaved(context, this@Engine, d.deviceName)
                    }
                }
            }
        }
    }

    suspend fun refreshStatus(): AppStatus = messenger.status().also {
        if (it.open) sayPolls() else saidPolls = false
        _status.value = it
    }

    /** Said since the account was opened. */
    @Volatile private var saidPolls = false

    /** This app shows polls. Until it says so, others are told that this person can't vote yet (PROTOCOL §4.9). */
    private suspend fun sayPolls() {
        if (saidPolls) return
        try {
            messenger.setShowsPolls(true)
            saidPolls = true
        } catch (e: VeasnaException) {
            // Said again at the next look at the account.
            Log.w("Veasna", "polls: ${e.message}")
        }
    }

    /** Opens the account with the key kept on this phone, if there is one. */
    suspend fun openIfPossible(): AppStatus {
        val s = refreshStatus()
        if (!s.account) groupsQuestion.noAccount()
        if (s.account && !s.open) {
            val key = DbKey.load(context)
            if (key != null) {
                try {
                    messenger.openAccount(key)
                } catch (e: VeasnaException) {
                    // Removed from the account by another device: that has its own screen.
                    if (!refreshStatus().removed) throw e
                    onRemoved()
                } finally {
                    key.fill(0)
                }
            }
        }
        return refreshStatus().also {
            if (it.open) {
                updateLeaseRank()
                launch { runCatching { groupsQuestion.start() } }
            }
        }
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
