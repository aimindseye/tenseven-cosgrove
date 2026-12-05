package io.github.aimindseye.tenseven.cosgrove.core

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** How a messaging app takes a prepared text. */
enum class DraftKind {
    /** An smsto: link: the phone's Messages app, or an SMS app that answers smsto. */
    Sms,

    /** A wa.me link with the number and the text. */
    WhatsApp,

    /** A tg://resolve link with the number and the text. */
    Telegram,

    /** LINE's share link: the text, and the owner picks the chat in LINE. */
    Line,

    /** Signal and Molly: their system-contact entry point, with the number and the text. */
    Signal,

    /** Android's share sheet aimed at the app: the text, and the owner picks the chat there. */
    Share,
}

/**
 * A messaging app Cosgrove can hand a text to. Only Messages is sent from Cosgrove itself, and only while he is the
 * phone's assistant; every other app opens with the text filled in, for the owner to send there. Package names are
 * the apps' own; each one is listed in the manifest's queries so Android says whether it is installed.
 */
data class MessagingApp(
    val id: String,
    /** The app's own name (a brand name, not translated); Messages is named by [AssistantText] instead. */
    val name: String,
    val packages: List<String>,
    val kind: DraftKind,
) {
    /** True when the draft opens with the recipient already chosen; otherwise the owner picks the chat there. */
    val carriesRecipient: Boolean get() = kind != DraftKind.Line && kind != DraftKind.Share
}

/** What pressing Send on a prepared text does. */
enum class TextRoute { SendHere, Draft }

/**
 * The apps Cosgrove knows, with the draft links they accept. The list and the links follow openminilaunch's
 * messaging catalogue (katoaapps/openminilaunch, Apache-2.0).
 */
object MessagingApps {
    val MESSAGES = MessagingApp("messages", "", emptyList(), DraftKind.Sms)

    val ALL: List<MessagingApp> =
        listOf(
            MESSAGES,
            MessagingApp("whatsapp", "WhatsApp", listOf("com.whatsapp"), DraftKind.WhatsApp),
            MessagingApp("whatsapp_business", "WhatsApp Business", listOf("com.whatsapp.w4b"), DraftKind.WhatsApp),
            MessagingApp("signal", "Signal", listOf("org.thoughtcrime.securesms"), DraftKind.Signal),
            MessagingApp("molly", "Molly", listOf("im.molly.app"), DraftKind.Signal),
            MessagingApp(
                "telegram",
                "Telegram",
                listOf("org.telegram.messenger", "org.telegram.messenger.web"),
                DraftKind.Telegram,
            ),
            MessagingApp("line", "LINE", listOf("jp.naver.line.android"), DraftKind.Line),
            MessagingApp("textnow", "TextNow", listOf("com.enflick.android.TextNow"), DraftKind.Sms),
            MessagingApp("textfree", "Textfree", listOf("com.pinger.textfree"), DraftKind.Sms),
            share("beeper", "Beeper", "com.beeper.android"),
            share("viber", "Viber", "com.viber.voip"),
            share("messenger", "Messenger", "com.facebook.orca"),
            share("slack", "Slack", "com.Slack"),
            share("teams", "Microsoft Teams", "com.microsoft.teams"),
            share("discord", "Discord", "com.discord"),
            share("kakaotalk", "KakaoTalk", "com.kakao.talk"),
            share("wechat", "WeChat", "com.tencent.mm"),
            share("groupme", "GroupMe", "com.groupme.android"),
            share("snapchat", "Snapchat", "com.snapchat.android"),
            share("zalo", "Zalo", "com.zing.zalo"),
            share("nextcloud_talk", "Nextcloud Talk", "com.nextcloud.talk2"),
        )

    /** Every package name in [ALL]; the manifest's queries must list each one (a test checks). */
    val PACKAGES: List<String> get() = ALL.flatMap { it.packages }

    fun byId(id: String?): MessagingApp = ALL.firstOrNull { it.id == id } ?: MESSAGES

    /** The app the owner named ("WhatsApp", "signal", "SMS", "text message"), or null when none matches. */
    fun named(words: String): MessagingApp? {
        val key =
            words
                .trim()
                .trimEnd('.', '!')
                .lowercase()
                .filter { it.isLetterOrDigit() }
        if (key in MESSAGES_NAMES) return MESSAGES
        return ALL.firstOrNull { app -> app != MESSAGES && (key == app.id.replace("_", "") || key == squash(app.name)) }
    }

    private fun squash(name: String) = name.lowercase().filter { it.isLetterOrDigit() }

    private val MESSAGES_NAMES = setOf("messages", "sms", "text", "textmessage", "googlemessages")

    /** Sent from Cosgrove only with Messages and Send automatically on; every other app gets a draft. */
    fun route(
        app: MessagingApp,
        sendAutomatically: Boolean,
    ): TextRoute = if (app == MESSAGES && sendAutomatically) TextRoute.SendHere else TextRoute.Draft

    /** https://wa.me/<digits>?text=… for a number in international form (+14155550100). */
    fun whatsAppLink(
        international: String,
        body: String,
    ): String = "https://wa.me/${international.filter(Char::isDigit)}?text=${encode(body)}"

    /** tg://resolve?phone=<digits>&text=… for a number, or ?domain=<username> for an @username. */
    fun telegramLink(
        to: String,
        international: String?,
        body: String,
    ): String? {
        val target =
            when {
                international != null -> "phone=${international.filter(Char::isDigit)}"
                USERNAME.matches(to.trim().removePrefix("@")) -> "domain=${to.trim().removePrefix("@")}"
                else -> return null
            }
        return "tg://resolve?$target&text=${encode(body)}"
    }

    fun lineLink(body: String): String = "https://line.me/R/share?text=${encode(body)}"

    /** Percent-encoding for a query value (a space is %20, not +). */
    fun encode(value: String): String = URLEncoder.encode(value.trim(), StandardCharsets.UTF_8).replace("+", "%20")

    private val USERNAME = Regex("[A-Za-z][A-Za-z0-9_]{3,31}")

    private fun share(
        id: String,
        name: String,
        pkg: String,
    ) = MessagingApp(id, name, listOf(pkg), DraftKind.Share)
}
