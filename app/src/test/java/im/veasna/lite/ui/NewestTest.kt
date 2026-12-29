package im.veasna.lite.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When a chat goes to its newest message, and when it stays at its end. */
class NewestTest {
    private val end = StayAtEnd(near = 40)

    private fun rest(below: Int) = end.moved(below, scrolling = false, up = false)
    private fun older(below: Int) = end.moved(below, scrolling = true, up = true)
    private fun newer(below: Int) = end.moved(below, scrolling = true, up = false)

    @Test
    fun aChatOpensAtTheNewest() = assertTrue(goToNewest(null, 9, false))

    @Test
    fun anotherPersonsMessageAloneMovesNothing() = assertFalse(goToNewest(8, 9, false))

    @Test
    fun yourOwnMessageShows() = assertTrue(goToNewest(8, 9, true))

    @Test
    fun aChangeAboveMovesNothing() = assertFalse(goToNewest(9, 9, true))

    @Test
    fun rowsThatGrowKeepItAtTheEnd() {
        assertTrue(rest(Int.MAX_VALUE))
        assertFalse(rest(0))
        // A picture gets its real height, a little at first.
        assertTrue(rest(12))
        assertFalse(rest(0))
        assertTrue(rest(600))
        assertFalse(rest(0))
        // A new message below the screen.
        assertTrue(rest(Int.MAX_VALUE))
    }

    @Test
    fun fewMessagesStayAtTheTop() {
        assertFalse(rest(-500))
        assertFalse(rest(-300))
    }

    @Test
    fun readingOlderOnesStays() {
        rest(0)
        assertFalse(older(300))
        assertFalse(end.moved(300, scrolling = false, up = true))
        assertFalse(end.moved(Int.MAX_VALUE, scrolling = false, up = true))
        // Back at the end by hand: it follows again.
        assertFalse(newer(0))
        assertTrue(rest(200))
    }

    @Test
    fun aSmallMoveIsLeftAlone() {
        rest(0)
        assertFalse(older(20))
        assertFalse(end.moved(20, scrolling = false, up = true))
        assertTrue(end.moved(120, scrolling = false, up = true))
    }

    @Test
    fun whatGrowsUnderTheFingerIsCaughtUpAfterwards() {
        assertFalse(newer(0))
        assertFalse(newer(300))
        assertTrue(rest(300))
    }
}
