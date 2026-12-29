package im.veasna.lite.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import im.veasna.lite.data.Engine
import im.veasna.lite.data.FirstWriting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The question for one screen. [lost] hears what is gone unsent when the screen closes. */
@Composable
fun rememberFirstWriting(engine: Engine, lost: (names: List<String>) -> Unit = {}): FirstWriting {
    val first = remember(engine) { FirstWriting(engine.groupAnswers, lost) }
    DisposableEffect(first) { onDispose { first.close() } }
    return first
}

/**
 * "Is … your device?", before something is sent in a group that came from a device this phone doesn't
 * know yet, or the line that says why nothing can be sent after a no (PROTOCOL §7.2.4). [group]: the
 * group's title, where it isn't the one on screen. [onDevices] opens the list of devices, with the
 * question whether to remove the given one, if any. [scope] has to live as long as the screen: what was held goes
 * out in it.
 */
@Composable
fun FirstWritingCard(
    first: FirstWriting,
    scope: CoroutineScope,
    group: String? = null,
    modifier: Modifier = Modifier,
    onDevices: (remove: String?) -> Unit,
) {
    val state by first.state.collectAsStateWithLifecycle()
    val devices = state.question?.devices.orEmpty()
    val open = devices.filter { !it.saidNo }
    val d = state.device
    val q = state.question
    if (d != null && q != null) {
        fun answer(yes: Boolean) {
            scope.launch { first.answer(yes)?.let(onDevices) }
        }
        CardOnTop(FirstWritingWords.title(d, q.changed, group), modifier) {
            Line(FirstWritingWords.text(d, q.changed, q.waits, group))
            if (q.disagree && open.size > 1) Line(FirstWritingWords.disagree(open))
            if (d.removed) Line(FirstWritingWords.REMOVED)
            Line(FirstWritingWords.YES_ONLY)
            if (state.holds) {
                Text(FirstWritingWords.KEPT, style = MaterialTheme.typography.bodyMedium, color = LocalTokens.current.text2)
            }
            if (state.names.isNotEmpty()) {
                Text(FirstWritingWords.keptHere(state.names), style = MaterialTheme.typography.bodyMedium, color = LocalTokens.current.text2)
            }
            ErrorText(state.error)
            Answers {
                Button(onClick = { answer(true) }, enabled = !state.busy) { Text("Yes, it's mine") }
                TextButton(onClick = { answer(false) }, enabled = !state.busy) { Text("No") }
            }
        }
    } else if (state.left.isNotEmpty()) {
        CardOnTop(FirstWritingWords.left(state.left), modifier) {
            Line(FirstWritingWords.LEFT)
            ErrorText(state.error)
            Answers {
                Button(onClick = { scope.launch { first.sendLeft() } }, enabled = !state.busy) { Text("Send") }
                TextButton(onClick = { first.dropLeft() }, enabled = !state.busy) { Text("Don't send") }
            }
        }
    } else if (state.closed) {
        Column(
            modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                FirstWritingWords.closed(devices, group),
                style = MaterialTheme.typography.bodyMedium,
                color = LocalTokens.current.text2,
            )
            devices.forEach { said ->
                OutlinedButton(onClick = { first.askAgain(said.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(FirstWritingWords.mine(said))
                }
            }
            TextButton(onClick = { onDevices(null) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Your devices") }
        }
    }
}
