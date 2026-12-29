package im.veasna.lite.ui

import im.veasna.core.MessagePageView
import im.veasna.core.MessageView
import im.veasna.lite.data.ChatPages
import im.veasna.lite.data.answered
import im.veasna.lite.data.endInView
import im.veasna.lite.data.nearEnd
import im.veasna.lite.data.newestShown
import im.veasna.lite.data.rowsOf
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reading a long chat, a part at a time. */
class ChatPagesTest {
    private var count = 1000L
    private var broken = false
    private val asked = mutableListOf<Long?>()

    /** A chat of [count] messages, as the engine gives it. */
    private val pages = ChatPages { at, before, after ->
        asked += at
        yield()
        if (broken) error("closed")
        if (at != null && at > count) return@ChatPages null
        val from = maxOf(1, (at ?: (count + 1)) - before.toLong())
        val to = if (at == null) count else minOf(count, at + after.toLong())
        page((from..to).map { message(it) }, moreBefore = from > 1, moreAfter = to < count)
    }

    private fun message(id: Long, album: Long = 0) = MessageView(
        id = id, envId = "e$id", outgoing = false, hlcMs = id, text = "m$id", replyToId = null,
        edited = false, deleted = false, delivered = true, read = false, reactions = emptyList(),
        file = null, voice = null, listened = false, senderHex = "aa", senderName = "", albumId = album,
        sticker = null, poll = null,
    )

    private fun page(
        messages: List<MessageView>,
        quoted: List<MessageView> = emptyList(),
        moreBefore: Boolean = false,
        moreAfter: Boolean = false,
    ) = MessagePageView(messages, quoted, moreBefore, moreAfter)

    private fun ends() = pages.page!!.messages.let { it.first().id to it.last().id }

    @Test
    fun goesUpToTheStartAndBackAndStaysSmall() = runBlocking {
        pages.refresh { null }
        assertEquals(801L to 1000L, ends())
        for (at in listOf(830L, 760L, 690L, 620L, 550L, 480L, 410L, 340L, 270L, 200L, 130L, 60L)) {
            pages.moved(listOf(at - 5, at, at + 5)) { at }
            assertTrue(pages.page!!.messages.any { it.id == at })
            assertTrue(pages.page!!.messages.size <= 201)
        }
        assertEquals(1L to 160L, ends())
        assertFalse(pages.page!!.moreBefore)
        pages.refresh { null }
        assertEquals(801L to 1000L, ends())
    }

    @Test
    fun staysWhereThePersonReadsWhenNewOnesCome() = runBlocking {
        pages.refresh { 500 }
        count += 50
        pages.refresh { 500 }
        assertEquals(400L to 600L, ends())
        assertTrue(pages.page!!.moreAfter)
    }

    @Test
    fun asksOncePerPlace() = runBlocking {
        pages.refresh { null }
        repeat(20) { pages.moved(listOf(815, 820, 825)) { 820 } }
        assertEquals(listOf(null, 820L), asked)
    }

    @Test
    fun goesToAMessageBeforeAnythingElseIsRead() = runBlocking {
        pages.refresh { null }
        var place: Long? = null
        val going = async { pages.goTo(300) { place = 300 } }
        yield()
        pages.refresh { place }
        assertEquals(ChatPages.Asked.HERE, going.await())
        assertEquals(200L to 400L, ends())
        assertEquals(ChatPages.Asked.GONE, pages.goTo(5000) { place = 5000 })
        assertEquals(300L, place)
        assertEquals(200L to 400L, ends())
    }

    @Test
    fun aPlaceThatIsGoneMeansTheNewest() = runBlocking {
        assertEquals(ChatPages.Asked.HERE, pages.refresh { 5000 })
        assertEquals(801L to 1000L, ends())
    }

    @Test
    fun afterAFailureThePersonDecides() = runBlocking {
        pages.refresh { null }
        broken = true
        pages.moved(listOf(820)) { 820 }
        assertTrue(pages.failed)
        assertEquals(801L to 1000L, ends())
        pages.moved(listOf(820)) { 820 }
        assertEquals(2, asked.size)
        broken = false
        pages.refresh { 820 }
        assertFalse(pages.failed)
        assertEquals(720L to 920L, ends())
    }

    @Test
    fun onlyAnEndWithMoreIsNear() {
        val all = (1L..200L).map { message(it) }
        assertTrue(nearEnd(page(all, moreBefore = true), listOf(10, 20)))
        assertFalse(nearEnd(page(all, moreBefore = true), listOf(180, 190)))
        assertTrue(nearEnd(page(all, moreAfter = true), listOf(180, 190)))
        assertFalse(nearEnd(page(all), listOf(1, 200)))
        assertFalse(nearEnd(page(all, moreBefore = true), emptyList()))
    }

    @Test
    fun aMessageIsShownOnceItsLowerEndIs() {
        // The screen goes from 0 to 1000.
        assertTrue(endInView(offset = 900, size = 100, top = 0, bottom = 1000))
        assertFalse(endInView(offset = 999, size = 100, top = 0, bottom = 1000))
        assertFalse(endInView(offset = 901, size = 100, top = 0, bottom = 1000))
        // Taller than the screen: its end is enough.
        assertFalse(endInView(offset = 0, size = 3000, top = 0, bottom = 1000))
        assertTrue(endInView(offset = -2100, size = 3000, top = 0, bottom = 1000))
        assertFalse(endInView(offset = -100, size = 100, top = 0, bottom = 1000))
    }

    @Test
    fun readsUpToTheLastItemOfTheLastRow() {
        val p = page(listOf(message(1), message(2, album = 2), message(3, album = 2)))
        assertEquals(3L, newestShown(p, lastRowShown = true))
        assertNull(newestShown(p, lastRowShown = false))
        // The last one here isn't the newest of the chat.
        assertNull(newestShown(page(p.messages, moreAfter = true), lastRowShown = true))
        assertNull(newestShown(page(emptyList()), lastRowShown = false))
    }

    @Test
    fun anAlbumIsOneRow() {
        val p = page(listOf(message(1), message(2, album = 2), message(3, album = 2), message(4)))
        assertEquals(listOf(1L, 2L, 4L), rowsOf(p).map { it.id })
        assertEquals(1, rowOf(p, 3))
        assertEquals(2, rowOf(p, 4))
        assertEquals(-1, rowOf(p, 9))
    }

    @Test
    fun findsWhatAReplyAnswersOutsideThePage() {
        val p = page(listOf(message(5)), quoted = listOf(message(1)))
        assertEquals(1L, answered(p, 1)?.id)
        assertEquals(5L, answered(p, 5)?.id)
        assertNull(answered(p, 2))
        assertNull(answered(p, null))
    }
}
