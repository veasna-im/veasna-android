package im.veasna.lite.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import im.veasna.core.NearbyPersonView
import im.veasna.core.NearbyStateView
import im.veasna.lite.data.Engine
import im.veasna.lite.data.plain
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Emoji to pick from for your Nearby card. */
private val EMOJI = listOf("👋", "😀", "🌴", "🌸", "☕", "🎧", "📚", "🐘", "🚲", "⭐")

/** One line under a person's name. */
fun nearbyLine(p: NearbyPersonView): String = when (p.status) {
    "asked" -> "Waved: “${p.waveText}”"
    "waiting" -> "You waved. Waiting for them to accept."
    "open" -> p.lastText.ifBlank { "Chat open" }
    else -> if (p.here) "Here now" else "Left"
}

/**
 * Nearby (PROTOCOL §6.6): chat with people on this Wi-Fi who have Nearby open, in Veasna Lite or
 * Nokor IM. Off until the person turns it on; on while this screen (or one of its chats) is open,
 * or up to 30 minutes after with "Stay visible".
 */
@Composable
fun NearbyScreen(engine: Engine, onBack: () -> Unit, onChat: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val tick = changes(engine) { it.kind == "nearby" }
    var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5000)
            again++
        }
    }
    val state by load(tick, again) { engine.messenger.nearbyState() }
    var editing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val leave = {
        scope.launch { engine.messenger.nearbyClose() }
        onBack()
    }
    BackHandler { leave() }

    Scaffold(topBar = { Bar("Nearby", { leave() }) }) { pad ->
        val s = state?.getOrNull()
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (s == null) return@Column
                if (!s.on || editing) {
                    NearbySetup(engine, s, if (s.on) "Save" else "Be visible on Nearby") {
                        editing = false
                        again++
                    }
                    return@Column
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Visible as ${s.emoji} ${s.name}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { editing = true }) { Text("Change") }
                }
                val left = ((s.visibleUntilMs - System.currentTimeMillis()) / 60000).toInt()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (left >= 0 && s.visibleUntilMs > 0) {
                        Text("Stays visible ${left + 1} min after you leave.", modifier = Modifier.align(Alignment.CenterVertically))
                        OutlinedButton(onClick = { scope.launch { runCatching { engine.messenger.nearbyStay(0u) }; again++ } }) { Text("Don't stay") }
                    } else {
                        OutlinedButton(onClick = { scope.launch { runCatching { engine.messenger.nearbyStay(30u) }; again++ } }) {
                            Text("Stay visible for 30 minutes")
                        }
                    }
                    OutlinedButton(onClick = { scope.launch { engine.messenger.nearbyStop(); again++ } }) {
                        Text("Stop", color = MaterialTheme.colorScheme.error)
                    }
                }
                Text(
                    "Anyone on this Wi-Fi who opens Nearby can see this name. Your chats are gone when you stop.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SectionTitle("People here")
                if (s.people.isEmpty()) {
                    Text(
                        "Nobody yet. People on this Wi-Fi show up here when they open Nearby in Veasna Lite or Nokor IM.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                s.people.forEach { p ->
                    PersonRow(p, onOpen = { onChat(p.keyHex) }) { answer ->
                        scope.launch {
                            error = null
                            try {
                                engine.messenger.nearbyAnswer(p.keyHex, answer)
                                if (answer == "accept") onChat(p.keyHex)
                            } catch (e: Exception) {
                                error = e.plain
                            }
                            again++
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                if (s.moreWaiting > 0u) Text("${s.moreWaiting} more waves waiting.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                ErrorText(error)
            }
        }
    }
}

@Composable
private fun NearbySetup(engine: Engine, s: NearbyStateView, action: String, done: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(s.name) }
    var emoji by remember { mutableStateOf(s.emoji.ifBlank { "👋" }) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Text(
        "Chat with people on this Wi-Fi who also have Nearby open, in Veasna Lite or Nokor IM. Your account isn't shared, and nothing is kept.",
        style = MaterialTheme.typography.bodyLarge,
    )
    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(40) },
        label = { Text("Name to show") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Text("Emoji", style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        EMOJI.forEach { e ->
            FilterChip(
                selected = emoji == e,
                onClick = { emoji = e },
                label = { Text(e) },
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Emoji $e"; selected = emoji == e },
            )
        }
    }
    Text(
        "Anyone on this Wi-Fi who opens Nearby can see this name. You see others only while you are visible.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ErrorText(error)
    Button(
        onClick = {
            busy = true
            error = null
            scope.launch {
                try {
                    engine.messenger.nearbyOpen(name, emoji)
                    done()
                } catch (e: Exception) {
                    error = e.plain
                }
                busy = false
            }
        },
        enabled = !busy && name.isNotBlank(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) { Text(action) }
}

@Composable
private fun PersonRow(p: NearbyPersonView, onOpen: () -> Unit, answer: (String) -> Unit) {
    val name = p.name.ifBlank { "Someone" }
    ListItem(
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${p.emoji} $name")
                if (p.unread > 0u) Badge { Text("${p.unread}") }
            }
        },
        supportingContent = { Text(nearbyLine(p)) },
        trailingContent = {
            if (p.status != "asked") {
                OutlinedButton(onClick = onOpen) { Text(if (p.status == "new") "Wave" else "Open") }
            }
        },
    )
    if (p.status == "asked") {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { answer("accept") }, modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = "Accept $name's wave" }) { Text("Accept") }
            OutlinedButton(onClick = { answer("ignore") }, modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = "Ignore $name's wave" }) { Text("Ignore") }
            OutlinedButton(onClick = { answer("block") }, modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = "Block $name" }) {
                Text("Block", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** A Nearby chat: a wave first, then messages once they accept; Add as contact when both tap it. */
@Composable
fun NearbyChatScreen(engine: Engine, keyHex: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val tick = changes(engine) { it.kind == "nearby" }
    var again by remember { mutableIntStateOf(0) }
    val state by load(tick, again) { engine.messenger.nearbyState() }
    val p = state?.getOrNull()?.people?.find { it.keyHex == keyHex }
    val messages by load(tick, again, p?.lastMs) { engine.messenger.nearbyMessages(keyHex) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    val all = messages?.getOrNull().orEmpty()
    LaunchedEffect(all.size) { if (all.isNotEmpty()) list.animateScrollToItem(all.size - 1) }
    val waving = p?.status == "new"
    val blocked = when {
        p == null -> "They left Nearby."
        p.status == "waiting" -> "You can write again once they accept your wave."
        p.status == "asked" -> "Accept their wave to chat."
        !p.here && p.status != "open" -> "They left Nearby."
        else -> null
    }

    Scaffold(topBar = { Bar(p?.let { "${it.emoji} ${it.name.ifBlank { "Someone" }}" } ?: "Nearby", onBack) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).imePadding()) {
            if (p?.status == "open") {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            note ?: when {
                                p.iOfferedContact && p.theyOfferContact -> "Added to your contacts."
                                p.iOfferedContact -> "Waiting for them to tap Add as contact too."
                                p.theyOfferContact -> "${p.name} wants to add you as a contact."
                                else -> "Want to keep in touch? Both of you tap Add as contact."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (!p.iOfferedContact) {
                            TextButton(onClick = {
                                scope.launch {
                                    try {
                                        val added = engine.messenger.nearbyAddContact(keyHex)
                                        note = if (added) "Added to your contacts." else "Sent. They are added once they tap Add as contact too."
                                    } catch (e: Exception) {
                                        error = e.plain
                                    }
                                    again++
                                }
                            }) { Text("Add as contact") }
                        }
                        TextButton(onClick = {
                            scope.launch {
                                runCatching { engine.messenger.nearbyAnswer(keyHex, "block") }
                                onBack()
                            }
                        }) { Text("Block", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), state = list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (all.isEmpty()) {
                    item {
                        Text(
                            if (waving) "Say hi. Your first message is a wave: they choose whether to chat." else "No messages yet.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
                items(all, key = { it.id }) { m ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = if (m.mine) Alignment.CenterEnd else Alignment.CenterStart) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (m.mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.widthIn(max = 320.dp),
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(m.text, style = MaterialTheme.typography.bodyLarge)
                                Text(timeOf(m.atMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.End))
                            }
                        }
                    }
                }
            }
            ErrorText(error)
            if (blocked != null) {
                Text(blocked, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            } else {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it.take(if (waving) 300 else 1000) },
                        placeholder = { Text(if (waving) "Say hi (a wave)" else "Write a message") },
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val t = text.trim()
                            scope.launch {
                                error = null
                                try {
                                    engine.messenger.nearbySend(keyHex, t)
                                    text = ""
                                } catch (e: Exception) {
                                    error = e.plain
                                }
                                again++
                            }
                        },
                        enabled = text.isNotBlank(),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(if (waving) "Wave" else "Send") }
                }
            }
        }
    }
}
