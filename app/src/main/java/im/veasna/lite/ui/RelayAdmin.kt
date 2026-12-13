package im.veasna.lite.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import im.veasna.core.AdminActionView
import im.veasna.core.MailUsageView
import im.veasna.core.RelayStatsView
import im.veasna.lite.data.Engine
import kotlinx.coroutines.launch
import java.net.URI

private fun host(url: String): String = runCatching { URI(url).host }.getOrNull() ?: url

/** Relays you run (PROTOCOL §9.7): the linked relays, and linking one with its invite. */
@Composable
fun RelaysScreen(engine: Engine, startLink: String?, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var again by remember { mutableIntStateOf(0) }
    val relays by load(again) { engine.messenger.relayAdminRelays() }
    var link by remember { mutableStateOf(startLink.orEmpty()) }
    var scanning by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun linkIt(text: String) {
        busy = true
        scope.launch {
            attempt({ error = it }) {
                val r = engine.messenger.relayAdminLink(text.trim())
                link = ""
                again++
                onOpen(r.relayUrl)
            }
            busy = false
        }
    }
    RelayPage("Relays you run", onBack) {
        Text(
            "If you run a Veasna relay, link it here to see how it is doing and who uses how much of its mail space. " +
                "It never shows what messages say or who sent them.",
            style = MaterialTheme.typography.bodyLarge,
        )
        relays?.getOrNull().orEmpty().forEach { r ->
            ListItem(
                headlineContent = { Text(host(r.relayUrl)) },
                supportingContent = { if (r.version.isNotBlank()) Text("Version ${r.version}") },
                modifier = Modifier.clickable(onClickLabel = "Open ${host(r.relayUrl)}") { onOpen(r.relayUrl) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        SectionTitle("Link a relay")
        Text(
            "On the relay's computer, run veasna-relay admin invite. Scan the code it shows, or paste its link. It works once, for 15 minutes.",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (scanning) {
            QrScanner { scanning = false; linkIt(it) }
            TextButton(onClick = { scanning = false }) { Text("Cancel") }
        } else {
            OutlinedTextField(
                value = link,
                onValueChange = { link = it },
                label = { Text("Admin invite link") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { linkIt(link) }, enabled = !busy && link.isNotBlank(), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (busy) "Linking…" else "Link relay")
            }
            OutlinedButton(onClick = { scanning = true; error = null }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Scan the code")
            }
        }
        ErrorText(error)
    }
}

@Composable
private fun RelayPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(topBar = { Bar(title, onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
        }
    }
}

/** One relay: its stats, mail use, admins and log. */
@Composable
fun RelayScreen(engine: Engine, relay: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val run: (String, String, String, (AdminActionView) -> Unit) -> Unit = { action, target, label, after ->
        scope.launch {
            note = null
            attempt({ error = it }) {
                val d = engine.messenger.relayAdminAction(relay, action, target, label)
                note = RelayWords.done(action, d.changed.toLong(), d.bytes.toLong())
                tick++
                after(d)
            }
        }
    }
    val tabs = listOf("Overview", "Mail use", "Admins", "Log")
    Scaffold(topBar = { Bar(host(relay), onBack) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i; note = null; error = null }, text = { Text(t) }) }
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    note?.let {
                        Text(
                            it,
                            color = LocalTokens.current.ok,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    ErrorText(error)
                    when (tab) {
                        0 -> Overview(engine, relay, tick, run)
                        1 -> MailUse(engine, relay, tick, run)
                        2 -> Admins(engine, relay, tick, run, onBack)
                        else -> Log(engine, relay, tick)
                    }
                }
            }
        }
    }
}

private typealias Run = (String, String, String, (AdminActionView) -> Unit) -> Unit

@Composable
private fun Loading(result: Result<*>?, retry: () -> Unit) {
    val e = result?.exceptionOrNull()
    if (e == null) {
        Text("Asking the relay…", style = MaterialTheme.typography.bodyLarge)
    } else {
        ErrorText(e.message ?: "Couldn't reach the relay.")
        OutlinedButton(onClick = retry) { Text("Try again") }
    }
}

@Composable
private fun Stat(label: String, value: String, sub: String?) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = LocalTokens.current.text2)
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        if (!sub.isNullOrBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = LocalTokens.current.text2)
    }
}

@Composable
private fun Chart(title: String, values: List<Long>) {
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val describe = if (values.isEmpty()) "no data yet" else "now ${RelayWords.count(values.last())}, highest ${RelayWords.count(values.max())}"
    val line = MaterialTheme.colorScheme.primary
    Text(title, style = MaterialTheme.typography.titleSmall)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
            .semantics { contentDescription = "$title: $describe" },
    ) {
        if (values.size < 2) return@Canvas
        val step = size.width / (values.size - 1)
        val h = size.height - 4f
        for (i in 1 until values.size) {
            drawLine(
                line,
                Offset((i - 1) * step, 2f + h - h * values[i - 1] / max),
                Offset(i * step, 2f + h - h * values[i] / max),
                strokeWidth = 4f,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Overview(engine: Engine, relay: String, tick: Int, run: Run) {
    var range by remember { mutableStateOf("day") }
    var again by remember { mutableIntStateOf(0) }
    val data by load(tick, range, again) { engine.messenger.relayAdminStats(relay, range) }
    val s: RelayStatsView = data?.getOrNull() ?: return Loading(data) { again++ }
    val stats = buildList {
        add(Triple("Running for", RelayWords.uptime(s.uptimeSecs.toLong()), "Version ${s.version}"))
        add(Triple("Connected now", RelayWords.count(s.connections.toLong()), "Highest ${RelayWords.count(s.peakConnections.toLong())}"))
        add(Triple("Traffic in", sizeOf(s.bytesIn), "${sizeOf(s.bytesOut)} out"))
        if (s.hasMailbox) {
            add(Triple(
                "Mailboxes",
                RelayWords.count(s.mailboxes.toLong()),
                (if (s.maxMailboxes > 0u) "of ${RelayWords.count(s.maxMailboxes.toLong())} · " else "") + "${RelayWords.count(s.online.toLong())} online",
            ))
            add(Triple(
                "Mail waiting",
                RelayWords.count(s.mail.toLong()),
                sizeOf(s.mailBytes) + RelayWords.percent(s.mailBytes.toLong(), s.maxMailBytes.toLong()).let { if (it.isEmpty()) "" else " · $it full" },
            ))
            add(Triple("Mail in since start", RelayWords.count(s.put.toLong()), "${RelayWords.count(s.fetched.toLong())} collected"))
        }
    }
    stats.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            pair.forEach { (label, value, sub) -> Box(Modifier.weight(1f).fillMaxHeight()) { Stat(label, value, sub) } }
            if (pair.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        }
    }
    if (s.certExpiresMs > 0) {
        val days = ((s.certExpiresMs - System.currentTimeMillis()) / 86_400_000L)
        if (days < 14) {
            Text(
                "The relay's certificate runs out in $days ${if (days == 1L) "day" else "days"}. Renew it soon, or apps can't connect.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
    SectionTitle("History")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = range == "day", onClick = { range = "day" }, label = { Text("Last day") })
        FilterChip(selected = range == "month", onClick = { range = "month" }, label = { Text("Last month") })
    }
    if (s.history.size < 2) {
        Text("History builds up while the relay runs.", style = MaterialTheme.typography.bodyMedium)
    } else {
        val per = if (range == "day") "per minute" else "per hour"
        Chart("Connected", s.history.map { it.connections.toLong() })
        Chart("Mail waiting", s.history.map { it.mail.toLong() })
        Chart("Mail in, $per", s.history.map { it.put.toLong() })
        Chart("Mail refused, $per", s.history.map { it.refused.toLong() })
    }
    if (s.refused.isNotEmpty()) {
        SectionTitle("Mail refused since start")
        s.refused.forEach { c ->
            ListItem(
                headlineContent = { Text(RelayWords.refusal(c.name)) },
                trailingContent = { Text(RelayWords.count(c.count.toLong()), fontWeight = FontWeight.SemiBold) },
            )
        }
    }
    SectionTitle("Maintenance")
    OutlinedButton(onClick = { run("reload", "", "") {} }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Reload lists and files") }
    if (s.hasMailbox) {
        OutlinedButton(onClick = { run("prune", "", "") {} }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Remove expired mail now") }
    }
}

private data class Ask(val row: MailUsageView, val action: String, val question: String, val yes: String)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MailUse(engine: Engine, relay: String, tick: Int, run: Run) {
    val scope = rememberCoroutineScope()
    var sort by remember { mutableStateOf("bytes") }
    var offset by remember { mutableIntStateOf(0) }
    var again by remember { mutableIntStateOf(0) }
    val names = remember { mutableStateMapOf<String, String>() }
    var ask by remember { mutableStateOf<Ask?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    val page by load(tick, sort, offset, again) { engine.messenger.relayAdminUsage(relay, sort, offset.toUInt(), 50u) }
    Text("Messages each account has waiting on this relay. Only sizes and times are shown.", style = MaterialTheme.typography.bodyLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("bytes" to "Most space", "mail" to "Most messages", "oldest" to "Oldest mail", "last_seen" to "Last seen", "registered" to "Newest")
            .forEach { (id, label) -> FilterChip(selected = sort == id, onClick = { sort = id; offset = 0 }, label = { Text(label) }) }
    }
    val p = page?.getOrNull() ?: return Loading(page) { again++ }
    if (p.rows.isEmpty()) Text("No one keeps a mailbox here yet.", style = MaterialTheme.typography.bodyLarge)
    p.rows.forEach { r ->
        val who = RelayWords.who(r.me, r.contactName, r.atName.ifBlank { names[r.rootHex].orEmpty() }, r.rootHex)
        val tags = listOfNotNull(if (r.visitor) "visitor" else null, if (r.badge) "badge" else null, if (!r.secured) "not secured" else null)
        ListItem(
            headlineContent = { Text(who, fontWeight = FontWeight.SemiBold) },
            supportingContent = {
                Column {
                    Text(
                        "${RelayWords.count(r.mail.toLong())} messages · ${sizeOf(r.bytes)}" +
                            RelayWords.percent(r.bytes.toLong(), r.maxBytes.toLong()).let { if (it.isEmpty()) "" else " ($it of limit)" },
                    )
                    Text(
                        (if (r.oldestMs > 0) "Oldest ${RelayWords.ago(r.oldestMs)}" else "Nothing waiting") +
                            " · seen ${RelayWords.ago(r.lastSeenMs)}" + if (tags.isEmpty()) "" else " · ${tags.joinToString(" · ")}",
                    )
                }
            },
            modifier = Modifier.clickable(onClickLabel = "Actions for $who") { open = if (open == r.rootHex) null else r.rootHex },
        )
        if (open == r.rootHex) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 16.dp)) {
                if (!r.me && r.contactName.isBlank() && r.atName.isBlank() && names[r.rootHex] == null) {
                    TextButton(onClick = { scope.launch { names[r.rootHex] = runCatching { engine.messenger.relayAdminName(r.rootHex) }.getOrDefault("") } }) {
                        Text("Look up name")
                    }
                }
                OutlinedButton(enabled = r.mail > 0u, onClick = {
                    ask = Ask(r, "clear_mailbox", "Remove the ${RelayWords.count(r.mail.toLong())} messages waiting for $who? They never get them.", "Remove messages")
                }) { Text("Clear") }
                OutlinedButton(onClick = {
                    ask = Ask(r, "drop_mailbox", "Remove $who's mailbox and everything in it? Their app makes a new one the next time it connects.", "Remove mailbox")
                }) { Text("Remove") }
                if (!r.me) {
                    OutlinedButton(
                        onClick = {
                            ask = Ask(r, "block_root", "Block $who from this relay? Their mailbox is removed and they can't make a new one until you unblock them.", "Block account")
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Block") }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
    if (p.total > 0u) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${offset + 1}–${offset + p.rows.size} of ${RelayWords.count(p.total.toLong())}", modifier = Modifier.weight(1f))
            TextButton(enabled = offset > 0, onClick = { offset = (offset - 50).coerceAtLeast(0) }) { Text("Previous") }
            TextButton(enabled = offset + p.rows.size < p.total.toInt(), onClick = { offset += 50 }) { Text("Next") }
        }
    }
    ask?.let { a ->
        AlertDialog(
            onDismissRequest = { ask = null },
            text = { Text(a.question) },
            confirmButton = {
                TextButton(onClick = {
                    ask = null
                    run(a.action, if (a.action == "block_root") a.row.rootHex else a.row.mailboxHex, "") {}
                }) { Text(a.yes) }
            },
            dismissButton = { TextButton(onClick = { ask = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Admins(engine: Engine, relay: String, tick: Int, run: Run, gone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var again by remember { mutableIntStateOf(0) }
    val data by load(tick, again) { engine.messenger.relayAdminAdmins(relay) }
    var label by remember { mutableStateOf("") }
    var invite by remember { mutableStateOf("") }
    var unlinking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val d = data?.getOrNull() ?: return Loading(data) { again++ }
    SectionTitle("Admins")
    d.admins.forEach { a ->
        ListItem(
            headlineContent = { Text(a.label.ifBlank { "Unnamed device" }) },
            supportingContent = {
                Text(if (a.you) "This phone" else if (a.lastUsedMs > 0) "Last used ${RelayWords.ago(a.lastUsedMs)}" else "Not used yet")
            },
            trailingContent = {
                if (!a.you) {
                    TextButton(onClick = { run("revoke", a.idHex, "") {} }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                }
            },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
    OutlinedTextField(
        value = label,
        onValueChange = { label = it.take(64) },
        label = { Text("Name for the new admin") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedButton(onClick = { run("invite", "", label.trim()) { invite = it.invite } }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        Text("Invite another admin")
    }
    if (invite.isNotBlank()) {
        Text("Open this link in Veasna Lite or Nokor IM on the other device within 15 minutes. It works once.", style = MaterialTheme.typography.bodyMedium)
        QrImage(invite, "QR code of the admin invite")
        Button(onClick = { clipboard.setText(AnnotatedString(invite)) }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Copy link") }
    }
    if (d.blocks.isNotEmpty()) {
        SectionTitle("Blocked")
        d.blocks.forEach { b ->
            ListItem(
                headlineContent = { Text("${if (b.kind == "account") "Account" else "Device"} ${RelayWords.shortKey(b.idHex)}") },
                supportingContent = { Text("Since ${RelayWords.ago(b.atMs)}") },
                trailingContent = {
                    TextButton(onClick = { run(if (b.kind == "account") "unblock_root" else "unblock_endpoint", b.idHex, "") {} }) { Text("Unblock") }
                },
            )
        }
    }
    SectionTitle("This phone")
    OutlinedButton(
        onClick = { unlinking = true },
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth().height(52.dp),
    ) { Text("Unlink this relay") }
    ErrorText(error)
    if (unlinking) {
        AlertDialog(
            onDismissRequest = { unlinking = false },
            text = { Text("Stop managing this relay from this phone? You need a new invite to link it again.") },
            confirmButton = {
                TextButton(onClick = {
                    unlinking = false
                    scope.launch { attempt({ error = it }) { engine.messenger.relayAdminUnlink(relay); gone() } }
                }) { Text("Unlink") }
            },
            dismissButton = { TextButton(onClick = { unlinking = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Log(engine: Engine, relay: String, tick: Int) {
    var again by remember { mutableIntStateOf(0) }
    val list by load(tick, again) { engine.messenger.relayAdminAudit(relay, 200u, 0L) }
    val l = list?.getOrNull() ?: return Loading(list) { again++ }
    if (l.isEmpty()) {
        Text("Nothing yet.", style = MaterialTheme.typography.bodyLarge)
        return
    }
    Text("Everything admins did on this relay, newest first. \"Host\" is someone on the relay's computer.", style = MaterialTheme.typography.bodyMedium)
    l.forEach { e ->
        ListItem(
            headlineContent = { Text(RelayWords.action(e.action)) },
            supportingContent = {
                Text(
                    listOfNotNull(
                        if (e.admin == "cli") "Host" else RelayWords.shortKey(e.admin),
                        RelayWords.ago(e.atMs),
                        e.target.takeIf { it.isNotBlank() }?.let { RelayWords.shortKey(it) },
                        e.detail.takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                )
            },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
