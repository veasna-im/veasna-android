package im.veasna.lite.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import im.veasna.core.MessagePageView
import im.veasna.core.MessageView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The messages of the chat on screen, a part at a time. The app holds the messages around what the
 * person looks at and asks for the part around it again when they come near either end, or when
 * something changed. So a long chat stays small, and what the engine gives is always one piece: no
 * message is there twice, none is left out. For the main thread.
 *
 * [load] takes the message to read around (null: the newest) and how many older and newer ones; it
 * gives null when that message isn't on this device.
 */
class ChatPages(private val load: suspend (at: Long?, before: UInt, after: UInt) -> MessagePageView?) {
    /** What became of a request: GONE when the message isn't on this device. */
    enum class Asked { HERE, GONE, FAILED }

    var page by mutableStateOf<MessagePageView?>(null)
        private set

    /** The last request didn't work. */
    var failed by mutableStateOf(false)
        private set

    private val turn = Mutex()

    /** The message the page is around. */
    private var around: Long? = null

    /** Reads the part in view again. [place]: the message in the middle of the screen; null while the newest is in view. */
    suspend fun refresh(place: () -> Long?): Asked = turn.withLock {
        val end = ask(place()) {}
        if (end == Asked.GONE) ask(null) {} else end
    }

    /** Goes to the part around a message. [there] runs together with the new page, before anything else is read. */
    suspend fun goTo(id: Long, there: () -> Unit): Asked = turn.withLock { ask(id, there) }

    /** The list moved: loads more when an end is near. After a failure the person decides. */
    suspend fun moved(inView: List<Long>, place: () -> Long?) {
        val p = page ?: return
        if (!failed && nearEnd(p, inView) && place() != around) refresh(place)
    }

    private suspend fun ask(at: Long?, there: () -> Unit): Asked {
        val got = try {
            if (at == null) load(null, NEWEST, 0u) else load(at, AROUND, AROUND)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
            return Asked.FAILED
        }
        if (got == null) return Asked.GONE
        around = at
        failed = false
        page = got
        there()
        return Asked.HERE
    }

    companion object {
        /**
         * Messages on either side of the one in view. The list finds the message at its top again only
         * when it moved by about a hundred rows or less, so not more than this.
         */
        const val AROUND = 100u

        /** Messages shown when the newest is in view. */
        const val NEWEST = 200u
    }
}

/** Asks for more when fewer than this many rows are left. */
private const val ROWS_LEFT = 40

/** The rows of a page: an album shows once, at its first item (PROTOCOL §5.2). */
fun rowsOf(page: MessagePageView?): List<MessageView> =
    page?.messages.orEmpty().filter { it.albumId == 0L || it.albumId == it.id }

/** Whether an end with more behind it is near the messages [inView], given from the top. */
fun nearEnd(page: MessagePageView, inView: List<Long>): Boolean {
    val rows = rowsOf(page)
    val first = rows.indexOfFirst { it.id == inView.firstOrNull() }
    val last = rows.indexOfLast { it.id == inView.lastOrNull() }
    if (first < 0 || last < 0) return false
    return (page.moreBefore && first < ROWS_LEFT) || (page.moreAfter && rows.size - 1 - last < ROWS_LEFT)
}

/** The message a reply answers, also when it isn't among those shown. */
fun answered(page: MessagePageView?, id: Long?): MessageView? {
    if (id == null || page == null) return null
    return page.messages.firstOrNull { it.id == id } ?: page.quoted.firstOrNull { it.id == id }
}

/** Whether the lower end of a row is on the screen: then it has been shown, however tall it is. */
fun endInView(offset: Int, size: Int, top: Int, bottom: Int): Boolean = offset + size in (top + 1)..bottom

/** The newest message of the chat, when the last row of the page is shown to its end; else null. */
fun newestShown(page: MessagePageView, lastRowShown: Boolean): Long? =
    if (lastRowShown && !page.moreAfter) page.messages.lastOrNull()?.id else null
