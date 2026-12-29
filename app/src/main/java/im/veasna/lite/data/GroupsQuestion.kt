package im.veasna.lite.data

import im.veasna.core.DeviceView
import im.veasna.core.WaitingDeviceView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What [GroupsQuestion] needs from the engine and from this phone's memory. */
interface OwnDevices {
    suspend fun all(): List<DeviceView>
    suspend fun waiting(): List<WaitingDeviceView>
    suspend fun groupsWait(): Boolean
    suspend fun approve(ids: List<String>)
    suspend fun notNow(ids: List<String>)

    /** The person looked through the account's devices once, or never has to. */
    var checked: Boolean
}

/** What the chat list shows about the account's devices. */
data class DeviceNews(
    /** The devices to ask about now, all in one question. Empty: no question. */
    val asking: List<DeviceView> = emptyList(),
    /** The account's devices, to look through once after the update. Empty: nothing to show. */
    val toCheck: List<DeviceView> = emptyList(),
    /** The older group messages of this phone wait for a tap on another device. */
    val groupsWait: Boolean = false,
)

/**
 * The question about own devices that wait for older group messages (PROTOCOL §7.2.3), and the one
 * time the devices of the account are shown after the update. The engine decides when to ask
 * (`groups_ask`) and remembers whom it asked about, so the question is one, comes back after a
 * restart or a lost event, and goes away when it was answered here or on another device.
 */
class GroupsQuestion(private val own: OwnDevices) {
    private val _news = MutableStateFlow(DeviceNews())
    val news: StateFlow<DeviceNews> = _news

    private val turn = Mutex()
    private var checking = false
    private var started = false

    /** There is no account on this phone: one that comes now has nothing to look through. */
    fun noAccount() {
        own.checked = true
    }

    /** An account that was on this phone already is open. Does its work once. */
    suspend fun start() = turn.withLock {
        if (started) return@withLock
        checking = !own.checked
        read()
        started = true
    }

    /** One of [KINDS] came. */
    suspend fun changed() = turn.withLock { read() }

    suspend fun approve(ids: List<String>) = turn.withLock {
        own.approve(ids)
        read()
    }

    suspend fun notNow(ids: List<String>) = turn.withLock {
        own.notNow(ids)
        read()
    }

    /** The person looked through the devices: never again on this phone. */
    suspend fun checked() = turn.withLock {
        checking = false
        own.checked = true
        _news.value = _news.value.copy(toCheck = emptyList())
    }

    /** The account was erased from this phone. */
    suspend fun forget() = turn.withLock {
        checking = false
        started = false
        own.checked = true
        _news.value = DeviceNews()
    }

    private suspend fun read() {
        val all = own.all()
        // Whom the question is about: the engine asked, and there is no answer yet.
        val open = own.waiting().filter { it.asked && !it.notNow }.map { it.id }.toSet()
        // With no other device there is nothing to look through, now or later.
        if (checking && all.all { it.thisDevice }) {
            checking = false
            own.checked = true
        }
        _news.value = DeviceNews(
            asking = all.filter { !it.thisDevice && it.id in open },
            toCheck = if (checking) all else emptyList(),
            groupsWait = own.groupsWait(),
        )
    }

    companion object {
        /** The changes that can matter here. */
        val KINDS = setOf("groups_ask", "groups_answered", "groups_wait", "devices", "refresh")
    }
}
