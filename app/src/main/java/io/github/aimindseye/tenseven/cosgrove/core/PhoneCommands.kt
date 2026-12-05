package io.github.aimindseye.tenseven.cosgrove.core

/** What a contact question asks for. */
enum class ContactField { Number, Address, Birthday, Email }

private const val MIDNIGHT = 0
private const val NOON = 12
private const val FIVE_PM = 17
private const val END_OF_DAY = 24

/** Part of a day an agenda question covers (hours, end not included). */
enum class DayPart(
    val fromHour: Int,
    val toHour: Int,
) {
    Day(MIDNIGHT, END_OF_DAY),
    Morning(MIDNIGHT, NOON),
    Afternoon(NOON, FIVE_PM),
    Evening(FIVE_PM, END_OF_DAY),
}

/** A contact's details of one kind. [work] is true for a contact from the Work profile. */
data class ContactDetails(
    val name: String,
    val work: Boolean,
    val values: List<String>,
)

/** The newest text with someone: [sent] when the owner sent it. */
data class LastText(
    val name: String,
    val sent: Boolean,
    val body: String,
    val at: Long,
)

/**
 * An event or (when [task]) a task due in the asked-for window. A task's [begin] and [end] are its due time, and
 * [allDay] means it has no time. [work] is true for an item from the Work profile.
 */
data class AgendaItem(
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val work: Boolean = false,
    val task: Boolean = false,
)

/**
 * A question Cosgrove answers on the phone, with no model: a contact's details, the last text with someone, the
 * calendar, an alarm or a timer. Everything is read on the phone and nothing reaches the model.
 */
sealed interface PhoneCommand {
    data class ContactInfo(
        val name: String,
        val field: ContactField,
    ) : PhoneCommand

    data class LastMessage(
        val name: String,
    ) : PhoneCommand

    /** [dayOffset] 0 is today, 1 tomorrow. */
    data class Agenda(
        val dayOffset: Int,
        val part: DayPart,
    ) : PhoneCommand

    data class Alarm(
        val hour: Int,
        val minute: Int,
    ) : PhoneCommand

    data class Timer(
        val seconds: Int,
    ) : PhoneCommand

    data object Help : PhoneCommand
}

/** Reads English phone questions; anything else is left for the model (null). */
object PhoneCommands {
    private val OPTS = RegexOption.IGNORE_CASE
    private const val NAME = """([\p{L}0-9.'’ -]{1,60}?)"""
    private val FIELD_WORDS =
        mapOf(
            "number" to ContactField.Number,
            "phone" to ContactField.Number,
            "phone number" to ContactField.Number,
            "mobile" to ContactField.Number,
            "contact number" to ContactField.Number,
            "address" to ContactField.Address,
            "birthday" to ContactField.Birthday,
            "email" to ContactField.Email,
            "email address" to ContactField.Email,
            "e-mail" to ContactField.Email,
        )
    private val FIELD = FIELD_WORDS.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
    private const val LEAD =
        """^(?:(?:what(?:'s| is)|find(?: me)?|get(?: me)?|show(?: me)?|give me|tell me)\s+)?(?:the\s+)?"""

    private val FIELD_OF = Regex("""$LEAD(?:$FIELD_PREFIX)?($FIELD)\s+(?:of|for)\s+$NAME[?.!]*$""", OPTS)
    private val POSSESSIVE = Regex("""$LEAD$NAME['’]s?\s+($FIELD)[?.!]*$""", OPTS)
    private val WHEN_BIRTHDAY = Regex("""^when(?:'s| is)\s+$NAME['’]s?\s+birthday[?.!]*$""", OPTS)
    private val WHERE_LIVES = Regex("""^where\s+does\s+$NAME\s+live[?.!]*$""", OPTS)
    private val LAST =
        Regex(
            """^(?:when\s+(?:did\s+i|was\s+the)\s+last\s+""" +
                """(?:message|text|messaged|texted|time\s+i\s+(?:messaged|texted))""" +
                """|(?:what\s+was\s+(?:the|my)\s+)?last\s+(?:message|text))""" +
                """\s+(?:from\s+|with\s+|to\s+)?$NAME[?.!]*$""",
            OPTS,
        )
    private val ALARM =
        Regex(
            """^(?:set\s+)?(?:an?\s+)?(?:alarm|wake\s+me(?:\s+up)?)\s+(?:for\s+|at\s+)?""" +
                """(\d{1,2})(?::(\d{2}))?\s*(am|pm|a\.m\.|p\.m\.)?[?.!]*$""",
            OPTS,
        )
    private val TIMER =
        Regex(
            """^(?:set\s+)?(?:an?\s+)?timer\s+(?:for\s+)?(\d{1,3})\s*""" +
                """(seconds?|secs?|minutes?|mins?|hours?|hrs?)[?.!]*$""",
            OPTS,
        )
    private val AGENDA_WORDS =
        Regex(
            """\b(how does|how's|what's on|what is on|do i have|any|meetings?|commitments?|calendar|schedule|""" +
                """agenda|plans?|busy|free)\b""",
            OPTS,
        )

    private const val FIELD_PREFIX = """(?:contact\s+)?"""
    private const val HOURS_IN_HALF_DAY = 12
    private const val HOURS_IN_DAY = 24
    private const val SECONDS_IN_MINUTE = 60
    private const val SECONDS_IN_HOUR = 3600
    private const val MAX_MINUTE = 59
    private const val MAX_TIMER_SECONDS = HOURS_IN_DAY * SECONDS_IN_HOUR

    fun parse(input: String): PhoneCommand? {
        val s = input.trim().replace(Regex("\\s+"), " ")
        return when {
            s.equals("/help", ignoreCase = true) || s.equals("help", ignoreCase = true) -> PhoneCommand.Help
            else -> contact(s) ?: last(s) ?: alarm(s) ?: timer(s) ?: agenda(s)
        }
    }

    private fun contact(s: String): PhoneCommand? =
        WHEN_BIRTHDAY.find(s)?.let { info(it.groupValues[1], ContactField.Birthday) }
            ?: WHERE_LIVES.find(s)?.let { info(it.groupValues[1], ContactField.Address) }
            ?: FIELD_OF.find(s)?.let { info(it.groupValues[2], field(it.groupValues[1])) }
            ?: POSSESSIVE.find(s)?.let { info(it.groupValues[1], field(it.groupValues[2])) }

    private fun field(word: String): ContactField = FIELD_WORDS.getValue(word.lowercase())

    private fun info(
        name: String,
        field: ContactField,
    ): PhoneCommand? = cleanName(name)?.let { PhoneCommand.ContactInfo(it, field) }

    private fun last(s: String): PhoneCommand? =
        LAST.find(s)?.let { match -> cleanName(match.groupValues[1])?.let(PhoneCommand::LastMessage) }

    private fun alarm(s: String): PhoneCommand? {
        val match = ALARM.find(s) ?: return null
        val (hourText, minuteText, halfText) = match.destructured
        var hour = hourText.toInt()
        val minute = minuteText.ifEmpty { "0" }.toInt()
        val half = halfText.lowercase().replace(".", "")
        if (half == "pm" && hour < HOURS_IN_HALF_DAY) hour += HOURS_IN_HALF_DAY
        if (half == "am" && hour == HOURS_IN_HALF_DAY) hour = 0
        val said = hourText.toInt()
        val valid = hour < HOURS_IN_DAY && minute <= MAX_MINUTE && (half.isEmpty() || said in 1..HOURS_IN_HALF_DAY)
        return if (valid) PhoneCommand.Alarm(hour, minute) else null
    }

    private fun timer(s: String): PhoneCommand? {
        val match = TIMER.find(s) ?: return null
        val amount = match.groupValues[1].toInt()
        val unit = match.groupValues[2].lowercase()
        val seconds =
            when {
                unit.startsWith("h") -> amount * SECONDS_IN_HOUR
                unit.startsWith("m") -> amount * SECONDS_IN_MINUTE
                else -> amount
            }
        return if (seconds in 1..MAX_TIMER_SECONDS) PhoneCommand.Timer(seconds) else null
    }

    /** "how does my afternoon look", "do I have meetings this evening", "what's on tomorrow". */
    private fun agenda(s: String): PhoneCommand? {
        val lower = s.lowercase()
        val part =
            when {
                "morning" in lower -> DayPart.Morning
                "afternoon" in lower -> DayPart.Afternoon
                "evening" in lower || "tonight" in lower -> DayPart.Evening
                else -> DayPart.Day
            }
        val day = if ("tomorrow" in lower) 1 else 0
        val aboutTime = part != DayPart.Day || "today" in lower || day == 1 || "my day" in lower
        val asks = AGENDA_WORDS.containsMatchIn(lower) || lower.startsWith("how does")
        return if (aboutTime && asks && lower.length <= MAX_AGENDA_LENGTH) PhoneCommand.Agenda(day, part) else null
    }

    private const val MAX_AGENDA_LENGTH = 80

    /** A name as said: trimmed, "Mr." kept, a leading "my " dropped; null when empty. */
    private fun cleanName(raw: String): String? =
        raw
            .trim()
            .removePrefix("my ")
            .trim('\'', '’', ' ')
            .takeIf { it.isNotEmpty() }
}
