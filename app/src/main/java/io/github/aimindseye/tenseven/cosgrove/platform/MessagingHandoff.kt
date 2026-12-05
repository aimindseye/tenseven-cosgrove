package io.github.aimindseye.tenseven.cosgrove.platform

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import io.github.aimindseye.tenseven.cosgrove.core.DraftKind
import io.github.aimindseye.tenseven.cosgrove.core.MessagingApp
import io.github.aimindseye.tenseven.cosgrove.core.MessagingApps
import java.util.Locale

/**
 * Opens a prepared text in a messaging app, for the owner to send there. Nothing is sent from here and nothing is
 * read back: Cosgrove only starts the app's own compose screen. Activities are found when the text is handed over,
 * never by a fixed class name, because apps rename them between releases.
 */
class MessagingHandoff(
    private val context: Context,
) {
    private val packages: PackageManager get() = context.packageManager

    /** The installed package for [app], or null when it is not installed. Messages is always there. */
    fun installedPackage(app: MessagingApp): String? = app.packages.firstOrNull(::isInstalled)

    fun isInstalled(app: MessagingApp): Boolean = app == MessagingApps.MESSAGES || installedPackage(app) != null

    /** Messages first, then the other apps that are installed, in catalogue order. */
    fun installed(): List<MessagingApp> = MessagingApps.ALL.filter(::isInstalled)

    /** Opens [body] for [to] in [app] (Messages when [app] is not installed). False when nothing could open it. */
    fun open(
        app: MessagingApp,
        to: String,
        body: String,
    ): Boolean {
        val pkg = installedPackage(app)
        val chosen = if (pkg == null) MessagingApps.MESSAGES else app
        return intents(chosen, pkg, to, body).any(::start)
    }

    private fun intents(
        app: MessagingApp,
        pkg: String?,
        to: String,
        body: String,
    ): List<Intent> {
        val international = international(to)
        val share = pkg?.let { shareIntent(it, body) }
        val first =
            when (app.kind) {
                DraftKind.Sms -> smsIntent(to, body).apply { pkg?.let(::setPackage) }
                DraftKind.WhatsApp -> international?.let { view(MessagingApps.whatsAppLink(it, body), pkg) }
                DraftKind.Telegram -> MessagingApps.telegramLink(to, international, body)?.let { view(it, pkg) }
                DraftKind.Line -> view(MessagingApps.lineLink(body), pkg)
                DraftKind.Signal -> international?.let { signalIntent(pkg, it, body) }
                DraftKind.Share -> null
            }
        return listOfNotNull(first, share)
    }

    private fun smsIntent(
        to: String,
        body: String,
    ) = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", to, null)).putExtra("sms_body", body.trim())

    private fun view(
        link: String,
        pkg: String?,
    ) = Intent(Intent.ACTION_VIEW, Uri.parse(link)).apply { pkg?.let(::setPackage) }

    private fun shareIntent(
        pkg: String,
        body: String,
    ) = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body.trim()).setPackage(pkg)

    /** Signal and Molly open a chat from a system-contact row: their exported contact activity, found by type. */
    private fun signalIntent(
        pkg: String?,
        international: String,
        body: String,
    ): Intent? {
        val activity =
            pkg?.let { name ->
                val find = Intent(Intent.ACTION_VIEW).setType(SIGNAL_CONTACT).setPackage(name)
                packages
                    .queryIntentActivities(find, PackageManager.MATCH_DEFAULT_ONLY)
                    .firstNotNullOfOrNull { found ->
                        found.activityInfo
                            ?.takeIf { it.exported && it.enabled && it.packageName == name }
                            ?.let { ComponentName(it.packageName, it.name) }
                    }
            }
        val data = Uri.parse("sms:$international?body=${MessagingApps.encode(body)}")
        return activity?.let { Intent(Intent.ACTION_VIEW).setComponent(it).setDataAndType(data, SIGNAL_CONTACT) }
    }

    private fun start(intent: Intent): Boolean =
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }

    /** [to] as +<country><number>, using the network's or SIM's country, or null when it is not a phone number. */
    private fun international(to: String): String? {
        val normalized = PhoneNumberUtils.normalizeNumber(to)
        val telephony = context.getSystemService(TelephonyManager::class.java)
        val country =
            listOfNotNull(telephony?.networkCountryIso, telephony?.simCountryIso, Locale.getDefault().country)
                .firstOrNull { it.isNotBlank() }
        return when {
            normalized.length < MIN_DIGITS -> null
            normalized.startsWith("+") && normalized.drop(1).all(Char::isDigit) -> normalized
            country == null -> null
            else -> PhoneNumberUtils.formatNumberToE164(normalized, country.uppercase(Locale.ROOT))
        }
    }

    private fun isInstalled(pkg: String): Boolean =
        runCatching { packages.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0)) }.isSuccess

    private companion object {
        const val SIGNAL_CONTACT = "vnd.android.cursor.item/vnd.org.thoughtcrime.securesms.contact"
        const val MIN_DIGITS = 3
    }
}
