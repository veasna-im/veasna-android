package im.veasna.lite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules of formatted text, from the file that the Desktop and iOS apps run too. */
class MarkdownTest {
    private val file = Json(
        checkNotNull(javaClass.getResourceAsStream("/markdown.cases.json")) { "markdown.cases.json is missing" }
            .use { it.readBytes().toString(Charsets.UTF_8) },
    ).read() as Map<*, *>
    private val stepsPerLetter = file["stepsPerLetter"] as Int

    /** A part as the case file writes it. */
    private fun asCase(p: Part): Any = when (p) {
        is Words -> p.text
        is InlineCode -> listOf("code", p.text)
        is WebLink -> listOf("link", p.url)
        is Marked -> listOf(p.mark.name.lowercase()) + p.parts.map(::asCase)
    }

    private fun asCase(b: Block): Any = when (b) {
        is CodeBlock -> listOf("codeblock", b.lang, b.code)
        is Paragraph -> listOf("paragraph") + b.parts.map(::asCase)
        is Heading -> listOf("heading", b.level.toString()) + b.parts.map(::asCase)
        is ListLine -> listOf("item", b.level.toString(), b.marker) + b.parts.map(::asCase)
    }

    private fun count(parts: List<Part>): Int = parts.sumOf { 1 + if (it is Marked) count(it.parts) else 0 }

    private fun partsOf(b: Block): List<Part> = when (b) {
        is CodeBlock -> emptyList()
        is Paragraph -> b.parts
        is Heading -> b.parts
        is ListLine -> b.parts
    }

    /** What each spoiler hides, as far as it is plain words and links. */
    private fun hidden(parts: List<Part>): List<String> = parts.filterIsInstance<Marked>().flatMap { m ->
        if (m.mark != Mark.SPOILER) hidden(m.parts)
        else listOf(m.parts.joinToString("") { if (it is Words) it.text else if (it is WebLink) it.url else "" })
    }

    @Test
    fun sharedCases() {
        val cases = file["cases"] as List<*>
        assertTrue(cases.size > 50)
        for (c in cases) {
            c as Map<*, *>
            val name = c["name"] as String
            val text = c["text"] as String
            val reader = MarkdownReader(text)
            assertEquals(name, c["blocks"], reader.read().map { asCase(it) })
            assertEquals(name, c["line"], oneLine(text))
            assertTrue(name, reader.steps <= stepsPerLetter * (text.length + 1))
        }
    }

    @Test
    fun sharedLongTexts() {
        val cases = file["long"] as List<*>
        assertTrue(cases.size > 20)
        for (c in cases) {
            c as Map<*, *>
            val name = c["name"] as String
            val length = c["length"] as Int
            val text = buildString {
                append(c["start"] as String)
                while (this.length < length) append(c["repeat"] as String)
                setLength(length)
            }
            val reader = MarkdownReader(text)
            val blocks = reader.read()
            assertEquals(name, c["blocks"], blocks.size)
            assertEquals(name, c["parts"], blocks.sumOf { count(partsOf(it)) })
            val covered = blocks.flatMap { hidden(partsOf(it)) }
            assertEquals(name, c["spoilers"], covered.size)
            assertEquals(name, c["hidden"], covered.take(3))
            assertTrue(name, reader.steps <= stepsPerLetter * length)
        }
    }

    @Test
    fun aLinkInASpoilerHasNoCard() {
        val url = "https://example.org/a"
        assertTrue(onlyInSpoilers(parseMarkdown("a ||**$url**||"), url))
        assertFalse(onlyInSpoilers(parseMarkdown("- ||$url|| $url"), url))
        assertFalse(onlyInSpoilers(parseMarkdown(url), url))
    }

    @Test
    fun codeSaysItsLanguageOrItsLength() {
        assertEquals("rust", codeTitle(CodeBlock("rust", "a")))
        assertEquals("1 line", codeTitle(CodeBlock("", "a")))
        assertEquals("3 lines", codeTitle(CodeBlock("", "a\n\nb")))
    }
}

/** Just enough JSON for the case file: the tests have no Android classes and no JSON library. */
private class Json(private val s: String) {
    private var i = 0

    fun read(): Any {
        skipSpace()
        return when (val c = s[i]) {
            '{' -> readObject()
            '[' -> readList()
            '"' -> readString()
            else -> {
                check(c.isDigit()) { "unexpected '$c' at $i" }
                val from = i
                while (s[i].isDigit()) i++
                s.substring(from, i).toInt()
            }
        }
    }

    private fun skipSpace() {
        while (s[i].isWhitespace()) i++
    }

    /** Moves past [c] if it comes next. */
    private fun take(c: Char): Boolean {
        skipSpace()
        if (s[i] != c) return false
        i++
        return true
    }

    private fun readObject(): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        check(take('{'))
        if (take('}')) return out
        do {
            skipSpace()
            val key = readString()
            check(take(':')) { "no ':' at $i" }
            out[key] = read()
        } while (take(','))
        check(take('}')) { "no '}' at $i" }
        return out
    }

    private fun readList(): List<Any> {
        val out = ArrayList<Any>()
        check(take('['))
        if (take(']')) return out
        do out.add(read()) while (take(','))
        check(take(']')) { "no ']' at $i" }
        return out
    }

    private fun readString(): String {
        check(s[i++] == '"')
        val out = StringBuilder()
        while (s[i] != '"') {
            if (s[i] != '\\') {
                out.append(s[i++])
                continue
            }
            when (val c = s[i + 1]) {
                'n' -> out.append('\n')
                'r' -> out.append('\r')
                't' -> out.append('\t')
                'u' -> {
                    out.append(s.substring(i + 2, i + 6).toInt(16).toChar())
                    i += 4
                }
                else -> out.append(c)
            }
            i += 2
        }
        i++
        return out.toString()
    }
}
