package im.veasna.lite.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class RelayWordsTest {
    @Test fun uptime() {
        assertEquals("45 s", RelayWords.uptime(45))
        assertEquals("2 h 5 min", RelayWords.uptime(7500))
        assertEquals("1 day 4 h", RelayWords.uptime(86_400 + 4 * 3600))
    }

    @Test fun ages() {
        val now = 10 * 86_400_000L
        assertEquals("just now", RelayWords.ago(now - 5_000, now))
        assertEquals("5 min ago", RelayWords.ago(now - 300_000, now))
        assertEquals("3 days ago", RelayWords.ago(now - 3 * 86_400_000L, now))
    }

    @Test fun namesAndNumbers() {
        val root = "ab".repeat(32)
        assertEquals("You", RelayWords.who(true, "", "", root))
        assertEquals("Dara", RelayWords.who(false, "Dara", "dara", root))
        assertEquals("@@sokha", RelayWords.who(false, "", "sokha", root))
        assertEquals("Account abababab…abab", RelayWords.who(false, "", "", root))
        assertEquals("1,204", RelayWords.count(1204))
        assertEquals("25 %", RelayWords.percent(50, 200))
        assertEquals("", RelayWords.percent(5, 0))
        assertEquals("Too many at once", RelayWords.refusal("rate_limited"))
        assertEquals("That mailbox was already empty.", RelayWords.done("clear_mailbox", 0, 0))
    }

    @Test
    fun statusLineSaysOnlineLastSeenOrRecently() {
        val now = 1_000_000_000L
        assertEquals("", RelayWords.statusLine(null, 0, now))
        assertEquals("online", RelayWords.statusLine("online", 0, now))
        assertEquals("last seen 5 min ago", RelayWords.statusLine("offline", now - 5 * 60_000, now))
        assertEquals("last seen just now", RelayWords.statusLine("away", now - 10_000, now))
        assertEquals("last seen recently", RelayWords.statusLine("offline", 0, now))
        assertEquals("last seen recently", RelayWords.statusLine("recently", 0, now))
    }
}
