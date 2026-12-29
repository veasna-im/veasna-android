package im.veasna.lite.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PeopleChangesTest {
    private val group = listOf("bob", "chan")

    @Test
    fun whoAnotherDeviceAddedMeanwhileStays() {
        val mine = PeopleChanges().toggled("eve", group).toggled("chan", group)
        assertEquals(listOf("bob", "eve"), mine.applied(group))
        assertEquals(listOf("bob", "dan", "eve"), mine.applied(group + "dan"))
        assertEquals(listOf("eve"), mine.applied(listOf("chan")))
    }

    @Test
    fun tappingTwiceChangesNothing() {
        val mine = PeopleChanges().toggled("eve", group).toggled("eve", group).toggled("bob", group).toggled("bob", group)
        assertEquals(PeopleChanges(), mine)
        // Whoever was only considered isn't taken out when another device adds them.
        assertEquals(group + "eve", mine.applied(group + "eve"))
    }
}
