package im.veasna.lite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import im.veasna.core.MessageView

/** The pinned message the bar shows: the one at [index], or the last one when there are fewer now. */
internal fun <T> pinAt(pins: List<T>, index: Int): Pair<Int, T>? =
    if (pins.isEmpty()) null else index.coerceIn(pins.indices).let { it to pins[it] }

/** What stands before the message's own words. */
internal fun pinLabel(index: Int, of: Int): String = "Pinned" + if (of > 1) " (${index + 1}/$of)" else ""

/**
 * Your own pinned messages of this chat (PROTOCOL §7.4), the one pinned last first: one line, also
 * with large text. A tap goes to the message.
 */
@Composable
fun PinBar(chat: String, pins: List<MessageView>, onGo: (Long) -> Unit, onUnpin: (Long) -> Unit) {
    var index by remember(chat) { mutableIntStateOf(0) }
    val (at, m) = pinAt(pins, index) ?: return
    val label = pinLabel(at, pins.size)
    val words = preview(m).removePrefix("You: ")
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)) { append("📌 $label  ") }
                append(words)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
                .clickable(onClickLabel = "Jump to pinned message", role = Role.Button) { onGo(m.id) }
                .semantics { contentDescription = "$label: $words" }
                .heightIn(min = 48.dp)
                .wrapContentHeight(Alignment.CenterVertically),
        )
        if (pins.size > 1) IconButton(onClick = { index = (at + 1) % pins.size }) {
            Icon(Icons.Filled.ArrowDownward, contentDescription = "Next pinned message")
        }
        IconButton(onClick = { onUnpin(m.id) }) { Icon(Icons.Filled.Close, contentDescription = "Unpin this message") }
    }
}

/** On a pinned message, before its time. */
@Composable
fun PinMark() {
    Text("📌", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(end = 4.dp).semantics { contentDescription = "Pinned" })
}
