package im.veasna.lite.ui

import im.veasna.core.DeviceView
import im.veasna.core.WaitingDeviceView
import im.veasna.lite.data.GroupsQuestion
import im.veasna.lite.data.OwnDevices
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The question about devices that wait for older group messages (PROTOCOL §7.2.3). */
class GroupsQuestionTest {
    private val now = 1_798_000_000_000L
    private val day = 86_400_000L

    /** An account in memory, with what the engine knows of its devices. */
    private inner class Account(override var checked: Boolean = true) : OwnDevices {
        var devices = listOf(device("me", thisDevice = true))
        var waits = listOf<WaitingDeviceView>()
        var approved = listOf<String>()
        var fails = false

        override suspend fun all() = devices
        override suspend fun waiting() = waits
        override suspend fun groupsWait() = false
        override suspend fun approve(ids: List<String>) {
            if (fails) error("not open")
            approved = approved + ids
            waits = waits.filter { it.id !in ids }
        }
        override suspend fun notNow(ids: List<String>) {
            waits = waits.map { if (it.id in ids) it.copy(notNow = true) else it }
        }

        fun arrives(id: String, asked: Boolean = true) {
            devices = devices + device(id)
            waits = waits +
                WaitingDeviceView(id = id, name = id, kind = "", sinceMs = now - day, notNow = false, asked = asked)
        }

        /** The engine asks now. */
        fun asks(vararg ids: String) {
            waits = waits.map { if (it.id in ids) it.copy(asked = true) else it }
        }

        /** The app, started with this account on the phone. */
        fun app() = GroupsQuestion(this).also { runBlocking { it.start() } }
    }

    private fun device(id: String, thisDevice: Boolean = false) = DeviceView(
        id = id, name = id, thisDevice = thisDevice, sinceMs = now - day, kind = "", lastSeenMs = 0, groups = thisDevice,
    )

    private fun GroupsQuestion.asks() = news.value.asking.map { it.id }

    @Test
    fun severalDevicesAreOneQuestion() = runBlocking {
        val a = Account()
        val app = a.app()
        assertEquals(emptyList<String>(), app.asks())
        a.arrives("a", asked = false)
        a.arrives("b", asked = false)
        a.asks("a", "b")
        app.changed()
        assertEquals(listOf("a", "b"), app.asks())
        app.approve(listOf("a", "b"))
        assertEquals(listOf("a", "b"), a.approved)
        assertEquals(emptyList<String>(), app.asks())
    }

    @Test
    fun waitsForTheEngineToAskAndIsThereAfterARestart() = runBlocking {
        val a = Account()
        a.arrives("a", asked = false)
        val app = a.app()
        app.changed()
        assertEquals(emptyList<String>(), app.asks())
        // Restarted before the engine asked: still its turn to say when.
        assertEquals(emptyList<String>(), a.app().asks())
        a.asks("a")
        assertEquals(listOf("a"), a.app().asks())
    }

    /** After lost events the engine only says `refresh`. */
    @Test
    fun aLostQuestionComesWithTheNextRefresh() = runBlocking {
        val a = Account()
        val app = a.app()
        a.arrives("a", asked = false)
        a.arrives("b", asked = false)
        a.asks("a")
        assertTrue("refresh" in GroupsQuestion.KINDS)
        app.changed()
        assertEquals(listOf("a"), app.asks())
    }

    @Test
    fun notNowStaysAfterARestart() = runBlocking {
        val a = Account()
        a.arrives("a")
        val app = a.app()
        app.notNow(listOf("a"))
        app.changed()
        assertEquals(emptyList<String>(), app.asks())
        assertEquals(emptyList<String>(), a.app().asks())
        assertEquals(emptyList<String>(), a.approved)
    }

    @Test
    fun goesAwayWhenAnotherDeviceAnswered() = runBlocking {
        val a = Account()
        a.arrives("a")
        a.arrives("b")
        val app = a.app()
        a.waits = a.waits.filter { it.id != "a" }
        app.changed()
        assertEquals(listOf("b"), app.asks())
        a.waits = emptyList()
        app.changed()
        assertEquals(emptyList<String>(), app.asks())
    }

    @Test
    fun staysWhenTheAnswerDidNotWork() = runBlocking {
        val a = Account()
        a.arrives("a")
        val app = a.app()
        a.fails = true
        assertTrue(runCatching { app.approve(listOf("a")) }.isFailure)
        assertEquals(listOf("a"), app.asks())
    }

    @Test
    fun theDevicesAreShownOnceAfterTheUpdate() = runBlocking {
        val a = Account(checked = false)
        a.devices = a.devices + device("a")
        val app = a.app()
        assertEquals(listOf("me", "a"), app.news.value.toCheck.map { it.id })
        app.checked()
        assertTrue(app.news.value.toCheck.isEmpty())
        assertTrue(a.app().news.value.toCheck.isEmpty())
    }

    @Test
    fun theyAreNeverShownOnANewInstallationOrToTheOnlyDevice() = runBlocking {
        val fresh = Account(checked = false)
        GroupsQuestion(fresh).noAccount()
        fresh.devices = fresh.devices + device("a")
        assertTrue(fresh.app().news.value.toCheck.isEmpty())

        val alone = Account(checked = false)
        assertFalse(alone.checked)
        assertTrue(alone.app().news.value.toCheck.isEmpty())
        alone.devices = alone.devices + device("a")
        assertTrue(alone.app().news.value.toCheck.isEmpty())
    }
}
