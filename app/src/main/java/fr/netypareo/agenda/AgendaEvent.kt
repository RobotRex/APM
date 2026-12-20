package fr.netypareo.agenda

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

enum class EventCategory {
    COURSE,
    TP,
    MEETING,
    OTHER
}

data class AgendaEvent(
    val uid: String,
    val title: String,
    val description: String,
    val location: String,
    val start: ZonedDateTime,
    val end: ZonedDateTime,
    val allDay: Boolean,
    val category: EventCategory
) {
    val occurrenceId: String
        get() = if (allDay) {
            "$uid|date|${start.toLocalDate()}"
        } else {
            "$uid|instant|${start.toInstant()}"
        }
}

internal data class IcsDateTime(
    val localDateTime: LocalDateTime,
    val zoneId: ZoneId,
    val allDay: Boolean
) {
    fun toZonedDateTime(): ZonedDateTime = localDateTime.atZone(zoneId)

    fun occurrenceKey(): String = if (allDay) {
        "date|${localDateTime.toLocalDate()}"
    } else {
        "instant|${toZonedDateTime().toInstant()}"
    }
}

internal enum class RecurrenceFrequency {
    DAILY,
    WEEKLY,
    MONTHLY,
    YEARLY
}

internal data class ByDay(
    val dayOfWeek: DayOfWeek,
    val ordinal: Int? = null
)

internal data class RecurrenceRule(
    val frequency: RecurrenceFrequency,
    val interval: Int = 1,
    val count: Int? = null,
    val until: IcsDateTime? = null,
    val byDay: List<ByDay> = emptyList(),
    val byMonthDay: List<Int> = emptyList(),
    val byMonth: List<Int> = emptyList(),
    val weekStart: DayOfWeek = DayOfWeek.MONDAY
)

internal data class RawCalendarEvent(
    val uid: String,
    val summary: String,
    val description: String,
    val location: String,
    val categories: String,
    val start: IcsDateTime,
    val end: IcsDateTime?,
    val duration: Duration?,
    val recurrenceRule: RecurrenceRule?,
    val exceptionDates: List<IcsDateTime>,
    val recurrenceId: IcsDateTime?,
    val cancelled: Boolean
)
