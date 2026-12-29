package im.veasna.lite.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** How a found message is shown. */
class SearchTest {
    @Test
    fun namesTheWriterInAGroup() {
        assertEquals("Dara: See you", foundLine(group = true, sender = "Dara", outgoing = false, words = "See you"))
        assertEquals("Someone: See you", foundLine(group = true, sender = "", outgoing = false, words = "See you"))
    }

    @Test
    fun yourOwnAndOneToOneStayAsTheyAre() {
        assertEquals("You: See you", foundLine(group = true, sender = "", outgoing = true, words = "You: See you"))
        assertEquals("See you", foundLine(group = false, sender = "", outgoing = false, words = "See you"))
    }
}
