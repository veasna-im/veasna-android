package im.veasna.lite.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import im.veasna.lite.data.Engine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pictures in a chat, opened only while their row is on screen (the chat is a LazyColumn, so a
 * row that scrolls away stops its load) and decoded at about the size they are shown, never full size.
 * Decoded pictures stay in memory for a while, so scrolling back shows them at once.
 */
object Pictures {
    /** At most an eighth of the app's memory, counted in bytes. */
    private val kept = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    private fun key(messageId: Long, side: Int, fill: Boolean) = "$messageId@$side${if (fill) "f" else ""}"

    fun keptFor(messageId: Long, side: Int, fill: Boolean): Bitmap? = kept.get(key(messageId, side, fill))

    /**
     * The power-of-two step that brings a [width] × [height] picture down to about [side] px, never
     * below it: on its longer side when it is fitted into a [side] box, on its shorter side when it
     * [fill]s a square tile (and is cropped).
     */
    fun sampleFor(width: Int, height: Int, side: Int, fill: Boolean): Int {
        if (width <= 0 || height <= 0 || side <= 0) return 1
        val measured = if (fill) minOf(width, height) else maxOf(width, height)
        var sample = 1
        while (measured / (sample * 2) >= side) sample *= 2
        return sample
    }

    /** The picture of message [messageId] at about [side] px, from memory or read and decoded off the main thread. */
    suspend fun open(engine: Engine, messageId: Long, side: Int, fill: Boolean): Bitmap? {
        keptFor(messageId, side, fill)?.let { return it }
        val bytes = engine.messenger.fileBytes(messageId)
        val bmp = withContext(Dispatchers.Default) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight, side, fill) }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } ?: return null
        kept.put(key(messageId, side, fill), bmp)
        return bmp
    }
}

/** The picture of [messageId] shown in a [shown] box (filling it if [fill]); null while it opens or if it can't be shown. */
@Composable
fun rememberPicture(engine: Engine, messageId: Long, available: Boolean, shown: Dp, fill: Boolean): State<Bitmap?> {
    val side = with(LocalDensity.current) { shown.roundToPx() }
    return produceState(Pictures.keptFor(messageId, side, fill), messageId, available, side, fill) {
        if (value == null && available) value = runCatching { Pictures.open(engine, messageId, side, fill) }.getOrNull()
    }
}
