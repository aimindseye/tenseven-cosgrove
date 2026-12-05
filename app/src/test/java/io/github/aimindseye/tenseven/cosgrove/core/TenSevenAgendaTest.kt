package io.github.aimindseye.tenseven.cosgrove.core

import org.junit.Assert.assertEquals
import org.junit.Test

class TenSevenAgendaTest {
    private val hour = 3_600_000L

    @Test
    fun mergesInTimeOrderAndShowsSharedEventsOnce() {
        val phone =
            listOf(
                AgendaItem("Dinner", 19 * hour, 20 * hour, allDay = false),
                AgendaItem("Gym", 17 * hour, 18 * hour, allDay = false),
            )
        val tenSeven =
            listOf(
                AgendaItem("dinner ", 19 * hour, 20 * hour, allDay = false),
                AgendaItem("Board call", 18 * hour, 19 * hour, allDay = false, work = true),
                AgendaItem("Send deck", 18 * hour, 18 * hour, allDay = false, work = true, task = true),
            )
        val merged = TenSevenAgenda.merge(phone, tenSeven, DayPart.Evening, MAX)
        assertEquals(listOf("Gym", "Board call", "Send deck", "dinner "), merged.map { it.title })
        assertEquals(true, merged[1].work)
    }

    @Test
    fun keepsAllDayItemsOnlyForTheWholeDay() {
        val items =
            listOf(
                AgendaItem("Holiday", 0, 24 * hour, allDay = true),
                AgendaItem("Pay rent", 0, 0, allDay = true, task = true),
                AgendaItem("Lunch", 12 * hour, 13 * hour, allDay = false),
            )
        assertEquals(listOf("Lunch"), TenSevenAgenda.merge(emptyList(), items, DayPart.Afternoon, MAX).map { it.title })
        assertEquals(3, TenSevenAgenda.merge(emptyList(), items, DayPart.Day, MAX).size)
        assertEquals(2, TenSevenAgenda.merge(emptyList(), items, DayPart.Day, 2).size)
    }

    private companion object {
        const val MAX = 12
    }
}
