package fr.netypareo.agenda

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarExpanderTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val windowStart = ZonedDateTime.of(2026, 12, 20, 0, 0, 0, 0, zone)
    private val windowEnd = windowStart.plusDays(30)

    @Test
    fun expandsWeeklyRuleWithCountAndExceptionDate() {
        val rawEvents = parse(
            "BEGIN:VEVENT",
            "UID:weekly",
            "DTSTART;TZID=Europe/Paris:20261221T080000",
            "DTEND;TZID=Europe/Paris:20261221T100000",
            "RRULE:FREQ=WEEKLY;COUNT=4;BYDAY=MO,WE",
            "EXDATE;TZID=Europe/Paris:20261228T080000",
            "SUMMARY:TP Java",
            "END:VEVENT"
        )

        val events = CalendarExpander().expand(rawEvents, windowStart, windowEnd)

        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 21),
                LocalDate.of(2026, 12, 23),
                LocalDate.of(2026, 12, 30)
            ),
            events.map { it.start.toLocalDate() }
        )
        assertTrue(events.all { it.category == EventCategory.TP })
    }

    @Test
    fun appliesModifiedAndCancelledOccurrences() {
        val rawEvents = parse(
            "BEGIN:VEVENT",
            "UID:weekly",
            "DTSTART;TZID=Europe/Paris:20261221T080000",
            "DTEND;TZID=Europe/Paris:20261221T100000",
            "RRULE:FREQ=WEEKLY;COUNT=3;BYDAY=MO",
            "SUMMARY:Cours hebdo",
            "END:VEVENT",
            "BEGIN:VEVENT",
            "UID:weekly",
            "RECURRENCE-ID;TZID=Europe/Paris:20261221T080000",
            "DTSTART;TZID=Europe/Paris:20261221T080000",
            "DTEND;TZID=Europe/Paris:20261221T100000",
            "SUMMARY:Cours annulé",
            "STATUS:CANCELLED",
            "END:VEVENT",
            "BEGIN:VEVENT",
            "UID:weekly",
            "RECURRENCE-ID;TZID=Europe/Paris:20261228T080000",
            "DTSTART;TZID=Europe/Paris:20261228T140000",
            "DTEND;TZID=Europe/Paris:20261228T160000",
            "SUMMARY:Réunion exceptionnelle",
            "END:VEVENT"
        )

        val events = CalendarExpander().expand(rawEvents, windowStart, windowEnd)

        assertEquals(2, events.size)
        assertEquals("Réunion exceptionnelle", events[0].title)
        assertEquals(14, events[0].start.hour)
        assertEquals(EventCategory.MEETING, events[0].category)
        assertEquals("Cours hebdo", events[1].title)
        assertEquals(LocalDate.of(2027, 1, 4), events[1].start.toLocalDate())
    }

    @Test
    fun keepsOnlyEventsOverlappingThirtyDayWindow() {
        val rawEvents = parse(
            "BEGIN:VEVENT",
            "UID:past",
            "DTSTART;TZID=Europe/Paris:20261219T100000",
            "DTEND;TZID=Europe/Paris:20261219T110000",
            "SUMMARY:Passé",
            "END:VEVENT",
            "BEGIN:VEVENT",
            "UID:ongoing",
            "DTSTART;TZID=Europe/Paris:20261220T070000",
            "DTEND;TZID=Europe/Paris:20261220T090000",
            "SUMMARY:En cours",
            "END:VEVENT",
            "BEGIN:VEVENT",
            "UID:before-end",
            "DTSTART;TZID=Europe/Paris:20270119T073000",
            "DTEND;TZID=Europe/Paris:20270119T083000",
            "SUMMARY:Avant la limite",
            "END:VEVENT",
            "BEGIN:VEVENT",
            "UID:at-end",
            "DTSTART;TZID=Europe/Paris:20270119T080000",
            "DTEND;TZID=Europe/Paris:20270119T090000",
            "SUMMARY:Après la limite",
            "END:VEVENT"
        )
        val start = ZonedDateTime.of(2026, 12, 20, 8, 0, 0, 0, zone)

        val events = CalendarExpander().expand(rawEvents, start, start.plusDays(30))

        assertEquals(listOf("En cours", "Avant la limite"), events.map { it.title })
    }

    @Test
    fun skipsMonthsWithoutTheConfiguredDay() {
        val rawEvents = parse(
            "BEGIN:VEVENT",
            "UID:monthly",
            "DTSTART;TZID=Europe/Paris:20260131T090000",
            "DTEND;TZID=Europe/Paris:20260131T110000",
            "RRULE:FREQ=MONTHLY;COUNT=3",
            "SUMMARY:Cours mensuel",
            "END:VEVENT"
        )
        val start = ZonedDateTime.of(2026, 1, 1, 0, 0, 0, 0, zone)

        val events = CalendarExpander().expand(rawEvents, start, start.plusMonths(6))

        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 3, 31),
                LocalDate.of(2026, 5, 31)
            ),
            events.map { it.start.toLocalDate() }
        )
    }

    private fun parse(vararg eventLines: String): List<RawCalendarEvent> {
        val calendar = (listOf("BEGIN:VCALENDAR") + eventLines + "END:VCALENDAR")
            .joinToString("\r\n")
        return IcsParser(zone).parse(calendar)
    }
}
