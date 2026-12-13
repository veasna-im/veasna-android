package im.veasna.lite.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import im.veasna.core.LinkInfoView
import im.veasna.lite.data.Engine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Add from a link (PROTOCOL §3.6): paste or scan any Veasna link (a contact, a relay admin invite, a
 * new device asking to join) and see what it is before anything happens. Pairing codes stay under
 * Add contact. `startLink` comes from a veasna:// link opened in another app.
 */
@Composable
fun AddLinkScreen(
    engine: Engine,
    startLink: String?,
    onBack: () -> Unit,
    onContactAdded: (String) -> Unit,
    onOpenRelay: (String) -> Unit,
    onDevices: () -> Unit,
    onAddContact: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(startLink.orEmpty()) }
    var info by remember { mutableStateOf<LinkInfoView?>(null) }
    var note by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun check(t: String) {
        info = null
        error = null
        if (t.isBlank()) return
        scope.launch { attempt({ error = it }) { info = engine.messenger.describeLink(t.trim()) } }
    }
    LaunchedEffect(Unit) { if (!startLink.isNullOrBlank()) check(startLink) }
    val picture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val found = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }?.let { readQr(it) }
            }
            if (found == null) error = "No QR code found in that picture." else { text = found; scanning = false; check(found) }
        }
    }
    fun run(block: suspend () -> Unit) {
        busy = true
        scope.launch {
            attempt({ error = it }) { block() }
            busy = false
        }
    }

    Scaffold(topBar = { Bar("Add from a link", onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Paste a Veasna link or scan its QR code. You'll see what it is before anything happens.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (scanning) {
                    QrScanner { scanning = false; text = it; check(it) }
                    TextButton(onClick = { picture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text("Pick a picture of the code instead")
                    }
                    TextButton(onClick = { scanning = false }) { Text("Paste a link instead") }
                } else {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it; info = null },
                        label = { Text("Link") },
                        supportingText = { Text("Contact links, relay admin invites and new-device links. For an 8-digit code, use Add contact.") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(onClick = { check(text) }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text("Check link")
                    }
                    OutlinedButton(onClick = { scanning = true; error = null }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text("Scan a QR code")
                    }
                }
                info?.let { i ->
                    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (i.kind) {
                            "contact" -> {
                                SectionTitle("Contact: ${i.name.ifBlank { "no name given" }}")
                                Text("Identity", style = MaterialTheme.typography.bodyMedium)
                                Text(i.fingerprint, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyLarge)
                                Text("Compare it with what they see, to be sure it's them.", style = MaterialTheme.typography.bodyMedium)
                                when {
                                    i.isSelf -> Text("This is your own link.", style = MaterialTheme.typography.bodyLarge)
                                    i.known -> Text("They're already in your contacts.", style = MaterialTheme.typography.bodyLarge)
                                    else -> {
                                        OutlinedTextField(
                                            value = note,
                                            onValueChange = { note = it.take(200) },
                                            label = { Text("A short note, so they know it's you (optional)") },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Button(
                                            onClick = { run { onContactAdded(engine.messenger.addContact(text.trim(), note)) } },
                                            enabled = !busy,
                                            modifier = Modifier.fillMaxWidth().height(52.dp),
                                        ) { Text(if (busy) "Sending…" else "Send contact request") }
                                    }
                                }
                            }
                            "relay_admin" -> {
                                SectionTitle("Admin invite for the relay ${i.name}")
                                Text(
                                    "You'll see this relay's stats and who uses how much of its mail space, never what messages say. " +
                                        "Your other devices get access too, each with its own key.",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                if (i.known) {
                                    Text("This relay is already linked.", style = MaterialTheme.typography.bodyLarge)
                                    Button(onClick = { onOpenRelay(i.target) }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Open it") }
                                } else {
                                    Button(
                                        onClick = { run { onOpenRelay(engine.messenger.relayAdminLink(text.trim()).relayUrl) } },
                                        enabled = !busy,
                                        modifier = Modifier.fillMaxWidth().height(52.dp),
                                    ) { Text(if (busy) "Linking…" else "Link this relay") }
                                }
                            }
                            "device_link" -> {
                                SectionTitle("A new device asking to join your account")
                                Text("Link it from Devices, where you compare four emoji first.", style = MaterialTheme.typography.bodyMedium)
                                Button(onClick = onDevices, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Open Devices") }
                            }
                            "invalid" -> {
                                SectionTitle("This link can't be used")
                                Text(i.error, style = MaterialTheme.typography.bodyLarge)
                            }
                            else -> {
                                SectionTitle("Not a Veasna link")
                                Text("This isn't a link Veasna Lite reads. If you have a pairing code, add a contact with it.", style = MaterialTheme.typography.bodyLarge)
                                TextButton(onClick = onAddContact) { Text("Add contact") }
                            }
                        }
                    }
                }
                ErrorText(error)
            }
        }
    }
}
