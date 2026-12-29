package im.veasna.lite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import im.veasna.core.ContactView
import im.veasna.core.GroupView
import im.veasna.core.MessageView
import im.veasna.core.SearchHitView
import im.veasna.lite.data.Engine
import im.veasna.lite.data.plain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** What the last message of a chat says, in a few words. */
fun preview(m: MessageView?): String = when {
    m == null -> ""
    m.deleted -> "Message deleted"
    m.voice != null -> (if (m.outgoing) "You sent " else "") + "a voice message"
    m.sticker != null -> (if (m.outgoing) "You sent " else "") + "a sticker " + m.text.trim()
    m.file != null -> (if (m.outgoing) "You sent " else "") + "a file: " + m.file!!.fileName
    m.poll != null -> (if (m.outgoing) "You: " else "") + "Poll: " + m.text
    else -> (if (m.outgoing) "You: " else "") + oneLine(m.text)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsScreen(
    engine: Engine,
    /** Opens a chat, at a message when one was found. */
    onOpen: (rootHex: String, at: Long?) -> Unit,
    onAdd: () -> Unit,
    onAddLink: () -> Unit,
    onNewGroup: () -> Unit,
    onSettings: () -> Unit,
    onBackup: () -> Unit,
    onDrop: () -> Unit,
    onNearby: () -> Unit,
    onDevices: (remove: String?) -> Unit,
) {
    val tick = changes(engine)
    val list by load(tick) { chatList(engine) }
    val status by load(tick) { engine.messenger.status() }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Chats", modifier = Modifier.semantics { heading() }) },
                actions = {
                    IconButton(onClick = { searching = !searching; query = "" }) {
                        Icon(
                            if (searching) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = if (searching) "Close search" else "Search messages",
                        )
                    }
                    IconButton(onClick = onAddLink) {
                        Icon(Icons.Filled.Link, contentDescription = "Add from a link: contacts, relay invites, new devices")
                    }
                    IconButton(onClick = onNewGroup) { Icon(Icons.Filled.GroupAdd, contentDescription = "New group") }
                    IconButton(onClick = onNearby) { Icon(Icons.Filled.WifiTethering, contentDescription = "Nearby: chat with people on this Wi-Fi") }
                    IconButton(onClick = onDrop) { Icon(Icons.Filled.Devices, contentDescription = "Quick Drop: send files to your other devices") }
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
                },
            )
        },
        floatingActionButton = {
            if (!searching) {
                ExtendedFloatingActionButton(
                    onClick = onAdd,
                    icon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
                    text = { Text("Add contact") },
                )
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            ConnectionLine(engine)
            if (status?.getOrNull()?.backedUp == false) {
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Write down your 24 words, so you can get your account back if you lose this phone.",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = onBackup) { Text("Back up") }
                    }
                }
            }
            if (searching) {
                SearchPane(engine, query, { query = it }, onOpen)
                return@Column
            }
            val (contacts, groups) = list?.getOrNull() ?: return@Column
            val visible = contacts.filter { it.state != "blocked" }
            LazyColumn(Modifier.fillMaxSize()) {
                // Always there and never empty, so that a question that comes is seen at the top and
                // moves nothing for someone who has scrolled down.
                item(key = "devices") {
                    Column(Modifier.fillMaxWidth().heightIn(min = 1.dp)) { DeviceCards(engine, onDevices) }
                }
                if (visible.isEmpty()) item(key = "empty") {
                    Centered {
                        Text("No contacts yet.", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Tap Add contact to share your link or QR code, or to chat with Jassica, the test contact.",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
                items(visible, key = { it.rootHex }) { c ->
                    ChatRow(engine, c, groups[c.rootHex]) { onOpen(c.rootHex, null) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
fun ChatRow(engine: Engine, c: ContactView, group: GroupView? = null, onClick: () -> Unit) {
    val line = when {
        group != null -> group.last?.let { "${senderName(group, it)}: ${preview(it).removePrefix("You: ")}" } ?: memberLine(group)
        c.state == "requested_in" -> "Wants to chat with you"
        c.state == "requested_out" -> "Waiting for them to accept"
        else -> preview(c.last)
    }
    val unread = c.unread.toInt()
    val muted = isMuted(c.mutedUntilMs)
    val time = c.last?.hlcMs?.let { timeOf(it) } ?: ""
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)
            .clearAndSetSemantics {
                contentDescription = buildString {
                    append(c.name)
                    if (muted) append(", muted")
                    if (unread > 0) append(", $unread unread")
                    if (line.isNotEmpty()) append(". $line")
                    if (time.isNotEmpty()) append(". $time")
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(engine, c.rootHex, c.name, c.avatar)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NameWithCheck(c.name, c.badges)
                        if (muted) Text(" 🔕", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text(time, style = MaterialTheme.typography.bodySmall, color = LocalTokens.current.text2)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (c.state == "requested_in") MaterialTheme.colorScheme.primary else LocalTokens.current.text2,
                    fontWeight = if (unread > 0 || c.state == "requested_in") FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (unread > 0) {
                    Box(
                        Modifier.padding(start = 8.dp).size(24.dp).background(
                            if (muted) LocalTokens.current.text2 else MaterialTheme.colorScheme.primary,
                            CircleShape,
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (unread > 99) "99+" else unread.toString(),
                            color = if (muted) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}

/** One line on how this phone is connected, refreshed every few seconds. */
@Composable
fun ConnectionLine(engine: Engine) {
    var text by remember { mutableStateOf("") }
    var ok by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            val c = engine.messenger.connection()
            val waiting = c?.waiting?.toInt() ?: 0
            ok = c?.online == true
            text = when {
                c == null -> "Starting…"
                !c.online -> "Offline. Messages will go out when you're back online."
                waiting > 0 -> "Connected. Sending $waiting message${if (waiting == 1) "" else "s"}…"
                else -> "Connected"
            }
            delay(3000)
        }
    }
    if (ok && text == "Connected") return
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (ok) LocalTokens.current.text2 else LocalTokens.current.danger,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** A message that was found: in a group, who wrote it stands first. */
internal fun foundLine(group: Boolean, sender: String, outgoing: Boolean, words: String): String =
    if (group && !outgoing) sender.ifBlank { "Someone" } + ": " + words else words

@Composable
private fun SearchPane(engine: Engine, query: String, onQuery: (String) -> Unit, onOpen: (String, Long?) -> Unit) {
    // The last answer, and what was asked.
    var answer by remember { mutableStateOf<Pair<String, List<SearchHitView>>?>(null) }
    var trouble by remember { mutableStateOf<String?>(null) }
    val asked = query.trim()
    // Starts when the person stops typing. A new letter ends the one before, so an old answer never counts.
    LaunchedEffect(asked) {
        trouble = null
        if (asked.length < 2) {
            answer = null
            return@LaunchedEffect
        }
        delay(250)
        try {
            val found = engine.messenger.search(asked)
            ensureActive()
            answer = asked to found
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            trouble = e.plain
        }
    }
    val chats by load(Unit) { chatList(engine) }
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        label = { Text("Search chats and messages") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    )
    ErrorText(trouble)
    val q = asked.lowercase()
    val groups = chats?.getOrNull()?.second.orEmpty()
    val people = if (q.length < 2) emptyList() else chats?.getOrNull()?.first.orEmpty().filter { it.state != "blocked" && it.name.lowercase().contains(q) }
    val found = answer?.second.orEmpty()
    LazyColumn(Modifier.fillMaxSize()) {
        if (people.isNotEmpty()) {
            item { Box(Modifier.padding(horizontal = 16.dp)) { SectionTitle("Chats") } }
            items(people, key = { "p" + it.rootHex }) { c -> ChatRow(engine, c, groups[c.rootHex]) { onOpen(c.rootHex, null) } }
        }
        if (found.isNotEmpty()) {
            item { Box(Modifier.padding(horizontal = 16.dp)) { SectionTitle("Messages") } }
            items(found, key = { "m" + it.message.id }) { h ->
                Column(
                    Modifier.fillMaxWidth().clickable { onOpen(h.rootHex, h.message.id) }.padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row {
                        Text(h.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(timeOf(h.message.hlcMs), style = MaterialTheme.typography.bodySmall, color = LocalTokens.current.text2)
                    }
                    Text(foundLine(h.group, h.sender, h.message.outgoing, preview(h.message)), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        if (q.length >= 2 && people.isEmpty() && found.isEmpty() && trouble == null) {
            item { Centered { Text(if (answer?.first == asked) "Nothing found for \"$asked\"." else "Searching…") } }
        }
    }
}

@Composable
fun RequestCard(engine: Engine, c: ContactView, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    Card(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${c.name} wants to chat with you.", style = MaterialTheme.typography.titleMedium)
            if (c.note.isNotBlank()) Text("“${c.note}”", style = MaterialTheme.typography.bodyLarge)
            Text("Accept only if you know who this is. Fingerprint: ${c.fingerprint}", style = MaterialTheme.typography.bodyMedium)
            ErrorText(error)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Button(onClick = {
                    scope.launch { attempt({ error = it }) { engine.messenger.acceptContact(c.rootHex); onDone() } }
                }) { Text("Accept") }
                OutlinedButton(onClick = {
                    scope.launch { attempt({ error = it }) { engine.messenger.blockContact(c.rootHex); onDone() } }
                }) { Text("Block") }
            }
        }
    }
}
