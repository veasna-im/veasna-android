package im.veasna.lite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceStripTest {
    @Test
    fun silenceIsFlat() {
        assertEquals(0f, stripHeight(0f), 0f)
        assertEquals(0f, stripHeight(-1f), 0f)
    }

    @Test
    fun quietSpeechShowsAndLoudStaysInRange() {
        assertTrue(stripHeight(0.03f) > 0.2f)
        assertEquals(1f, stripHeight(1f), 0f)
    }
}
