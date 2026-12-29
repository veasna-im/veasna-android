package im.veasna.lite.ui

import im.veasna.core.AskedDeviceView
import im.veasna.core.GroupQuestionView
import im.veasna.lite.data.FirstWriting
import im.veasna.lite.data.GroupAnswers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The question before the first writing in a group from an own device not known here (PROTOCOL §7.2.4). */
class FirstWritingTest {
    /** An engine in memory. A yes settles a device in every group; a no is remembered. */
    private class Groups(val asks: MutableMap<String, List<AskedDeviceView>>) : GroupAnswers {
        var reads = 0
        var fails = false
        /** An own device changed the groups, and that isn't shown until the answer. */
        var waits = false

        override suspend fun question(group: String): GroupQuestionView? {
            reads++
            val open = asks[group].orEmpty()
            if (open.isEmpty()) return null
            return GroupQuestionView(devices = open, disagree = open.size > 1, changed = waits, waits = waits)
        }

        override suspend fun answer(device: String, yes: Boolean) {
            if (fails) error("no space")
            asks.keys.toList().forEach { g ->
                asks[g] = asks.getValue(g).mapNotNull { d ->
                    if (d.id != device) d else if (yes) null else d.copy(saidNo = true)
                }
            }
        }
    }

    private fun device(id: String, name: String = id, kind: String = "", removed: Boolean = false) =
        AskedDeviceView(id = id, name = name, kind = kind, addedMs = 1_798_000_000_000L, removed = removed, saidNo = false)

    private fun groups(vararg asks: Pair<String, List<AskedDeviceView>>) = Groups(mutableMapOf(*asks))

    @Test
    fun aGroupWithoutAQuestionSendsAtOnce() = runBlocking {
        val engine = groups()
        val first = FirstWriting(engine)
        var sent = 0
        first.look("g")
        first.before("g", "message") { sent++ }
        assertEquals(1, sent)
        assertEquals(1, engine.reads)
    }

    @Test
    fun readingAsksNothing() = runBlocking {
        val first = FirstWriting(groups("g" to listOf(device("a"))))
        first.look("g")
        assertNull(first.state.value.device)
        assertFalse(first.state.value.closed)
    }

    @Test
    fun aChangeThatIsNotShownYetAsksWhenTheGroupIsOpened() = runBlocking {
        val engine = groups("g" to listOf(device("a")))
        engine.waits = true
        val first = FirstWriting(engine)
        first.look("g")
        assertEquals("a", first.state.value.device?.id)
        assertFalse(first.state.value.asking)
        var sent = 0
        first.before("g", "message") { sent++ }
        assertTrue(first.state.value.asking)
        first.answer(true)
        assertEquals(1, sent)
        first.look("g")
        assertNull(first.state.value.device)
    }

    @Test
    fun openingAsksNothingOnceEveryDeviceGotANo() = runBlocking {
        val engine = groups("g" to listOf(device("a").copy(saidNo = true)))
        engine.waits = true
        val first = FirstWriting(engine)
        first.look("g")
        assertNull(first.state.value.device)
        assertTrue(first.state.value.closed)
    }

    @Test
    fun whatWasSentWaitsAndGoesOutOnceAfterAYes() = runBlocking {
        val first = FirstWriting(groups("g" to listOf(device("a"))))
        val sent = mutableListOf<String>()
        first.before("g", "message") { sent += "message" }
        first.before("g", "message") { sent += "message" }
        first.before("g", "file") { sent += "file" }
        assertEquals("a", first.state.value.device?.id)
        assertTrue(sent.isEmpty())
        assertNull(first.answer(true))
        assertEquals(listOf("message", "file"), sent)
        assertNull(first.state.value.device)
    }

    @Test
    fun aNoOpensTheRemovalAndClosesTheGroupUntilAYes() = runBlocking {
        val first = FirstWriting(groups("g" to listOf(device("a"))))
        var sent = 0
        first.before("g", "message") { sent++ }
        assertEquals("a", first.answer(false))
        assertTrue(first.state.value.closed)
        assertEquals(0, sent)
        first.askAgain("a")
        assertFalse(first.state.value.closed)
        assertEquals("a", first.state.value.device?.id)
        first.answer(true)
        assertEquals(1, sent)
    }

    @Test
    fun aRemovedDeviceIsNotRemovedAgain() = runBlocking {
        val first = FirstWriting(groups("g" to listOf(device("a", removed = true))))
        first.before("g", "message") {}
        assertNull(first.answer(false))
        assertTrue(first.state.value.closed)
    }

    @Test
    fun everyDeviceIsAskedAboutBeforeAnythingGoesOut() = runBlocking {
        val first = FirstWriting(groups("g" to listOf(device("a"), device("b"))))
        var sent = 0
        first.before("g", "message") { sent++ }
        first.answer(true)
        assertEquals("b", first.state.value.device?.id)
        assertEquals(0, sent)
        first.answer(true)
        assertEquals(1, sent)
    }

    @Test
    fun nothingGoesOutByItselfWhenTheQuestionEndsWithoutAYes() = runBlocking {
        val engine = groups("g" to listOf(device("a")))
        val first = FirstWriting(engine)
        val sent = mutableListOf<String>()
        first.before("g", "message") { sent += "message" }
        first.before("g", "voice", "a voice message") { sent += "voice" }
        assertTrue(first.state.value.holds)
        assertTrue(first.state.value.left.isEmpty())
        // A member brings the group.
        engine.asks["g"] = emptyList()
        first.look("g")
        assertTrue(sent.isEmpty())
        assertNull(first.state.value.device)
        assertEquals(listOf("a voice message"), first.state.value.left)
        // Something new goes out alone.
        first.before("g", "message") { sent += "next" }
        assertEquals(listOf("next"), sent)
        first.sendLeft()
        assertEquals(listOf("next", "voice"), sent)
        assertTrue(first.state.value.left.isEmpty())
    }

    @Test
    fun aNoThatEndsTheQuestionSendsNothing() = runBlocking {
        val asks = mutableMapOf("g" to true)
        val engine = object : GroupAnswers {
            override suspend fun question(group: String) =
                if (asks[group] == true) GroupQuestionView(listOf(device("a")), disagree = false, changed = true, waits = false) else null

            override suspend fun answer(device: String, yes: Boolean) {
                asks["g"] = false
            }
        }
        val first = FirstWriting(engine)
        var sent = 0
        first.before("g", "message") { sent++ }
        first.before("g", "sticker", "a sticker") { sent++ }
        assertEquals("a", first.answer(false))
        assertEquals(listOf("a sticker"), first.state.value.left)
        first.dropLeft()
        assertTrue(first.state.value.left.isEmpty())
        assertEquals(0, sent)
    }

    @Test
    fun aLookWhileAYesIsOnItsWayDropsNothing() = runBlocking {
        lateinit var first: FirstWriting
        var asks = true
        val engine = object : GroupAnswers {
            override suspend fun question(group: String) =
                if (asks) GroupQuestionView(listOf(device("a")), disagree = false, changed = true, waits = false) else null

            override suspend fun answer(device: String, yes: Boolean) {
                asks = false
                // The engine tells of the change before the answer is back.
                first.look("g")
            }
        }
        first = FirstWriting(engine)
        var sent = 0
        first.before("g", "message") { sent++ }
        first.answer(true)
        assertEquals(1, sent)
        assertFalse(first.state.value.asking)
    }

    @Test
    fun whatIsDoneAgainByHandGoesOutOnce() = runBlocking {
        val engine = groups("g" to listOf(device("a")))
        val first = FirstWriting(engine)
        val sent = mutableListOf<String>()
        first.before("g", "react", "the reaction 👍") { sent += "first" }
        first.before("g", "voice", "a voice message") { sent += "voice" }
        engine.asks["g"] = emptyList()
        first.look("g")
        first.before("g", "react", "the reaction 👍") { sent += "again" }
        assertEquals(listOf("a voice message"), first.state.value.left)
        first.sendLeft()
        assertEquals(listOf("again", "voice"), sent)
    }

    @Test
    fun whatIsLeftAsksAgainAndWhatIsLostIsSaid() = runBlocking {
        val engine = groups("g" to listOf(device("a")))
        val lost = mutableListOf<List<String>>()
        val first = FirstWriting(engine) { lost += it }
        var sent = 0
        first.before("g", "voice", "a voice message") { sent++ }
        engine.asks["g"] = emptyList()
        first.look("g")
        engine.asks["g"] = listOf(device("b"))
        first.sendLeft()
        assertEquals("b", first.state.value.device?.id)
        assertTrue(lost.isEmpty())
        first.close()
        assertEquals(listOf(listOf("a voice message")), lost)
        assertEquals(0, sent)
    }

    @Test
    fun anotherGroupGetsNothingOfWhatWasHeld() = runBlocking {
        val first = FirstWriting(groups("g" to listOf(device("a"))))
        var sent = 0
        first.before("g", "message") { sent++ }
        first.look("h")
        assertEquals(0, sent)
        assertNull(first.state.value.device)
    }

    @Test
    fun anAnswerThatCouldNotBeStoredKeepsTheQuestion() = runBlocking {
        val engine = groups("g" to listOf(device("a")))
        val first = FirstWriting(engine)
        var sent = 0
        first.before("g", "message") { sent++ }
        engine.fails = true
        first.answer(true)
        assertEquals("no space", first.state.value.error)
        assertEquals("a", first.state.value.device?.id)
        assertFalse(first.state.value.busy)
        engine.fails = false
        first.answer(true)
        assertEquals(1, sent)
    }

    @Test
    fun severalGroupsAreAskedAboutBeforeAnythingGoesToOne() = runBlocking {
        val first = FirstWriting(groups("g" to listOf(device("a")), "h" to listOf(device("b"))))
        val at = mutableListOf<String>()
        var sent = 0
        first.beforeAll(listOf("g", "h"), "forward", at = { at += it }) { sent++ }
        first.answer(true)
        assertEquals("b", first.state.value.device?.id)
        assertEquals(0, sent)
        first.answer(true)
        assertEquals(1, sent)
        assertEquals(listOf("g", "h"), at)
    }

    @Test
    fun theWordsNameTheDevices() {
        val a = device("a", "Laptop", "computer")
        val b = device("b", "", "android")
        val c = device("c", "")
        assertEquals("Is Laptop your device?", FirstWritingWords.title(a, changed = false))
        assertEquals("Is this device yours?", FirstWritingWords.title(b, changed = false))
        assertEquals("Laptop changed this group. Is it your device?", FirstWritingWords.title(a, changed = true))
        assertEquals("A device changed the group Family. Is it yours?", FirstWritingWords.title(b, changed = true, group = "Family"))
        assertTrue(FirstWritingWords.text(b, changed = true, waits = true).startsWith("Android phone or tablet. It was added"))
        assertTrue(FirstWritingWords.text(a, changed = false, waits = false, group = "Family").endsWith("The group Family came from that device."))
        assertTrue(FirstWritingWords.disagree(listOf(a, b)).startsWith("Laptop and Android phone or tablet say different things"))
        assertTrue(FirstWritingWords.closed(listOf(c)).contains("you said a device without a name isn't yours"))
        assertTrue(FirstWritingWords.closed(listOf(a, b, c)).contains("Laptop, Android phone or tablet and a device without a name aren't yours"))
        assertEquals("It is mine", FirstWritingWords.mine(b))
        assertEquals("Not sent to Trip: a voice message.", FirstWritingWords.lost("Trip", listOf("a voice message")))
    }
}
