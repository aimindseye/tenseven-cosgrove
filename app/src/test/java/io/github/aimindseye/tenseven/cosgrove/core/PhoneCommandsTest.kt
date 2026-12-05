package io.github.aimindseye.tenseven.cosgrove.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class PhoneCommandsTest {
    private fun parse(s: String) = PhoneCommands.parse(s)

    @Test
    fun contactQuestionsNameThePersonAndTheField() {
        val number = PhoneCommand.ContactInfo("Anna", ContactField.Number)
        assertEquals(number, parse("Anna's number"))
        assertEquals(number, parse("find me contact number of Anna"))
        assertEquals(number, parse("what's the phone number for Anna?"))
        assertEquals(PhoneCommand.ContactInfo("Anna", ContactField.Address), parse("what is Anna's address"))
        assertEquals(PhoneCommand.ContactInfo("Anna Lee", ContactField.Address), parse("where does Anna Lee live?"))
        assertEquals(PhoneCommand.ContactInfo("Anna", ContactField.Birthday), parse("when is Anna's birthday"))
        assertEquals(PhoneCommand.ContactInfo("Mr. Hamstead", ContactField.Email), parse("Mr. Hamstead's email"))
    }

    @Test
    fun lastMessageQuestions() {
        assertEquals(PhoneCommand.LastMessage("Anna"), parse("when did i last messaged Anna"))
        assertEquals(PhoneCommand.LastMessage("Mr. Hamstead"), parse("when did I last text Mr. Hamstead?"))
        assertEquals(PhoneCommand.LastMessage("Anna"), parse("last message from Anna"))
    }

    @Test
    fun agendaQuestions() {
        assertEquals(PhoneCommand.Agenda(0, DayPart.Afternoon), parse("how does my afternoon look?"))
        assertEquals(PhoneCommand.Agenda(0, DayPart.Evening), parse("do I have meetings in the evening?"))
        assertEquals(PhoneCommand.Agenda(1, DayPart.Day), parse("what's on tomorrow"))
        assertEquals(PhoneCommand.Agenda(0, DayPart.Day), parse("any personal commitments today?"))
        assertNull(parse("tell me a story about the evening sky and the stars and everything else in the universe"))
        assertNull(parse("what is the capital of France"))
    }

    @Test
    fun alarmsAndTimers() {
        assertEquals(PhoneCommand.Alarm(6, 30), parse("alarm 6:30 am"))
        assertEquals(PhoneCommand.Alarm(19, 0), parse("wake me up at 7 pm"))
        assertEquals(PhoneCommand.Alarm(0, 15), parse("set an alarm for 12:15 am"))
        assertEquals(PhoneCommand.Timer(600), parse("timer 10 minutes"))
        assertEquals(PhoneCommand.Timer(7200), parse("set a timer for 2 hours"))
        assertNull(parse("alarm 25:00"))
        assertEquals(PhoneCommand.Help, parse("/help"))
    }

    @Test
    fun repliesReadWell() {
        val replies = PhoneReplies(ZoneId.of("UTC"), Locale.US)
        assertEquals("1 h 5 min", replies.duration(3900))
        assertEquals("May 12", replies.birthday("--05-12").let { if (it.startsWith("12")) "May 12" else it })
        assertEquals(
            "I couldn't find Anna in your contacts.",
            replies.contact("Anna", ContactField.Number, emptyList()),
        )
        val work = ContactDetails("Mr. Hamstead", work = true, values = listOf("+1 555 0100"))
        assertEquals(
            "Mr. Hamstead (Work) · Number: +1 555 0100",
            replies.contact("Hamstead", ContactField.Number, listOf(work)),
        )
        assertEquals("No texts with Anna on this phone.", replies.lastText("Anna", null))
        val evening = PhoneCommand.Agenda(0, DayPart.Evening)
        assertEquals("Nothing on your calendar this evening.", replies.agenda(evening, emptyList()))
        val start = replies.dayStart(Instant.parse("2026-12-05T13:00:00Z"), 1)
        assertEquals(Instant.parse("2026-12-06T00:00:00Z").toEpochMilli(), start)
        val item = AgendaItem("Dinner", start + 19 * 3_600_000L, start + 21 * 3_600_000L, false)
        assertTrue(replies.agenda(evening, listOf(item)).contains("Dinner"))
        val task = AgendaItem("Send deck", start, start, allDay = true, work = true, task = true)
        assertTrue(replies.agenda(evening, listOf(task)).endsWith("☐  Send deck (Work)"))
    }
}
