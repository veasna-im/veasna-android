package im.veasna.lite.ui

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import im.veasna.core.LinkPreviewView
import im.veasna.lite.data.Engine
import im.veasna.lite.data.plain
import kotlinx.coroutines.launch

/** What sites answered since the app started. A site is asked once for each link. */
private val answers = HashMap<String, LinkPreviewView>()

/** Hands a web address to the browser. A phone without one does nothing. */
fun openInBrowser(context: Context, address: String) {
    val view = Intent(Intent.ACTION_VIEW, Uri.parse(address)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(view) }
}

/** The site of a link, for as long as it hasn't said its own name. */
private fun siteOf(address: String): String =
    runCatching { Uri.parse(address).host }.getOrNull()?.removePrefix("www.") ?: address

/**
 * The card for the first web link of a message. The site is asked only after "Show preview" is
 * pressed: before that, nobody can learn from the card that the message was read. The page is on top,
 * and one press anywhere on it opens the link; the site and ✕ are in the foot. ✕ takes the card away
 * for as long as the chat is open. [onMenu] is for a long press, as on the rest of the bubble.
 */
@Composable
fun LinkCard(engine: Engine, url: String, onMenu: () -> Unit) {
    var removed by rememberSaveable(url) { mutableStateOf(false) }
    var page by remember(url) { mutableStateOf(answers[url]) }
    if (removed) return
    val site = page?.site?.ifBlank { null } ?: siteOf(url)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.padding(top = 8.dp).fillMaxWidth(),
    ) {
        Column {
            when (val p = page) {
                null -> AskForPage(engine, url) { page = it }
                else -> LinkedPage(p, site, url, onMenu)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    site,
                    style = MaterialTheme.typography.labelMedium,
                    color = LocalTokens.current.text2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { removed = true }) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Remove this link preview",
                        tint = LocalTokens.current.text2,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/** Before the site was asked: the button, and under it how the asking goes. */
@Composable
private fun AskForPage(engine: Engine, url: String, onPage: (LinkPreviewView) -> Unit) {
    val scope = rememberCoroutineScope()
    var asking by remember(url) { mutableStateOf(false) }
    var reason by remember(url) { mutableStateOf("") }
    val ask = {
        asking = true
        reason = ""
        scope.launch {
            try {
                val p = engine.messenger.linkPreview(url)
                answers[url] = p
                onPage(p)
            } catch (e: Exception) {
                reason = e.plain
            } finally {
                asking = false
            }
        }
        Unit
    }
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
            onClick = ask,
            enabled = !asking,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
                contentDescription = "Show preview. Loads this page's title and picture; the website sees this phone's address."
            },
        ) { Text("Show preview") }
        val line = when {
            asking -> "Getting the preview…"
            reason.isNotEmpty() -> "There's nothing to show for this link. $reason"
            else -> ""
        }
        if (line.isNotEmpty()) Text(
            line,
            style = MaterialTheme.typography.bodySmall,
            color = LocalTokens.current.text2,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** What the page says of itself: its picture from edge to edge, its title and its first lines. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LinkedPage(page: LinkPreviewView, site: String, url: String, onMenu: () -> Unit) {
    val context = LocalContext.current
    val picture = remember(page) {
        page.picture.takeIf { it.isNotEmpty() }?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap()
    }
    val title = page.title.ifBlank { site }
    val spoken = buildString {
        append(title)
        if (page.video) append(", video")
        append(", opens in your browser")
        if (page.description.isNotBlank()) append(". ").append(page.description)
    }
    Column(
        Modifier.fillMaxWidth()
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = "Message options",
                onLongClick = onMenu,
                onClick = { openInBrowser(context, url) },
            )
            .semantics { contentDescription = spoken },
    ) {
        if (picture != null) Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentAlignment = Alignment.Center) {
            Image(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            if (page.video) Icon(
                Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(50))
                    .padding(horizontal = 18.dp, vertical = 8.dp).size(28.dp),
            )
        }
        Column(
            Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (page.description.isNotBlank()) Text(
                page.description,
                style = MaterialTheme.typography.bodySmall,
                color = LocalTokens.current.text2,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
