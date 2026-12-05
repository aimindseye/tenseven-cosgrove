package io.github.aimindseye.tenseven.cosgrove.platform

import android.Manifest
import android.content.Context
import io.github.aimindseye.tenseven.cosgrove.core.AssistantText.t
import io.github.aimindseye.tenseven.cosgrove.core.Butler
import io.github.aimindseye.tenseven.cosgrove.core.PhoneCommand
import io.github.aimindseye.tenseven.cosgrove.core.PhoneReplies
import java.time.Instant

/** Answers a [PhoneCommand] from the phone itself. Call [missing] first; [answer] may take a moment (texts). */
class PhoneCommandRunner(
    context: Context,
    private val phone: PhoneActions,
) {
    private val lookup = PhoneLookup(context)
    private val clock = ClockHandoff(context)
    private val replies = PhoneReplies()

    /** The permissions [command] needs that the owner has not granted yet. */
    fun missing(command: PhoneCommand): List<String> = needs(command).filterNot(lookup::can)

    /** The line that asks for [command]'s permissions, when the owner says no. */
    fun deniedKey(command: PhoneCommand): String =
        when (command) {
            is PhoneCommand.LastMessage -> "sms_read_permission"
            is PhoneCommand.Agenda -> "calendar_permission"
            else -> "contacts_permission"
        }

    fun answer(command: PhoneCommand): String =
        when (command) {
            is PhoneCommand.ContactInfo -> {
                replies.contact(command.name, command.field, lookup.contact(command.name, command.field))
            }

            is PhoneCommand.LastMessage -> {
                val numbers = phone.recipients(command.name)
                val shown = numbers.firstOrNull()?.name ?: command.name
                val last = if (numbers.isEmpty()) null else lookup.lastText(shown, numbers.map { it.number })
                replies.lastText(shown, last)
            }

            is PhoneCommand.Agenda -> {
                replies.agenda(command, lookup.agenda(replies.dayStart(Instant.now(), command.dayOffset), command.part))
            }

            is PhoneCommand.Alarm -> {
                if (clock.alarm(command.hour, command.minute)) replies.alarm(command) else t("clock_failed")
            }

            is PhoneCommand.Timer -> {
                if (clock.timer(command.seconds)) replies.timer(command) else t("clock_failed")
            }

            PhoneCommand.Help -> {
                t("help_text")
            }
        }

    private fun needs(command: PhoneCommand): List<String> =
        when (command) {
            is PhoneCommand.ContactInfo -> {
                listOf(Manifest.permission.READ_CONTACTS)
            }

            is PhoneCommand.LastMessage -> {
                listOfNotNull(
                    Manifest.permission.READ_CONTACTS.takeUnless { Butler.isNumber(command.name) },
                    Manifest.permission.READ_SMS,
                )
            }

            is PhoneCommand.Agenda -> {
                listOf(Manifest.permission.READ_CALENDAR)
            }

            else -> {
                emptyList()
            }
        }
}
