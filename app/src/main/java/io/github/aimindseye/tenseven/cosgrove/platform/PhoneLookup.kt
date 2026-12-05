package io.github.aimindseye.tenseven.cosgrove.platform

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds
import android.provider.Telephony
import android.telephony.PhoneNumberUtils
import io.github.aimindseye.tenseven.cosgrove.core.AgendaItem
import io.github.aimindseye.tenseven.cosgrove.core.ContactDetails
import io.github.aimindseye.tenseven.cosgrove.core.ContactField
import io.github.aimindseye.tenseven.cosgrove.core.DayPart
import io.github.aimindseye.tenseven.cosgrove.core.LastText
import io.github.aimindseye.tenseven.cosgrove.core.TenSevenAgenda

/**
 * Reads the phone for [io.github.aimindseye.tenseven.cosgrove.core.PhoneCommand]s: contacts (Work contacts through
 * Android's work-contacts search, numbers and emails only), texts, the calendars, and TenSeven Calendar's and
 * TenSeven Tasks' Personal and Work items. Only what was asked is read,
 * and nothing is stored or sent anywhere. Each needs its permission; the activity asks first.
 */
class PhoneLookup(
    private val context: Context,
) {
    fun can(permission: String): Boolean = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun contact(
        name: String,
        field: ContactField,
    ): List<ContactDetails> {
        val found = personal(name, field)
        val work =
            when (field) {
                ContactField.Number -> work(CommonDataKinds.Phone.ENTERPRISE_CONTENT_FILTER_URI, name, PHONE_COLUMNS)
                ContactField.Email -> work(CommonDataKinds.Email.ENTERPRISE_CONTENT_FILTER_URI, name, EMAIL_COLUMNS)
                else -> emptyList()
            }
        return found + work.filter { w -> found.none { it.name == w.name && it.values == w.values } }
    }

    /** Personal contacts matching [name], with the [field] values from their data rows. */
    private fun personal(
        name: String,
        field: ContactField,
    ): List<ContactDetails> {
        val ids = mutableMapOf<Long, String>()
        val filter = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(name))
        query(filter, arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)) { c ->
            ids[c.getLong(0)] = c.getString(1).orEmpty()
            ids.size < MAX_CONTACTS
        }
        val (mime, column) = DATA_KINDS.getValue(field)
        return ids.mapNotNull { (id, display) ->
            val values = mutableListOf<String>()
            query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(column),
                Where(
                    "${ContactsContract.Data.CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?" +
                        if (field == ContactField.Birthday) {
                            " AND ${CommonDataKinds.Event.TYPE}=${CommonDataKinds.Event.TYPE_BIRTHDAY}"
                        } else {
                            ""
                        },
                    arrayOf(id.toString(), mime),
                ),
            ) { c ->
                c
                    .getString(0)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() && it !in values }
                    ?.let { values += it }
                true
            }
            ContactDetails(display, work = false, values = values)
        }
    }

    /** Work contacts matching [name] (Android's work-contacts search; it gives numbers and emails, not addresses). */
    private fun work(
        uri: Uri,
        name: String,
        columns: Array<String>,
    ): List<ContactDetails> {
        val byName = linkedMapOf<String, MutableList<String>>()
        query(Uri.withAppendedPath(uri, Uri.encode(name)), columns + ContactsContract.Data.CONTACT_ID) { c ->
            val isWork = ContactsContract.Contacts.isEnterpriseContactId(c.getLong(2))
            val value = c.getString(1)?.trim().orEmpty()
            if (isWork && value.isNotEmpty()) byName.getOrPut(c.getString(0).orEmpty()) { mutableListOf() }.add(value)
            true
        }
        return byName.entries.take(MAX_CONTACTS).map { (n, v) -> ContactDetails(n, work = true, values = v.distinct()) }
    }

    /** The newest text to or from any of [numbers], looking back over the latest [SCAN] texts. */
    fun lastText(
        name: String,
        numbers: List<String>,
    ): LastText? {
        var found: LastText? = null
        query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.TYPE, Telephony.Sms.BODY, Telephony.Sms.DATE),
            sort = "${Telephony.Sms.DATE} DESC",
        ) { c ->
            val address = c.getString(0).orEmpty()
            if (numbers.any { PhoneNumberUtils.areSamePhoneNumber(it, address, country()) }) {
                val sent = c.getInt(1) != Telephony.Sms.MESSAGE_TYPE_INBOX
                found = LastText(name, sent, c.getString(2).orEmpty(), c.getLong(DATE_COLUMN))
            }
            found == null && c.position < SCAN
        }
        return found
    }

    /**
     * Events on the phone's calendars that overlap [part] of the day [dayStart] begins, with TenSeven Calendar's
     * and TenSeven Tasks' Personal and Work items once those apps share them (see [TenSevenAgenda]).
     */
    fun agenda(
        dayStart: Long,
        part: DayPart,
    ): List<AgendaItem> {
        val from = dayStart + part.fromHour * HOUR
        val to = dayStart + part.toHour * HOUR
        val tenSeven = tenSevenEvents(from, to) + tenSevenTasks(from, to)
        return TenSevenAgenda.merge(phoneEvents(from, to), tenSeven, part, MAX_EVENTS)
    }

    private fun phoneEvents(
        from: Long,
        to: Long,
    ): List<AgendaItem> {
        if (!can(READ_CALENDAR)) return emptyList()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uri, from)
        ContentUris.appendId(uri, to)
        val items = mutableListOf<AgendaItem>()
        query(
            uri.build(),
            arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
            ),
            Where("${CalendarContract.Instances.VISIBLE}=1"),
            sort = "${CalendarContract.Instances.BEGIN} ASC",
        ) { c ->
            items += AgendaItem(c.getString(0).orEmpty(), c.getLong(1), c.getLong(2), c.getInt(ALL_DAY_COLUMN) == 1)
            items.size < MAX_READ
        }
        return items
    }

    /** TenSeven Calendar's events in the window; none when it does not share them (yet). */
    private fun tenSevenEvents(
        from: Long,
        to: Long,
    ): List<AgendaItem> {
        val items = mutableListOf<AgendaItem>()
        val columns = arrayOf(TenSevenAgenda.TITLE, TenSevenAgenda.BEGIN, TenSevenAgenda.END, TenSevenAgenda.ALL_DAY)
        query(tenSeven(TenSevenAgenda.CALENDAR_AUTHORITY, TenSevenAgenda.EVENTS_PATH, from, to), null) { c ->
            val at = columns.map { c.getColumnIndex(it) }
            val title = c.getString(at[0]).orEmpty()
            if (at.none { it < 0 } && title.isNotBlank()) {
                val allDay = c.getInt(at[ALL_DAY_COLUMN]) == 1
                items += AgendaItem(title, c.getLong(at[1]), c.getLong(at[2]), allDay, work = isWork(c))
            }
            items.size < MAX_READ
        }
        return items
    }

    /** TenSeven Tasks' open tasks due in the window; none when it does not share them (yet). */
    private fun tenSevenTasks(
        from: Long,
        to: Long,
    ): List<AgendaItem> {
        val items = mutableListOf<AgendaItem>()
        val columns = arrayOf(TenSevenAgenda.TITLE, TenSevenAgenda.DUE, TenSevenAgenda.HAS_TIME)
        query(tenSeven(TenSevenAgenda.TASKS_AUTHORITY, TenSevenAgenda.TASKS_PATH, from, to), null) { c ->
            val at = columns.map { c.getColumnIndex(it) }
            val title = if (at[0] < 0) "" else c.getString(at[0]).orEmpty()
            if (at.none { it < 0 } && title.isNotBlank()) {
                val due = c.getLong(at[1])
                val noTime = c.getInt(at[2]) == 0
                items += AgendaItem(title, due, due, allDay = noTime, work = isWork(c), task = true)
            }
            items.size < MAX_READ
        }
        return items
    }

    private fun tenSeven(
        authority: String,
        path: String,
        from: Long,
        to: Long,
    ): Uri =
        Uri
            .Builder()
            .scheme("content")
            .authority(authority)
            .appendPath(path)
            .appendQueryParameter(TenSevenAgenda.FROM, from.toString())
            .appendQueryParameter(TenSevenAgenda.TO, to.toString())
            .build()

    private fun isWork(c: Cursor): Boolean {
        val at = c.getColumnIndex(TenSevenAgenda.SPACE)
        return at >= 0 && c.getString(at) == TenSevenAgenda.SPACE_WORK
    }

    private fun country(): String =
        context.resources.configuration.locales[0]
            .country
            .ifEmpty { "US" }

    /** A query's selection and its arguments. */
    private class Where(
        val selection: String? = null,
        val args: Array<String>? = null,
    )

    /** Reads [uri] row by row while [row] says go on; a missing app or permission reads as no rows. */
    private fun query(
        uri: Uri,
        columns: Array<String>?,
        where: Where = Where(),
        sort: String? = null,
        row: (Cursor) -> Boolean,
    ) {
        runCatching {
            context.contentResolver.query(uri, columns, where.selection, where.args, sort)?.use { c ->
                while (c.moveToNext() && row(c)) Unit
            }
        }
    }

    companion object {
        const val READ_SMS = Manifest.permission.READ_SMS
        const val READ_CALENDAR = Manifest.permission.READ_CALENDAR
        const val READ_CONTACTS = Manifest.permission.READ_CONTACTS
        private const val MAX_CONTACTS = 3
        private const val MAX_EVENTS = 12
        private const val MAX_READ = 50
        private const val ALL_DAY_COLUMN = 3
        private const val DATE_COLUMN = 3
        private const val SCAN = 2000
        private const val HOUR = 3_600_000L
        private val PHONE_COLUMNS = arrayOf(CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY, CommonDataKinds.Phone.NUMBER)
        private val EMAIL_COLUMNS = arrayOf(CommonDataKinds.Email.DISPLAY_NAME_PRIMARY, CommonDataKinds.Email.ADDRESS)
        private val DATA_KINDS =
            mapOf(
                ContactField.Number to (CommonDataKinds.Phone.CONTENT_ITEM_TYPE to CommonDataKinds.Phone.NUMBER),
                ContactField.Email to (CommonDataKinds.Email.CONTENT_ITEM_TYPE to CommonDataKinds.Email.ADDRESS),
                ContactField.Address to
                    (
                        CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE to
                            CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS
                    ),
                ContactField.Birthday to (CommonDataKinds.Event.CONTENT_ITEM_TYPE to CommonDataKinds.Event.START_DATE),
            )
    }
}
