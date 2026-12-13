package im.veasna.lite.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import im.veasna.core.DropView
import java.io.File
import java.util.UUID

/**
 * Files for Quick Drop (PROTOCOL §6.5) between Android's storage and the engine, which works with
 * plain paths: picked files and folders are copied into the app's cache before sending, and files
 * taken from another device are moved to Downloads › Veasna Quick Drop, where other apps see them.
 * No protocol logic here. Only your own devices take part.
 */
object Drops {
    /** The folder in Downloads that taken drops go to. */
    const val FOLDER = "Veasna Quick Drop"

    /** Where the person finds taken drops, in words. */
    val savedIn: String
        get() = if (Build.VERSION.SDK_INT >= 29) "Downloads › $FOLDER" else "Veasna Lite's own folder"

    private fun outbox(context: Context): File =
        File(context.cacheDir, "drop-out/${UUID.randomUUID()}").apply { mkdirs() }

    /** Removes copies made for drops that have finished. Run at start, when nothing is sending. */
    fun clearOutbox(context: Context) {
        File(context.cacheDir, "drop-out").deleteRecursively()
    }

    /** Copies picked files into the cache and returns their paths, for `dropSend`. */
    fun stageFiles(context: Context, uris: List<Uri>): List<String> {
        val dir = outbox(context)
        val taken = HashSet<String>()
        return uris.map { uri ->
            val name = unique(safe(displayName(context, uri) ?: "file"), taken)
            val out = File(dir, name)
            context.contentResolver.openInputStream(uri)?.use { i -> out.outputStream().use { i.copyTo(it) } }
                ?: throw IllegalStateException("That file can't be read.")
            out.path
        }
    }

    /** Copies a picked folder (all it holds) into the cache and returns its path, for `dropSend`. */
    fun stageFolder(context: Context, tree: Uri): String {
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val name = safe(displayNameOf(context, tree, rootId) ?: "Folder")
        val out = File(outbox(context), name)
        copyTree(context, tree, rootId, out)
        return out.path
    }

    private fun copyTree(context: Context, tree: Uri, docId: String, out: File) {
        out.mkdirs()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        val taken = HashSet<String>()
        context.contentResolver.query(children, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = unique(safe(c.getString(1) ?: continue), taken)
                if (c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) {
                    copyTree(context, tree, id, File(out, name))
                } else {
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    context.contentResolver.openInputStream(uri)?.use { i -> File(out, name).outputStream().use { i.copyTo(it) } }
                }
            }
        }
    }

    /**
     * Moves the files of a finished drop from the engine's folder to Downloads › Veasna Quick Drop
     * (Android 10 and later). Returns the names now there. On Android 9 they stay where they are.
     */
    fun publish(context: Context, drop: DropView): List<String> {
        if (Build.VERSION.SDK_INT < 29 || !drop.incoming || drop.state != "done") return emptyList()
        return drop.savedTo.mapNotNull { path ->
            val f = File(path)
            if (!f.exists()) return@mapNotNull null
            runCatching { put(context, f, FOLDER) }.getOrNull()?.let {
                f.deleteRecursively()
                f.name
            }
        }
    }

    @androidx.annotation.RequiresApi(29)
    private fun put(context: Context, f: File, dir: String) {
        if (f.isDirectory) {
            f.listFiles()?.forEach { put(context, it, "$dir/${f.name}") }
            return
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, f.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(f.name))
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$dir")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val cr = context.contentResolver
        val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Downloads can't be written.")
        try {
            cr.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o) } }
                ?: throw IllegalStateException("Downloads can't be written.")
            cr.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            cr.delete(uri, null, null)
            throw e
        }
    }

    private fun mimeOf(name: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
            ?: "application/octet-stream"

    private fun displayName(context: Context, uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    private fun displayNameOf(context: Context, tree: Uri, docId: String): String? =
        displayName(context, DocumentsContract.buildDocumentUriUsingTree(tree, docId))

    /** A name that is one plain file name (the engine checks names again before sending). */
    private fun safe(name: String): String {
        val n = name.replace('/', '_').replace('\\', '_').trim().trimStart('.')
        return n.ifEmpty { "file" }
    }

    private fun unique(name: String, taken: MutableSet<String>): String {
        if (taken.add(name)) return name
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        var i = 2
        while (true) {
            val n = name.substring(0, dot) + " ($i)" + name.substring(dot)
            if (taken.add(n)) return n
            i++
        }
    }
}
