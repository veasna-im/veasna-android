package im.veasna.lite.ui

import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import im.veasna.core.MessagePageView
import im.veasna.lite.data.ChatPages
import im.veasna.lite.data.Engine
import im.veasna.lite.data.endInView
import im.veasna.lite.data.newestShown
import im.veasna.lite.data.rowsOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** The line above the messages is always there, so a message's row is one further down. */
private const val ROWS_ABOVE = 1

/** The line below the messages is always there too. */
private const val ROWS_BELOW = 1

/** How long to wait until the list shows the message to go to. */
private const val MOST_WAIT_MS = 5_000L

/**
 * The way to a message's row. A new page is known before the list has its rows, and until then the list
 * cuts the place to what it has, or stays with a row it had before. So this waits for the rows, and goes
 * again until the message is on the screen.
 */
internal class WayToRow {
    enum class Step { WAIT, GO, THERE }

    private var tries = 0

    /**
     * What to do after each drawing of the list. [rows]: the messages' rows in the page. [drawn]: all rows
     * the list has. [height]: of the visible part. [inView]: the message's row is on the screen.
     */
    fun next(rows: Int, drawn: Int, height: Int, inView: Boolean): Step = when {
        drawn != ROWS_ABOVE + rows + ROWS_BELOW || height <= 0 -> Step.WAIT
        // One that was in view before still moves to its place. Not for ever, whatever the list does.
        tries > 0 && (inView || tries >= MOST_TRIES) -> Step.THERE
        else -> {
            tries++
            Step.GO
        }
    }

    companion object {
        const val MOST_TRIES = 20
    }
}

/**
 * Whether the chat stays at its end. Only the person's own scrolling to older messages leaves it.
 * [near]: this close still counts as the end, in pixels.
 */
internal class StayAtEnd(private val near: Int) {
    private var was = 0
    private var top: Any? = null
    private var asked: Pair<Int, Any?>? = null

    /**
     * Whether the chat is at its end now, when it was [before]. [below]: what is under the visible part,
     * in pixels. [up]: the last scrolling went to older messages. [top]: the row at the top and its
     * place. While that stays the same nobody scrolled, also under a finger that rests on the list.
     */
    fun here(before: Boolean, below: Int, scrolling: Boolean, up: Boolean, top: Any?): Boolean {
        val moved = top != this.top
        this.top = top
        return below <= near || (before && !(scrolling && up && moved))
    }

    /** Whether to go back to the end: something grew. A small move by hand isn't pulled back. */
    fun back(here: Boolean, below: Int, scrolling: Boolean): Boolean {
        // Not again from the very same place: a list that can't get to its end would never rest.
        val back = here && !scrolling && below > 0 && (below > near || below > was) && asked != below to top
        if (back) asked = below to top else if (below <= 0) asked = null
        was = below
        return back
    }
}

/** Where the person is in a chat, and the messages around that place. [start]: the message it opens at; null: the newest. [near]: see [StayAtEnd]. */
@Stable
class ChatPlace(val pages: ChatPages, val list: LazyListState, near: Int, private val start: Long? = null) {
    private val end = StayAtEnd(near)

    /** The chat is at its newest message and stays there, also when new ones come. */
    var following by mutableStateOf(start == null)
        private set

    /** The newest message, while it is shown to its lower end: so far the person has read. */
    var seen by mutableStateOf<Long?>(null)
        private set

    /** The message to go to once it is drawn. */
    var target by mutableStateOf<Long?>(null)
        private set

    /** The message that is highlighted for a moment. */
    var flash by mutableStateOf<Long?>(null)
        private set

    private fun inView(): List<Long> = list.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? Long }

    private fun place(): Long? = target ?: if (following) null else inView().let { it.getOrNull(it.size / 2) }

    /** Loads the messages for the first time. Gives what to tell the person, if anything. */
    suspend fun open(): String? {
        val said = start?.let { goTo(it) }
        if (pages.page == null) {
            // Nothing to open there: at the newest.
            following = true
            refresh()
        }
        return said
    }

    /** Reads the messages again after a change. */
    suspend fun refresh(): ChatPages.Asked {
        val before = pages.page
        val end = pages.refresh(::place)
        stayAtRow(before)
        return end
    }

    /** The list moved, by the person or by itself. */
    suspend fun moved() {
        val page = pages.page ?: return
        if (target != null) return
        val inView = inView()
        val last = rowsOf(page).lastOrNull()?.id
        val info = list.layoutInfo
        val lastRow = info.visibleItemsInfo.firstOrNull { it.key == last }
        seen = newestShown(page, lastRow != null && endInView(lastRow.offset, lastRow.size, info.viewportStartOffset, info.viewportEndOffset))
        val top = info.visibleItemsInfo.firstOrNull() ?: return
        val scrolling = list.isScrollInProgress
        val below = if (lastRow == null || page.moreAfter) Int.MAX_VALUE else lastRow.offset + lastRow.size - (info.viewportEndOffset - info.afterContentPadding)
        following = end.here(following, below, scrolling, list.lastScrolledBackward, top.key to top.offset)
        if (!page.moreAfter && end.back(following, below, scrolling)) toEnd()
        pages.moved(inView, ::place)
        stayAtRow(page)
    }

    /**
     * The list finds the message at its top again by itself. When the line above the messages is at the
     * top, it would stay with that line, and the messages would move away.
     */
    private fun stayAtRow(before: MessagePageView?) {
        if (pages.page === before || following || target != null) return
        if (list.layoutInfo.visibleItemsInfo.firstOrNull()?.key is Long) return
        val first = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key is Long } ?: return
        val row = rowsOf(pages.page).indexOfFirst { it.id == first.key }
        if (row >= 0) list.requestScrollToItem(row + ROWS_ABOVE, -first.offset)
    }

    /** Goes to a quoted message, with the messages around it when it isn't loaded. Gives what to tell the person, if anything. */
    suspend fun goTo(id: Long): String? {
        val there = {
            following = false
            target = id
        }
        if (pages.page?.messages?.any { it.id == id } == true) {
            there()
            return null
        }
        return when (pages.goTo(id, there)) {
            ChatPages.Asked.HERE -> null
            ChatPages.Asked.GONE -> "That message isn't on this device any more."
            ChatPages.Asked.FAILED -> "Couldn't load that message. Try again."
        }
    }

    /** Back to the newest message, by the button or because the person sent one. Gives what to tell the person, if anything. */
    suspend fun toNewest(): String? {
        list.stopScroll()
        target = null
        following = true
        if (pages.page?.moreAfter != true) {
            toEnd()
            return null
        }
        if (refresh() != ChatPages.Asked.FAILED) return null
        following = false
        return "Couldn't load newer messages. Try again."
    }

    /** To the lower end of the last message that is loaded, however tall it is: the list stops at its end by itself. */
    fun toEnd() {
        val rows = rowsOf(pages.page).size
        if (rows > 0) list.requestScrollToItem(rows - 1 + ROWS_ABOVE, 1_000_000)
    }

    /** Shows the message to go to, a third down the screen, and highlights it. */
    suspend fun showTarget() {
        val id = target ?: return
        val way = WayToRow()
        // Each drawing of the list, until the message is there or isn't in the chat any more. Not for
        // ever: while there is a target the chat doesn't load more or follow the person.
        withTimeoutOrNull(MOST_WAIT_MS) {
            snapshotFlow { pages.page to list.layoutInfo }.first { (page, info) ->
                val row = rowOf(page, id)
                if (row < 0) return@first true
                val rows = rowsOf(page)
                val key = rows[row].id
                val height = info.viewportSize.height
                when (way.next(rows.size, info.totalItemsCount, height, info.visibleItemsInfo.any { it.key == key })) {
                    WayToRow.Step.WAIT -> false
                    WayToRow.Step.GO -> {
                        list.requestScrollToItem(row + ROWS_ABOVE, -height / 3)
                        false
                    }
                    WayToRow.Step.THERE -> {
                        flash = key
                        true
                    }
                }
            }
        }
        // Another one may have been asked for meanwhile.
        if (target == id) target = null
    }

    suspend fun endFlash() {
        if (flash == null) return
        delay(1_600)
        flash = null
    }
}

/** The row that shows a message; an album's items are all in the row of the first. */
internal fun rowOf(page: MessagePageView?, id: Long): Int {
    val m = page?.messages?.firstOrNull { it.id == id } ?: return -1
    val shownBy = if (m.albumId != 0L) m.albumId else m.id
    return rowsOf(page).indexOfFirst { it.id == shownBy }
}

/**
 * The messages of a chat, read again at every [tick] and as the person scrolls. [at]: the message the
 * chat opens at, once; coming back to it from another screen is at the newest, as always.
 */
@Composable
fun rememberChatPlace(engine: Engine, rootHex: String, tick: Int, at: Long?, onTrouble: (String) -> Unit): ChatPlace {
    var opened by rememberSaveable(rootHex) { mutableStateOf(false) }
    val list = rememberLazyListState()
    val near = with(LocalDensity.current) { 40.dp.roundToPx() }
    val place = remember(engine, rootHex) {
        ChatPlace(ChatPages { at, before, after -> engine.messenger.messagesAt(rootHex, at, before, after) }, list, near, at.takeUnless { opened })
    }
    val ticks by rememberUpdatedState(tick)
    // One read at a time; changes that come meanwhile are one more.
    LaunchedEffect(place) {
        opened = true
        place.open()?.let(onTrouble)
        snapshotFlow { ticks }.collect { place.refresh() }
    }
    LaunchedEffect(place) {
        snapshotFlow { listOf(list.layoutInfo, list.isScrollInProgress, list.lastScrolledBackward, place.target) }.collect { place.moved() }
    }
    LaunchedEffect(place, place.pages.page?.messages?.lastOrNull()?.id) {
        // Under a finger it waits: the list says when it was let go.
        if (place.following && !list.isScrollInProgress) place.toEnd()
    }
    LaunchedEffect(place, place.target) { place.showTarget() }
    LaunchedEffect(place, place.flash) { place.endFlash() }
    return place
}

/** The two ends of the messages on screen: more on the way, the start of the chat, or a way to try again. */
@Composable
fun ChatEnd(older: Boolean, page: MessagePageView?, failed: Boolean, onRetry: () -> Unit) {
    val more = if (older) page?.moreBefore == true else page?.moreAfter == true
    val which = if (older) "older" else "newer"
    when {
        failed && (if (older) page == null || more else page != null) -> Column(
            Modifier.fillMaxWidth().padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                if (page == null) "Couldn't load the messages." else "Couldn't load $which messages.",
                style = MaterialTheme.typography.bodyMedium,
                color = LocalTokens.current.text2,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            TextButton(onClick = onRetry) { Text("Try again") }
        }
        more -> EndLine("Loading $which messages…")
        older && page?.messages?.isNotEmpty() == true -> EndLine("This is the start of the chat.")
    }
}

@Composable
private fun EndLine(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = LocalTokens.current.text2,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/** Shown while the newest message isn't in view. */
@Composable
fun ToNewest(modifier: Modifier, onClick: () -> Unit) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        // This button hides its text from TalkBack, so the picture says it.
        icon = { Icon(Icons.Filled.ArrowDownward, contentDescription = "Newest messages") },
        text = { Text("Newest messages") },
        modifier = modifier,
    )
}
