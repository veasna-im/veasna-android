package im.veasna.lite.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import im.veasna.core.PollView
import im.veasna.lite.data.Engine
import kotlinx.coroutines.launch

/**
 * A poll in its message (PROTOCOL §4.9). A long press opens the message's menu, also on an answer. [sends]
 * does something that sends to this chat, after the question about a device if there is one (§7.2.4).
 */
@Composable
internal fun PollBody(
    engine: Engine,
    envId: String,
    poll: PollView,
    onMenu: () -> Unit,
    onChanged: () -> Unit,
    sends: (key: String, name: String?, act: suspend () -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val t = LocalTokens.current
    val mine = PollWords.mine(poll)
    // Several answers: what is ticked and not sent yet. Null: what the vote says.
    var ticked by rememberSaveable(envId) { mutableStateOf<IntArray?>(null) }
    val chosen = PollWords.chosen(poll, ticked?.toList())
    var names by rememberSaveable(envId) { mutableStateOf(false) }
    var closing by rememberSaveable(envId) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // Once the vote is there the ticks follow it again; ticks made since stay.
    LaunchedEffect(poll, ticked) { if (ticked?.toList() == mine) ticked = null }
    val votes = remember(envId) {
        NewestVote { picks ->
            engine.messenger.vote(envId, picks.map { it.toUInt() })
            onChanged()
        }
    }
    val vote: (List<Int>) -> Unit = { picks ->
        votes.choose(picks)
        // One choice of several answers stays ticked. Any other isn't seen on the poll while it waits.
        val seen = poll.several && picks.isNotEmpty()
        sends("vote $envId", if (seen) null else "your vote") { attempt({ error = it }) { votes.go() } }
    }
    val close: () -> Unit = {
        if (!busy) {
            busy = true
            scope.launch {
                attempt({ error = it }) {
                    engine.messenger.closePoll(envId)
                    closing = false
                    onChanged()
                }
                busy = false
            }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            when {
                poll.closed -> "Poll · Closed"
                poll.several -> "Poll · Several answers allowed"
                else -> "Poll"
            },
            style = MaterialTheme.typography.labelMedium,
            color = t.text2,
        )
        // The font's own line height: it leaves room for the Khmer signs above and below the letters.
        Text(poll.question, style = MaterialTheme.typography.titleMedium.copy(lineHeight = TextUnit.Unspecified))
        poll.answers.forEachIndexed { i, a ->
            Answer(poll, i, on = i in chosen, onMenu = onMenu) {
                if (poll.several) ticked = (if (i in chosen) chosen - i else chosen + i).sorted().toIntArray()
                else if ((votes.going ?: mine) != listOf(i)) vote(listOf(i))
            }
            if (names && a.voters.isNotEmpty()) Text(
                a.voters.joinToString(", ") { it.name.ifBlank { "Someone" } },
                style = MaterialTheme.typography.bodySmall,
                color = t.text2,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        (listOf(PollWords.people(poll)) + PollWords.notes(poll)).forEach {
            Text(it, style = MaterialTheme.typography.bodySmall, color = t.text2)
        }
        // One below the other: they stay whole with large text.
        if (poll.several && poll.canVote && chosen.isNotEmpty() && chosen != mine) {
            Button(onClick = { vote(chosen) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (mine.isEmpty()) "Vote" else "Change my vote")
            }
        }
        if (poll.canVote && mine.isNotEmpty()) PollButton("Take back my vote") {
            ticked = null
            vote(emptyList())
        }
        if (poll.people > 0u) PollButton(if (names) "Hide who voted" else "Show who voted") { names = !names }
        if (poll.canClose) PollButton("Close poll…", !busy) { sends("close $envId", null) { error = null; closing = true } }
        if (!closing) ErrorText(error)
    }
    if (closing && poll.canClose) ClosePoll(poll, busy, error, onClose = close) {
        error = null
        closing = false
    }
}

@Composable
private fun PollButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) { Text(label) }
}

/** An answer with its bar. The words, the count and a tick say it all; the bar only repeats it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Answer(poll: PollView, i: Int, on: Boolean, onMenu: () -> Unit, onPress: () -> Unit) {
    val a = poll.answers[i]
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    val press = if (poll.canVote) {
        Modifier.combinedClickable(
            role = if (poll.several) Role.Checkbox else Role.RadioButton,
            onLongClickLabel = "Message options",
            onLongClick = onMenu,
            onClick = onPress,
        ).semantics {
            if (poll.several) toggleableState = ToggleableState(on) else selected = on
        }
    } else {
        Modifier.semantics(mergeDescendants = true) {}
    }
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).background(colors.surface)
            .border(BorderStroke(1.dp, colors.outlineVariant), shape)
            .then(press)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .clearAndSetSemantics { contentDescription = PollWords.label(a, poll) },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val mark = if (poll.several) RoundedCornerShape(5.dp) else CircleShape
            Box(
                Modifier.size(20.dp).clip(mark).background(if (on) colors.primary else colors.surface)
                    .border(BorderStroke(2.dp, if (on) colors.primary else LocalTokens.current.text2), mark),
                contentAlignment = Alignment.Center,
            ) {
                if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(a.text, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                Text(
                    PollWords.count(a, poll) + if (a.mine) " · Your choice" else "",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (a.mine) FontWeight.SemiBold else FontWeight.Normal,
                    color = LocalTokens.current.text2,
                )
            }
        }
        Box(
            Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                .border(BorderStroke(1.dp, LocalTokens.current.text2), RoundedCornerShape(4.dp)),
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(PollWords.share(a, poll).coerceIn(0, 100) / 100f).background(colors.primary))
        }
    }
}

/** Asks before a poll is closed for good, with the result as it will stay. */
@Composable
private fun ClosePoll(poll: PollView, busy: Boolean, error: String?, onClose: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        title = { Text("Close this poll?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("The result stays as it is now, and the poll can't be opened again. Votes that are still on their way won't count.")
                Text(poll.question, fontWeight = FontWeight.SemiBold)
                poll.answers.forEach { a ->
                    Row(Modifier.semantics(mergeDescendants = true) {}) {
                        Text(a.text, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Text(PollWords.count(a, poll))
                    }
                }
                Text(PollWords.people(poll))
                ErrorText(error)
            }
        },
        confirmButton = { TextButton(onClick = onClose, enabled = !busy) { Text("Close poll") } },
        dismissButton = { TextButton(onClick = onCancel, enabled = !busy) { Text("Cancel") } },
    )
}
