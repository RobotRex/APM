package fr.netypareo.agenda

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

internal class CalendarExpander {
    fun expand(
        rawEvents: List<RawCalendarEvent>,
        windowStart: ZonedDateTime,
        windowEnd: ZonedDateTime
    ): List<AgendaEvent> {
        if (!windowEnd.isAfter(windowStart)) return emptyList()
        val masters = rawEvents.filter {
            it.recurrenceRule != null && it.recurrenceId == null && !it.cancelled
        }
        val masterUids = masters.mapTo(mutableSetOf()) { it.uid }
        val overrides = rawEvents.filter { it.recurrenceId != null }.groupBy { it.uid }
        val result = mutableListOf<AgendaEvent>()

        rawEvents.filter {
            it.recurrenceRule == null && it.recurrenceId == null && !it.cancelled
        }.forEach { result += toAgendaEvent(it) }

        masters.forEach { master ->
            result += expandMaster(
                master = master,
                overrides = overrides[master.uid].orEmpty(),
                windowStart = windowStart,
                windowEnd = windowEnd
            )
        }

        rawEvents.filter {
            it.recurrenceId != null && it.uid !in masterUids && !it.cancelled
        }.forEach { result += toAgendaEvent(it) }

        return result
            .filter { isWithinWindow(it, windowStart, windowEnd) }
            .distinctBy { it.occurrenceId }
            .sortedWith(
                compareBy<AgendaEvent> { it.start.toInstant() }
                    .thenBy { it.end.toInstant() }
                    .thenBy { it.title }
            )
    }

    private fun expandMaster(
        master: RawCalendarEvent,
        overrides: List<RawCalendarEvent>,
        windowStart: ZonedDateTime,
        windowEnd: ZonedDateTime
    ): List<AgendaEvent> {
        val rule = master.recurrenceRule ?: return emptyList()
        val start = master.start.toZonedDateTime()
        val overridesByKey = overrides.associateBy { it.recurrenceId?.occurrenceKey() }
        val exceptionKeys = master.exceptionDates.mapTo(mutableSetOf()) { it.occurrenceKey() }
        val handledOverrides = mutableSetOf<String>()
        val result = mutableListOf<AgendaEvent>()
        var generatedCount = 0
        var periodIndex = 0
        var stopped = false

        while (periodIndex < MAX_PERIODS && !stopped) {
            val lowerBound = periodLowerBound(start, rule, periodIndex)
            if (!lowerBound.toInstant().isBefore(windowEnd.toInstant())) break
            val candidates = candidatesForPeriod(start, rule, periodIndex)
            for (candidate in candidates) {
                if (isAfterUntil(candidate, rule.until)) {
                    stopped = true
                    break
                }
                if (!candidate.toInstant().isBefore(windowEnd.toInstant())) {
                    stopped = true
                    break
                }
                if (rule.count != null && generatedCount >= rule.count) {
                    stopped = true
                    break
                }
                generatedCount++
                val key = occurrenceKey(candidate, master.start.allDay)
                if (key in exceptionKeys) continue
                val override = overridesByKey[key]
                if (override != null) {
                    handledOverrides += key
                    if (!override.cancelled) result += toAgendaEvent(override)
                } else {
                    result += toAgendaEvent(master, candidate)
                }
                if (rule.count != null && generatedCount >= rule.count) {
                    stopped = true
                    break
                }
            }
            periodIndex++
        }

        overridesByKey.forEach { (key, override) ->
            if (key != null && key !in handledOverrides && key !in exceptionKeys && !override.cancelled) {
                result += toAgendaEvent(override)
            }
        }
        return result.filter { isWithinWindow(it, windowStart, windowEnd) }
    }

    private fun candidatesForPeriod(
        start: ZonedDateTime,
        rule: RecurrenceRule,
        periodIndex: Int
    ): List<ZonedDateTime> {
        val periodStart = periodStart(start, rule, periodIndex)
        val candidates = when (rule.frequency) {
            RecurrenceFrequency.DAILY -> listOf(periodStart).filter { matchesCommonFilters(it, rule) }
            RecurrenceFrequency.WEEKLY -> weeklyCandidates(periodStart, start, rule)
            RecurrenceFrequency.MONTHLY -> monthlyCandidates(periodStart, start, rule)
            RecurrenceFrequency.YEARLY -> yearlyCandidates(periodStart, start, rule)
        }
        return (candidates + if (periodIndex == 0) listOf(start) else emptyList())
            .filter { !it.isBefore(start) && matchesCommonFilters(it, rule) }
            .distinct()
            .sortedWith(compareBy<ZonedDateTime> { it.toInstant() }.thenBy { it.toLocalDateTime() })
    }

    private fun weeklyCandidates(
        periodStart: ZonedDateTime,
        start: ZonedDateTime,
        rule: RecurrenceRule
    ): List<ZonedDateTime> {
        val days = rule.byDay.map { it.dayOfWeek }.distinct().ifEmpty { listOf(start.dayOfWeek) }
        return days.map { day ->
            periodStart.plusDays(dayOffset(day, rule.weekStart).toLong())
        }.filter { matchesCommonFilters(it, rule) }
    }

    private fun monthlyCandidates(
        periodStart: ZonedDateTime,
        start: ZonedDateTime,
        rule: RecurrenceRule
    ): List<ZonedDateTime> {
        val month = YearMonth.from(periodStart)
        val days = when {
            rule.byMonthDay.isNotEmpty() -> rule.byMonthDay.mapNotNull { resolveMonthDay(month, it) }
            rule.byDay.isNotEmpty() -> rule.byDay.flatMap { resolveByDay(month, it) }
            else -> listOfNotNull(resolveMonthDay(month, start.dayOfMonth))
        }
        return days.distinct().sorted().map { day ->
            month.atDay(day).atTime(start.toLocalTime()).atZone(start.zone)
        }.filter { matchesCommonFilters(it, rule) }
    }

    private fun yearlyCandidates(
        periodStart: ZonedDateTime,
        start: ZonedDateTime,
        rule: RecurrenceRule
    ): List<ZonedDateTime> {
        val year = Year.from(periodStart)
        val dates = when {
            rule.byDay.isNotEmpty() && rule.byMonth.isEmpty() ->
                rule.byDay.flatMap { resolveByDay(year, it) }
            rule.byMonthDay.isNotEmpty() && rule.byMonth.isEmpty() ->
                (1..12).flatMap { month ->
                    val yearMonth = year.atMonth(month)
                    rule.byMonthDay.mapNotNull { resolveMonthDay(yearMonth, it) }.map(yearMonth::atDay)
                }
            else -> {
                val months = rule.byMonth.ifEmpty { listOf(start.monthValue) }
                months.flatMap { month ->
                    val yearMonth = year.atMonth(month)
                    when {
                        rule.byMonthDay.isNotEmpty() ->
                            rule.byMonthDay.mapNotNull { resolveMonthDay(yearMonth, it) }.map(yearMonth::atDay)
                        rule.byDay.isNotEmpty() ->
                            rule.byDay.flatMap { resolveByDay(yearMonth, it) }.map(yearMonth::atDay)
                        else -> listOfNotNull(resolveMonthDay(yearMonth, start.dayOfMonth)).map(yearMonth::atDay)
                    }
                }
            }
        }
        return dates.distinct().sorted().map { date ->
            date.atTime(start.toLocalTime()).atZone(start.zone)
        }.filter { matchesCommonFilters(it, rule) }
    }

    private fun resolveMonthDay(month: YearMonth, day: Int): Int? {
        val resolved = if (day > 0) day else month.lengthOfMonth() + 1 + day
        return resolved.takeIf { it in 1..month.lengthOfMonth() }
    }

    private fun resolveByDay(month: YearMonth, byDay: ByDay): List<Int> {
        if (byDay.ordinal == null) {
            return (1..month.lengthOfMonth()).filter {
                month.atDay(it).dayOfWeek == byDay.dayOfWeek
            }
        }
        val date = if (byDay.ordinal > 0) {
            month.atDay(1)
                .with(TemporalAdjusters.nextOrSame(byDay.dayOfWeek))
                .plusWeeks(byDay.ordinal - 1L)
        } else {
            month.atEndOfMonth()
                .with(TemporalAdjusters.previousOrSame(byDay.dayOfWeek))
                .minusWeeks(-byDay.ordinal - 1L)
        }
        return if (YearMonth.from(date) == month) listOf(date.dayOfMonth) else emptyList()
    }

    private fun resolveByDay(year: Year, byDay: ByDay): List<LocalDate> {
        if (byDay.ordinal == null) {
            return (1..year.length()).map(year::atDay).filter { it.dayOfWeek == byDay.dayOfWeek }
        }
        val date = if (byDay.ordinal > 0) {
            year.atDay(1)
                .with(TemporalAdjusters.nextOrSame(byDay.dayOfWeek))
                .plusWeeks(byDay.ordinal - 1L)
        } else {
            year.atDay(year.length())
                .with(TemporalAdjusters.previousOrSame(byDay.dayOfWeek))
                .minusWeeks(-byDay.ordinal - 1L)
        }
        return if (Year.from(date) == year) listOf(date) else emptyList()
    }

    private fun matchesCommonFilters(candidate: ZonedDateTime, rule: RecurrenceRule): Boolean {
        if (rule.byMonth.isNotEmpty() && candidate.monthValue !in rule.byMonth) return false
        if (rule.byMonthDay.isNotEmpty() && rule.byMonthDay.none { matchesMonthDay(candidate, it) }) {
            return false
        }
        if (rule.byDay.isNotEmpty() && rule.byDay.none { it.dayOfWeek == candidate.dayOfWeek }) {
            return false
        }
        return true
    }

    private fun matchesMonthDay(candidate: ZonedDateTime, expected: Int): Boolean {
        val resolved = if (expected > 0) {
            expected
        } else {
            candidate.toLocalDate().lengthOfMonth() + 1 + expected
        }
        return candidate.dayOfMonth == resolved
    }

    private fun periodStart(
        start: ZonedDateTime,
        rule: RecurrenceRule,
        periodIndex: Int
    ): ZonedDateTime {
        val offset = periodIndex.toLong() * rule.interval
        return when (rule.frequency) {
            RecurrenceFrequency.DAILY -> start.plusDays(offset)
            RecurrenceFrequency.WEEKLY -> {
                val firstWeek = start.minusDays(dayOffset(start.dayOfWeek, rule.weekStart).toLong())
                firstWeek.plusWeeks(offset)
            }
            RecurrenceFrequency.MONTHLY -> start.plusMonths(offset)
            RecurrenceFrequency.YEARLY -> start.plusYears(offset)
        }
    }

    private fun periodLowerBound(
        start: ZonedDateTime,
        rule: RecurrenceRule,
        periodIndex: Int
    ): ZonedDateTime {
        val periodStart = periodStart(start, rule, periodIndex)
        return when (rule.frequency) {
            RecurrenceFrequency.MONTHLY -> periodStart.withDayOfMonth(1)
            RecurrenceFrequency.YEARLY -> periodStart.withDayOfYear(1)
            else -> periodStart
        }
    }

    private fun isAfterUntil(candidate: ZonedDateTime, until: IcsDateTime?): Boolean {
        if (until == null) return false
        return if (until.allDay) {
            candidate.toLocalDate().isAfter(until.localDateTime.toLocalDate())
        } else {
            candidate.toInstant().isAfter(until.toZonedDateTime().toInstant())
        }
    }

    private fun dayOffset(day: DayOfWeek, weekStart: DayOfWeek): Int =
        (day.value - weekStart.value + 7) % 7

    private fun occurrenceKey(start: ZonedDateTime, allDay: Boolean): String = if (allDay) {
        "date|${start.toLocalDate()}"
    } else {
        "instant|${start.toInstant()}"
    }

    private fun toAgendaEvent(
        raw: RawCalendarEvent,
        occurrenceStart: ZonedDateTime? = null
    ): AgendaEvent {
        val start = occurrenceStart ?: raw.start.toZonedDateTime()
        val end = when {
            occurrenceStart == null && raw.end != null -> raw.end.toZonedDateTime()
            raw.end != null -> recurringEnd(raw, start)
            raw.duration != null -> start.plus(raw.duration)
            raw.start.allDay -> start.plusDays(1)
            else -> start
        }
        return AgendaEvent(
            uid = raw.uid,
            title = raw.summary,
            description = raw.description,
            location = raw.location,
            start = start,
            end = end,
            allDay = raw.start.allDay,
            category = EventClassifier.classify(
                listOf(raw.summary, raw.categories, raw.description).joinToString(" ")
            )
        )
    }

    private fun recurringEnd(raw: RawCalendarEvent, occurrenceStart: ZonedDateTime): ZonedDateTime {
        val rawEnd = raw.end ?: return occurrenceStart
        val originalStart = raw.start.toZonedDateTime()
        val originalEnd = rawEnd.toZonedDateTime()
        return if (raw.start.allDay) {
            val days = ChronoUnit.DAYS.between(
                raw.start.localDateTime.toLocalDate(),
                rawEnd.localDateTime.toLocalDate()
            )
            occurrenceStart.plusDays(days)
        } else {
            occurrenceStart.plus(Duration.between(originalStart, originalEnd))
        }
    }

    private fun isWithinWindow(
        event: AgendaEvent,
        windowStart: ZonedDateTime,
        windowEnd: ZonedDateTime
    ): Boolean = event.start.toInstant().isBefore(windowEnd.toInstant()) &&
        event.end.toInstant().isAfter(windowStart.toInstant())

    private companion object {
        const val MAX_PERIODS = 10_000
    }
}
