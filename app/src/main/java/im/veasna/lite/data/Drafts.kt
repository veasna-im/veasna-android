package im.veasna.lite.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

/**
 * Text typed in a chat but not sent. The engine keeps it in the account's encrypted database, on
 * this phone only; it never goes to the account's other devices and goes with the account.
 */
class Drafts(
    private val scope: CoroutineScope,
    private val read: suspend (String) -> String,
    private val write: suspend (String, String) -> Unit,
) {
    /** What the app knows, by chat. A chat that isn't here hasn't been read yet. */
    private val known = ConcurrentHashMap<String, String>()
    private val unsaved: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val saving = Mutex()
    private var timer: Job? = null

    /** What was typed in this chat, as far as the app knows. */
    fun now(chat: String): String = known[chat].orEmpty()

    /** The same, read from the engine the first time. What was typed meanwhile wins. */
    suspend fun load(chat: String): String {
        if (!known.containsKey(chat)) runCatching { read(chat) }.onSuccess { known.putIfAbsent(chat, it) }
        return now(chat)
    }

    /** Keeps what is in the message box now. An empty box says nothing before the text was read. */
    fun keep(chat: String, text: String) {
        val t = if (text.isBlank()) "" else text
        val was = known[chat]
        if (was == t || (was == null && t.isEmpty())) return
        known[chat] = t
        unsaved.add(chat)
        timer?.cancel()
        timer = scope.launch { delay(WRITE_AFTER_MS); scope.launch { save() } }
    }

    /** Writes what isn't written yet. */
    suspend fun save() = saving.withLock {
        for (chat in unsaved.toList()) {
            unsaved.remove(chat)
            // If the account is closed, the text is still in memory.
            runCatching { write(chat, now(chat)) }
        }
    }

    /** The account was erased from this phone. */
    fun forget() {
        timer?.cancel()
        unsaved.clear()
        known.clear()
    }

    private companion object {
        const val WRITE_AFTER_MS = 400L
    }
}
