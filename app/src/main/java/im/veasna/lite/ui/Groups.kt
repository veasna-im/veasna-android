package im.veasna.lite.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import im.veasna.core.ContactView
import im.veasna.core.GroupView
import im.veasna.core.MessageView
import im.veasna.lite.data.Engine
import kotlinx.coroutines.launch

/** The most people in a group, you included. */
const val MAX_GROUP = 50

/** A group as a chat-list entry; its id stands wherever a chat takes a contact's root. */
fun GroupView.asChat(): ContactView = ContactView(
    rootHex = uidHex,
    name = title,
    state = "approved",
    note = "",
    fingerprint = "",
    safetyNumber = "",
    unread = if (left) 0u else unread,
    avatar = null,
    badges = 0u,
    last = last,
)

/** Contacts and groups together, newest chat first; requests stay on top. */
suspend fun chatList(engine: Engine): Pair<List<ContactView>, Map<String, GroupView>> {
    val groups = engine.messenger.groups()
    val all = engine.messenger.contacts() + groups.map { it.asChat() }
    val order = all.sortedWith(
        compareBy<ContactView> { if (it.state == "requested_in") 0 else 1 }.thenByDescending { it.last?.hlcMs ?: 0L },
    )
    return order to groups.associateBy { it.uidHex }
}

/** "4 people", or that you left. */
fun memberLine(g: GroupView): String = when {
    g.left -> "You left this group"
    g.members.size == 1 -> "Only you"
    else -> "${g.members.size} people"
}

/** Who wrote a group message: their contact name, else the name they sent. */
fun senderName(g: GroupView, m: MessageView): String {
    if (m.outgoing) return "You"
    val member = g.members.firstOrNull { it.rootHex == m.senderHex }
    return member?.name?.ifBlank { null } ?: m.senderName.ifBlank { null } ?: "Someone"
}

/** A new group (`uidHex` null), or a group's name and people, and leaving it. */
@Composable
fun GroupScreen(engine: Engine, uidHex: String?, onBack: () -> Unit, onDone: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val group by load(uidHex) { uidHex?.let { engine.messenger.group(it) } }
    val contacts by load(Unit) { engine.messenger.contacts().filter { it.state == "approved" } }
    val g = group?.getOrNull()
    var title by remember { mutableStateOf("") }
    val picked = remember { mutableStateListOf<String>() }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    LaunchedEffect(g?.uidHex, g?.updatedMs) {
        if (g != null) {
            title = g.title
            picked.clear()
            picked.addAll(g.members.filter { !it.me }.map { it.rootHex })
        }
    }
    val friends = contacts?.getOrNull().orEmpty()
    // Members who aren't your contacts stay listed, so they can be taken out.
    val strangers = g?.members.orEmpty().filter { m -> !m.me && friends.none { it.rootHex == m.rootHex } }
    val full = picked.size + 1 >= MAX_GROUP
    val before = g?.members.orEmpty().filter { !it.me }.map { it.rootHex }.sorted()
    val changed = g == null || title.trim() != g.title || picked.sorted() != before

    Scaffold(topBar = { Bar(if (uidHex == null) "New group" else "Group", onBack = onBack) }) { pad ->
        if (g?.left == true) {
            Column(Modifier.fillMaxSize().padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(g.title, style = MaterialTheme.typography.titleLarge)
                Text("You left this group. Its messages stay on this phone, and nothing new reaches you.", style = MaterialTheme.typography.bodyLarge)
            }
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            item {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(128); saved = "" },
                    label = { Text("Group name") },
                    placeholder = { Text("For example: Family") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                if (g != null) Text(memberLine(g), style = MaterialTheme.typography.bodyMedium, color = LocalTokens.current.text2, modifier = Modifier.padding(top = 4.dp))
                SectionTitle("People")
                Text(
                    "Up to $MAX_GROUP people, you included. Everyone in the group can add and remove people. " +
                        "Messages go straight to each person's phone or computer, so they arrive when both of you are online.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalTokens.current.text2,
                )
                if (friends.isEmpty() && contacts != null) Text("Add contacts first, then make a group with them.", modifier = Modifier.padding(vertical = 8.dp))
            }
            items(friends, key = { it.rootHex }) { c ->
                PickRow(engine, c.rootHex, c.name, c.avatar, null, c.rootHex in picked, enabled = c.rootHex in picked || !full) {
                    saved = ""
                    if (c.rootHex in picked) picked.remove(c.rootHex) else picked.add(c.rootHex)
                }
            }
            items(strangers, key = { "s" + it.rootHex }) { m ->
                PickRow(engine, m.rootHex, m.name.ifBlank { "Someone" }, null, "Not one of your contacts", m.rootHex in picked, enabled = true) {
                    saved = ""
                    if (m.rootHex in picked) picked.remove(m.rootHex) else picked.add(m.rootHex)
                }
            }
            item {
                if (full) Text("The group is full.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                ErrorText(error)
                if (saved.isNotEmpty()) Text(saved, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 4.dp))
                Button(
                    enabled = !busy && changed,
                    onClick = {
                        error = null
                        saved = ""
                        when {
                            title.isBlank() -> error = "Give the group a name."
                            picked.isEmpty() -> error = "Pick at least one contact."
                            else -> scope.launch {
                                busy = true
                                attempt({ error = it }) {
                                    if (g == null) {
                                        val made = engine.messenger.createGroup(title.trim(), picked.toList())
                                        onDone(made.uidHex)
                                    } else {
                                        val same = picked.sorted() == before
                                        engine.messenger.updateGroup(
                                            g.uidHex,
                                            if (title.trim() != g.title) title.trim() else null,
                                            if (same) null else picked.toList(),
                                        )
                                        saved = "Saved. Everyone in the group gets the change."
                                    }
                                }
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.padding(top = 12.dp).heightIn(min = 48.dp),
                ) {
                    Text(
                        when {
                            busy -> "Saving…"
                            g != null -> "Save changes"
                            picked.isEmpty() -> "Create group"
                            else -> "Create group with ${picked.size + 1} people"
                        },
                    )
                }
                if (g != null) {
                    SectionTitle("Leave")
                    Text("The others get a new key without you. The messages stay on this phone.", style = MaterialTheme.typography.bodyMedium, color = LocalTokens.current.text2)
                    OutlinedButton(onClick = { confirmLeave = true }, modifier = Modifier.padding(vertical = 12.dp).heightIn(min = 48.dp)) {
                        Text("Leave group", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.heightIn(min = 32.dp))
            }
        }
    }
    if (confirmLeave && g != null) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Leave ${g.title}?") },
            text = { Text("You stop getting its messages. The others can add you again.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    scope.launch { attempt({ error = it }) { engine.messenger.leaveGroup(g.uidHex); onDone(g.uidHex) } }
                }) { Text("Leave") }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PickRow(
    engine: Engine,
    rootHex: String,
    name: String,
    avatar: String?,
    sub: String?,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Checkbox, onClick = onToggle)
            .semantics(mergeDescendants = true) {
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                stateDescription = if (checked) "In the group" else "Not in the group"
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Spacer(Modifier.width(8.dp))
        Avatar(engine, rootHex, name, avatar, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(name.ifBlank { "Unnamed" }, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = LocalTokens.current.text2)
        }
    }
}
