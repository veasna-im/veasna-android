package im.veasna.lite.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Shortcut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import im.veasna.core.ContactView
import im.veasna.core.GroupView
import im.veasna.core.MessageView
import im.veasna.core.StickerView
import im.veasna.core.StatusView
import im.veasna.lite.Notifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import im.veasna.lite.data.Engine
import im.veasna.lite.data.answered
import im.veasna.lite.data.rowsOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color

private val QUICK = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

/** At most half of the height that is left. Unlike a weight it leaves no gap when it needs less. */
private fun Modifier.atMostHalf() = layout { measurable, room ->
    val max = if (room.hasBoundedHeight) room.maxHeight / 2 else room.maxHeight
    val placed = measurable.measure(room.copy(minHeight = 0, maxHeight = max))
    layout(placed.width, placed.height) { placed.place(0, 0) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(engine: Engine, rootHex: String, onBack: () -> Unit, onPerson: (group: Boolean) -> Unit, onMember: (rootHex: String) -> Unit = {}, at: Long? = null, onDevices: (remove: String?) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val events = changes(engine) { it.contactHex == rootHex || it.kind == "refresh" }
    var again by remember { mutableIntStateOf(0) }
    val tick = events * 100000 + again
    val contact by load(tick) { engine.messenger.contacts().firstOrNull { it.rootHex == rootHex } }
    // Group members' pictures, for the ones who are your contacts.
    val memberPicsLoad by load(tick) { engine.messenger.contacts().associate { it.rootHex to it.avatar } }
    val memberPics = memberPicsLoad?.getOrNull().orEmpty()
    val groupLoad by load(tick) { engine.messenger.groups().firstOrNull { it.uidHex == rootHex } }
    val group = groupLoad?.getOrNull()
    var text by remember(rootHex) { mutableStateOf(engine.drafts.now(rootHex)) }
    var replyTo by remember { mutableStateOf<MessageView?>(null) }
    var editing by remember { mutableStateOf<MessageView?>(null) }
    var menu by remember { mutableStateOf<MessageView?>(null) }
    var forwarding by remember { mutableStateOf<MessageView?>(null) }
    var confirmDelete by remember { mutableStateOf<MessageView?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var recording by remember { mutableStateOf(false) }
    // Stickers (PROTOCOL §5.6): the panel, and a pack open in its sheet.
    var stickers by remember { mutableStateOf(false) }
    var packSheet by remember { mutableStateOf<Triple<String, String, List<String>>?>(null) }
    // Polls (PROTOCOL §4.9): offered where the other side can show one.
    var newPoll by rememberSaveable(rootHex) { mutableStateOf(false) }
    val canPollLoad by load(rootHex, tick) { engine.messenger.canShowPolls(rootHex) }
    val canPoll = canPollLoad?.getOrNull() == true
    val place = rememberChatPlace(engine, rootHex, tick, at) { error = it }
    // Everything that sends goes through here: in some groups the app asks about a device first.
    var waitsFor by remember { mutableStateOf("") }
    val first = rememberFirstWriting(engine) { names ->
        Toast.makeText(context.applicationContext, FirstWritingWords.lost(waitsFor, names), Toast.LENGTH_LONG).show()
    }
    val asked by first.state.collectAsStateWithLifecycle()
    // In the screen's scope: what was held goes out there, also when the next change comes meanwhile.
    LaunchedEffect(rootHex, tick) { scope.launch { runCatching { first.look(rootHex) } } }
    val keyboard = LocalSoftwareKeyboardController.current
    // [name]: what it is called, when it can't be seen in the chat while it waits.
    fun sends(key: String, name: String? = null, act: suspend () -> Unit) {
        if (name != null) waitsFor = group?.title?.ifBlank { null } ?: "a group"
        scope.launch {
            attempt({ error = it }) { first.before(rootHex, key, name) { attempt({ error = it }) { act() } } }
            // The keyboard would hide the answers.
            if (first.state.value.asking) keyboard?.hide()
        }
    }
    // Your own pins (PROTOCOL §7.4).
    val pinsLoad by load(tick) { engine.messenger.pinnedMessages(rootHex) }
    val pins = pinsLoad?.getOrNull().orEmpty()
    val pin: (Long, Boolean) -> Unit = { id, on ->
        scope.launch {
            attempt({ error = it }) {
                if (on) engine.messenger.pinMessage(rootHex, id) else engine.messenger.unpinMessage(rootHex, id)
                again++
            }
        }
    }
    val sendSticker: (StickerView) -> Unit = { st ->
        sends("sticker ${st.src} ${st.pack} ${st.id}", "a sticker") {
            val reply = replyTo
            replyTo = null
            if (Stickers.singleEmoji(text) == st.emoji) text = ""
            engine.messenger.sendSticker(rootHex, st, reply?.id)
            error = place.toNewest()
            again++
        }
    }
    // Keep what is typed for when this chat opens again. While editing, the box holds an old message.
    LaunchedEffect(rootHex, text, editing) {
        if (editing == null) engine.drafts.keep(rootHex, text)
    }
    LaunchedEffect(rootHex) {
        val kept = engine.drafts.load(rootHex)
        if (editing == null && text.isEmpty()) text = kept
    }
    // Leaves editing, back to what was typed before it.
    val stopEditing = { if (editing != null) { editing = null; text = engine.drafts.now(rootHex) } }
    // The box as it is when it goes out: also what was changed in it while the question was open.
    val sendBox: suspend () -> Unit = {
        val body = text
        val edit = editing
        val reply = replyTo
        if (edit != null) stopEditing() else text = ""
        replyTo = null
        attempt({
            error = it
            if (it != null) {
                // Back in the box, with anything typed since after it.
                if (edit != null) editing = edit
                text = if (edit != null || text.isBlank()) body else body + "\n" + text
            }
        }) {
            if (body.isBlank()) return@attempt
            if (edit != null) {
                engine.messenger.editText(rootHex, edit.envId, body)
            } else {
                engine.messenger.sendText(rootHex, body, reply?.id)
                error = place.toNewest()
            }
            again++
        }
    }
    val c = contact?.getOrNull() ?: group?.asChat()
    val page = place.pages.page
    val list = page?.messages.orEmpty()
    // PROTOCOL §9.8: online / last seen for a 1:1 chat, asked again every minute while it's open.
    var status by remember(rootHex) { mutableStateOf<StatusView?>(null) }
    val approved = group == null && contact?.getOrNull()?.state == "approved"
    LaunchedEffect(rootHex, approved) {
        while (approved) {
            runCatching { engine.messenger.contactStatuses(listOf(rootHex)).firstOrNull() }.getOrNull()?.let { status = it }
            kotlinx.coroutines.delay(60_000)
        }
    }

    DisposableEffect(rootHex) {
        val screen = Any()
        engine.openChat.opened(rootHex, screen)
        Notifier.clear(context, rootHex)
        onDispose { engine.openChat.closed(screen) }
    }
    val shown = remember(page) { rowsOf(page) }
    val atNewest = place.following && page?.moreAfter == false
    // Read up to the newest message once it is shown to its end: the contact sees ✓✓ (PROTOCOL §4.5).
    // One that came since then isn't marked. Only while this screen is in front, or when it is again.
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(place.seen, c?.state, owner) {
        val seen = place.seen
        if (seen == null || c?.state != "approved") return@LaunchedEffect
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) { runCatching { engine.messenger.markReadTo(rootHex, seen) } }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) sends("file $uri", "a file") { sendUri(engine, context, rootHex, uri); error = place.toNewest(); again++ }
    }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) recording = true
        else error = "To record voice messages, allow the microphone for Veasna Lite in your phone's settings."
    }
    var saving by remember { mutableStateOf<MessageView?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri: Uri? ->
        val m = saving
        if (uri != null && m != null) scope.launch {
            attempt({ error = it }) {
                withContext(Dispatchers.IO) { saveToUri(engine, context, m.id, uri) }
            }
        }
        saving = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        Modifier.clickable { onPerson(group != null) }.semantics {
                            contentDescription = if (group != null) "${group.title}, ${memberLine(group)}, open group" else "${c?.name ?: ""}, open profile"
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (c != null) {
                            Avatar(engine, c.rootHex, c.name, c.avatar, 36.dp)
                            Spacer(Modifier.width(10.dp))
                            if (group != null) Column {
                                Text(group.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(memberLine(group), style = MaterialTheme.typography.bodySmall, color = LocalTokens.current.text2)
                            } else Column {
                                NameWithCheck(c.name, c.badges, MaterialTheme.typography.titleMedium)
                                val line = RelayWords.statusLine(status?.state, status?.lastSeenMs ?: 0)
                                if (line.isNotEmpty()) Text(
                                    line,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (status?.state == "online") LocalTokens.current.ok else LocalTokens.current.text2,
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    // PROTOCOL §7.1.2: mute or unmute this chat's notifications.
                    if (c?.state == "approved" && group?.left != true) MuteAction(c.mutedUntilMs) { until ->
                        scope.launch { attempt({ error = it }) { engine.messenger.setMute(rootHex, until); again++ } }
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding()) {
            if (c?.state == "requested_in") RequestCard(engine, c) {}
            if (c?.state == "approved") PinBar(rootHex, pins, onGo = { id -> scope.launch { error = place.goTo(id) } }, onUnpin = { id -> pin(id, false) })
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(Modifier.fillMaxSize(), state = place.list, contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp)) {
                    // Always there, also when it's empty: a message's row is one further down (ChatPlace).
                    item(key = "older") { ChatEnd(older = true, page, place.pages.failed) { again++ } }
                    itemsIndexed(shown, key = { _, it -> it.id }) { i, m ->
                        val album = if (m.albumId == 0L) emptyList() else list.filter { it.albumId == m.albumId }
                        // Groups: the name on the first message of one person's run, their picture beside the last.
                        val run = if (group != null && !m.outgoing) RunPlace(
                            first = !sameRun(shown.getOrNull(i - 1), m),
                            last = !sameRun(m, shown.getOrNull(i + 1)),
                            picture = memberPics[m.senderHex],
                        ) else null
                        val color = if (place.flash == m.id) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
                        Box(Modifier.background(color, RoundedCornerShape(14.dp))) {
                            Bubble(engine, rootHex, m, answered(page, m.replyToId), group, album, pinned = pins.any { it.id == m.id }, onChanged = { again++ }, sends = ::sends,
                                onOpenPack = { st -> packSheet = Triple(st.src, st.pack, st.relays) }, place = run,
                                onMember = { onMember(m.senderHex) },
                                onQuote = { id -> scope.launch { error = place.goTo(id) } }) { menu = m }
                        }
                    }
                    item(key = "newer") { ChatEnd(older = false, page, place.pages.failed) { again++ } }
                }
                if (page != null && !atNewest) ToNewest(Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                    scope.launch { error = place.toNewest() }
                }
            }
            if (c?.state == "requested_out") {
                Text(
                    "${c.name} hasn't accepted yet. Your messages go out once they do.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalTokens.current.text2,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            ErrorText(error?.let { it })
            // It takes at most half of the room, and scrolls: the messages and the box stay in reach.
            if (group?.left != true && (asked.device != null || asked.closed || asked.left.isNotEmpty())) {
                Column(Modifier.atMostHalf().verticalScroll(rememberScrollState())) {
                    FirstWritingCard(first, scope, onDevices = onDevices)
                }
            }
            if (group?.left == true) {
                Text(
                    "You left this group, so you can't write here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalTokens.current.text2,
                    modifier = Modifier.padding(16.dp),
                )
            } else if (!asked.closed && (c?.state == "approved" || c?.state == "requested_out")) {
                val above = editing ?: replyTo
                if (above != null) {
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(start = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            (if (editing != null) "Editing: " else "Replying to: ") + preview(above).removePrefix("You: "),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { stopEditing(); replyTo = null }) {
                            Icon(Icons.Filled.Close, contentDescription = if (editing != null) "Stop editing" else "Don't reply")
                        }
                    }
                }
                if (recording) {
                    RecordBar(
                        onSend = { bytes, ms, levels ->
                            recording = false
                            sends("voice ${System.nanoTime()}", "a voice message") {
                                engine.messenger.sendVoice(rootHex, bytes, "audio/mp4", ms.toULong(), levels)
                                error = place.toNewest()
                                again++
                            }
                        },
                        onCancel = { recording = false },
                        onFailed = { recording = false; error = it },
                    )
                } else Column {
                if (editing == null && c?.state == "approved") StickerSuggestions(engine, text) { st ->
                    Stickers.noteRecent(context, st)
                    sendSticker(st)
                }
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.Bottom) {
                    AttachButton(enabled = editing == null, canPoll, onFile = { pick.launch(arrayOf("*/*")) }, onPoll = {
                        // Asked before the form, not when it is filled in.
                        sends("poll") { newPoll = true }
                    })
                    IconButton(onClick = { stickers = true }, enabled = editing == null && c?.state == "approved") {
                        Text("🙂", fontSize = 22.sp, modifier = Modifier.semantics { contentDescription = "Stickers" })
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        placeholder = { Text("Message") },
                        maxLines = 6,
                        modifier = Modifier.weight(1f),
                    )
                    if (text.isBlank() && editing == null && c?.state == "approved") IconButton(
                        // Asked before it starts, not when the recording is done.
                        onClick = {
                            sends("record") {
                                replyTo = null
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) recording = true
                                else askMic.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                    ) { Icon(Icons.Filled.Mic, contentDescription = "Record a voice message") } else IconButton(
                        onClick = {
                            val was = editing?.id
                            // Not when the box holds something else by the time the question is answered.
                            sends("box") { if (editing?.id == was) sendBox() }
                        },
                        enabled = text.isNotBlank(),
                    ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = if (editing != null) "Save the change" else "Send") }
                }
                }
            }
        }
    }

    if (stickers) StickerPicker(engine, onPick = { st -> stickers = false; sendSticker(st) },
        onOpenPack = { s, p, r -> stickers = false; packSheet = Triple(s, p, r) }, onDismiss = { stickers = false })
    packSheet?.let { (s, p, r) ->
        StickerPackSheet(engine, s, p, r, onSend = if (c?.state == "approved") sendSticker else null, onDismiss = { packSheet = null })
    }

    if (newPoll) PollForm(
        send = { question, answers, several ->
            engine.messenger.createPoll(rootHex, question, answers, several, replyTo?.id)
            replyTo = null
            scope.launch { error = place.toNewest(); again++ }
        },
        onDone = { newPoll = false },
    )

    val m = menu
    if (m != null) {
        ModalBottomSheet(onDismissRequest = { menu = null }) {
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                QUICK.forEach { e ->
                    TextButton(onClick = {
                        menu = null
                        sends("react ${m.envId}", "the reaction $e") { engine.messenger.react(rootHex, m.envId, e); again++ }
                    }, modifier = Modifier.semantics { contentDescription = "React with $e" }) { Text(e, style = MaterialTheme.typography.headlineSmall) }
                }
            }
            val clipboard = LocalClipboardManager.current
            if (!m.deleted) {
                SheetItem(Icons.AutoMirrored.Filled.Reply, "Reply") { menu = null; stopEditing(); replyTo = m }
                if (m.text.isNotBlank()) SheetItem(Icons.Filled.ContentCopy, "Copy text") { menu = null; clipboard.setText(AnnotatedString(m.text)) }
                val pinned = pins.any { it.id == m.id }
                SheetItem(Icons.Filled.PushPin, if (pinned) "Unpin" else "Pin") { menu = null; pin(m.id, !pinned) }
                SheetItem(Icons.Filled.Shortcut, "Forward") { menu = null; forwarding = m }
                val f = m.file
                if (f != null && f.available) {
                    SheetItem(Icons.Filled.Download, "Save to…") { menu = null; saving = m; save.launch(f.fileName) }
                    SheetItem(Icons.Filled.Share, "Open or share") {
                        menu = null
                        scope.launch { attempt({ error = it }) { shareFile(engine, context, m) } }
                    }
                }
                if (m.outgoing && m.file == null && m.poll == null) SheetItem(Icons.Filled.Edit, "Edit") { menu = null; editing = m; replyTo = null; text = m.text }
                if (m.outgoing) SheetItem(Icons.Filled.Delete, "Delete for everyone") { menu = null; confirmDelete = m }
            }
            Spacer(Modifier.size(24.dp))
        }
    }
    confirmDelete?.let { d ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(if (d.albumId != 0L) "Delete this album?" else "Delete this message?") },
            text = { Text(if (group != null) "It is deleted for everyone in ${group.title}." else "It is deleted for you and for ${c?.name ?: "them"}.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    // An album goes as a whole.
                    val all = if (d.albumId == 0L) listOf(d) else list.filter { it.albumId == d.albumId }
                    sends("delete ${d.envId}") { all.forEach { engine.messenger.deleteMessage(rootHex, it.envId) }; again++ }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
    forwarding?.let { f -> ForwardDialog(engine, f, onDevices = { forwarding = null; onDevices(it) }) { forwarding = null; error = it } }
}

@Composable
private fun SheetItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** One check = sent, a check on a line = delivered, two checks = read (as on the desktop). */
@Composable
fun StatusTick(m: MessageView) {
    val state = if (m.read) "Read" else if (m.delivered) "Delivered" else "Sent"
    val color = if (m.read) MaterialTheme.colorScheme.primary else LocalTokens.current.text2
    Canvas(Modifier.size(width = 18.dp, height = 12.dp).semantics { contentDescription = state }) {
        val sx = size.width / 18f
        val sy = size.height / 12f
        fun path(vararg p: Pair<Float, Float>) = Path().apply {
            moveTo(p[0].first * sx, p[0].second * sy)
            p.drop(1).forEach { lineTo(it.first * sx, it.second * sy) }
        }
        val stroke = Stroke(width = 1.5f * sx, cap = StrokeCap.Round)
        when (state) {
            "Sent" -> drawPath(path(5.75f to 6.5f, 9f to 9.75f, 15.25f to 2.25f), color, style = stroke)
            "Delivered" -> {
                drawPath(path(5.75f to 5.5f, 9f to 8.75f, 15.25f to 1.25f), color, style = stroke)
                drawPath(path(4f to 11f, 16f to 11f), color, style = Stroke(width = 1.2f * sx, cap = StrokeCap.Round))
            }
            else -> {
                drawPath(path(1.5f to 6.5f, 4.75f to 9.75f, 11f to 2.25f), color, style = stroke)
                drawPath(path(8f to 8.75f, 9f to 9.75f, 15.25f to 2.25f), color, style = stroke)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(
    engine: Engine,
    rootHex: String,
    m: MessageView,
    reply: MessageView?,
    group: GroupView?,
    album: List<MessageView>,
    pinned: Boolean,
    onChanged: () -> Unit,
    /** Does something that sends to this chat, after the question about a device if there is one. */
    sends: (key: String, name: String?, act: suspend () -> Unit) -> Unit,
    onOpenPack: (StickerView) -> Unit,
    place: RunPlace? = null,
    onMember: () -> Unit = {},
    onQuote: (Long) -> Unit = {},
    onMenu: () -> Unit,
) {
    val t = LocalTokens.current
    val nameColor = if (place != null) {
        val dark = androidx.compose.foundation.isSystemInDarkTheme()
        Color.hsv(nameHue(m.senderHex), if (dark) 0.45f else 0.7f, if (dark) 0.9f else 0.55f)
    } else MaterialTheme.colorScheme.primary
    val sticker = m.sticker
    if (sticker != null && !m.deleted) {
        // A sticker message (PROTOCOL §5.6): the picture alone, no bubble; its text is the emoji.
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp),
            horizontalArrangement = if (m.outgoing) Arrangement.End else Arrangement.Start,
        ) {
            Column(horizontalAlignment = Alignment.End) {
                if (group != null && place?.first == true) SenderLine(group, m, nameColor, onMember)
                StickerMessage(engine, sticker, onOpenPack = { onOpenPack(sticker) }, onMenu = onMenu)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (pinned) PinMark()
                    Text(timeOf(m.hlcMs), style = MaterialTheme.typography.labelSmall, color = t.text2)
                    if (m.outgoing) { Spacer(Modifier.width(4.dp)); StatusTick(m) }
                }
            }
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = if (m.outgoing) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (group != null && place != null) MemberPicture(engine, group, m, place, onMember)
        Surface(
            color = if (m.outgoing) t.bubbleOut else t.bubbleIn,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.widthIn(max = 320.dp).combinedClickable(onClick = {}, onLongClick = onMenu, onLongClickLabel = "Message options"),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (group != null && place?.first == true) SenderLine(group, m, nameColor, onMember)
                if (reply != null) {
                    Text(
                        preview(reply).removePrefix("You: "),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = t.text2,
                        modifier = Modifier.padding(bottom = 4.dp).heightIn(min = 24.dp)
                            .combinedClickable(
                                onClickLabel = "Go to this message",
                                role = Role.Button,
                                onLongClickLabel = "Message options",
                                onLongClick = onMenu,
                            ) { onQuote(reply.id) }
                            .wrapContentHeight(Alignment.CenterVertically),
                    )
                }
                val f = m.file
                val poll = m.poll
                val blocks = remember(m.text) { parseMarkdown(m.text) }
                when {
                    m.deleted -> Text("Message deleted", style = MaterialTheme.typography.bodyMedium, color = t.text2)
                    album.size > 1 -> {
                        AlbumBody(engine, album)
                        if (m.text.isNotBlank()) RichText(blocks, onMenu, Modifier.padding(top = 6.dp))
                    }
                    poll != null -> PollBody(engine, m.envId, poll, onMenu, onChanged, sends)
                    m.voice != null -> VoiceBody(engine, rootHex, m, onPlayed = onChanged)
                    f != null -> {
                        FileBody(engine, m)
                        // The caption (PROTOCOL §5.2).
                        if (m.text.isNotBlank()) RichText(blocks, onMenu, Modifier.padding(top = 6.dp))
                    }
                    else -> {
                        RichText(blocks, onMenu)
                        val link = remember(m.text) { engine.messenger.firstWebLink(m.text)?.takeUnless { onlyInSpoilers(blocks, it) } }
                        if (link != null) LinkCard(engine, link, onMenu)
                    }
                }
                if (m.reactions.isNotEmpty()) {
                    Text(
                        m.reactions.groupBy { it.emoji }.entries.joinToString("  ") { (e, l) -> if (l.size > 1) "$e ${l.size}" else e },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    if (pinned) PinMark()
                    if (m.edited && !m.deleted) Text("edited · ", style = MaterialTheme.typography.labelSmall, color = t.text2)
                    Text(timeOf(m.hlcMs), style = MaterialTheme.typography.labelSmall, color = t.text2)
                    if (m.outgoing && !m.deleted) {
                        Spacer(Modifier.width(4.dp))
                        StatusTick(album.lastOrNull() ?: m)
                    }
                }
            }
        }
    }
}

private val SHOWN = setOf("image/jpeg", "image/png", "image/gif", "image/webp")

/** Photos and videos sent together: a grid of square tiles, 2 across for 2 or 4, else 3. */
@Composable
private fun AlbumBody(engine: Engine, items: List<MessageView>) {
    val across = if (items.size == 2 || items.size == 4) 2 else 3
    val videos = items.count { it.file?.mimeType?.startsWith("video/") == true }
    val photos = items.size - videos
    val label = "Album, " + listOfNotNull(
        if (photos > 0) "$photos photo${if (photos == 1) "" else "s"}" else null,
        if (videos > 0) "$videos video${if (videos == 1) "" else "s"}" else null,
    ).joinToString(" and ")
    Column(Modifier.width(280.dp).semantics { contentDescription = label }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.chunked(across).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { m -> AlbumTile(engine, m, Modifier.weight(1f)) }
                repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun AlbumTile(engine: Engine, m: MessageView, modifier: Modifier) {
    val f = m.file
    val video = f?.mimeType?.startsWith("video/") == true
    val bmp = if (f != null && f.available && f.mimeType in SHOWN && f.size <= 8uL * 1024uL * 1024uL) {
        // Tiles are at most 140 dp across (2 in a 280 dp album).
        rememberPicture(engine, m.id, f.available, 140.dp, fill = true).value
    } else {
        null
    }
    Box(
        modifier.aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics { contentDescription = (if (video) "Video " else "Photo ") + (f?.fileName ?: "") },
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        } else {
            Text(if (video) "▶" else "🖼", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun FileBody(engine: Engine, m: MessageView) {
    val f = m.file ?: return
    val picture = f.available && f.mimeType in SHOWN && f.size <= 8uL * 1024uL * 1024uL
    if (picture) {
        // Shown at most 280 × 320 dp: decoded to fit 320 dp, not at full size.
        val bmp = rememberPicture(engine, m.id, f.available, 320.dp, fill = false).value
        if (bmp != null) {
            Image(
                bmp.asImageBitmap(),
                contentDescription = "Picture: ${f.fileName}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.widthIn(max = 280.dp).heightIn(max = 320.dp),
            )
            return
        }
    }
    Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.InsertDriveFile, contentDescription = null, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(f.fileName, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                sizeOf(f.size) + when {
                    f.available -> ""
                    f.partsTotal > 1u -> " · Arriving… (${f.partsHere} of ${f.partsTotal} parts here)"
                    else -> " · Arriving…"
                },
                style = MaterialTheme.typography.bodySmall,
                color = LocalTokens.current.text2,
            )
        }
    }
    directNote(m)?.let { note ->
        Spacer(Modifier.height(6.dp))
        // Red, with a warning sign so it is not colour alone (WCAG 1.4.1).
        Text(
            "⚠ $note",
            style = MaterialTheme.typography.bodySmall,
            color = LocalTokens.current.danger,
            modifier = Modifier.widthIn(max = 280.dp),
        )
    }
    }
}

/** A file this big gets the note that it goes straight between the two devices. */
private const val LARGE_FILE = 10uL * 1024uL * 1024uL

/**
 * The small red note on a large file while it travels: files go straight from one device to the
 * other, so a big one takes time and can be cut off by a slow or unstable internet; it then carries
 * on by itself.
 */
internal fun directNote(m: MessageView): String? {
    val f = m.file ?: return null
    if (f.size < LARGE_FILE) return null
    return when {
        m.outgoing && !m.delivered -> "This file goes straight to their device, not through a server. A large file can take a while and may stop if either internet is slow or unstable. It carries on by itself while you're both online."
        !m.outgoing && !f.available -> "This file comes straight from their device. A large file can take a while and may stop if either internet is slow or unstable. It carries on by itself while you're both online."
        else -> null
    }
}

@Composable
private fun ForwardDialog(engine: Engine, m: MessageView, onDevices: (remove: String?) -> Unit, onDone: (String?) -> Unit) {
    val scope = rememberCoroutineScope()
    // First every group that has a question about a device, so that it goes to all or to none.
    val first = rememberFirstWriting(engine)
    val asked by first.state.collectAsStateWithLifecycle()
    var about by remember { mutableStateOf("") }
    var trouble by remember { mutableStateOf<String?>(null) }
    val contacts by load(Unit) {
        val (all, groups) = chatList(engine)
        all.filter { it.state == "approved" && groups[it.rootHex]?.left != true }
    }
    val picked = remember { mutableStateListOf<String>() }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text("Forward to") },
        text = {
            if (asked.device != null || asked.closed) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    FirstWritingCard(first, scope, group = about, onDevices = onDevices)
                    TextButton(onClick = { scope.launch { first.look(null) } }) { Text("Choose others") }
                }
            } else LazyColumn(Modifier.heightIn(max = 360.dp)) {
                item(key = "trouble") { ErrorText(trouble) }
                if (m.poll != null) item(key = "poll") {
                    Text("Each chat gets a new poll without votes.", modifier = Modifier.padding(bottom = 8.dp))
                }
                items(contacts?.getOrNull().orEmpty(), key = { it.rootHex }) { c ->
                    Row(
                        Modifier.fillMaxWidth().clickable { if (c.rootHex in picked) picked.remove(c.rootHex) else picked.add(c.rootHex) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = c.rootHex in picked, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Text(c.name)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = picked.isNotEmpty() && asked.device == null && !asked.closed, onClick = {
                val to = picked.toList()
                scope.launch {
                    attempt({ trouble = it }) {
                        val groups = engine.messenger.groups().filter { it.uidHex in to }.associate { it.uidHex to it.title }
                        first.beforeAll(groups.keys.toList(), "forward", at = { about = groups[it].orEmpty() }) {
                            var err: String? = null
                            attempt({ err = it }) { engine.messenger.forward(m.id, to) }
                            onDone(err)
                        }
                    }
                }
            }) { Text("Send") }
        },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel") } },
    )
}

/** Where a group message sits in one person's run, and that person's picture (if a contact). */
data class RunPlace(val first: Boolean, val last: Boolean, val picture: String?)

/** A group member's name (opens their profile) and their owner or admin label. */
@Composable
private fun SenderLine(group: GroupView, m: MessageView, color: Color, onMember: () -> Unit) {
    val name = senderName(group, m)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 2.dp)) {
        Text(
            name,
            style = MaterialTheme.typography.labelLarge,
            color = color,
            modifier = Modifier.heightIn(min = 24.dp)
                .clickable(onClickLabel = "Open profile", role = Role.Button) { onMember() }
                .wrapContentHeight(Alignment.CenterVertically),
        )
        roleOf(group, m.senderHex)?.let { role ->
            Text(
                role,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                modifier = Modifier.padding(start = 6.dp)
                    .background(color.copy(alpha = 0.14f), RoundedCornerShape(50))
                    .padding(horizontal = 7.dp, vertical = 1.dp),
            )
        }
    }
}

/** The sender's picture beside the last message of their run; an empty space of the same width before. */
@Composable
private fun MemberPicture(engine: Engine, group: GroupView, m: MessageView, place: RunPlace, onMember: () -> Unit) {
    if (place.last) {
        val name = senderName(group, m)
        Box(
            Modifier.size(44.dp).clip(CircleShape)
                .clickable(onClickLabel = "Open profile", role = Role.Button) { onMember() }
                .semantics { contentDescription = "$name, open profile" },
            contentAlignment = Alignment.Center,
        ) { Avatar(engine, m.senderHex, name, place.picture, 36.dp) }
    } else {
        Spacer(Modifier.width(44.dp))
    }
    Spacer(Modifier.width(4.dp))
}
