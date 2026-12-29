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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import im.veasna.core.ContactView
import im.veasna.core.GroupMemberView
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
    mutedUntilMs = mutedUntilMs,
)

/** Everyone in the group but you. */
private fun GroupView.others(): List<String> = members.filter { !it.me }.map { it.rootHex }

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
/** The label next to a member's name in a group chat: "owner", "admin", or none. */
fun roleOf(g: GroupView, rootHex: String): String? = when {
    g.ownerHex.isNotEmpty() && g.ownerHex == rootHex -> "owner"
    rootHex in g.admins -> "admin"
    else -> null
}

/** A hue (0–359) for a person's name, the same on every device. */
fun nameHue(rootHex: String): Float {
    var h = 0
    for (ch in rootHex.take(16)) h = (h * 31 + ch.code) % 360
    return h.toFloat()
}

/** Whether two messages belong to one person's run in a group (same sender, same day, not yours). */
fun sameRun(a: MessageView?, b: MessageView?): Boolean =
    a != null && b != null && !a.outgoing && !b.outgoing && a.senderHex == b.senderHex &&
        java.time.Instant.ofEpochMilli(a.hlcMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate() ==
        java.time.Instant.ofEpochMilli(b.hlcMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate()

fun senderName(g: GroupView, m: MessageView): String {
    if (m.outgoing) return "You"
    val member = g.members.firstOrNull { it.rootHex == m.senderHex }
    return member?.name?.ifBlank { null } ?: m.senderName.ifBlank { null } ?: "Someone"
}

/** A new group (`uidHex` null), or a group's name and people, and leaving it. */
@Composable
fun GroupScreen(engine: Engine, uidHex: String?, onBack: () -> Unit, onDevices: (remove: String?) -> Unit = {}, onGone: () -> Unit = {}, onDone: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    // Every change sends something: first the question about the device the group came from, if any.
    val first = rememberFirstWriting(engine)
    val asked by first.state.collectAsStateWithLifecycle()
    val events = changes(engine) { it.contactHex == uidHex || it.kind == "refresh" || it.kind.startsWith("groups_") }
    var bump by remember { mutableStateOf(0) }
    val group by load(uidHex, bump, events) { uidHex?.let { engine.messenger.group(it) } }
    val contacts by load(Unit) { engine.messenger.contacts().filter { it.state == "approved" } }
    val g = group?.getOrNull()
    // Only what the person changed here is kept, so that what others change meanwhile stays.
    var typed by remember { mutableStateOf<String?>(null) }
    var people by remember { mutableStateOf(PeopleChanges()) }
    val title = typed ?: g?.title.orEmpty()
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    // In the screen's scope: what was held goes out there, also when the next change comes meanwhile.
    LaunchedEffect(uidHex, events) { if (uidHex != null) scope.launch { runCatching { first.look(uidHex) } } }
    /** Does something that sends in this group; [act] handles its own errors. */
    fun change(key: String, act: suspend () -> Unit) {
        scope.launch { attempt({ error = it }) { if (uidHex == null) act() else first.before(uidHex, key, act = act) } }
    }
    // A Make admin, Remove admin, Step down, Make owner or Claim back waiting for "Yes" (§4.8.7).
    var ask by remember { mutableStateOf<GroupAsk?>(null) }
    val friends = contacts?.getOrNull().orEmpty()
    // Members who aren't your contacts stay listed, so they can be taken out.
    val strangers = g?.members.orEmpty().filter { m -> !m.me && friends.none { it.rootHex == m.rootHex } }
    val before = g?.others().orEmpty()
    val picked = people.applied(before)
    fun toggle(root: String) {
        saved = ""
        people = people.toggled(root, before)
    }
    val full = picked.size + 1 >= MAX_GROUP
    val changed = g == null || title.trim() != g.title || picked.toSet() != before.toSet()
    val tools = g?.let {
        AdminTools(
            !it.left, it.iAdmin, it.iOwner, it.allSupportAdmin, it.allSupportAdminV2, it.admins.size,
            it.canClaimBack, it.successionUntilMs > 0, it.prevOwnerHex,
        )
    }
    // A group with admins is changed by them only; the others see it as it is.
    val managed = g != null && g.admins.isNotEmpty()
    val canEdit = !managed || tools?.inCharge == true
    /** Whether a member's box may be unticked: admins only by the owner with v2, the owner never. */
    fun canUntick(root: String): Boolean {
        val m = g?.members?.firstOrNull { it.rootHex == root } ?: return true
        return !managed || tools?.canTakeOut(m.admin, m.owner, m.rootHex) != false
    }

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
                    onValueChange = { v -> typed = v.take(128).takeIf { it != g?.title }; saved = "" },
                    label = { Text("Group name") },
                    placeholder = { Text("For example: Family") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                if (g != null) Text(memberLine(g), style = MaterialTheme.typography.bodyMedium, color = LocalTokens.current.text2, modifier = Modifier.padding(top = 4.dp))
                SectionTitle("People")
                Text(
                    "Up to $MAX_GROUP people, you included. " +
                        (if (managed) "Its admins add and remove people. " else "Everyone in the group can add and remove people. ") +
                        "Messages go straight to each person's phone or computer, so they arrive when both of you are online.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalTokens.current.text2,
                )
                if (friends.isEmpty() && contacts != null) Text("Add contacts first, then make a group with them.", modifier = Modifier.padding(vertical = 8.dp))
            }
            items(friends, key = { it.rootHex }) { c ->
                PickRow(engine, c.rootHex, c.name, c.avatar, null, c.rootHex in picked, enabled = canEdit && (if (c.rootHex in picked) canUntick(c.rootHex) else !full)) {
                    toggle(c.rootHex)
                }
            }
            items(strangers, key = { "s" + it.rootHex }) { m ->
                PickRow(engine, m.rootHex, m.name.ifBlank { "Someone" }, null, "Not one of your contacts", m.rootHex in picked, enabled = canEdit && (m.rootHex !in picked || canUntick(m.rootHex))) {
                    toggle(m.rootHex)
                }
            }
            item {
                if (full) Text("The group is full.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                ErrorText(error)
                FirstWritingCard(first, scope, onDevices = onDevices)
                if (saved.isNotEmpty()) Text(saved, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 4.dp))
                if (canEdit) Button(
                    enabled = !busy && changed,
                    onClick = {
                        error = null
                        saved = ""
                        when {
                            title.isBlank() -> error = "Give the group a name."
                            picked.isEmpty() -> error = "Pick at least one contact."
                            else -> change("save") {
                                busy = true
                                attempt({ error = it }) {
                                    if (g == null) {
                                        val made = engine.messenger.createGroup(title.trim(), picked)
                                        onDone(made.uidHex)
                                    } else {
                                        // After an answer about a device the group may be another one than this screen still shows.
                                        val cur = engine.messenger.group(g.uidHex)
                                        val now = cur.others()
                                        val wanted = people.applied(now)
                                        engine.messenger.updateGroup(
                                            g.uidHex,
                                            typed?.trim()?.takeIf { it != cur.title },
                                            if (wanted.toSet() == now.toSet()) null else wanted,
                                        )
                                        typed = null
                                        people = PeopleChanges()
                                        bump++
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
                if (g != null && tools != null) AdminsSection(engine, g, tools) { ask = it }
                if (g != null) {
                    SectionTitle("Leave")
                    Text(
                        if (asked.closed) "The group goes from this phone only, and nobody is told. It comes back when a member brings it, or when you say yes after all."
                        else "The others get a new key without you. The messages stay on this phone.",
                        style = MaterialTheme.typography.bodyMedium, color = LocalTokens.current.text2)
                    OutlinedButton(onClick = { confirmLeave = true }, modifier = Modifier.padding(vertical = 12.dp).heightIn(min = 48.dp)) {
                        Text("Leave group", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.heightIn(min = 32.dp))
            }
        }
    }
    ask?.let { q ->
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text(q.title) },
            text = { Text(q.text) },
            confirmButton = {
                TextButton(onClick = {
                    ask = null
                    change("ask ${q.title}") { attempt({ error = it }) { q.run(); saved = q.done; bump++ } }
                }) { Text(q.yes) }
            },
            dismissButton = { TextButton(onClick = { ask = null }) { Text("Cancel") } },
        )
    }
    if (confirmLeave && g != null) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Leave ${g.title}?") },
            text = {
                Text(
                    if (asked.closed) "It goes from this phone only, and nobody is told."
                    else "You stop getting its messages. The others can add you again.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    if (asked.closed) {
                        // Nothing is sent, so there is nothing to ask.
                        scope.launch { attempt({ error = it }) { engine.messenger.leaveGroup(g.uidHex); onGone() } }
                    } else {
                        change("leave") { attempt({ error = it }) { engine.messenger.leaveGroup(g.uidHex); onDone(g.uidHex) } }
                    }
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

/** A change to the group's admins, asked first: the question, the button, what it does and what to say after. */
private class GroupAsk(val title: String, val text: String, val yes: String, val done: String, val run: suspend () -> Unit)

/** "Admins": who they are, and what this account may do about it (PROTOCOL §4.8.7, §4.8.7.1). */
@Composable
private fun AdminsSection(engine: Engine, g: GroupView, tools: AdminTools, ask: (GroupAsk) -> Unit) {
    val m = engine.messenger
    SectionTitle("Admins")
    if (g.notice.isNotBlank()) Text(g.notice, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 4.dp))
    if (g.admins.isEmpty()) {
        Text("This group has no admin yet. Any member can take it over.", style = MaterialTheme.typography.bodyMedium, color = LocalTokens.current.text2)
        if (!g.allSupportAdmin) Text("Taking it over waits until everyone in the group has updated their app.", style = MaterialTheme.typography.bodyMedium, color = LocalTokens.current.text2)
        if (tools.claim) OutlinedButton(onClick = {
            ask(GroupAsk("Take over this group?", "You become its admin: from then on, only an admin changes it.", "Become admin", "You're the admin of this group now.") { m.claimGroupAdmin(g.uidHex) })
        }, modifier = Modifier.padding(vertical = 8.dp).heightIn(min = 48.dp)) { Text("Become admin") }
        return
    }
    fun nameOf(root: String) = g.members.firstOrNull { it.rootHex == root }?.let { if (it.me) "You" else it.name.ifBlank { "Someone" } } ?: "Someone"
    if (tools.claimBack) {
        val until = java.text.DateFormat.getDateInstance().format(java.util.Date(g.successionUntilMs))
        Text("While you were away, the members made ${nameOf(g.ownerHex)} the owner. You can claim the group back until $until; they stay an admin.", style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = {
            ask(GroupAsk("Claim this group back?", "You become its owner again. The owner the members chose stays an admin.", "Claim back", "You own this group again.") { m.claimGroupBack(g.uidHex) })
        }, modifier = Modifier.padding(vertical = 8.dp).heightIn(min = 48.dp)) { Text("Claim back") }
    }
    if (g.ownerAway && !g.left) {
        val others = g.members.filter { it.rootHex != g.ownerHex }.sortedBy { it.joined }
        val next = others.firstOrNull { it.admin } ?: others.firstOrNull()
        Text(
            "${nameOf(g.ownerHex)} hasn't been heard from for 30 days. The members' apps are agreeing to make ${next?.let { nameOf(it.rootHex) } ?: "someone"} the owner. Two thirds of the members must agree.",
            style = MaterialTheme.typography.bodyMedium, color = LocalTokens.current.text2,
        )
    }
    if (!g.allSupportAdminV2 && tools.inCharge) Text(
        "Remove admin, Step down and Make owner appear once everyone in the group has updated their app.",
        style = MaterialTheme.typography.bodySmall, color = LocalTokens.current.text2,
    )
    g.members.sortedByDescending { it.admin }.forEach { p -> AdminRow(engine, g, p, tools, ask) }
    if (tools.stepDown) OutlinedButton(onClick = {
        val me = g.members.first { it.me }.rootHex
        ask(GroupAsk("Step down as admin?", "You stay in the group as a member. An admin can make you admin again.", "Step down", "You're no longer an admin.") { m.removeGroupAdmin(g.uidHex, me) })
    }, modifier = Modifier.padding(vertical = 8.dp).heightIn(min = 48.dp)) { Text("Step down as admin") }
}

@Composable
private fun AdminRow(engine: Engine, g: GroupView, p: GroupMemberView, tools: AdminTools, ask: (GroupAsk) -> Unit) {
    val m = engine.messenger
    val name = if (p.me) "You" else p.name.ifBlank { "Someone" }
    val label = when {
        p.owner -> "owner"
        p.admin -> "admin"
        else -> null
    }
    val action = tools.member(p.me, p.admin, p.owner, p.rootHex)
    val owner = tools.makeOwner(p.me)
    if (label == null && action == null && !owner) return
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            if (label != null) Text(label, style = MaterialTheme.typography.bodySmall, color = LocalTokens.current.text2)
        }
        when (action) {
            "make" -> TextButton(onClick = {
                ask(GroupAsk("Make $name an admin?", "Admins rename the group, add and remove people, and make admins. Only the owner removes admins.", "Make admin", "$name is an admin now.") { m.makeGroupAdmins(g.uidHex, listOf(p.rootHex)) })
            }) { Text("Make admin") }
            "remove" -> TextButton(onClick = {
                ask(GroupAsk("Remove $name as admin?", "They stay in the group as a member.", "Remove admin", "$name is no longer an admin.") { m.removeGroupAdmin(g.uidHex, p.rootHex) })
            }) { Text("Remove admin") }
        }
        if (owner) TextButton(onClick = {
            ask(GroupAsk("Make $name the owner?", "They become an admin too, and only they can remove admins. You stay an admin.", "Make owner", "$name owns this group now.") { m.makeGroupOwner(g.uidHex, p.rootHex) })
        }) { Text("Make owner") }
    }
}
