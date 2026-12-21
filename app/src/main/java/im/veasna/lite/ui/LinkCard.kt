package im.veasna.lite.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import im.veasna.core.LinkPreviewView
import kotlinx.coroutines.launch

/** Cards already loaded while the app runs, so scrolling back doesn't ask the site again. */
private val loaded = HashMap<String, LinkPreviewView>()

/**
 * The card under a message with a web link. Chats here are P2P, so nothing is fetched until the
 * person presses Preview: a contact can't learn that the link was opened. The engine does the
 * fetch (`Messenger.linkPreview`); this only draws it. ✕ hides the card until the chat reopens.
 */
@Composable
fun LinkCard(engine: im.veasna.lite.data.Engine, url: String) {
    val t = LocalTokens.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hidden by rememberSaveable(url) { mutableStateOf(false) }
    var card by remember(url) { mutableStateOf(loaded[url]) }
    var busy by remember(url) { mutableStateOf(false) }
    var problem by remember(url) { mutableStateOf<String?>(null) }
    if (hidden) return
    val picture = remember(card) {
        card?.picture?.takeIf { it.isNotEmpty() }?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }
    val open = {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        Unit
    }
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.08f)),
    ) {
        Box(Modifier.width(3.dp).heightIn(min = 48.dp).background(accent))
        Column(Modifier.weight(1f).padding(start = 8.dp, top = 6.dp, bottom = 6.dp)) {
            val c = card
            val host = runCatching { Uri.parse(url).host?.removePrefix("www.") }.getOrNull() ?: url
            Text(c?.site?.ifBlank { null } ?: host, style = MaterialTheme.typography.labelLarge, color = accent, fontWeight = FontWeight.SemiBold)
            if (c != null) {
                if (c.title.isNotBlank()) Text(
                    c.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 3,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.clickable(role = Role.Button, onClick = open),
                )
                if (c.description.isNotBlank()) Text(
                    c.description, style = MaterialTheme.typography.bodySmall, color = t.text2, maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                if (picture != null) {
                    val what = c.title.ifBlank { "this link" }
                    Box(
                        Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(6.dp))
                            .clickable(role = Role.Button, onClick = open)
                            .semantics { contentDescription = if (c.video) "Play $what in the browser" else "Open $what" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(picture, contentDescription = null, contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp))
                        if (c.video) Box(Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                    }
                }
            } else if (busy) {
                Text("Loading preview…", style = MaterialTheme.typography.bodySmall, color = t.text2)
            } else {
                problem?.let { Text("No preview: $it", style = MaterialTheme.typography.bodySmall, color = t.text2) }
                OutlinedButton(
                    onClick = {
                        busy = true
                        problem = null
                        scope.launch {
                            runCatching { engine.messenger.linkPreview(url) }
                                .onSuccess { loaded[url] = it; card = it }
                                .onFailure { problem = it.message ?: "That website didn't answer." }
                            busy = false
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).semantics {
                        contentDescription = "Preview. Loads this page's title and picture; the website sees this phone's address."
                    },
                ) { Text("Preview") }
            }
        }
        IconButton(onClick = { hidden = true }) { Icon(Icons.Filled.Close, contentDescription = "Hide link preview", tint = t.text2) }
    }
}
