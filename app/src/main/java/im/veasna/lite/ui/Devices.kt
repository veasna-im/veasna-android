package im.veasna.lite.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import im.veasna.core.LinkAsk
import im.veasna.lite.data.Engine
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** This account's devices, and linking a new one by its code (PROTOCOL §8). */
@Composable
fun DevicesScreen(engine: Engine, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var again by remember { mutableIntStateOf(0) }
    val tick = changes(engine) { it.kind == "devices" }
    val devices by load(tick, again) { engine.messenger.ownDevices() }
    var mode by remember { mutableStateOf("list") }
    var code by remember { mutableStateOf("") }
    var ask by remember { mutableStateOf<LinkAsk?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf<String?>(null) }
    fun join(text: String) {
        busy = true
        scope.launch { attempt({ error = it }) { ask = engine.messenger.linkJoin(text) }; busy = false }
    }
    Scaffold(topBar = { Bar("Devices", onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val a = ask
                when {
                    a != null -> {
                        Text("${a.deviceName} wants to use your account.", style = MaterialTheme.typography.titleMedium)
                        Text("Check that it shows the same 4 pictures. If they differ, say no.", style = MaterialTheme.typography.bodyLarge)
                        CheckRow(a.check)
                        Button(onClick = {
                            busy = true
                            scope.launch {
                                attempt({ error = it }) {
                                    engine.messenger.linkApprove()
                                    done = "${a.deviceName} now uses your account. Your contacts and messages follow in a few minutes."
                                    ask = null
                                    mode = "list"
                                    again++
                                }
                                busy = false
                            }
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("They match, approve") }
                        OutlinedButton(onClick = {
                            scope.launch { runCatching { engine.messenger.linkDecline() }; ask = null; mode = "list" }
                        }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("They don't match") }
                    }
                    mode == "scan" -> {
                        Text("On the new device, choose \"I already use Veasna on another device\". Then scan its code.", style = MaterialTheme.typography.bodyLarge)
                        QrScanner { join(it) }
                        TextButton(onClick = { mode = "type" }) { Text("Type 8 digits instead") }
                        TextButton(onClick = { mode = "list" }) { Text("Cancel") }
                    }
                    mode == "type" -> {
                        Text("Type the 8 digits the new device shows.", style = MaterialTheme.typography.bodyLarge)
                        OutlinedTextField(
                            value = code,
                            onValueChange = { v -> code = v.filter { it.isDigit() }.take(8) },
                            label = { Text("8 digits") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(onClick = { join(code) }, enabled = !busy && code.length == 8, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                            Text("Continue")
                        }
                        TextButton(onClick = { mode = "list" }) { Text("Cancel") }
                    }
                    else -> {
                        done?.let { Text(it, color = LocalTokens.current.ok, style = MaterialTheme.typography.bodyLarge) }
                        devices?.getOrNull().orEmpty().forEach { d ->
                            ListItem(
                                headlineContent = { Text(if (d.thisDevice) "This phone" else d.name.ifBlank { "Another device" }) },
                                supportingContent = { Text("Since ${DateFormat.getDateInstance().format(Date(d.sinceMs))}") },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        Button(onClick = { mode = "scan"; error = null }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                            Text("Link a new device")
                        }
                    }
                }
                ErrorText(error)
            }
        }
    }
}
