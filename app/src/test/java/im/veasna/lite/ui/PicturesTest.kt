package im.veasna.lite.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PicturesTest {
    @Test fun fittedPicturesShrinkByTheirLongerSide() {
        // A 4000 × 3000 photo in a 960 px box: 1000 × 750, not 4000 × 3000.
        assertEquals(4, Pictures.sampleFor(4000, 3000, 960, fill = false))
        assertEquals(1, Pictures.sampleFor(800, 600, 960, fill = false))
    }

    @Test fun tilesKeepEnoughToFillTheSquare() {
        // A tall photo cropped into a 420 px tile keeps at least 420 px across.
        assertEquals(4, Pictures.sampleFor(1800, 4000, 420, fill = true))
        assertEquals(2, Pictures.sampleFor(1000, 1000, 420, fill = true))
    }

    @Test fun oddSizesAreLeftAlone() {
        assertEquals(1, Pictures.sampleFor(0, 0, 420, fill = true))
        assertEquals(1, Pictures.sampleFor(4000, 3000, 0, fill = false))
    }
}
