package io.github.aimindseye.tenseven.cosgrove.core

import io.github.aimindseye.tenseven.cosgrove.core.AssistantText.t
import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Cosgrove's answers to [PhoneCommand]s, in the phone's language, from what was read on the phone. */
class PhoneReplies(
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val locale: Locale = Locale.getDefault(),
) {
    fun contact(
        name: String,
        field: ContactField,
        found: List<ContactDetails>,
    ): String {
        if (found.isEmpty()) return t("contact_none", name)
        val label = t(FIELD_KEYS.getValue(field))
        return found.joinToString("\n") { c ->
            val shown = if (c.work) t("contact_work", c.name) else c.name
            if (c.values.isEmpty()) {
                t("contact_missing", shown, label)
            } else {
                val values = if (field == ContactField.Birthday) c.values.map(::birthday) else c.values
                t("contact_line", shown, label, values.joinToString(", "))
            }
        }
    }

    /** "1990-05-12" or "--05-12" (no year) as "12 May 1990" or "12 May"; anything else as it is. */
    fun birthday(value: String): String =
        runCatching {
            if (value.startsWith("--")) {
                MonthDay.parse(value).format(DateTimeFormatter.ofPattern("d MMMM", locale))
            } else {
                val long = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)
                LocalDate.parse(value.take(ISO_DATE)).format(long)
            }
        }.getOrDefault(value)

    fun lastText(
        name: String,
        last: LastText?,
    ): String {
        if (last == null) return t("last_none", name)
        val whenSent = dateTime(last.at)
        val body = last.body.take(MAX_QUOTE)
        val key = if (last.sent) "last_sent" else "last_received"
        return t(key, last.name, whenSent, body)
    }

    fun agenda(
        command: PhoneCommand.Agenda,
        items: List<AgendaItem>,
    ): String {
        val period = t(periodKey(command))
        if (items.isEmpty()) return t("agenda_none", period)
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).withZone(zone)
        val lines =
            items.map { item ->
                val begin = time.format(Instant.ofEpochMilli(item.begin))
                val span =
                    when {
                        item.task && item.allDay -> null
                        item.task -> begin
                        item.allDay -> t("all_day")
                        else -> "$begin–${time.format(Instant.ofEpochMilli(item.end))}"
                    }
                val title = if (item.work) t("contact_work", item.title) else item.title
                val mark = if (item.task) TASK_MARK else EVENT_MARK
                listOfNotNull(mark, span, title).joinToString("  ")
            }
        return (listOf(t("agenda_header", period)) + lines).joinToString("\n")
    }

    fun alarm(command: PhoneCommand.Alarm): String {
        val time = java.time.LocalTime.of(command.hour, command.minute)
        return t("alarm_set", DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(time))
    }

    fun timer(command: PhoneCommand.Timer): String = t("timer_set", duration(command.seconds))

    /** "1 h 5 min", "90 s" stays "1 min 30 s". */
    fun duration(seconds: Int): String {
        val h = seconds / SECONDS_IN_HOUR
        val m = seconds % SECONDS_IN_HOUR / SECONDS_IN_MINUTE
        val s = seconds % SECONDS_IN_MINUTE
        return listOfNotNull(
            h.takeIf { it > 0 }?.let { "$it h" },
            m.takeIf { it > 0 }?.let { "$it min" },
            s.takeIf { it > 0 }?.let { "$it s" },
        ).joinToString(" ")
    }

    /** Midnight at the start of today ([offset] 0) or tomorrow (1), in the phone's time zone. */
    fun dayStart(
        now: Instant,
        offset: Int,
    ): Long =
        now
            .atZone(zone)
            .toLocalDate()
            .plusDays(offset.toLong())
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()

    private fun dateTime(millis: Long): String =
        DateTimeFormatter
            .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(locale)
            .withZone(zone)
            .format(Instant.ofEpochMilli(millis))

    companion object {
        private const val ISO_DATE = 10
        private const val EVENT_MARK = "•"
        private const val TASK_MARK = "☐"
        private const val MAX_QUOTE = 160
        private const val SECONDS_IN_HOUR = 3600
        private const val SECONDS_IN_MINUTE = 60
        private val FIELD_KEYS =
            mapOf(
                ContactField.Number to "field_number",
                ContactField.Address to "field_address",
                ContactField.Birthday to "field_birthday",
                ContactField.Email to "field_email",
            )

        fun periodKey(command: PhoneCommand.Agenda): String {
            val day = if (command.dayOffset == 0) "" else "tomorrow_"
            return when (command.part) {
                DayPart.Day -> if (command.dayOffset == 0) "period_today" else "period_tomorrow"
                DayPart.Morning -> "period_${day}morning"
                DayPart.Afternoon -> "period_${day}afternoon"
                DayPart.Evening -> "period_${day}evening"
            }
        }
    }
}
