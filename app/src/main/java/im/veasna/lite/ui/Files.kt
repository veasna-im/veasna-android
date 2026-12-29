package im.veasna.lite.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import im.veasna.core.ByteSink
import im.veasna.core.ByteSource
import im.veasna.core.MessageView
import im.veasna.lite.data.Engine
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Feeds a picked file to the engine a piece at a time, so a big one never sits in memory. */
class StreamSource(private val input: InputStream) : ByteSource {
    override fun read(max: UInt): ByteArray = try {
        val buf = ByteArray(max.toInt())
        val n = input.read(buf)
        if (n <= 0) ByteArray(0) else buf.copyOf(n)
    } catch (e: Exception) {
        ByteArray(0)
    }

    // There is no way to stop a send here. The engine doesn't send a file that ends early.
    override fun stopped() = false
}

/** Takes a file from the engine a piece at a time, straight into a document or a cache file. */
class StreamSink(private val out: OutputStream) : ByteSink {
    override fun write(bytes: ByteArray): Boolean = try {
        out.write(bytes)
        true
    } catch (e: Exception) {
        false
    }
}

/**
 * Sends a picked file of any size: the engine reads, encrypts and stores it one 32 MB part at a
 * time (PROTOCOL §5.3). A file whose size the system doesn't say is read whole, as before.
 */
suspend fun sendUriStreamed(engine: Engine, context: Context, rootHex: String, uri: Uri): MessageView {
    val cr = context.contentResolver
    var name = "file"
    var size = -1L
    cr.query(uri, null, null, null, null)?.use { cur ->
        if (cur.moveToFirst()) {
            val n = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val s = cur.getColumnIndex(OpenableColumns.SIZE)
            if (n >= 0) name = cur.getString(n) ?: name
            if (s >= 0 && !cur.isNull(s)) size = cur.getLong(s)
        }
    }
    val mime = cr.getType(uri) ?: ""
    if (size < 0) {
        val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalStateException("That file can't be read.")
        return engine.messenger.sendFile(rootHex, bytes, name, mime)
    }
    val input = cr.openInputStream(uri) ?: throw IllegalStateException("That file can't be read.")
    return input.use { engine.messenger.sendFileStream(rootHex, StreamSource(it), size.toULong(), name, mime) }
}

/** Saves a message's file into a document the person picked, a piece at a time. */
suspend fun saveToUri(engine: Engine, context: Context, messageId: Long, uri: Uri) {
    val out = context.contentResolver.openOutputStream(uri) ?: throw IllegalStateException("Could not save the file there.")
    out.use { engine.messenger.saveFileStream(messageId, StreamSink(it)) }
}

/** Reads a picked file and sends it, a part at a time. */
suspend fun sendUri(engine: Engine, context: Context, rootHex: String, uri: Uri) {
    withContext(Dispatchers.IO) { sendUriStreamed(engine, context, rootHex, uri) }
}

/** Opens a received file in another app, through a short-lived copy only that app may read. */
suspend fun shareFile(engine: Engine, context: Context, m: MessageView) {
    val f = m.file ?: return
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val safe = f.fileName.replace(Regex("[/\\\\:]"), "_").ifBlank { "file" }
    val out = File(dir, safe)
    withContext(Dispatchers.IO) { out.outputStream().use { engine.messenger.saveFileStream(m.id, StreamSink(it)) } }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", out)
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, f.mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(view, f.fileName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
