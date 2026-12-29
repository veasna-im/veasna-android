package im.veasna.lite.ui

// Reads the marks of a message text: **bold**, lists, headings and so on. Only what is shown changes;
// the text itself stays as typed.
//
// The Desktop and iOS apps have the same reader. All three run the same markdown.cases.json: change a
// rule in all of them together. No step here is repeated over the same letters without a fixed limit,
// so the work grows evenly with the text.

/** A piece of text inside a block. */
sealed interface Part

data class Words(val text: String) : Part

data class InlineCode(val text: String) : Part

data class WebLink(val url: String) : Part

/** `at` is where the mark starts in the text: it tells one spoiler of a message from another. */
data class Marked(val mark: Mark, val parts: List<Part>, val at: Int) : Part

enum class Mark { BOLD, ITALIC, STRIKE, SPOILER }

sealed interface Block

data class Paragraph(val parts: List<Part>) : Block

data class CodeBlock(val lang: String, val code: String) : Block

data class Heading(val level: Int, val parts: List<Part>) : Block

/** One line of a list. `marker` is what was typed: "-", "*" or a number like "12.". */
data class ListLine(val level: Int, val marker: String, val parts: List<Part>) : Block

/** What the one-line places say instead of a spoiler. */
const val HIDDEN_TEXT = "Hidden text"

/** A longer text is shown as it was typed, with its links and with its spoilers hidden. */
private const val MAX_FORMATTED = 20_000

/**
 * A text with more headings, list lines and code blocks than this is shown like one that is too long:
 * a few letters each would otherwise fill the screen with thousands of parts.
 */
private const val MAX_BLOCKS = 200

/** Marks inside marks: what is inside the fifth is shown as typed. */
private const val MAX_DEPTH = 4

private const val NL = 10
private const val CR = 13
private const val SPACE = 32
private const val HASH = 35
private const val STAR = 42
private const val PLUS = 43
private const val DASH = 45
private const val DOT = 46
private const val UNDERSCORE = 95
private const val BACKTICK = 96
private const val PIPE = 124
private const val TILDE = 126

/** White space as the desktop app has it. Written out, so that it is the same on every device. */
private fun isSpace(c: Int): Boolean =
    if (c < 128) c == SPACE || c in 9..13
    else c == 0xa0 || c == 0x1680 || c in 0x2000..0x200a || c == 0x2028 || c == 0x2029 ||
        c == 0x202f || c == 0x205f || c == 0x3000 || c == 0xfeff

private fun isDigit(c: Int): Boolean = c in 48..57

private fun isWordChar(c: Int): Boolean = isDigit(c) || c in 65..90 || c in 97..122 || c == UNDERSCORE

/** First and last of the signs that join the letter before them: accents, vowels, emoji parts. */
private val JOINING = intArrayOf(
    0x0300, 0x036f, 0x0483, 0x0489, 0x0591, 0x05bd, 0x05bf, 0x05bf, 0x05c1, 0x05c2, 0x05c4, 0x05c5, 0x05c7, 0x05c7,
    0x0610, 0x061a, 0x064b, 0x065f, 0x0670, 0x0670, 0x06d6, 0x06dc, 0x06df, 0x06e4, 0x06e7, 0x06e8, 0x06ea, 0x06ed,
    0x0900, 0x0903, 0x093a, 0x093c, 0x093e, 0x094f, 0x0e31, 0x0e31, 0x0e34, 0x0e3a, 0x0e47, 0x0e4e, 0x0eb1, 0x0eb1,
    0x0eb4, 0x0ebc, 0x0ec8, 0x0ece, 0x102b, 0x103e, 0x17b4, 0x17d3, 0x17dd, 0x17dd, 0x1ab0, 0x1aff, 0x1dc0, 0x1dff,
    0x200c, 0x200d, 0x20d0, 0x20ff, 0xfe00, 0xfe0f, 0xfe20, 0xfe2f,
)

/** A mark with such a sign after it is part of a character, like the star of the keycap *️⃣. */
private fun joins(c: Int): Boolean {
    if (c < 0x0300) return false
    for (i in JOINING.indices step 2) if (c >= JOINING[i] && c <= JOINING[i + 1]) return true
    return false
}

/** Reads one text. Places are counted in UTF-16 units, as in the desktop app. */
class MarkdownReader(private val s: String) {
    /** How many letters were looked at, for the test that long texts stay quick. */
    var steps = 0
        private set

    /** Where the spoilers of the last whole [inline] call begin and end. */
    private var spoilers = ArrayList<IntRange>()

    /** The same for the blocks that were read, in order: what stays hidden above the limits. */
    private val hidden = ArrayList<IntRange>()

    /** A line that is a heading ([marker] "") or belongs to a list. [body] is where its words start. */
    private class BlockLine(val start: Int, val end: Int, val next: Int, val body: Int, val level: Int, val marker: String)

    /** The next star and underscore that can end italic text. They only move on. */
    private class Ends(var star: Int, var underscore: Int)

    /** The letter at [i], or -1 outside of [from]..[to]. */
    private fun at(i: Int, from: Int, to: Int): Int = if (i in from until to) s[i].code else -1

    private fun blank(from: Int, to: Int): Boolean {
        var i = from
        while (i < to && isSpace(s[i].code)) i++
        steps += i - from + 1
        return i >= to
    }

    /** [to] without the line end right before it. */
    private fun withoutLineEnd(from: Int, to: Int): Int = when {
        at(to - 1, from, to) != NL -> to
        at(to - 2, from, to) == CR -> to - 2
        else -> to - 1
    }

    /** [i], or the place after the line end that starts there. */
    private fun afterLineEnd(i: Int): Int = when {
        at(i, 0, s.length) == NL -> i + 1
        at(i, 0, s.length) == CR && at(i + 1, 0, s.length) == NL -> i + 2
        else -> i
    }

    // ── Blocks ──

    fun read(): List<Block> {
        val whole = s.length
        if (whole == 0) return listOf(Paragraph(listOf(Words(""))))
        val blocks = ArrayList<Block>()
        var last = 0
        while (true) {
            val open = fence(last)
            if (open < 0) break
            var body = open + 3
            while (isLang(at(body, 0, whole))) body++
            val lang = s.substring(open + 3, body)
            body = afterLineEnd(body)
            val close = fence(body)
            if (close < 0) break
            section(last, withoutLineEnd(last, open), blocks)
            blocks.add(CodeBlock(lang, s.substring(body, withoutLineEnd(body, close))))
            last = afterLineEnd(close + 3)
        }
        section(last, whole, blocks)
        val tooMany = blocks.count { it !is Paragraph } > MAX_BLOCKS
        return if (whole > MAX_FORMATTED || tooMany) listOf(Paragraph(onlySpoilers())) else blocks
    }

    /**
     * The whole text as typed, with its links, but with everything hidden that its spoilers hide. They
     * were found by all the rules: a || in code or between other marks hides nothing here either.
     */
    private fun onlySpoilers(): List<Part> {
        val out = ArrayList<Part>()
        var plain = 0
        for (spoiler in hidden) {
            val start = spoiler.first
            val end = spoiler.last + 1
            out.addAll(links(plain, start))
            out.add(Marked(Mark.SPOILER, links(start + 2, end - 2), start))
            plain = end
        }
        out.addAll(links(plain, s.length))
        return out
    }

    private fun isLang(c: Int): Boolean {
        steps++
        return isWordChar(c) || c == DASH || c == PLUS
    }

    /** The next ``` from [i] on, or -1. */
    private fun fence(i: Int): Int {
        val found = s.indexOf("```", i)
        steps += (if (found < 0) s.length else found) - i + 1
        return found
    }

    /** The text between two code blocks: paragraphs, headings and list lines. */
    private fun section(from: Int, to: Int, out: MutableList<Block>) {
        if (from >= to) return
        val lines = blockLines(from, to)
        val whole = inline(from, to, 0)
        if (lines.isEmpty() || spoilerCrosses(lines)) {
            out.add(Paragraph(whole))
            hidden.addAll(spoilers)
            return
        }
        var at = from
        for (l in lines) {
            if (l.start > at) out.add(Paragraph(inBlock(at, withoutLineEnd(at, l.start))))
            val parts = inBlock(l.body, l.end)
            out.add(if (l.marker.isEmpty()) Heading(l.level, parts) else ListLine(l.level, l.marker, parts))
            at = l.next
        }
        if (at < to) out.add(Paragraph(inBlock(at, to)))
    }

    /** Reads what one block holds, and keeps where its spoilers are. */
    private fun inBlock(from: Int, to: Int): List<Part> {
        val parts = inline(from, to, 0)
        hidden.addAll(spoilers)
        return parts
    }

    /**
     * Whether a spoiler over several lines has one of [lines] in it. It stays one spoiler then, and the
     * text has no headings and lists: hidden words never show because of how a line starts.
     */
    private fun spoilerCrosses(lines: List<BlockLine>): Boolean {
        var l = 0
        // The spoilers come in order and never overlap.
        for (spoiler in spoilers) {
            val start = spoiler.first
            val end = spoiler.last + 1
            while (l < lines.size && lines[l].end <= start) l++
            steps++
            if (l < lines.size && lines[l].start < end && (lines[l].start > start || lines[l].end < end)) return true
        }
        return false
    }

    private fun blockLines(from: Int, to: Int): List<BlockLine> {
        val out = ArrayList<BlockLine>()
        var start = from
        while (start < to) {
            var nl = start
            while (nl < to && s[nl].code != NL) nl++
            steps += nl - start + 1
            val next = minOf(nl + 1, to)
            blockLine(start, withoutLineEnd(start, next), next)?.let { out.add(it) }
            start = next
        }
        return out
    }

    private fun blockLine(start: Int, end: Int, next: Int): BlockLine? {
        var i = start
        while (i - start < 4 && at(i, start, end) == HASH) i++
        val hashes = i - start
        if (hashes > 0) {
            val heading = hashes < 4 && at(i, start, end) == SPACE && !blank(i, end)
            return if (heading) BlockLine(start, end, next, i + 1, hashes, "") else null
        }
        while (at(i, start, end) == SPACE) i++
        val indent = i - start
        steps += indent + 1
        if (indent == 1) return null
        val mark = i
        val c = at(i, start, end)
        if (c == DASH || c == STAR) {
            i++
        } else {
            while (i - mark < 2 && isDigit(at(i, start, end))) i++
            if (i == mark || at(i, start, end) != DOT) return null
            i++
        }
        if (at(i, start, end) != SPACE || blank(i, end)) return null
        return BlockLine(start, end, next, i + 1, if (indent == 0) 1 else 2, s.substring(mark, i))
    }

    // ── Inside a block ──

    /** Reads `code`, **bold**, ~~strike~~, ||spoiler||, *italic*, _italic_, and web links. */
    private fun inline(from: Int, to: Int, depth: Int): List<Part> {
        if (depth == 0) spoilers = ArrayList()
        if (from >= to) return emptyList()
        if (depth > MAX_DEPTH) return listOf(Words(s.substring(from, to)))
        val out = ArrayList<Part>()
        val ends = Ends(from, from)
        var plain = from
        var i = from
        while (i < to) {
            steps++
            val c = s[i].code
            var end = -1
            var part: Part? = null
            if (c == BACKTICK) {
                end = codeEnd(i, to)
                if (end >= 0) part = InlineCode(s.substring(i + 1, end))
                end += 1
            } else if (c == STAR || c == TILDE || c == PIPE) {
                end = pairEnd(c, i, from, to)
                if (end >= 0) {
                    if (c == PIPE) spoilers.add(i..end + 1)
                    val mark = if (c == STAR) Mark.BOLD else if (c == TILDE) Mark.STRIKE else Mark.SPOILER
                    part = Marked(mark, inline(i + 2, end, depth + 1), i)
                }
                end += 2
            }
            if (part == null && (c == STAR || c == UNDERSCORE)) {
                end = italicEnd(c, i, from, to, ends)
                if (end >= 0) part = Marked(Mark.ITALIC, inline(i + 1, end, depth + 1), i)
                end += 1
            }
            if (part != null) {
                out.addAll(links(plain, i))
                out.add(part)
                plain = end
                i = end
            } else {
                i++
            }
        }
        out.addAll(links(plain, to))
        return out
    }

    /** The backtick that ends the code starting at [i]: on the same line, with something between. */
    private fun codeEnd(i: Int, to: Int): Int {
        if (joins(at(i + 1, i, to))) return -1
        var e = i + 1
        while (e < to) {
            val c = s[e].code
            if (c == NL) break
            if (c == BACKTICK && !joins(at(e + 1, i, to))) break
            e++
        }
        steps += e - i
        return if (e < to && e > i + 1 && s[e].code == BACKTICK) e else -1
    }

    private fun isPair(c: Int, i: Int, from: Int, to: Int): Boolean =
        at(i, from, to) == c && at(i + 1, from, to) == c && !joins(at(i + 2, from, to))

    /** The next pair of [c] after the one at [i], when there are words between the two. */
    private fun pairEnd(c: Int, i: Int, from: Int, to: Int): Int {
        if (!isPair(c, i, from, to)) return -1
        var e = i + 2
        while (e < to && !isPair(c, e, from, to)) e++
        steps += e - i
        return if (e < to && e > i + 2 && !blank(i + 2, e)) e else -1
    }

    /** `*…*` or `_…_`: no white space inside next to the marks, and `_` doesn't count within a word. */
    private fun italicEnd(c: Int, i: Int, from: Int, to: Int, ends: Ends): Int {
        val next = at(i + 1, from, to)
        if (c == UNDERSCORE && isWordChar(at(i - 1, from, to))) return -1
        if (next == c || next == SPACE || next == NL || next == CR || joins(next)) return -1
        val first = maxOf(if (c == STAR) ends.star else ends.underscore, i + 2)
        var e = first
        while (e < to && !endsItalic(c, e, from, to)) e++
        steps += e - first + 1
        if (c == STAR) ends.star = e else ends.underscore = e
        return if (e < to) e else -1
    }

    private fun endsItalic(c: Int, i: Int, from: Int, to: Int): Boolean {
        if (s[i].code != c) return false
        val before = at(i - 1, from, to)
        val next = at(i + 1, from, to)
        if (before == SPACE || before == NL || next == c || joins(next)) return false
        return c == STAR || !isWordChar(next)
    }

    // ── Links ──

    /** Text with its http(s) addresses as links. */
    private fun links(from: Int, to: Int): List<Part> {
        val out = ArrayList<Part>()
        var plain = from
        var i = from
        while (i < to) {
            steps++
            val start = addressStart(i, to)
            if (start < 0) {
                i++
                continue
            }
            var end = start
            while (end < to && !endsAddress(s[end])) end++
            steps += end - i
            val stop = withoutPunctuation(i, end)
            if (stop - i > "https://".length) {
                if (i > plain) out.add(Words(s.substring(plain, i)))
                out.add(WebLink(s.substring(i, stop)))
                plain = stop
            }
            i = end
        }
        if (plain < to) out.add(Words(s.substring(plain, to)))
        return out
    }

    /** The place after `http://` or `https://` at [i], or -1. */
    private fun addressStart(i: Int, to: Int): Int {
        for (scheme in SCHEMES) if (i + scheme.length <= to && s.startsWith(scheme, i)) return i + scheme.length
        return -1
    }

    private fun endsAddress(c: Char): Boolean = isSpace(c.code) || c in "<>[]{}\"'`"

    /** Leaves out the punctuation of the sentence, but keeps a `)` that was opened in the address. */
    private fun withoutPunctuation(from: Int, to: Int): Int {
        var open = 0
        for (i in from until to) {
            if (s[i] == '(') open++ else if (s[i] == ')') open--
        }
        steps += to - from
        var end = to
        while (end > from && s[end - 1] in ".,!?;:)") {
            if (s[end - 1] == ')') {
                if (open >= 0) break
                open++
            }
            end--
        }
        return end
    }

    private companion object {
        val SCHEMES = listOf("http://", "https://")
    }
}

/** Splits text into code blocks, headings, list lines and paragraphs, with the marks inside them. */
fun parseMarkdown(text: String): List<Block> = MarkdownReader(text).read()

/** A message in one line, for the chat list and quotes: its words without the marks. */
fun oneLine(text: String): String {
    val line = parseMarkdown(text).joinToString(" ") { b ->
        when (b) {
            is CodeBlock -> b.code
            is Paragraph -> plainWords(b.parts)
            is Heading -> plainWords(b.parts)
            // A number is worth reading, a bullet isn't.
            is ListLine -> (if (b.marker.endsWith(".")) b.marker + " " else "") + plainWords(b.parts)
        }
    }
    // A message of only marks, like ``` ```, has nothing left: it stays as typed.
    return onOneLine(line).ifEmpty { onOneLine(text) }
}

private fun plainWords(parts: List<Part>): String = parts.joinToString("") { p ->
    when (p) {
        is Words -> p.text
        is InlineCode -> p.text
        is WebLink -> p.url
        is Marked -> if (p.mark == Mark.SPOILER) HIDDEN_TEXT else plainWords(p.parts)
    }
}

/** Every run of white space becomes one space, with none at the ends. */
private fun onOneLine(text: String): String {
    val out = StringBuilder(text.length)
    var gap = false
    for (c in text) {
        if (isSpace(c.code)) {
            gap = out.isNotEmpty()
        } else {
            if (gap) out.append(' ')
            gap = false
            out.append(c)
        }
    }
    return out.toString()
}

/** Whether [url] is only in spoilers of this message: a card for it would give it away. */
fun onlyInSpoilers(blocks: List<Block>, url: String): Boolean {
    var covered = false
    var open = false
    fun look(parts: List<Part>, inSpoiler: Boolean) {
        for (p in parts) {
            if (p is Marked) look(p.parts, inSpoiler || p.mark == Mark.SPOILER)
            else if (p is WebLink && p.url == url) if (inSpoiler) covered = true else open = true
        }
    }
    for (b in blocks) {
        when (b) {
            is Paragraph -> look(b.parts, false)
            is Heading -> look(b.parts, false)
            is ListLine -> look(b.parts, false)
            is CodeBlock -> Unit
        }
    }
    return covered && !open
}
