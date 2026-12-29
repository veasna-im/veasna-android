package im.veasna.lite.ui

import im.veasna.core.PollAnswerView
import im.veasna.core.PollView
import im.veasna.core.PollVoterView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a new poll has to have, and the words on a poll's card. */
class PollTest {
    private fun poll(mine: Boolean = true, people: UInt = 3u, closed: Boolean = false, missing: Boolean = false) = PollView(
        question = "Lunch?",
        several = false,
        answers = listOf(
            PollAnswerView("Rice", mine, listOf(PollVoterView("aa", "Ana"), PollVoterView("bb", "Bo"))),
            PollAnswerView("Soup", false, listOf(PollVoterView("cc", "Chan"))),
        ),
        people = people,
        closed = closed,
        canVote = !closed,
        canClose = false,
        myVoteMissing = missing,
        myVoteDiffers = false,
        authorGone = false,
        includesLeft = false,
        someCannotVote = false,
    )

    @Test
    fun saysWhatIsWrongNextToItsField() {
        assertNull(PollWords.problems("Lunch?", listOf("Rice", "", "Soup")))
        assertEquals("Write a question.", PollWords.problems("  ", listOf("Rice", "Soup"))?.question)
        assertEquals(listOf(null, "Write at least 2 answers."), PollWords.problems("Lunch?", listOf("Rice", " "))?.answers)
        assertEquals("This answer is already there.", PollWords.problems("Lunch?", listOf("Rice", "  rice "))?.answers?.get(1))
        assertEquals("This is 1 character too long.", PollWords.problems("Lunch?", listOf("a".repeat(101), "b"))?.answers?.get(0))
        assertTrue(PollWords.problems("Lunch\u0007?", listOf("a", "b"))?.question.orEmpty().startsWith("This has an unseen character"))
        assertNull(PollWords.problems("Lunch\n\u2028now?", listOf("a", "b")))
        assertNull(PollWords.problems("😀".repeat(300), listOf("a", "b")))
        assertEquals("This is 2 characters too long.", PollWords.problems("😀".repeat(302), listOf("a", "b"))?.question)
    }

    @Test
    fun ticksThatWereNeverSentAreNoVoteOnceThePollIsClosed() {
        assertEquals(listOf(1), PollWords.chosen(poll(), listOf(1)))
        assertEquals(listOf(0), PollWords.chosen(poll(), null))
        assertEquals(listOf(0), PollWords.chosen(poll(closed = true), listOf(1)))
    }

    @Test
    fun theNewestChoiceGoesOnceAfterTheVoteOnItsWay() = runBlocking {
        val sent = mutableListOf<List<Int>>()
        val arrived = CompletableDeferred<Unit>()
        val votes = NewestVote { picks ->
            sent += picks
            arrived.await()
        }
        votes.choose(listOf(1))
        val first = launch { votes.go() }
        yield()
        for (pick in listOf(0, 1, 0)) {
            votes.choose(listOf(pick))
            votes.go()
        }
        assertEquals(listOf(listOf(1)), sent)
        arrived.complete(Unit)
        first.join()
        assertEquals(listOf(listOf(1), listOf(0)), sent)
        assertNull(votes.going)
    }

    @Test
    fun saysCountShareAndOwnChoiceInWords() {
        val p = poll()
        assertEquals("2 votes · 67 %", PollWords.count(p.answers[0], p))
        assertEquals("Rice, 2 votes, 67 percent, your choice", PollWords.label(p.answers[0], p))
        assertEquals("Soup, 1 vote, 33 percent", PollWords.label(p.answers[1], p))
        assertEquals("3 people voted", PollWords.people(p))
        assertEquals("No votes yet", PollWords.people(poll(people = 0u)))
    }

    @Test
    fun saysThatVotesAreSeenOnlyBeforeTheFirstOne() {
        assertEquals(listOf("Everyone here can see what you vote for."), PollWords.notes(poll(mine = false)))
        assertEquals(emptyList<String>(), PollWords.notes(poll()))
        assertEquals(listOf("Your vote isn't in the result."), PollWords.notes(poll(mine = false, closed = true, missing = true)))
    }
}
