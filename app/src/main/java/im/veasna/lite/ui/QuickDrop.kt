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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import im.veasna.lite.Notifier
import im.veasna.lite.data.Drops
import im.veasna.lite.data.Engine
import im.veasna.lite.data.plain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** "Dara Sok's device", "Your device" or the device's own name. */
private fun owner(n: NearbyView, names: Map<String, String>): String =
    if (n.own) "Your device" else names[n.rootHex]?.let { "$it's device" } ?: "A contact's device"

/** "Holiday and 2 more · 48 files, 177 MB". */
fun dropSummary(d: DropView): String {
    val first = d.names.firstOrNull() ?: "Files"
    val what = if (d.names.size > 1) "$first and ${d.names.size - 1} more" else first
    val files = if (d.files == 1u) "1 file" else "${d.files} files"
    return "$what · $files, ${sizeOf(d.totalBytes)}"
}

private fun stateText(d: DropView, published: List<String>?): String = when (d.state) {
    "waiting" -> if (d.incoming) "Waiting for your answer" else "Waiting for them to say yes"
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
 * Quick Drop (PROTOCOL §6.5): your own devices and contacts on this Wi-Fi, sending them files or a
 * folder, and the drops so far.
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
    val names by load(tick) { engine.messenger.contacts().associate { it.rootHex to it.name } }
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
                    "Send files and folders straight to your own devices and your contacts on this Wi-Fi. Nothing goes through the internet, and there is no size limit.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (lan?.getOrNull() == false) {
                    ErrorText("Quick Drop is off. Turn on \"Find devices on this Wi-Fi\" in Settings.")
                }
                SectionTitle("Nearby")
                val list = nearby?.getOrNull().orEmpty()
                if (list.isEmpty()) {
                    Text(
                        "No devices yet. Open Veasna Lite or Nokor IM on the other device, on the same Wi-Fi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                list.forEach { n ->
                    val label = n.deviceName.ifBlank { "A device" }
                    ListItem(
                        headlineContent = { Text(label) },
                        supportingContent = { Text(owner(n, names?.getOrNull().orEmpty())) },
                    )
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

                SectionTitle("Drops")
                val all = drops?.getOrNull().orEmpty()
                if (all.isEmpty()) {
                    Text("Nothing sent or taken yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                all.forEach { d ->
                    val who = d.deviceName.ifBlank { "a device" }
                    val running = d.state == "sending" || d.state == "receiving"
                    val done = progress[d.id]
                    ListItem(
                        headlineContent = { Text((if (d.incoming) "From " else "To ") + who + " · " + timeOf(d.atMs)) },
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
                    "Files you take are saved in ${Drops.savedIn}. Your own devices' drops are saved at once; a contact's drop asks you first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }
}

/** A contact's drop waiting for an answer, shown over any screen. It is declined after 60 s. */
@Composable
fun DropOfferDialog(engine: Engine) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val offers by engine.dropOffers.collectAsStateWithLifecycle()
    val id = offers.firstOrNull() ?: return
    val drop by load(id) { engine.messenger.drops().find { it.id == id } }
    val names by load(id) { engine.messenger.contacts().associate { it.rootHex to it.name } }
    val d = drop?.getOrNull() ?: return
    var left by remember(id) { mutableIntStateOf(60) }
    LaunchedEffect(id) {
        val end = d.atMs + 60_000
        while (true) {
            left = ((end - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(0)
            if (left == 0) break
            delay(1000)
        }
    }
    fun answer(yes: Boolean) {
        engine.dropOffers.value = engine.dropOffers.value - id
        Notifier.clearDrop(context)
        scope.launch { engine.messenger.dropAnswer(id, yes) }
    }
    val who = names?.getOrNull()?.get(d.rootHex) ?: "A contact"
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Take these files?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$who wants to send you ${dropSummary(d)} from ${d.deviceName.ifBlank { "their device" }}.", style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (left > 0) "If you don't answer, it is declined in $left seconds." else "It was declined because there was no answer.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            Button(onClick = { answer(true) }, enabled = left > 0, modifier = Modifier.heightIn(min = 48.dp)) { Text("Save them") }
        },
        dismissButton = {
            TextButton(onClick = { answer(false) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (left > 0) "Decline" else "Close") }
        },
    )
}
