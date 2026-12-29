package im.veasna.lite.data

import im.veasna.core.AskedDeviceView
import im.veasna.core.GroupQuestionView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What [FirstWriting] needs from the engine. */
interface GroupAnswers {
    suspend fun question(group: String): GroupQuestionView?
    suspend fun answer(device: String, yes: Boolean)
}

/** What a screen shows of the question. */
data class FirstWritingState(
    /** What the engine said last about the group. */
    val question: GroupQuestionView? = null,
    /** The person tried something, and it waits, or they want to say yes after a no. Else the question came with the group. */
    val asking: Boolean = false,
    /** The device they said no to and may say yes to now. */
    val again: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
    /** Something waits for a yes. */
    val holds: Boolean = false,
    /** The names of what waits. */
    val names: List<String> = emptyList(),
) {
    /** What waited, once the question is gone without a yes: the person says whether it still goes out. */
    val left: List<String>
        get() = if (question == null && !asking) names else emptyList()

    /** The device to ask about now: when something was tried, or isn't shown until the answer. */
    val device: AskedDeviceView?
        get() {
            val all = question?.devices.orEmpty()
            if (!asking && question?.waits != true) return null
            return all.firstOrNull { it.id == again } ?: all.firstOrNull { !it.saidNo }
        }

    /** The person said no to all of them: the group can be read, and nothing is sent in it. */
    val closed: Boolean
        get() = question != null && question.devices.all { it.saidNo } && device == null
}

/**
 * The question before something is sent in a group that came only from own devices which this phone
 * doesn't know yet (PROTOCOL §7.2.4). The engine says whether there is one and sends nothing until it is
 * answered. What the person wanted to do is held here meanwhile, and done after a yes. When the question
 * ends in another way nothing goes out by itself: what has a name waits for the person, the rest is let go.
 * One screen uses it, from its own thread; what it is given to do handles its own errors. [lost] hears what
 * is gone unsent, because another group is on screen or none.
 */
class FirstWriting(private val engine: GroupAnswers, private val lost: (names: List<String>) -> Unit = {}) {
    private val _state = MutableStateFlow(FirstWritingState())
    val state: StateFlow<FirstWritingState> = _state

    /** Something that waits. [name]: what it is called, when it is nowhere else on the screen and would be lost. */
    private class Held(val name: String?, val act: suspend () -> Unit)

    /** What waits for the answer. The same thing tried twice waits once. */
    private val held = LinkedHashMap<String, Held>()
    private val checking = mutableSetOf<String>()
    private var group: String? = null
    /** The engine was asked about this group. */
    private var known = false
    private var turn = 0

    private fun start(g: String?) {
        if (g == group) return
        group = g
        known = false
        turn++
        val gone = _state.value.names
        held.clear()
        checking.clear()
        _state.value = FirstWritingState()
        if (gone.isNotEmpty()) lost(gone)
    }

    /** The screen is gone. */
    fun close() = start(null)

    private fun noteHeld() {
        _state.value = _state.value.copy(holds = held.isNotEmpty(), names = held.values.mapNotNull { it.name }.distinct())
    }

    /** Asks the engine. Of two reads at once, the later one counts. */
    private suspend fun read(g: String): GroupQuestionView? {
        val mine = ++turn
        val q = engine.question(g)
        if (mine == turn && g == group) {
            known = true
            _state.value = _state.value.copy(question = q)
        }
        return q
    }

    private suspend fun goOn() {
        val all = held.values.toList()
        held.clear()
        noteHeld()
        _state.value = _state.value.copy(asking = false, again = null)
        all.forEach { it.act() }
    }

    /** The question is gone without a yes here. While an answer is on its way, that decides what goes out. */
    private fun ended() {
        if (_state.value.busy) return
        held.values.removeAll { it.name == null }
        noteHeld()
        _state.value = _state.value.copy(asking = false, again = null)
    }

    /** Does [act], which sends something in this group: at once, or after a yes. For [name] see [Held]. */
    suspend fun before(g: String, key: String, name: String? = null, act: suspend () -> Unit) {
        start(g)
        if (known && _state.value.question == null) {
            // Done again by hand: what is left of it doesn't go out as well.
            held.remove(key)
            noteHeld()
            return act()
        }
        if (!checking.add(key)) return
        val q = try {
            read(g)
        } catch (e: CancellationException) {
            if (name != null) lost(listOf(name))
            throw e
        } finally {
            checking.remove(key)
        }
        if (g != group) {
            if (name != null) lost(listOf(name))
            return
        }
        if (q == null) {
            held.remove(key)
            ended()
            return act()
        }
        held[key] = Held(name, act)
        noteHeld()
        _state.value = _state.value.copy(asking = true)
    }

    /** The same for several groups, one after the other ([at] says which): [act] runs once, at the end. */
    suspend fun beforeAll(groups: List<String>, key: String, at: (group: String) -> Unit, act: suspend () -> Unit) {
        val g = groups.firstOrNull() ?: return act()
        at(g)
        before(g, key) { beforeAll(groups.drop(1), key, at, act) }
    }

    /** A group is on screen (null: none), or something changed. */
    suspend fun look(g: String?) {
        start(g)
        if (g == null) return
        val q = read(g)
        if (g != group) return
        if (q == null) ended() else askForHeld()
    }

    private fun askForHeld() {
        if (held.isNotEmpty()) _state.value = _state.value.copy(asking = true)
    }

    /** Sends what is left, after a new question if there is one by now. */
    suspend fun sendLeft() {
        val g = group ?: return
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true, error = null)
        try {
            val q = read(g)
            if (g != group) return
            if (q == null) goOn() else askForHeld()
        } catch (e: Exception) {
            _state.value = _state.value.copy(error = e.plain)
        } finally {
            _state.value = _state.value.copy(busy = false)
        }
    }

    fun dropLeft() {
        held.clear()
        noteHeld()
    }

    /** The answer about the device shown. Returns the device to open the removal of, after a no. */
    suspend fun answer(yes: Boolean): String? {
        val s = _state.value
        val d = s.device ?: return null
        val g = group ?: return null
        if (s.busy) return null
        _state.value = s.copy(busy = true, error = null)
        try {
            engine.answer(d.id, yes)
            _state.value = _state.value.copy(again = null)
            if (read(g) == null && g == group) {
                if (yes) goOn()
            }
        } catch (e: Exception) {
            _state.value = _state.value.copy(error = e.plain)
            return null
        } finally {
            _state.value = _state.value.copy(busy = false)
            // After a no, or when the answer failed and the question ended meanwhile.
            if (g == group && known && _state.value.question == null) ended()
        }
        // A no removes nothing by itself: the removal asks again.
        return if (yes || d.removed) null else d.id
    }

    /** The person said no to this device before, and wants to say yes. */
    fun askAgain(id: String) {
        _state.value = _state.value.copy(asking = true, again = id)
    }
}
