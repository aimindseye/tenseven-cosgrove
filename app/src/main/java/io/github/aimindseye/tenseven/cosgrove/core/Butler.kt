package io.github.aimindseye.tenseven.cosgrove.core

/**
 * What Cosgrove may do on the phone: prepare a text message (SMS). Nothing is ever sent until the
 * owner presses Send on the confirm card, whether the owner typed the command or the model
 * proposed it, so a reply shaped by text someone shared into the chat cannot send on its own.
 * Pure Kotlin: the activity resolves the name on the phone and sends.
 */
sealed interface ButlerAction {
    /**
     * A text to [to], a contact's name or a phone number, as the owner or the model wrote it. [app] is a
     * [MessagingApps] id when the owner named one ("on WhatsApp"); null means the app chosen in Settings.
     */
    data class SendSms(
        val to: String,
        val body: String,
        val app: String? = null,
    ) : ButlerAction
}

object Butler {
    const val MAX_TO = 60
    const val MAX_BODY = 1_000

    /** The line the model answers with to propose a text (Persona.system says how). */
    const val SMS_TAG = "SEND_SMS"
    private const val SMS_SEPARATOR = "::"

    /** Words that start a typed text command. The colon keeps "text me a poem" a question. */
    private val SMS_WORDS = setOf("text", "sms", "message", "/text", "/send", "/message")

    /** "Anna on WhatsApp", "Anna via Signal": the words that put an app after the name. */
    private val APP_WORDS = Regex("""^(.+?)\s+(?:on|via|in|using|with)\s+(.+)$""", RegexOption.IGNORE_CASE)

    /**
     * "text Anna: running late", "sms +15551234567: on my way" or "/send Anna on WhatsApp: running late": a text the
     * owner typed, which needs no model. Null when [input] is anything else (then it goes to the model).
     */
    fun typed(input: String): ButlerAction.SendSms? {
        val s = input.trim()
        val word = s.substringBefore(' ', "").lowercase()
        val rest = s.substringAfter(' ')
        val command = word in SMS_WORDS && ':' in rest
        return if (command) action(rest.substringBefore(':'), rest.substringAfter(':')) else null
    }

    /** "SEND_SMS Anna :: running late" (or "SEND_SMS Anna on WhatsApp :: …") on a line of its own; null otherwise. */
    fun proposed(reply: String): ButlerAction.SendSms? {
        val line =
            reply
                .lineSequence()
                .map { it.trim().trim('`').trim() }
                .firstOrNull { it.startsWith("$SMS_TAG ") && SMS_SEPARATOR in it } ?: return null
        val rest = line.removePrefix(SMS_TAG)
        return action(rest.substringBefore(SMS_SEPARATOR), rest.substringAfter(SMS_SEPARATOR))
    }

    private fun action(
        to: String,
        body: String,
    ): ButlerAction.SendSms? {
        val (who, app) = recipientAndApp(to.trim())
        val name = who.trim().trim('"', '\'').trim()
        val text = body.trim().trim('"').trim()
        if (name.isEmpty() || text.isEmpty() || name.length > MAX_TO) return null
        return ButlerAction.SendSms(name, text.take(MAX_BODY), app)
    }

    /** Splits "Anna on WhatsApp" into Anna and the app's id; a name with no known app after it stays whole. */
    private fun recipientAndApp(to: String): Pair<String, String?> {
        val match = APP_WORDS.find(to)
        val app = match?.let { MessagingApps.named(it.groupValues[2]) }
        return if (match == null || app == null) to to null else match.groupValues[1] to app.id
    }

    /** "send a message to", "text", "tell" …: how a spoken text starts (speech has no colon). */
    private val SPOKEN_START =
        Regex(
            """^(?:please\s+)?(?:send\s+(?:a\s+)?(?:text|message|sms)(?:\s+message)?\s+to|""" +
                """message|text|sms|tell|/send|/text)\s+(.+)$""",
            RegexOption.IGNORE_CASE,
        )
    private val APP_JOINERS = setOf("on", "via", "in", "using", "with")
    private val BODY_JOINERS = setOf("that", "saying", "say", "to")
    private const val MAX_NAME_WORDS = 4

    /**
     * A text said without a colon ("text Anna on WhatsApp running late"), for when no model is set up to read it.
     * Where the name ends is unknown, so this gives every reading, the longest name first; the activity keeps the
     * first whose name is a contact or a number. Empty when [input] does not start like a text.
     */
    fun spoken(input: String): List<ButlerAction.SendSms> {
        val rest = SPOKEN_START.find(input.trim())?.groupValues?.get(1) ?: return emptyList()
        val words = rest.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return (minOf(MAX_NAME_WORDS, words.size - 1) downTo 1).mapNotNull { n -> reading(words, n) }
    }

    private fun reading(
        words: List<String>,
        nameWords: Int,
    ): ButlerAction.SendSms? {
        var body = words.drop(nameWords)
        var app: String? = null
        if (body.size > 1 && body.first().lowercase() in APP_JOINERS) {
            val two = body.drop(1).take(2).joinToString(" ")
            val named = MessagingApps.named(two)?.let { 2 to it } ?: MessagingApps.named(body[1])?.let { 1 to it }
            if (named != null) {
                app = named.second.id
                body = body.drop(1 + named.first)
            }
        }
        if (body.firstOrNull()?.lowercase() in BODY_JOINERS) body = body.drop(1)
        val name = words.take(nameWords).joinToString(" ").trimEnd(',', ':')
        val text =
            body
                .joinToString(" ")
                .trim()
                .trimStart(',', ':')
                .trim()
        val usable = text.isNotEmpty() && name.length <= MAX_TO && words[nameWords - 1].lowercase() !in APP_JOINERS
        return if (usable) ButlerAction.SendSms(name, text.take(MAX_BODY), app) else null
    }

    /** True when [to] is a phone number rather than a name: digits with + ( ) - . and spaces. */
    fun isNumber(to: String): Boolean {
        val digits = to.count { it.isDigit() }
        return digits >= MIN_DIGITS && to.all { it.isDigit() || it in NUMBER_PUNCTUATION }
    }

    private const val MIN_DIGITS = 3
    private const val NUMBER_PUNCTUATION = "+()-. "
}
