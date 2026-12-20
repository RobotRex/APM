package fr.netypareo.agenda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalendarUrlValidatorTest {
    @Test
    fun keepsHttpsUrlAndQueryToken() {
        val url = "https://example.com/ical?id=abc%20123&token=secret"
        assertEquals(url, CalendarUrlValidator.normalizeOrNull("  $url  "))
    }

    @Test
    fun rejectsUnsafeOrInvalidUrls() {
        val invalidUrls = listOf(
            "",
            "not a url",
            "http://example.com/calendar.ics",
            "https://",
            "https://user:password@example.com/calendar.ics",
            "https://example.com/calendar.ics#private"
        )
        invalidUrls.forEach { url ->
            assertNull(url, CalendarUrlValidator.normalizeOrNull(url))
        }
    }
}
