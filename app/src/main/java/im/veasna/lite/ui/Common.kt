package im.veasna.lite.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import im.veasna.core.UiEvent
import im.veasna.lite.data.Engine
import im.veasna.lite.data.plain
import java.text.DateFormat
import java.util.Date

/** Bumps when the engine reports a change that `matches`, so screens reload. */
@Composable
fun changes(engine: Engine, matches: (UiEvent) -> Boolean = { true }): Int {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(engine) {
        engine.events.collect { if (matches(it)) tick++ }
    }
    return tick
}

/** Loads something from the engine, again whenever `keys` change. Null while loading. */
@Composable
fun <T> load(vararg keys: Any?, block: suspend () -> T): State<Result<T>?> =
    produceState<Result<T>?>(null, *keys) {
        value = runCatching { block() }
    }

/** A screen's top bar with a back button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Bar(title: String, onBack: (() -> Unit)?, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, modifier = Modifier.semantics { heading() }) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
        },
        actions = { actions() },
    )
}

@Composable
fun ErrorText(text: String?) {
    if (!text.isNullOrBlank()) {
        Text(
            text,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(vertical = 4.dp).semantics { contentDescription = "Error: $text" },
        )
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() },
    )
}

/** A round picture, or the first letter of the name on a coloured circle. */
@Composable
fun Avatar(engine: Engine, rootHex: String, name: String, avatar: String?, size: Dp = 44.dp) {
    val pic by load(rootHex, avatar) { if (avatar == null) null else engine.messenger.avatar(rootHex) }
    val bmp = remember(pic) {
        pic?.getOrNull()?.let { BitmapFactory.decodeByteArray(it.bytes, 0, it.bytes.size) }
    }
    Box(
        Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        } else {
            Text(
                name.trim().take(1).uppercase().ifEmpty { "?" },
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

/** Honour badges (PROTOCOL §2.6): one check (Official beats Verified), then the others. */
data class Badge(val label: String, val explain: String, val gold: Boolean = false, val check: Boolean = false)

fun badgesOf(bits: UInt): List<Badge> {
    val b = bits.toInt()
    val out = mutableListOf<Badge>()
    if (b and 16 != 0) {
        out += Badge("Official", "Gold check: an official account of the Veasna project, confirmed by the project owner.", gold = true, check = true)
    } else if (b and 8 != 0) {
        out += Badge("Verified", "Blue check: the project owner confirmed who this person is.", check = true)
    }
    if (b and 1 != 0) out += Badge("Tester", "Helps test Veasna before releases.")
    if (b and 2 != 0) out += Badge("Supporter", "Supports the Veasna project.")
    if (b and 4 != 0) out += Badge("Contributor", "Contributed to Veasna's code, design or translations.")
    if (b and 32 != 0) out += Badge("Early User", "One of the first people to use Veasna.")
    return out
}

/** A name followed by its check mark, if any. */
@Composable
fun NameWithCheck(name: String, badges: UInt, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyLarge) {
    val check = badgesOf(badges).firstOrNull { it.check }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = style, maxLines = 1)
        if (check != null) {
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Filled.Verified,
                contentDescription = check.label,
                tint = if (check.gold) LocalTokens.current.gold else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

fun levelHint(level: Int): String = when (level) {
    0 -> "New member. Endorsements from people who know them raise the level."
    1 -> "Other members vouch for them."
    2 -> "Several members vouch for them."
    3 -> "Many members vouch for them."
    else -> "Among the most trusted members."
}

fun timeOf(ms: Long): String {
    val d = Date(ms)
    val today = DateFormat.getDateInstance(DateFormat.SHORT).format(Date())
    val day = DateFormat.getDateInstance(DateFormat.SHORT).format(d)
    return if (day == today) DateFormat.getTimeInstance(DateFormat.SHORT).format(d) else day
}

fun sizeOf(bytes: ULong): String {
    val b = bytes.toDouble()
    return when {
        b >= 1024 * 1024 -> "%.1f MB".format(b / (1024 * 1024))
        b >= 1024 -> "%.0f KB".format(b / 1024)
        else -> "${bytes} bytes"
    }
}

/** Runs an engine call and turns its error into plain words for `onError`. */
suspend fun attempt(onError: (String?) -> Unit, block: suspend () -> Unit) {
    onError(null)
    try {
        block()
    } catch (e: Exception) {
        onError(e.plain)
    }
}

@Composable
fun Centered(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
fun rememberMutable(initial: String = "") = remember { mutableStateOf(initial) }
