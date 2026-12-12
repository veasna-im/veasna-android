package im.veasna.lite.ui

import android.content.Intent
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import im.veasna.lite.data.Engine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Adding a contact: show my QR code and link, scan or paste theirs, pair with an 8-digit code,
 * or ask Jassica, the test contact. `startLink` comes from a veasna:// link opened in another app.
 */
@Composable
fun AddContactScreen(engine: Engine, startLink: String?, onBack: () -> Unit, onAdded: (String) -> Unit) {
    var tab by remember { mutableIntStateOf(if (startLink != null) 1 else 0) }
    val tabs = listOf("My code", "Scan or paste", "8 digits", "Directory")
    Scaffold(topBar = { Bar("Add contact", onBack) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    when (tab) {
                        0 -> MyCode(engine, onAdded)
                        1 -> ScanOrPaste(engine, startLink, onAdded)
                        2 -> PairCode(engine, onAdded)
                        else -> DirectorySearch(engine, onAdded)
                    }
                }
            }
        }
    }
}

@Composable
private fun MyCode(engine: Engine, onAdded: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val link by load(Unit) { engine.messenger.myLink() }
    val jassica by load(Unit) { engine.messenger.loopbackState() }
    var error by remember { mutableStateOf<String?>(null) }
    Text("Let your contact scan this code, or send them your link.", style = MaterialTheme.typography.bodyLarge)
    val l = link?.getOrNull()
    if (l != null) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            QrImage(l, "Your contact QR code")
        }
        Button(
            onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "Chat with me on Veasna: $l")
                context.startActivity(Intent.createChooser(send, "Share your link"))
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Share my link") }
    }
    link?.exceptionOrNull()?.let { ErrorText(it.message) }
    when (jassica?.getOrNull()) {
        "add" -> {
            SectionTitle("Try it out")
            Text(
                "Jassica is a test contact. She accepts at once and answers what you send, so you can see how chats work.",
                style = MaterialTheme.typography.bodyLarge,
            )
            OutlinedButton(
                onClick = { scope.launch { attempt({ error = it }) { onAdded(engine.messenger.addLoopback()) } } },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("Chat with Jassica") }
        }
        "pending" -> Text("Jassica will accept in a moment.", style = MaterialTheme.typography.bodyMedium)
    }
    ErrorText(error)
}

@Composable
private fun ScanOrPaste(engine: Engine, startLink: String?, onAdded: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf(startLink ?: "") }
    var note by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(startLink == null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val picture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }?.let { readQr(it) }
            }
            if (text == null) error = "No QR code found in that picture." else { link = text; scanning = false; error = null }
        }
    }
    if (scanning) {
        QrScanner { link = it; scanning = false }
        TextButton(onClick = { picture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
            Text("Pick a picture of the code instead")
        }
        TextButton(onClick = { scanning = false }) { Text("Paste a link instead") }
    } else {
        OutlinedTextField(
            value = link,
            onValueChange = { link = it },
            label = { Text("Their link") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(200) },
            label = { Text("A short note, so they know it's you (optional)") },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                busy = true
                scope.launch {
                    attempt({ error = it }) { onAdded(engine.messenger.addContact(link, note)) }
                    busy = false
                }
            },
            enabled = !busy && link.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Send contact request") }
        TextButton(onClick = { scanning = true; error = null }) { Text("Scan a code instead") }
    }
    ErrorText(error)
}

@Composable
private fun PairCode(engine: Engine, onAdded: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var shown by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { engine.messenger.pairCancel() } }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        engine.events.collect { e ->
            if (e.kind == "paired") onAdded(e.contactHex)
            if (e.kind == "pair_failed") { shown = null; error = e.error }
        }
    }
    Text(
        "Meeting in person or on a call? One of you shows a code, the other types it. You are then contacts straight away.",
        style = MaterialTheme.typography.bodyLarge,
    )
    val s = shown
    if (s != null) {
        Text("Read this code to the other person:", style = MaterialTheme.typography.bodyLarge)
        Text(s, style = MaterialTheme.typography.displaySmall, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text("Waiting for them… The code works for 3 minutes.", style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = { engine.messenger.pairCancel(); shown = null }) { Text("Stop") }
    } else {
        Button(
            onClick = {
                busy = true
                scope.launch { attempt({ error = it }) { shown = engine.messenger.pairShow() }; busy = false }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { if (busy && typed.isEmpty()) CircularProgressIndicator(Modifier.size(20.dp)) else Text("Show a code") }
        SectionTitle("Or type their code")
        OutlinedTextField(
            value = typed,
            onValueChange = { v -> typed = v.filter { it.isDigit() }.take(8) },
            label = { Text("8 digits") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                busy = true
                scope.launch { attempt({ error = it }) { onAdded(engine.messenger.pairJoin(typed)) }; busy = false }
            },
            enabled = !busy && typed.length == 8,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Pair") }
    }
    ErrorText(error)
}
