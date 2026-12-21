package im.veasna.lite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mute choices and words (PROTOCOL §7.1.2). */
class MuteTest {
    private val now = 1_798_000_000_000L

    @Test
    fun choicesEndFromNowOrNever() {
        assertEquals(now + 8 * 3_600_000L, muteUntil(MUTE_CHOICES[1].second, now))
        assertEquals(MUTE_FOREVER_MS, muteUntil(null, now))
    }

    @Test
    fun mutedOnlyBeforeTheTime() {
        assertFalse(isMuted(0, now))
        assertFalse(isMuted(now - 1, now))
        assertTrue(isMuted(now + 1, now))
        assertNull(mutedLabel(0, now))
        assertEquals("Muted", mutedLabel(MUTE_FOREVER_MS, now))
        assertTrue(mutedLabel(now + 2 * 86_400_000L, now)!!.startsWith("Muted until "))
    }
}
