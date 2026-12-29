package im.veasna.lite.ui

import im.veasna.lite.data.Drafts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** Typed text per chat, kept by the engine. */
class DraftsTest {
    private val kept = mutableMapOf<String, String>()
    private fun drafts() = Drafts(
        CoroutineScope(Dispatchers.Default),
        read = { kept[it].orEmpty() },
        write = { chat, text -> if (text.isEmpty()) kept.remove(chat) else kept[chat] = text },
    )

    @Test
    fun isThereAfterARestart() = runBlocking {
        val before = drafts()
        before.keep("a", "for A")
        before.keep("b", "gone")
        before.keep("b", " ")
        before.save()
        assertEquals(mapOf("a" to "for A"), kept)
        assertEquals("for A", drafts().load("a"))
    }

    @Test
    fun anEmptyBoxRemovesNothingBeforeTheTextIsRead() = runBlocking {
        kept["a"] = "old"
        val d = drafts()
        d.keep("a", "")
        d.save()
        assertEquals("old", d.load("a"))
    }
}
