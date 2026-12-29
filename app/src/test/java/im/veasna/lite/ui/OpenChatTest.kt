package im.veasna.lite.ui

import im.veasna.lite.data.OpenChat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which chat is on screen. */
class OpenChatTest {
    private val open = OpenChat()
    private val old = Any()
    private val new = Any()

    @Test
    fun theOldScreenOfTheSameChatDoesntCloseIt() {
        open.opened("a", old)
        // A notification opens the chat over itself.
        open.opened("a", new)
        open.closed(old)
        assertEquals("a", open.chat)
        open.closed(new)
        assertNull(open.chat)
    }

    @Test
    fun theOldScreenCanGoFirst() {
        open.opened("a", old)
        open.closed(old)
        assertNull(open.chat)
        open.opened("b", new)
        assertEquals("b", open.chat)
    }
}
