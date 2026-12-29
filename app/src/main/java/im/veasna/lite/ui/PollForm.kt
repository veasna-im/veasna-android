package im.veasna.lite.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

/** Sends a file, or asks which when a poll can be made here too. */
@Composable
internal fun AttachButton(enabled: Boolean, canPoll: Boolean, onFile: () -> Unit, onPoll: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { if (canPoll) open = true else onFile() }, enabled = enabled) {
            Icon(Icons.Filled.AttachFile, contentDescription = if (canPoll) "Send a file or a poll" else "Send a file")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("File") },
                leadingIcon = { Icon(Icons.Filled.InsertDriveFile, contentDescription = null) },
                onClick = { open = false; onFile() },
            )
            DropdownMenuItem(
                text = { Text("Poll") },
                leadingIcon = { Icon(Icons.Filled.Poll, contentDescription = null) },
                onClick = { open = false; onPoll() },
            )
        }
    }
}

/** Makes a new poll (PROTOCOL §4.9). [send] fails with words for the person; after it [onDone] closes the form. */
@Composable
internal fun PollForm(send: suspend (question: String, answers: List<String>, several: Boolean) -> Unit, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var question by rememberSaveable { mutableStateOf("") }
    var answers by rememberSaveable { mutableStateOf(arrayListOf("", "")) }
    var several by rememberSaveable { mutableStateOf(false) }
    // Problems show after the first try, and then follow what is typed.
    var tried by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // The question's field, then those of the answers.
    val fields = remember { List(PollWords.MAX_ANSWERS + 1) { FocusRequester() } }
    var goTo by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(goTo) {
        goTo?.let { fields[it].requestFocus() }
        goTo = null
    }
    val problems = if (tried) PollWords.problems(question, answers) else null
    // Something was typed, and the person wants to close the form: that is asked first.
    var leaving by rememberSaveable { mutableStateOf(false) }
    val leave: () -> Unit = {
        val typed = question.isNotBlank() || answers.any { it.isNotBlank() }
        if (typed && !busy) {
            leaving = true
        } else if (!busy) {
            onDone()
        }
    }
    val submit: () -> Unit = {
        tried = true
        val wrong = PollWords.problems(question, answers)
        if (wrong != null) {
            goTo = if (wrong.question != null) 0 else wrong.answers.indexOfFirst { it != null } + 1
        } else if (!busy) {
            busy = true
            scope.launch {
                attempt({ error = it }) {
                    send(question, answers, several)
                    onDone()
                }
                busy = false
            }
        }
    }
    Dialog(
        onDismissRequest = leave,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Scaffold(topBar = { Bar("New poll", onBack = leave) }) { pad ->
            Column(
                Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding()
                    .verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PollField("Question", question, problems?.question, Modifier.fillMaxWidth().focusRequester(fields[0])) { question = it }
                answers.forEachIndexed { i, a ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PollField("Answer ${i + 1}", a, problems?.answers?.get(i), Modifier.weight(1f).focusRequester(fields[i + 1])) { words ->
                            answers = ArrayList(answers).also { it[i] = words }
                        }
                        if (answers.size > PollWords.MIN_ANSWERS) IconButton(onClick = {
                            answers = ArrayList(answers).also { it.removeAt(i) }
                        }) { Icon(Icons.Filled.Close, contentDescription = "Remove answer ${i + 1}") }
                    }
                }
                if (answers.size < PollWords.MAX_ANSWERS) {
                    OutlinedButton(
                        onClick = {
                            answers = ArrayList(answers).also { it.add("") }
                            goTo = answers.size
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Add an answer") }
                } else {
                    Hint("A poll has at most ${PollWords.MAX_ANSWERS} answers.")
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(several, role = Role.Checkbox) { several = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = several, onCheckedChange = null)
                    Spacer(Modifier.width(12.dp))
                    Text("Allow several answers")
                }
                Hint("Everyone here can see who voted for what.")
                ErrorText(error)
                Button(onClick = submit, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(if (busy) "Sending…" else "Send poll")
                }
            }
        }
        if (leaving) LeavePoll(onStay = { leaving = false }, onLeave = onDone)
    }
}

@Composable
private fun LeavePoll(onStay: () -> Unit, onLeave: () -> Unit) {
    AlertDialog(
        onDismissRequest = onStay,
        title = { Text("Throw away this poll?") },
        text = { Text("What you typed is lost.") },
        confirmButton = { TextButton(onClick = onLeave) { Text("Throw away") } },
        dismissButton = { TextButton(onClick = onStay) { Text("Keep writing") } },
    )
}

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = LocalTokens.current.text2)

@Composable
private fun PollField(label: String, value: String, problem: String?, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        isError = problem != null,
        supportingText = problem?.let { { Text(it) } },
        maxLines = 4,
        modifier = modifier,
    )
}
