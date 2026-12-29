package im.veasna.lite.ui

import im.veasna.lite.ui.WayToRow.Step
import org.junit.Assert.assertEquals
import org.junit.Test

/** Going to a message, also when the list doesn't have it yet. */
class WayToRowTest {
    private val way = WayToRow()

    /** A chat of 131 messages. [drawn]: the rows the list has, with the lines above and below. */
    private fun drawing(drawn: Int, inView: Boolean = false, height: Int = 2000) = way.next(131, drawn, height, inView)

    @Test
    fun waitsForTheFirstDrawing() {
        assertEquals(Step.WAIT, drawing(0, height = 0))
        // Only the lines above and below the messages.
        repeat(50) { assertEquals(Step.WAIT, drawing(2)) }
        assertEquals(Step.WAIT, drawing(133, height = 0))
        assertEquals(Step.GO, drawing(133))
        assertEquals(Step.THERE, drawing(133, inView = true))
    }

    @Test
    fun goesAgainWhenTheListStillHadTheOldPage() {
        // A quoted message that was loaded, and the page before it had as many rows.
        assertEquals(Step.GO, drawing(133))
        assertEquals(Step.GO, drawing(133))
        assertEquals(Step.THERE, drawing(133, inView = true))
    }

    @Test
    fun oneInViewMovesToItsPlaceOnce() {
        assertEquals(Step.GO, drawing(133, inView = true))
        assertEquals(Step.THERE, drawing(133, inView = true))
    }

    @Test
    fun endsInAnyCase() {
        repeat(WayToRow.MOST_TRIES) { assertEquals(Step.GO, drawing(133)) }
        assertEquals(Step.THERE, drawing(133))
    }
}
