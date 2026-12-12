package im.veasna.lite.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import im.veasna.core.PersonView
import im.veasna.lite.data.Engine
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** A contact's profile: picture, name, badges, reputation, the numbers to check who they are. */
@Composable
fun PersonScreen(engine: Engine, rootHex: String, onBack: () -> Unit, onBlocked: () -> Unit) {
    val scope = rememberCoroutineScope()
    var again by remember { mutableIntStateOf(0) }
    val tick = changes(engine) { it.contactHex == rootHex }
    val local by load(tick, again) { engine.messenger.person(rootHex) }
    // Ask a relay for the newest reputation once, in the background.
    val fresh by load(Unit) { engine.messenger.refreshPerson(rootHex) }
    val p = fresh?.getOrNull() ?: local?.getOrNull()
    val endorse by load(tick, again) { engine.messenger.endorseState(rootHex) }
    var error by remember { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf(false) }
    var blockAsk by remember { mutableStateOf(false) }
    Scaffold(topBar = { Bar(p?.name ?: "", onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (p == null) return@Column
                ProfileTop(engine, p)
                if (p.safetyNumber.isNotBlank()) {
                    SectionTitle("Check who this is")
                    Text(
                        "Compare this number with the one on their phone, in person or on a call. If it is the same, nobody is in between.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(p.safetyNumber, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyLarge)
                    pqLine(p.pqStatus, p.name)?.let { (title, text) ->
                        Text(title, style = MaterialTheme.typography.titleSmall)
                        Text(text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                val user = p.reputation?.username
                if (!user.isNullOrBlank()) {
                    SectionTitle("@@$user")
                    NameCertBox(engine, rootHex, own = false, tick = tick)
                }
                val e = endorse?.getOrNull()
                if (e != null) {
                    SectionTitle("Endorse")
                    when (e.state) {
                        "yes" -> {
                            Text("Endorse ${p.name} if you know them well. It raises their reputation.", style = MaterialTheme.typography.bodyMedium)
                            Button(onClick = { asking = true }) { Text("Endorse") }
                        }
                        "done" -> Text("You endorsed ${p.name}.", style = MaterialTheme.typography.bodyMedium)
                        "too_soon" -> Text(
                            "You can endorse ${p.name} from ${DateFormat.getDateInstance().format(Date(e.fromMs))}, once you have known each other here for 3 days.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        "need_trusted" -> Text("You can endorse others once your own level is Trusted.", style = MaterialTheme.typography.bodyMedium)
                        else -> {}
                    }
                }
                ErrorText(error)
                OutlinedButton(onClick = { blockAsk = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("Block ${p.name}", color = LocalTokens.current.danger)
                }
            }
        }
    }
    if (asking && p != null) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Endorse ${p.name}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Only endorse people you know. You have a few endorsements a month.")
                    OutlinedTextField(value = reason, onValueChange = { reason = it.take(140) }, label = { Text("How you know them (optional)") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    scope.launch { attempt({ error = it }) { engine.messenger.endorse(rootHex, reason); again++ } }
                }) { Text("Endorse") }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
        )
    }
    if (blockAsk && p != null) {
        AlertDialog(
            onDismissRequest = { blockAsk = false },
            title = { Text("Block ${p.name}?") },
            text = { Text("They can't send you messages or requests. You can unblock them later in Settings.") },
            confirmButton = {
                TextButton(onClick = {
                    blockAsk = false
                    scope.launch { attempt({ error = it }) { engine.messenger.blockContact(rootHex); onBlocked() } }
                }) { Text("Block") }
            },
            dismissButton = { TextButton(onClick = { blockAsk = false }) { Text("Cancel") } },
        )
    }
}

/** Picture, name with badges, reputation and fingerprint: the top of a profile. */
@Composable
fun ProfileTop(engine: Engine, p: PersonView) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Avatar(engine, p.rootHex, p.name, if (p.avatarReady) p.avatar else null, 96.dp)
        NameWithCheck(p.name, p.badges, MaterialTheme.typography.headlineSmall)
        val r = p.reputation
        if (r != null && r.username.isNotBlank()) Text("@@${r.username}", style = MaterialTheme.typography.titleMedium)
    }
    val badges = badgesOf(p.badges)
    if (badges.isNotEmpty()) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                badges.forEach { b -> Text("${b.label}: ${b.explain}", style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
    val r = p.reputation
    SectionTitle("Reputation")
    if (r == null) {
        Text("Not known yet.", style = MaterialTheme.typography.bodyMedium)
    } else {
        Text("${r.levelName} · ${r.score} points", style = MaterialTheme.typography.bodyLarge)
        Text(levelHint(r.level.toInt()), style = MaterialTheme.typography.bodyMedium, color = LocalTokens.current.text2)
    }
    SectionTitle("Fingerprint")
    Text(p.fingerprint, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyLarge)
}

/** Plain words for how well a contact's devices take quantum-safe key wraps (PROTOCOL §2.4). */
internal fun pqLine(status: String, name: String): Pair<String, String>? {
    val who = name.ifBlank { "this person" }
    return when (status) {
        "safe" -> "🛡️ Quantum-safe" to "Your messages with $who use keys that stay safe even against future quantum computers."
        "partial" -> "🛡️ Partly quantum-safe" to "Some of $who's devices use quantum-safe keys. The others need the latest app."
        "none" -> "Not quantum-safe yet" to "Your messages are encrypted. For quantum-safe keys too, $who needs the latest app."
        else -> null
    }
}
