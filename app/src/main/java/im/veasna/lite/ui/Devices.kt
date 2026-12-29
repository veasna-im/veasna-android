package im.veasna.lite.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import im.veasna.core.DeviceView
import im.veasna.core.LinkAsk
import im.veasna.lite.data.Engine
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

internal fun nameOf(d: DeviceView): String = d.name.ifBlank { kindOf(d.kind) }

internal fun kindOf(kind: String): String = when (kind) {
    "android" -> "Android phone or tablet"
    "ios" -> "iPhone or iPad"
    "computer" -> "Computer"
    else -> "Another device"
}

internal fun dayOf(ms: Long): String = DateFormat.getDateInstance().format(Date(ms))

/** What tells one device from another: when it joined and when it was last heard from. */
private fun about(d: DeviceView): String {
    val joined = "Joined ${dayOf(d.sinceMs)}"
    if (d.thisDevice) return joined
    if (d.lastSeenMs <= 0) return "$joined, not heard from yet"
    return "$joined, last heard from ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(d.lastSeenMs))}"
}

/**
 * This account's devices, and linking a new one by its code (PROTOCOL §8). [remove]: ask right away
 * whether to remove this one.
 */
@Composable
fun DevicesScreen(engine: Engine, remove: String?, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var again by remember { mutableIntStateOf(0) }
    val tick = changes(engine) { it.kind == "devices" || it.kind.startsWith("groups_") }
    val devices by load(tick, again) { engine.messenger.ownDevices() }
    var mode by remember { mutableStateOf("list") }
    var code by remember { mutableStateOf("") }
    var ask by remember { mutableStateOf<LinkAsk?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<DeviceView?>(null) }
    val news by engine.groupsQuestion.news.collectAsStateWithLifecycle()
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(devices) {
        val list = devices?.getOrNull()
        if (opened || list == null) return@LaunchedEffect
        opened = true
        removing = list.find { !it.thisDevice && it.id == remove }
    }
    fun giveGroups(d: DeviceView) {
        done = null
        busy = true
        scope.launch {
            attempt({ error = it }) {
                engine.groupsQuestion.approve(listOf(d.id))
                done = "${nameOf(d)} will get your older group messages once both devices are online."
                again++
            }
            busy = false
        }
    }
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
                        if (devices?.getOrNull().orEmpty().any { !it.thisDevice }) {
                            Text(
                                "If you don't know a device here, press Remove. It says what to do before anything is removed.",
                                color = LocalTokens.current.text2,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        devices?.getOrNull().orEmpty().forEach { d ->
                            ListItem(
                                headlineContent = { Text(if (d.thisDevice) "This phone" else nameOf(d)) },
                                supportingContent = {
                                    Column {
                                        Text(about(d))
                                        when {
                                            d.thisDevice -> if (news.groupsWait) Text(GROUPS_WAIT)
                                            d.groups -> Text("Gets older group messages from here")
                                            else -> {
                                                Text("Doesn't get older group messages from here yet")
                                                TextButton(
                                                    onClick = { giveGroups(d) },
                                                    enabled = !busy,
                                                    contentPadding = PaddingValues(vertical = 8.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                        .semantics { contentDescription = "Give older group messages to ${nameOf(d)}" },
                                                ) { Text("Give older group messages") }
                                            }
                                        }
                                    }
                                },
                                trailingContent = if (d.thisDevice) null else ({
                                    TextButton(
                                        onClick = { done = null; removing = d },
                                        enabled = !busy,
                                        modifier = Modifier.semantics { contentDescription = "Remove ${nameOf(d)}, ${about(d)}" },
                                    ) {
                                        Text("Remove", color = LocalTokens.current.danger)
                                    }
                                }),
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
    removing?.let { d ->
        val name = nameOf(d)
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove this device?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("$name. ${about(d)}.")
                    Text("Your contacts, groups and other devices stop writing to it, and Veasna Lite closes on it when it is next online. Messages already on it stay there.")
                    Text("If you don't know this device, or someone may have used it unlocked, removing isn't enough: they could add one again. Then make a new account and tell your contacts.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    busy = true
                    scope.launch {
                        attempt({ error = it }) {
                            val open = engine.messenger.removeDevice(d.id).groupsOpen
                            done = "$name is removed." + if (open.isEmpty()) "" else
                                " Only an admin can change the key of ${open.joinToString()}. Ask one to rename the group: that makes a new key."
                            again++
                        }
                        busy = false
                    }
                }) { Text("Remove device", color = LocalTokens.current.danger) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

/** Another device removed this phone from the account (PROTOCOL §4.7.1). Nothing is erased by itself. */
@Composable
fun RemovedScreen(engine: Engine) {
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Scaffold { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("This phone was removed from your account", style = MaterialTheme.typography.headlineSmall)
            Text("Another of your devices removed it. No new messages arrive here, and the chats on it stay closed.", style = MaterialTheme.typography.bodyLarge)
            Text("If that wasn't you, someone else may have your 24 words. Make a new account and tell your contacts.", style = MaterialTheme.typography.bodyLarge)
            OutlinedButton(onClick = { asking = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text("Erase the account from this phone", color = LocalTokens.current.danger)
            }
            ErrorText(error)
        }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Erase the account from this phone?") },
            text = { Text("This erases its messages, contacts and files from this phone. It can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    scope.launch { attempt({ error = it }) { engine.messenger.eraseRemovedAccount(); engine.drafts.forget(); engine.groupsQuestion.forget(); engine.refreshStatus() } }
                }) { Text("Erase", color = LocalTokens.current.danger) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
        )
    }
}
