package im.veasna.lite.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import im.veasna.core.Check
import im.veasna.core.LinkListener
import im.veasna.lite.R
import im.veasna.lite.data.DbKey
import im.veasna.lite.data.Engine
import kotlinx.coroutines.launch

/** A column for the start screens: centred, scrollable, readable width, clear of the keyboard. */
@Composable
private fun StartPage(onBack: (() -> Unit)?, title: String, content: @Composable () -> Unit) {
    Scaffold(topBar = { if (onBack != null) Bar(title, onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                content()
            }
        }
    }
}

@Composable
fun WelcomeScreen(onCreate: () -> Unit, onRestore: () -> Unit, onLink: () -> Unit) {
    StartPage(null, "") {
        Spacer(Modifier.height(32.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Image(
                painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(120.dp),
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MaterialTheme.colorScheme.primary),
            )
        }
        Text(
            "Veasna Lite",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.fillMaxWidth().semantics { heading() },
            textAlign = TextAlign.Center,
        )
        Text(
            "Private messages that go straight from your phone to your contacts. No phone number, no email.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onCreate, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Create an account") }
        OutlinedButton(onClick = onRestore, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Restore with my 24 words")
        }
        TextButton(onClick = onLink, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("I already use Veasna on another device")
        }
    }
}

@Composable
fun CreateScreen(engine: Engine, onBack: () -> Unit, onDone: (List<String>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    StartPage(onBack, "Create an account") {
        Text("What should your contacts call you? You can change it later.", style = MaterialTheme.typography.bodyLarge)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(64) },
            label = { Text("Your name") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        ErrorText(error)
        Button(
            onClick = {
                busy = true
                scope.launch {
                    attempt({ error = it }) {
                        val key = DbKey.forNewAccount(context)
                        try {
                            val words = engine.messenger.createAccount(key, name)
                            engine.refreshStatus()
                            onDone(words)
                        } finally {
                            key.fill(0)
                        }
                    }
                    busy = false
                }
            },
            enabled = !busy && name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { if (busy) CircularProgressIndicator(Modifier.size(20.dp)) else Text("Create") }
    }
}

/** The 24 words, behind a warning. Shown after creating an account and from Settings. */
@Composable
fun BackupScreen(engine: Engine, words: List<String>, onBack: (() -> Unit)?, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Keep the words out of screenshots and the recent-apps preview.
    DisposableEffect(Unit) {
        val w = (context as? android.app.Activity)?.window
        w?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { w?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
    var shown by remember { mutableStateOf(false) }
    StartPage(onBack ?: onDone, "Your 24 words") {
        Text(
            "These 24 words are the only way back into your account if you lose this phone. Write them " +
                "down on paper, in order, and keep them somewhere safe. Anyone with them can read your " +
                "messages, so never share them or type them anywhere else.",
            style = MaterialTheme.typography.bodyLarge,
        )
        if (!shown) {
            Button(onClick = { shown = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Show my words")
            }
        } else {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    words.chunked(2).forEachIndexed { row, pair ->
                        Row(Modifier.fillMaxWidth()) {
                            pair.forEachIndexed { col, w ->
                                val n = row * 2 + col + 1
                                Text(
                                    "$n. $w",
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
            Button(
                onClick = { scope.launch { runCatching { engine.messenger.confirmBackup() }; engine.refreshStatus(); onDone() } },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("I wrote them down") }
        }
        if (onBack == null) {
            TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Remind me later") }
        }
    }
}

@Composable
fun RestoreScreen(engine: Engine, onBack: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var phrase by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val count = phrase.split(Regex("\\s+")).count { it.isNotBlank() }
    StartPage(onBack, "Restore your account") {
        Text(
            "Type your 24 words in order, with a space between them. Your contacts and messages come " +
                "back from your other devices, if you have any.",
            style = MaterialTheme.typography.bodyLarge,
        )
        OutlinedTextField(
            value = phrase,
            onValueChange = { phrase = it },
            label = { Text("Your 24 words") },
            supportingText = { Text("$count of 24 words") },
            minLines = 4,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(64) },
            label = { Text("Your name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        ErrorText(error)
        Button(
            onClick = {
                busy = true
                scope.launch {
                    attempt({ error = it }) {
                        val key = DbKey.forNewAccount(context)
                        try {
                            engine.messenger.restoreAccount(key, name, phrase)
                            phrase = ""
                            engine.refreshStatus()
                            onDone()
                        } finally {
                            key.fill(0)
                        }
                    }
                    busy = false
                }
            },
            enabled = !busy && count == 24 && name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { if (busy) CircularProgressIndicator(Modifier.size(20.dp)) else Text("Restore") }
    }
}

/** The 4 pictures both devices show, with their names for screen readers. */
@Composable
fun CheckRow(check: Check) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        check.emoji.forEachIndexed { i, e ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(e, style = MaterialTheme.typography.displaySmall)
                Text(check.names.getOrElse(i) { "" }, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** On a phone with no account: show a code for a device that has one. */
@Composable
fun LinkThisPhoneScreen(engine: Engine, onBack: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var qr by remember { mutableStateOf(true) }
    var code by remember { mutableStateOf<String?>(null) }
    var check by remember { mutableStateOf<Check?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { engine.messenger.linkNewCancel() } }
    fun shownCheck(c: Check) { check = c }
    fun failed(e: String) { code = null; check = null; error = e }
    fun start() {
        code = null
        check = null
        busy = true
        scope.launch {
            attempt({ error = it }) {
                val key = DbKey.forNewAccount(context)
                code = engine.messenger.linkNewShow(
                    key,
                    qr,
                    object : LinkListener {
                        override fun onCheck(check: Check) {
                            scope.launch { shownCheck(check) }
                        }

                        override fun onLinked() {
                            scope.launch { engine.refreshStatus(); onDone() }
                        }

                        override fun onFailed(error: String) {
                            scope.launch { failed(error) }
                        }
                    },
                )
                key.fill(0)
            }
            busy = false
        }
    }
    StartPage(onBack, "Use your account here") {
        Text(
            "On the device that has your account, open Settings, then Devices, then Link a new device. " +
                "Then scan or type the code below.",
            style = MaterialTheme.typography.bodyLarge,
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(selected = qr, onClick = { qr = true; code = null }, shape = SegmentedButtonDefaults.itemShape(0, 2)) {
                Text("QR code")
            }
            SegmentedButton(selected = !qr, onClick = { qr = false; code = null }, shape = SegmentedButtonDefaults.itemShape(1, 2)) {
                Text("8 digits")
            }
        }
        val c = check
        val shown = code
        when {
            c != null -> {
                Text("Check that the other device shows these 4 pictures, then approve it there.", style = MaterialTheme.typography.bodyLarge)
                CheckRow(c)
            }
            shown != null -> {
                if (qr) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        QrImage(shown, "QR code to link this phone")
                    }
                } else {
                    Text(
                        shown,
                        style = MaterialTheme.typography.displaySmall,
                        fontFamily = FontFamily.Monospace,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text("The code works for 3 minutes.", style = MaterialTheme.typography.bodyMedium)
            }
            else -> Button(onClick = { start() }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp)) else Text("Show a code")
            }
        }
        ErrorText(error)
    }
}
