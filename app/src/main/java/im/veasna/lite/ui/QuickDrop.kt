package im.veasna.lite.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import im.veasna.core.DropView
import im.veasna.core.NearbyView
import im.veasna.lite.data.Drops
import im.veasna.lite.data.Engine
import im.veasna.lite.data.plain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** "Holiday and 2 more · 48 files, 177 MB". */
fun dropSummary(d: DropView): String {
    val first = d.names.firstOrNull() ?: "Files"
    val what = if (d.names.size > 1) "$first and ${d.names.size - 1} more" else first
    val files = if (d.files == 1u) "1 file" else "${d.files} files"
    return "$what · $files, ${sizeOf(d.totalBytes)}"
}

private fun stateText(d: DropView, published: List<String>?): String = when (d.state) {
    "waiting" -> "Waiting…"
    "sending" -> "Sending…"
    "receiving" -> "Receiving…"
    "done" -> when {
        !d.incoming -> "Sent"
        published != null -> "Saved in ${Drops.savedIn}"
        else -> "Saved"
    }
    "declined" -> d.reason.ifBlank { "Not taken" }
    else -> d.reason.ifBlank { "It didn't go through." }
}

/**
 * Quick Drop (PROTOCOL §6.5): your other devices on this Wi-Fi, sending them files or a folder, and
 * the drops so far. Files for other people go through a chat.
 */
@Composable
fun QuickDropScreen(engine: Engine, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tick = changes(engine) { it.kind.startsWith("drop_") && it.kind != "drop_progress" }
    var again by remember { mutableIntStateOf(0) }
    // Devices come and go; look again every few seconds while this screen is open.
    LaunchedEffect(Unit) {
        while (true) {
            delay(4000)
            again++
        }
    }
    val nearby by load(tick, again) { engine.messenger.dropNearby() }
    val drops by load(tick) { engine.messenger.drops() }
    val lan by load(Unit) { engine.messenger.getSettings().lan }
    val progress by engine.dropProgress.collectAsStateWithLifecycle()
    val published by engine.dropPublished.collectAsStateWithLifecycle()
    var target by remember { mutableStateOf<NearbyView?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun send(stage: () -> List<String>) {
        val to = target ?: return
        busy = true
        error = null
        scope.launch {
            try {
                val paths = withContext(Dispatchers.IO) { stage() }
                val id = engine.messenger.dropSend(to.deviceHex, paths)
                paths.firstOrNull()?.let { File(it).parentFile }?.let { engine.dropStaged[id] = it }
            } catch (e: Exception) {
                error = e.plain
            }
            busy = false
        }
    }
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) send { Drops.stageFiles(context, uris) }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree: Uri? ->
        if (tree != null) send { listOf(Drops.stageFolder(context, tree)) }
    }

    Scaffold(topBar = { Bar("Quick Drop", onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Move files and folders between your own devices on this Wi-Fi. To send files to someone else, use a chat.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (lan?.getOrNull() == false) {
                    ErrorText("Quick Drop is off. Turn on \"Find devices on this Wi-Fi\" in Settings.")
                }
                SectionTitle("Your devices nearby")
                val list = nearby?.getOrNull().orEmpty()
                if (list.isEmpty()) {
                    Text(
                        "None yet. Open Veasna Lite or Nokor IM on your other device, on the same Wi-Fi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                list.forEach { n ->
                    val label = n.deviceName.ifBlank { "Your other device" }
                    ListItem(headlineContent = { Text(label) })
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { target = n; pickFiles.launch(arrayOf("*/*")) },
                            enabled = !busy,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = "Send files to $label" },
                        ) { Text("Send files") }
                        OutlinedButton(
                            onClick = { target = n; pickFolder.launch(null) },
                            enabled = !busy,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = "Send a folder to $label" },
                        ) { Text("Send a folder") }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                if (busy) Text("Getting the files ready…", style = MaterialTheme.typography.bodyMedium)
                ErrorText(error)

                val all = drops?.getOrNull().orEmpty()
                if (all.isNotEmpty()) SectionTitle("Recent")
                all.forEach { d ->
                    val who = d.deviceName.ifBlank { "your other device" }
                    val running = d.state == "sending" || d.state == "receiving"
                    val done = progress[d.id]
                    ListItem(
                        headlineContent = { Text((if (d.incoming) "From " else "To ") + who) },
                        supportingContent = {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(dropSummary(d))
                                Text(stateText(d, published[d.id]), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (running && done != null && d.totalBytes > 0u) {
                                    val f = (done.toDouble() / d.totalBytes.toDouble()).coerceIn(0.0, 1.0).toFloat()
                                    LinearProgressIndicator(
                                        progress = { f },
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                            .semantics { contentDescription = "${(f * 100).toInt()} percent" },
                                    )
                                }
                            }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                Text(
                    "Files you get are saved in ${Drops.savedIn}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }
}
