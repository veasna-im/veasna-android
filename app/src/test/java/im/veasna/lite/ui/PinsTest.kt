package im.veasna.lite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The bar with the pinned messages. */
class PinsTest {
    @Test
    fun showsTheOneChosen() = assertEquals(1 to "b", pinAt(listOf("a", "b", "c"), 1))

    @Test
    fun showsTheLastWhenThereAreFewerNow() = assertEquals(0 to "a", pinAt(listOf("a"), 2))

    @Test
    fun isGoneWithoutPins() = assertNull(pinAt(emptyList<String>(), 0))

    @Test
    fun countsOnlySeveral() {
        assertEquals("Pinned", pinLabel(0, 1))
        assertEquals("Pinned (2/3)", pinLabel(1, 3))
    }
}
