package fr.netypareo.agenda

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class IcsParserTest {
    private val zone = ZoneId.of("Europe/Paris")

    @Test
    fun parsesFoldedTextTimeZonesAndAllDayEvents() {
        val calendar = listOf(
            "BEGIN:VCALENDAR",
            "BEGIN:VEVENT",
            "UID:course-1",
            "DTSTART;TZID=Europe/Paris:20261221T080000",
            "DTEND;TZID=Europe/Paris:20261221T100000",
            "SUMMARY:Cours de math\\, groupe 1",
            "DESCRIPTION:Première ligne\\nDeuxième ligne avec un texte",
            "  replié",
            "LOCATION:Salle B\\; 204",
            "CATEGORIES:COURS",
            "END:VEVENT",
            "BEGIN:VEVENT",
            "UID:day-1",
            "DTSTART;VALUE=DATE:20261222",
            "SUMMARY:Réunion pédagogique",
            "END:VEVENT",
            "END:VCALENDAR"
        ).joinToString("\r\n")

        val rawEvents = IcsParser(zone).parse(calendar)
        assertEquals(2, rawEvents.size)
        assertEquals("Cours de math, groupe 1", rawEvents[0].summary)
        assertEquals("Salle B; 204", rawEvents[0].location)
        assertTrue(rawEvents[0].description.contains("Première ligne\nDeuxième ligne"))
        assertTrue(rawEvents[0].description.endsWith("replié"))

        val events = CalendarExpander().expand(
            rawEvents,
            ZonedDateTime.of(2026, 12, 20, 8, 0, 0, 0, zone),
            ZonedDateTime.of(2027, 1, 19, 8, 0, 0, 0, zone)
        )
        assertEquals(2, events.size)
        assertEquals(EventCategory.COURSE, events[0].category)
        assertEquals(8, events[0].start.hour)
        assertEquals(10, events[0].end.hour)
        assertTrue(events[1].allDay)
        assertEquals(events[1].start.toLocalDate().plusDays(1), events[1].end.toLocalDate())
        assertEquals(EventCategory.MEETING, events[1].category)
    }

    @Test
    fun rejectsContentThatIsNotACalendar() {
        assertThrows(IcsParseException::class.java) {
            IcsParser(zone).parse("This is not an iCalendar file")
        }
    }
}
