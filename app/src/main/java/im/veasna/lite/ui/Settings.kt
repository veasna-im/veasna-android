package im.veasna.lite.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.RadioButton
import androidx.compose.ui.unit.dp
import androidx.core.graphics.scale
import im.veasna.lite.BuildConfig
import im.veasna.lite.ConnectionService
import im.veasna.lite.data.Engine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
private fun Page(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(topBar = { Bar(title, onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
        }
    }
}

@Composable
private fun Toggle(label: String, hint: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = hint?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    )
}

@Composable
private fun Link(label: String, hint: String? = null, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = hint?.let { { Text(it) } },
        modifier = Modifier.clickable(onClick = onClick),
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** A picked picture as a 512 × 512 JPEG, cut to a square. Re-encoding drops all metadata. */
private fun squareJpeg(context: android.content.Context, uri: Uri): ByteArray {
    val src: Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, _, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val side = minOf(src.width, src.height)
    val sq = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
    val out = sq.scale(512, 512)
    return ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}

@Composable
fun SettingsScreen(
    engine: Engine,
    onBack: () -> Unit,
    onBackup: () -> Unit,
    onDevices: () -> Unit,
    onBlocked: () -> Unit,
    onNetwork: () -> Unit,
    onRelays: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var again by remember { mutableIntStateOf(0) }
    val tick = changes(engine) { it.kind == "profile" || it.kind == "badges" }
    val me by load(tick, again) { engine.messenger.person("") }
    val relayTick = changes(engine) { it.kind == "relay_admin" }
    val relays by load(relayTick) { engine.messenger.relayAdminRelays() }
    val standing by load(again) { engine.messenger.repStanding() }
    var name by remember { mutableStateOf<String?>(null) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var settings by remember { mutableStateOf(engine.messenger.getSettings()) }
    var stay by remember { mutableStateOf(ConnectionService.wanted(context)) }
    var wanted by remember { mutableStateOf("") }
    val p = me?.getOrNull()
    LaunchedEffect(p?.name) { if (name == null && p != null) name = p.name }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null && p != null) scope.launch {
            attempt({ error = it }) {
                val jpeg = withContext(Dispatchers.Default) { squareJpeg(context, uri) }
                engine.messenger.setProfile(p.name, jpeg, false)
                again++
            }
        }
    }
    Page("Settings", onBack) {
        if (p != null) {
            ProfileTop(engine, p)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Text(if (p.avatar != null) "Change picture" else "Add a picture")
                }
                if (p.avatar != null) {
                    TextButton(onClick = {
                        scope.launch { attempt({ error = it }) { engine.messenger.setProfile(p.name, ByteArray(0), true); again++ } }
                    }) { Text("Remove picture") }
                }
            }
            OutlinedTextField(
                value = name ?: "",
                onValueChange = { name = it.take(64); nameError = null },
                label = { Text("Your name") },
                singleLine = true,
                isError = nameError != null,
                // Here and not in the page's error line, which is further down than a phone shows.
                supportingText = nameError?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth(),
            )
            if (name != null && name != p.name) {
                Button(onClick = {
                    scope.launch { attempt({ nameError = it }) { engine.messenger.setProfile(name ?: "", ByteArray(0), false); again++ } }
                }) { Text("Save name") }
            }
        }
        val s = standing?.getOrNull()
        if (s != null) {
            s.endorsementsLeft?.let { Text("You can endorse $it more people this month.", style = MaterialTheme.typography.bodyMedium) }
            if (s.mayPick.isNotEmpty()) {
                SectionTitle("Your @@name")
                Text(
                    if (s.name == null) "You can pick a @@name that others can find you by." else "Your @@name is @@${s.name}. You can change it.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                val problem = if (wanted.isBlank()) "" else engine.messenger.nameProblem(wanted, s.level)
                OutlinedTextField(
                    value = wanted,
                    onValueChange = { wanted = it.removePrefix("@").removePrefix("@").take(32) },
                    label = { Text("@@name") },
                    prefix = { Text("@@") },
                    singleLine = true,
                    isError = problem.isNotEmpty(),
                    supportingText = { if (problem.isNotEmpty()) Text(problem) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(enabled = wanted.isNotBlank() && problem.isEmpty(), onClick = {
                    scope.launch { attempt({ error = it }) { engine.messenger.pickName(wanted); wanted = ""; again++ } }
                }) { Text("Use this name") }
            } else if (s.name != null) {
                SectionTitle("Your @@name")
                Text("Your @@name is @@${s.name}.", style = MaterialTheme.typography.bodyMedium)
            }
            if (s.name != null) NameCertBox(engine, "", own = true, tick = again)
        }
        if (p != null) DirectorySettings(engine, hasPicture = p.avatar != null)
        ErrorText(error)
        SectionTitle("Notifications")
        Toggle("Notify me of new messages", null, settings.notify) {
            scope.launch { attempt({ error = it }) { engine.messenger.setNotify(it, settings.notifyText); settings = engine.messenger.getSettings() } }
        }
        Toggle("Show the message text", "Off: notifications only say who wrote.", settings.notifyText) {
            scope.launch { attempt({ error = it }) { engine.messenger.setNotify(settings.notify, it); settings = engine.messenger.getSettings() } }
        }
        Toggle(
            "Stay connected in the background",
            "Messages arrive while the app is closed. Uses a little more battery.",
            stay,
        ) { stay = it; ConnectionService.setWanted(context, it) }
        LastSeenSetting(engine)
        SectionTitle("Account")
        Link("Back up your 24 words", if (settings.backedUp) null else "Not done yet", onBackup)
        Link("Devices", "Use your account on another phone or computer", onDevices)
        Link("Blocked people", null, onBlocked)
        Link("Network", "Relays and the local network", onNetwork)
        if (relays?.getOrNull().orEmpty().isNotEmpty()) {
            Link("Relays you run", "See how your relays are doing", onRelays)
        }
        SectionTitle("About")
        Text("Veasna Lite ${BuildConfig.VERSION_NAME}. Free software under the MIT licence.", style = MaterialTheme.typography.bodyMedium)
        // Licences of the built-in sticker packs (PROTOCOL §5.6).
        val context = androidx.compose.ui.platform.LocalContext.current
        Stickers.credits(context).forEach { cr ->
            Text(cr.credit, style = MaterialTheme.typography.bodySmall)
            if (cr.licenceUrl.isNotEmpty()) TextButton(onClick = {
                runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(cr.licenceUrl))) }
            }) { Text("Sticker licence") }
        }
    }
}

@Composable
fun BlockedScreen(engine: Engine, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var again by remember { mutableIntStateOf(0) }
    val list by load(again) { engine.messenger.contacts().filter { it.state == "blocked" } }
    var error by remember { mutableStateOf<String?>(null) }
    Page("Blocked people", onBack) {
        val l = list?.getOrNull().orEmpty()
        if (list != null && l.isEmpty()) Text("You haven't blocked anyone.", style = MaterialTheme.typography.bodyLarge)
        l.forEach { c ->
            ListItem(
                headlineContent = { Text(c.name) },
                supportingContent = { Text(c.fingerprint) },
                trailingContent = {
                    TextButton(onClick = {
                        scope.launch { attempt({ error = it }) { engine.messenger.unblockContact(c.rootHex); again++ } }
                    }) { Text("Unblock") }
                },
            )
        }
        if (l.isNotEmpty()) Text("Once unblocked, they are no longer a contact. Either of you can send a new request.", style = MaterialTheme.typography.bodyMedium)
        ErrorText(error)
    }
}

@Composable
fun NetworkScreen(engine: Engine, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val start = remember { engine.messenger.getSettings() }
    var relays by remember { mutableStateOf(start.relays.joinToString("\n")) }
    var mailboxes by remember { mutableStateOf(start.mailboxes.joinToString("\n")) }
    var lan by remember { mutableStateOf(start.lan) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }
    val conn by load(saved) { engine.messenger.connection() }
    Page("Network", onBack) {
        val c = conn?.getOrNull()
        if (c != null) {
            Text(
                (if (c.online) "Connected" else "Offline") +
                    ". ${c.relays} relays, ${c.mailboxes} offline-message relays" +
                    (c.relayListSeq?.let { ", relay list $it" } ?: "") + ".",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Toggle("Find devices on this Wi-Fi", "Your own devices and contacts on the same network connect directly.", lan) { lan = it }
        Text(
            "Most people leave the fields below empty: Veasna Lite then uses the relays in the signed relay list.",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
            value = relays,
            onValueChange = { relays = it },
            label = { Text("Extra relays, one per line") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = mailboxes,
            onValueChange = { mailboxes = it },
            label = { Text("Offline-message relays (address#id), one per line") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        ErrorText(error)
        if (saved) Text("Saved. Veasna Lite reconnected.", style = MaterialTheme.typography.bodyMedium, color = LocalTokens.current.ok)
        Button(onClick = {
            scope.launch {
                attempt({ error = it }) {
                    engine.messenger.setNetwork(
                        relays.lines().map { it.trim() }.filter { it.isNotEmpty() },
                        mailboxes.lines().map { it.trim() }.filter { it.isNotEmpty() },
                        lan,
                    )
                    saved = true
                }
            }
        }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Save and reconnect") }
    }
}

/** Last seen & online (PROTOCOL §9.8): who may see it. Saved at once. */
@Composable
private fun LastSeenSetting(engine: Engine) {
    val scope = rememberCoroutineScope()
    var who by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { who = runCatching { engine.messenger.statusVisibility() }.getOrNull() }
    SectionTitle("Last seen & online")
    Text(
        "Who can see when you're online. If you hide yours, you won't see anyone else's either.",
        style = MaterialTheme.typography.bodySmall,
    )
    Column(Modifier.selectableGroup()) {
        listOf("everybody" to "Everybody", "contacts" to "My contacts", "nobody" to "Nobody").forEach { (value, label) ->
            ListItem(
                headlineContent = { Text(label) },
                leadingContent = { RadioButton(selected = who == value, onClick = null) },
                modifier = Modifier.selectable(selected = who == value, role = Role.RadioButton) {
                    scope.launch {
                        attempt({ error = it }) {
                            engine.messenger.setStatusVisibility(value)
                            who = value
                        }
                    }
                },
            )
        }
    }
    ErrorText(error)
}
