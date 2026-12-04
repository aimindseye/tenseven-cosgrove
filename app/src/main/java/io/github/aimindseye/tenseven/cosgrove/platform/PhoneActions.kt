package io.github.aimindseye.tenseven.cosgrove.platform

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import io.github.aimindseye.tenseven.cosgrove.core.Butler

/** One number to text, with the name the owner will see on the confirm card. */
data class Recipient(
    val name: String,
    val number: String,
)

/**
 * Cosgrove's hands on the phone: find who a text is for, and hand it to the Messages app once the owner has
 * confirmed. The owner sends it from there; Cosgrove never sends a text itself (no SEND_SMS permission).
 * Contacts are read on the phone and never reach the model.
 */
class PhoneActions(
    private val context: Context,
) {
    fun canReadContacts(): Boolean = granted(Manifest.permission.READ_CONTACTS)

    /** Contacts whose name matches [to] (a number is its own recipient), best first, at most [MAX]. */
    fun recipients(to: String): List<Recipient> =
        when {
            Butler.isNumber(to) -> listOf(Recipient(to.trim(), to.trim()))
            canReadContacts() -> contacts(to)
            else -> emptyList()
        }

    private fun contacts(to: String): List<Recipient> {
        val uri = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(to.trim()))
        val columns =
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            )
        val found = mutableListOf<Recipient>()
        runCatching {
            context.contentResolver
                .query(uri, columns, null, null, ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY + " DESC")
                ?.use { c ->
                    while (c.moveToNext() && found.size < MAX) {
                        val name = c.getString(0).orEmpty()
                        val number = c.getString(1).orEmpty()
                        if (number.isNotBlank() && found.none { it.number == number }) found += Recipient(name, number)
                    }
                }
        }
        return found
    }

    /** The text in the Messages app instead, for the owner to send there. */
    fun draftInMessages(
        number: String,
        body: String,
    ): Boolean =
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
                    .putExtra("sms_body", body)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        }.getOrDefault(false)

    private fun granted(name: String) = context.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val MAX = 4
    }
}
