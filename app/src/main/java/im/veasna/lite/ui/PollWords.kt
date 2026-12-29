package im.veasna.lite.ui

import im.veasna.core.PollAnswerView
import im.veasna.core.PollView
import java.text.Normalizer
import kotlin.math.roundToInt

/**
 * Polls (PROTOCOL §4.9): what a person typed for a new one, and the words a card shows. The engine
 * makes, counts and closes polls; this only says early, next to its field, what it would refuse.
 */
internal object PollWords {
    const val MAX_QUESTION = 300
    const val MAX_ANSWER = 100
    const val MIN_ANSWERS = 2
    const val MAX_ANSWERS = 10

    /** What is wrong with a new poll, by field; the answers in the order typed. */
    data class Problems(val question: String?, val answers: List<String?>)

    private val SPACES = Regex("[\\s\\p{Z}\\u0085]+")

    /** What the engine can't put into a line: unseen control characters, which come along with some pasted text. */
    private val UNUSABLE = Regex("[\\u0000-\\u001f\\u007f-\\u009f]")

    /** Words as the engine sends them: one space for each run of white space, none at the ends. */
    private fun tidy(words: String): String =
        Normalizer.normalize(words, Normalizer.Form.NFC).replace(SPACES, " ").trim(' ')

    private fun wrongWords(words: String, max: Int): String? {
        if (UNUSABLE.containsMatchIn(words)) return "This has an unseen character that can't be sent. Delete the text and type it again."
        val over = words.codePointCount(0, words.length) - max
        return if (over > 0) "This is $over ${if (over == 1) "character" else "characters"} too long." else null
    }

    /** Null when it can be sent. Answers left empty aren't sent. */
    fun problems(question: String, answers: List<String>): Problems? {
        val ask = tidy(question)
        val words = answers.map(::tidy)
        val seen = mutableSetOf<String>()
        val wrong = words.map { w ->
            when {
                w.isEmpty() -> null
                !seen.add(w.lowercase()) -> "This answer is already there."
                else -> wrongWords(w, MAX_ANSWER)
            }
        }.toMutableList()
        if (words.count { it.isNotEmpty() } < MIN_ANSWERS) {
            val empty = words.indexOfFirst { it.isEmpty() }
            if (empty >= 0) wrong[empty] = "Write at least $MIN_ANSWERS answers."
        }
        val q = if (ask.isEmpty()) "Write a question." else wrongWords(ask, MAX_QUESTION)
        return if (q == null && wrong.all { it == null }) null else Problems(q, wrong)
    }

    private fun votes(n: Int) = if (n == 1) "1 vote" else "$n votes"

    /** The share of the voters who chose this, in whole percent. */
    fun share(a: PollAnswerView, p: PollView): Int =
        if (p.people == 0u) 0 else (a.voters.size * 100.0 / p.people.toInt()).roundToInt()

    /** Beside an answer: "3 votes · 60 %". */
    fun count(a: PollAnswerView, p: PollView): String =
        if (p.people == 0u) votes(0) else "${votes(a.voters.size)} · ${share(a, p)} %"

    /** What TalkBack says for an answer. */
    fun label(a: PollAnswerView, p: PollView): String = listOfNotNull(
        a.text,
        votes(a.voters.size),
        if (p.people > 0u) "${share(a, p)} percent" else null,
        if (a.mine) "your choice" else null,
    ).joinToString(", ")

    fun people(p: PollView): String = when (p.people) {
        0u -> "No votes yet"
        1u -> "1 person voted"
        else -> "${p.people} people voted"
    }

    /** The numbers of the answers this person chose. */
    fun mine(p: PollView): List<Int> = p.answers.indices.filter { p.answers[it].mine }

    /** What is shown as chosen: ticks that aren't sent yet only while they still can be. */
    fun chosen(p: PollView, ticked: List<Int>?): List<Int> = ticked?.takeIf { p.canVote } ?: mine(p)

    /** Small notes under a poll, the ones that matter for this person now. */
    fun notes(p: PollView): List<String> = listOfNotNull(
        "Everyone here can see what you vote for.".takeIf { p.canVote && mine(p).isEmpty() },
        "Not everyone here can vote yet: their app may need an update.".takeIf { p.someCannotVote },
        ("The person who made this poll isn't in the group any more, so nobody can close it. " +
            "Others may see a slightly different count.").takeIf { p.authorGone },
        "Your vote isn't in the result.".takeIf { p.myVoteMissing },
        "The result has another vote of yours.".takeIf { p.myVoteDiffers },
        "The result includes people who have left since.".takeIf { p.includesLeft },
    )
}

/**
 * Sends what was chosen last. One vote goes at a time, and of those chosen while it is on its way only the
 * last goes after it, once. Used from one thread.
 */
internal class NewestVote(private val send: suspend (List<Int>) -> Unit) {
    private var next: List<Int>? = null

    /** The choice on its way, or the one that goes after it. */
    var going: List<Int>? = null
        private set

    fun choose(picks: List<Int>) {
        if (going == picks) return
        next = picks
        if (going != null) going = picks
    }

    /** Sends it now. Fails when the last one does. */
    suspend fun go() {
        if (going != null) return
        try {
            while (true) {
                val picks = next ?: return
                next = null
                going = picks
                try {
                    send(picks)
                } catch (e: Exception) {
                    if (next == null) throw e
                }
            }
        } finally {
            going = null
        }
    }
}
