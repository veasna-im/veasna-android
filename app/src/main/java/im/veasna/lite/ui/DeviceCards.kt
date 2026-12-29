package im.veasna.lite.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import im.veasna.core.DeviceView
import im.veasna.lite.data.Engine
import kotlinx.coroutines.launch

/** On a device whose older group messages wait: above its chats and in its list of devices. */
internal const val GROUPS_WAIT = "Older group messages wait for a tap on another of your devices."

/**
 * On top of the chats: the one question about devices that wait for older group messages, or the
 * account's devices to look through once after the update (PROTOCOL §7.2.3). It scrolls with the
 * chats and covers nothing. [onDevices] opens the list of devices, with the question whether to remove
 * the given one.
 */
@Composable
fun DeviceCards(engine: Engine, onDevices: (remove: String?) -> Unit) {
    val news by engine.groupsQuestion.news.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun answer(what: suspend () -> Unit) {
        busy = true
        scope.launch { attempt({ error = it }) { what() }; busy = false }
    }
    val asking = news.asking
    val only = asking.singleOrNull()
    if (asking.isNotEmpty()) {
        val ids = asking.map { it.id }
        CardOnTop(
            if (only != null) "Give older group messages to ${nameOf(only)}?" else "Give older group messages to these devices?",
        ) {
            if (only != null) {
                Line("It was added to your account on ${dayOf(only.sinceMs)}. Say yes only if it's yours.")
            } else {
                Line("They were added to your account:")
                Names(asking) { dayOf(it.sinceMs) }
                Line("Say yes only if all of them are yours.")
            }
            Line(
                if (only != null) {
                    "It already gets your contacts, 1:1 chats and new group messages; this is only about the older ones."
                } else {
                    "They already get your contacts, 1:1 chats and new group messages; this is only about the older ones."
                },
            )
            Text(
                "You can also do this later, in the list of your devices.",
                style = MaterialTheme.typography.bodyMedium,
                color = LocalTokens.current.text2,
            )
            ErrorText(error)
            Answers {
                Button(onClick = { answer { engine.groupsQuestion.approve(ids) } }, enabled = !busy) { Text("Yes, give them") }
                TextButton(onClick = { answer { engine.groupsQuestion.notNow(ids) } }, enabled = !busy) { Text("Not now") }
                TextButton(onClick = { onDevices(only?.id) }, enabled = !busy) {
                    Text(if (only != null) "This isn't mine" else "One isn't mine")
                }
            }
        }
    } else if (news.toCheck.isNotEmpty()) {
        CardOnTop("Are all these devices yours?") {
            Line("They all use your account. If you don't know one, the list of your devices says what to do.")
            Names(news.toCheck) { "Joined ${dayOf(it.sinceMs)}" }
            ErrorText(error)
            Answers {
                Button(onClick = { answer { engine.groupsQuestion.checked() } }, enabled = !busy) { Text("Yes, all mine") }
                TextButton(
                    onClick = { answer { engine.groupsQuestion.checked(); onDevices(null) } },
                    enabled = !busy,
                ) { Text("I don't know one") }
            }
        }
    }
    if (news.groupsWait) {
        Text(
            GROUPS_WAIT,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalTokens.current.text2,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
internal fun CardOnTop(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
            )
            content()
        }
    }
}

@Composable
internal fun Line(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun Names(devices: List<DeviceView>, line: (DeviceView) -> String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        devices.forEach { d ->
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(if (d.thisDevice) "This phone" else nameOf(d), style = MaterialTheme.typography.titleSmall)
                Text(line(d), style = MaterialTheme.typography.bodyMedium, color = LocalTokens.current.text2)
            }
        }
    }
}

/** The answers, one after another, or below each other when the text is large. */
@Composable
internal fun Answers(buttons: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { buttons() }
}
