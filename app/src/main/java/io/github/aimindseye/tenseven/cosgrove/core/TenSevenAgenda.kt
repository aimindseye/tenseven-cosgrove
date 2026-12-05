package io.github.aimindseye.tenseven.cosgrove.core

/**
 * What Cosgrove reads from TenSeven Calendar and TenSeven Tasks, which share the owner's Personal and Work items
 * (each app's Work copy hands its items to its Personal copy over Android's connected-apps link). The full
 * contract, for the apps that serve it, is in docs/TENSEVEN_AGENDA.md. Until an app serves it, Cosgrove finds
 * nothing there and answers from the phone's calendars alone.
 */
object TenSevenAgenda {
    /** Signature permission: only apps signed with the TenSeven key can read the items. */
    const val PERMISSION = "io.github.aimindseye.tenseven.permission.READ_AGENDA"

    const val CALENDAR_AUTHORITY = "io.github.aimindseye.tenseven.calendar.agenda"
    const val TASKS_AUTHORITY = "io.github.aimindseye.tenseven.tasks.agenda"
    const val EVENTS_PATH = "events"
    const val TASKS_PATH = "tasks"

    /** Query parameters: the window, epoch milliseconds, [FROM] included and [TO] not. */
    const val FROM = "from"
    const val TO = "to"

    const val TITLE = "title"
    const val BEGIN = "begin"
    const val END = "end"
    const val ALL_DAY = "all_day"
    const val DUE = "due"
    const val HAS_TIME = "has_time"

    /** "personal" or "work". */
    const val SPACE = "space"
    const val SPACE_WORK = "work"

    /**
     * Cosgrove's agenda: the phone's calendars plus TenSeven's events and tasks, in time order, with an event that
     * both list (same title and start) shown once, as TenSeven has it. All-day events and tasks with no time are
     * kept only when the whole day was asked for; at most [max] items.
     */
    fun merge(
        phone: List<AgendaItem>,
        tenSeven: List<AgendaItem>,
        part: DayPart,
        max: Int,
    ): List<AgendaItem> {
        val shared = tenSeven.filterNot { it.task }.map { it.title.trim().lowercase() to it.begin }.toSet()
        val own = phone.filterNot { (it.title.trim().lowercase() to it.begin) in shared }
        return (own + tenSeven)
            .filter { !it.allDay || part == DayPart.Day }
            .sortedWith(compareBy<AgendaItem>({ !it.allDay }, { it.begin }, { it.task }))
            .take(max)
    }
}
