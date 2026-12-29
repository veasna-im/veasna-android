package im.veasna.lite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When a chat stays at its newest message. */
class StayAtEndTest {
    private val end = StayAtEnd(near = 40)
    private var here = true

    /** The list says something new. [top]: what is above the screen. Gives whether it goes back to the end. */
    private fun list(top: Int, below: Int, scrolling: Boolean = false, up: Boolean = false): Boolean {
        here = end.here(here, below, scrolling, up, top)
        return end.back(here, below, scrolling)
    }

    @Test
    fun opensAtTheVeryEndAndStaysWhileRowsGrow() {
        assertTrue(list(0, Int.MAX_VALUE))
        assertFalse(list(900, 0))
        // A picture gets its real height, a little at first.
        assertTrue(list(900, 12))
        assertFalse(list(912, 0))
        assertTrue(list(912, 600))
        assertFalse(list(1512, 0))
        // A new message below the screen.
        assertTrue(list(1512, Int.MAX_VALUE))
        assertFalse(list(1600, 0))
        assertTrue(list(1600, Int.MAX_VALUE))
        assertTrue(here)
    }

    @Test
    fun fewMessagesStayAtTheTop() {
        assertFalse(list(0, -500))
        assertFalse(list(0, -300))
        assertTrue(here)
    }

    @Test
    fun readingOlderOnesStays() {
        list(900, 0)
        assertFalse(list(600, 300, scrolling = true, up = true))
        assertFalse(here)
        assertFalse(list(600, 300, up = true))
        assertFalse(list(600, Int.MAX_VALUE, up = true))
        assertFalse(here)
        // Back at the end by hand: it stays there again.
        assertFalse(list(900, 0, scrolling = true))
        assertTrue(here)
        assertTrue(list(900, 200))
    }

    @Test
    fun aSmallMoveIsLeftAlone() {
        list(900, 0)
        assertFalse(list(880, 20, scrolling = true, up = true))
        assertFalse(list(880, 20, up = true))
        assertTrue(list(880, 120, up = true))
    }

    @Test
    fun whatGrowsUnderARestingFingerIsntLeaving() {
        list(900, 0)
        list(880, 20, scrolling = true, up = true)
        // A picture above the end, then a new message.
        assertFalse(list(880, 320, scrolling = true, up = true))
        assertFalse(list(880, Int.MAX_VALUE, scrolling = true, up = true))
        assertTrue(here)
        assertTrue(list(880, Int.MAX_VALUE, up = true))
    }

    @Test
    fun whatGrowsWhileScrollingDownIsCaughtUpAfterwards() {
        list(900, 0)
        assertFalse(list(910, 300, scrolling = true))
        assertTrue(here)
        assertTrue(list(910, 300))
    }

    @Test
    fun asksOnceWhenTheListCantGetThere() {
        val asked = List(3) { list(0, Int.MAX_VALUE) }
        assertEquals(listOf(true, false, false), asked)
    }
}
