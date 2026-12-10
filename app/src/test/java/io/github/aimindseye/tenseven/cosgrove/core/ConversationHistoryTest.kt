package io.github.aimindseye.tenseven.cosgrove.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationHistoryTest {
    private val settings =
        AssistantSettings(provider = AssistantProvider.Custom, address = "https://server.invalid/v1", model = "chosen")

    private fun body(
        history: ConversationHistory,
        question: String,
    ): String = (history.plan(settings, question) as AskPlan.Send).body

    private fun messages(body: String): List<*> = Json.at(Json.parse(body), "messages") as List<*>

    @Test
    fun completedTurnsPersistAndFailedRequestsNeverEnterHistory() {
        val history = ConversationHistory()
        history.record("First question", "First answer")
        body(history, "Unanswered question")
        val wire = messages(body(history, "Next question"))
        assertEquals(listOf("system", "user", "assistant", "user"), wire.map { Json.at(it, "role") })
        assertEquals("First question", Json.at(wire, 1, "content"))
        assertEquals("First answer", Json.at(wire, 2, "content"))
        assertEquals("Next question", Json.at(wire, 3, "content"))
        history.clear()
        assertEquals(2, messages(body(history, "Fresh question")).size)
    }

    @Test
    fun historyEvictsWholePairsAndRemainsWithinRequestBudget() {
        val history = ConversationHistory()
        repeat(20) { index -> history.record("Question $index", "Answer $index") }
        val wire = messages(body(history, "Latest"))
        assertEquals(20, wire.size)
        assertEquals("Question 11", Json.at(wire, 1, "content"))
        assertEquals("Latest", Json.at(wire, wire.lastIndex, "content"))
        history.record("A".repeat(4000), "B".repeat(4000))
        val bounded = body(history, "Next")
        assertTrue(bounded.toByteArray(Charsets.UTF_8).size <= ChatProtocol.MAX_REQUEST_BYTES)
        assertEquals(2, messages(bounded).size)
    }

    @Test
    fun blankOversizedAndControlCharacterMessagesAreNotSentOrRecorded() {
        val history = ConversationHistory()
        listOf("", " ", "é".repeat(2049), "bad\u0000").forEach {
            assertNull(history.plan(settings, it))
            history.record(it, "Answer")
            history.record("Question", it)
        }
        assertEquals(2, messages(body(history, "Valid")).size)
        assertTrue(history.plan(AssistantSettings(), "Valid") is AskPlan.Blocked)
        assertEquals("Valid", Json.at(messages(body(history, "Valid")), 1, "content"))
        assertNull(history.plan(settings, "\\".repeat(4096)))
    }
}
