package im.veasna.lite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** What the parts of one message share. */
private class TextLook(
    val linkColor: Color,
    val codeBack: Color,
    val cover: Color,
    val openBack: Color,
    /** The spoilers that are shown now, by where they start in the text. */
    val shown: Set<Int>,
    val onSpoilers: (places: List<Int>, show: Boolean) -> Unit,
    val onLink: (String) -> Unit,
    val onMenu: () -> Unit,
)

/**
 * The text of a message with its marks: headings, lists, bold, links and so on (Markdown.kt).
 * [onMenu] is for a long press on a link or spoiler, which would else keep it from the bubble.
 */
@Composable
fun RichText(blocks: List<Block>, onMenu: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var shown by remember(blocks) { mutableStateOf(emptySet<Int>()) }
    val ink = MaterialTheme.colorScheme.onSurface
    val look = TextLook(
        linkColor = MaterialTheme.colorScheme.primary,
        codeBack = ink.copy(alpha = 0.10f),
        cover = LocalTokens.current.text2,
        openBack = ink.copy(alpha = 0.09f),
        shown = shown,
        onSpoilers = { places, show -> shown = if (show) shown + places else shown - places.toSet() },
        onLink = { openInBrowser(context, it) },
        onMenu = onMenu,
    )
    // The bubble is read as one piece. With more than one block, each is read by itself, in order.
    val alone = blocks.size == 1
    val views = remember(blocks) { withLists(blocks) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        views.forEach { v ->
            when (val b = v.first()) {
                is Paragraph -> PartsText(b.parts, look, MaterialTheme.typography.bodyLarge, Modifier.semantics(mergeDescendants = !alone) {})
                is Heading -> PartsText(b.parts, look, headingStyle(b.level), Modifier.semantics(mergeDescendants = true) { heading() })
                is CodeBlock -> CodeBox(b)
                is ListLine -> ListLines(v.filterIsInstance<ListLine>(), look)
            }
        }
    }
}

/** Puts the list lines that follow each other together. Every other block is by itself. */
private fun withLists(blocks: List<Block>): List<List<Block>> {
    val out = ArrayList<MutableList<Block>>()
    for (b in blocks) {
        if (b is ListLine && out.lastOrNull()?.last() is ListLine) out.last().add(b) else out.add(mutableListOf(b))
    }
    return out
}

/**
 * A heading is a little larger than the text, not a page title. It has no line height of its own: the
 * font's is used, which leaves room for the Khmer signs above and below the letters.
 */
@Composable
private fun headingStyle(level: Int): TextStyle {
    val base = MaterialTheme.typography.bodyLarge
    val scale = when (level) {
        1 -> 1.3f
        2 -> 1.18f
        else -> 1.07f
    }
    return base.copy(fontSize = base.fontSize * scale, fontWeight = FontWeight.Bold, lineHeight = TextUnit.Unspecified)
}

@Composable
private fun ListLines(lines: List<ListLine>, look: TextLook) {
    Column(
        Modifier.semantics { collectionInfo = CollectionInfo(rowCount = lines.size, columnCount = 1) },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        lines.forEachIndexed { n, line ->
            Row(
                Modifier.padding(start = if (line.level == 1) 0.dp else 20.dp).semantics(mergeDescendants = true) {
                    collectionItemInfo = CollectionItemInfo(rowIndex = n, rowSpan = 1, columnIndex = 0, columnSpan = 1)
                },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val number = line.marker.endsWith(".")
                Text(
                    if (number) line.marker else if (line.level == 1) "•" else "◦",
                    style = MaterialTheme.typography.bodyLarge,
                    // The bullet says nothing that "list" doesn't; a number is read.
                    modifier = Modifier.widthIn(min = 14.dp).then(if (number) Modifier else Modifier.clearAndSetSemantics {}),
                )
                PartsText(line.parts, look, MaterialTheme.typography.bodyLarge, Modifier.weight(1f, fill = false))
            }
        }
    }
}

/** One run of text with its marks. A long press on a link or spoiler opens the message menu. */
@Composable
private fun PartsText(parts: List<Part>, look: TextLook, style: TextStyle, modifier: Modifier = Modifier) {
    val text = remember(parts, look.shown, look.linkColor) { styled(parts, look) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val current by rememberUpdatedState(text)
    val menu by rememberUpdatedState(look.onMenu)
    val spoilers = spoilersOf(parts)
    val actions = spoilerActions(spoilers, look)
    Text(
        text,
        style = style,
        onTextLayout = { layout = it },
        modifier = modifier
            .then(if (actions.isEmpty()) Modifier else Modifier.semantics { customActions = actions })
            .pointerInput(Unit) {
                awaitEachGesture {
                    // Looked at before the link sees it: a link takes every touch for itself.
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val place = layout?.getOffsetForPosition(down.position) ?: return@awaitEachGesture
                    if (current.getLinkAnnotations(maxOf(place - 1, 0), place + 1).isEmpty()) return@awaitEachGesture
                    var ended = false
                    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        waitForUpOrCancellation(PointerEventPass.Initial)
                        ended = true
                    }
                    if (ended) return@awaitEachGesture
                    menu()
                    // The rest of this touch is used up, so the link doesn't open when the finger lifts.
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            },
    )
}

/** Compose closes the app when one element has more than 32 actions. */
private const val MAX_ACTIONS = 20

/** What TalkBack offers for the spoilers: one action each, or one for all when there are many. */
private fun spoilerActions(spoilers: List<Int>, look: TextLook): List<CustomAccessibilityAction> {
    fun action(which: String, places: List<Int>): CustomAccessibilityAction {
        val show = places.any { it !in look.shown }
        return CustomAccessibilityAction(if (show) "Show $which" else "Hide $which again") { look.onSpoilers(places, show); true }
    }
    return when {
        spoilers.isEmpty() -> emptyList()
        spoilers.size == 1 -> listOf(action("hidden text", spoilers))
        spoilers.size > MAX_ACTIONS -> listOf(action("all hidden text", spoilers))
        else -> spoilers.mapIndexed { n, at -> action("hidden text ${n + 1}", listOf(at)) }
    }
}

private fun spoilersOf(parts: List<Part>): List<Int> = parts.flatMap { p ->
    if (p !is Marked) emptyList() else if (p.mark == Mark.SPOILER) listOf(p.at) else spoilersOf(p.parts)
}

private fun styled(parts: List<Part>, look: TextLook): AnnotatedString = buildAnnotatedString { add(parts, look, null, false) }

/** Adds [parts]. Inside a shown spoiler, a tap on anything but a link does [onTap]: it hides it again. */
private fun AnnotatedString.Builder.add(parts: List<Part>, look: TextLook, onTap: LinkAnnotation?, struck: Boolean) {
    for (p in parts) {
        when (p) {
            is Words -> tappable(onTap) { append(p.text) }
            is InlineCode -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = look.codeBack)) {
                tappable(onTap) { append(p.text) }
            }
            is WebLink -> {
                // The line of the link would take the place of the one through struck text.
                val line = if (struck) TextDecoration.Underline + TextDecoration.LineThrough else TextDecoration.Underline
                val underlined = TextLinkStyles(SpanStyle(color = look.linkColor, textDecoration = line))
                withLink(LinkAnnotation.Url(p.url, underlined) { look.onLink(p.url) }) { append(p.url) }
            }
            is Marked -> when (p.mark) {
                Mark.BOLD -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { add(p.parts, look, onTap, struck) }
                Mark.ITALIC -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { add(p.parts, look, onTap, struck) }
                Mark.STRIKE -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { add(p.parts, look, onTap, true) }
                Mark.SPOILER -> {
                    val toggle = LinkAnnotation.Clickable("spoiler", TextLinkStyles()) { look.onSpoilers(listOf(p.at), p.at !in look.shown) }
                    if (p.at in look.shown) {
                        withStyle(SpanStyle(background = look.openBack)) { add(p.parts, look, toggle, struck) }
                    } else {
                        // The hidden words aren't in the text at all, so nothing can read them out. What
                        // stands there, in the colour of its own background, is what TalkBack says.
                        withStyle(SpanStyle(color = look.cover, background = look.cover)) {
                            tappable(toggle) { append(HIDDEN_TEXT) }
                        }
                    }
                }
            }
        }
    }
}

private fun AnnotatedString.Builder.tappable(onTap: LinkAnnotation?, words: AnnotatedString.Builder.() -> Unit) {
    if (onTap == null) words() else withLink(onTap) { words() }
}

/** Code with a head: its language, or how long it is when none was given, and a button to copy it. */
@Composable
private fun CodeBox(b: CodeBlock) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }
    val t = LocalTokens.current
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}
            .clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(codeTitle(b), style = MaterialTheme.typography.labelLarge, color = t.text2, modifier = Modifier.weight(1f))
            TextButton(onClick = { clipboard.setText(AnnotatedString(b.code)); copied = true }) {
                Text(if (copied) "Code copied" else "Copy code", modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        Text(
            b.code,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            softWrap = false,
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

/** The language of a code block, or how long the code is when none was given. */
internal fun codeTitle(b: CodeBlock): String {
    if (b.lang.isNotEmpty()) return b.lang
    val lines = b.code.count { it == '\n' } + 1
    return if (lines == 1) "1 line" else "$lines lines"
}
