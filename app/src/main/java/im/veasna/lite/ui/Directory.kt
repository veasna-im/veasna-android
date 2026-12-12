package im.veasna.lite.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.graphics.scale
import im.veasna.core.DirEntryView
import im.veasna.lite.data.Engine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

// Name certificates and the member directory (PROTOCOL §2.7.3, §2.7.5). The engine checks and
// signs everything; these screens only ask and show.

/** Who vouches for a @@name, and a button to save its certificate. Empty `rootHex` means yours. */
@Composable
fun NameCertBox(engine: Engine, rootHex: String, own: Boolean, tick: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cert by load(rootHex, tick) { engine.messenger.nameCert(rootHex) }
    var note by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val c = cert?.getOrNull() ?: return
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri != null) scope.launch {
            attempt({ error = it }) {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(c.file.toByteArray()) }
                        ?: error("Couldn't save the file there.")
                }
                note = "Saved."
            }
        }
    }
    val words = when {
        !c.shown && own -> "Waiting for a second relay or a Verified member to vouch for it. Until then, contacts don't see it."
        !c.shown -> "Nobody besides the relay that issued it vouches for it yet."
        c.witnesses == 1u -> "Vouched for by 1 relay or member besides the one that issued it."
        else -> "Vouched for by ${c.witnesses} relays or members besides the one that issued it."
    }
    Text(words, style = MaterialTheme.typography.bodyMedium)
    OutlinedButton(onClick = { save.launch("${c.name}.veasna-cert") }) { Text("Save certificate") }
    note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    ErrorText(error)
}

/** The profile picture as a 128 × 128 WebP of at most 16 KiB, for the directory. */
private fun thumbWebp(jpeg: ByteArray): ByteArray {
    val src = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: error("Could not read your profile picture.")
    val side = minOf(src.width, src.height)
    val sq = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side).scale(128, 128)
    for (q in listOf(80, 65, 50, 35, 20)) {
        // Android 9 and 10 only have the old WEBP format, which is lossy below quality 100.
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        val out = ByteArrayOutputStream().also { sq.compress(format, q, it) }.toByteArray()
        if (out.size <= 16 * 1024) return out
    }
    error("Could not make your picture small enough for the directory.")
}

/** On your own settings: how you appear in the member directory. */
@Composable
fun DirectorySettings(engine: Engine, hasPicture: Boolean) {
    val scope = rememberCoroutineScope()
    var again by remember { mutableIntStateOf(0) }
    val settings by load(again) { engine.messenger.dirSettings() }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf<String?>(null) }
    val s = settings?.getOrNull() ?: return

    fun change(byDisplay: Boolean, photo: Boolean) {
        busy = true
        error = null
        scope.launch {
            attempt({ error = it }) {
                val webp = if (photo && !s.photo) {
                    val pic = engine.messenger.avatar("") ?: error("Add a profile picture first.")
                    withContext(Dispatchers.Default) { thumbWebp(pic.bytes) }
                } else {
                    ByteArray(0)
                }
                engine.messenger.setDirProfile(byDisplay, webp, !photo)
                done = "Saved. The relays get it in a moment."
                again++
            }
            busy = false
        }
    }

    SectionTitle("Member directory")
    Text(
        "From Trusted, people can find you by your @@name. You choose whether they can also find you by your name and see your picture.",
        style = MaterialTheme.typography.bodyMedium,
    )
    DirToggle("Let people find me by my name", null, s.byDisplay, !busy) { change(it, s.photo) }
    DirToggle(
        "Show my picture in the directory",
        if (hasPicture || s.photo) "A small copy of your profile picture, without camera details, that anyone can see." else "Add a profile picture first.",
        s.photo,
        !busy && (hasPicture || s.photo),
    ) { change(s.byDisplay, it) }
    done?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    ErrorText(error)
}

@Composable
private fun DirToggle(label: String, hint: String?, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = hint?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        modifier = Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
    )
}

/** Add contact → Directory: find people by @@name or, from Trusted, by part of a name. */
@Composable
fun DirectorySearch(engine: Engine, onOpen: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<DirEntryView>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun search() {
        if (q.isBlank()) return
        busy = true
        error = null
        scope.launch {
            attempt({ error = it; found = null }) { found = engine.messenger.dirSearch(q.trim()) }
            busy = false
        }
    }
    Text("Find people who are in the member directory.", style = MaterialTheme.typography.bodyLarge)
    OutlinedTextField(
        value = q,
        onValueChange = { q = it.take(64) },
        label = { Text("Name or @@name") },
        supportingText = { Text("Anyone can look up an exact @@name. From Trusted, you can search by part of a name, 3 letters or more.") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { search() }),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(enabled = !busy && q.isNotBlank(), onClick = { search() }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        Text(if (busy) "Searching…" else "Search")
    }
    val list = found
    if (list != null) {
        if (list.isEmpty()) {
            Text(
                "Nobody found. People show up here once they reach Trusted.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            Text(
                if (list.size == 1) "1 person found" else "${list.size} people found",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            list.forEach { DirRow(engine, it, onOpen) }
        }
    }
    ErrorText(error)
}

@Composable
private fun DirRow(engine: Engine, p: DirEntryView, onOpen: (String) -> Unit) {
    val thumb by load(p.thumbSha) { if (p.thumbSha.isEmpty()) null else engine.messenger.dirThumb(p.thumbSha) }
    val bmp = remember(thumb) { thumb?.getOrNull()?.let { BitmapFactory.decodeByteArray(it.bytes, 0, it.bytes.size) } }
    val title = p.display.ifBlank { "@@${p.name}" }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                if (bmp != null) {
                    Image(bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp))
                } else {
                    Text(title.removePrefix("@@").take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text("@@${p.name} · ${levelName(p.level.toInt())}", style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
            }
        }
        if (p.inContacts) {
            OutlinedButton(onClick = { onOpen(p.rootHex) }) { Text("Open chat") }
        } else {
            Text("Ask them for their link or 8-digit code to add them.", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun levelName(level: Int): String = when (level) {
    0 -> "New"
    1 -> "Trusted"
    2 -> "Established"
    3 -> "Respected"
    else -> "Honoured"
}
