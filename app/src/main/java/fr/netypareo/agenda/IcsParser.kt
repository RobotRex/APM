package fr.netypareo.agenda

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

internal class IcsParseException(message: String) : Exception(message)

internal data class IcsProperty(
    val name: String,
    val parameters: Map<String, String>,
    val value: String
)

internal class IcsParser(private val defaultZone: ZoneId) {
    fun parse(input: String): List<RawCalendarEvent> {
        val lines = unfoldLines(input)
        if (lines.none { it.equals("BEGIN:VCALENDAR", ignoreCase = true) }) {
            throw IcsParseException("Missing VCALENDAR")
        }
        val rawEvents = mutableListOf<RawCalendarEvent>()
        var currentEvent: MutableList<IcsProperty>? = null
        for (line in lines) {
            when {
                line.equals("BEGIN:VEVENT", ignoreCase = true) -> currentEvent = mutableListOf()
                line.equals("END:VEVENT", ignoreCase = true) -> {
                    val properties = currentEvent ?: throw IcsParseException("Unexpected END:VEVENT")
                    buildEvent(properties)?.let(rawEvents::add)
                    currentEvent = null
                }
                currentEvent != null -> currentEvent?.let { event ->
                    parseProperty(line)?.let(event::add)
                }
            }
        }
        if (currentEvent != null) throw IcsParseException("Unclosed VEVENT")
        return rawEvents
    }

    private fun buildEvent(properties: List<IcsProperty>): RawCalendarEvent? {
        val grouped = properties.groupBy { it.name }
        val uid = grouped.value("UID")?.let(::decodeText)?.takeIf { it.isNotBlank() } ?: return null
        val startProperty = grouped["DTSTART"]?.firstOrNull() ?: return null
        val start = parseDateTime(startProperty.value, startProperty.parameters) ?: return null
        val end = grouped["DTEND"]?.firstOrNull()?.let {
            parseDateTime(it.value, it.parameters)
        }
        val duration = grouped.value("DURATION")?.let(::parseDuration)
        val recurrenceRule = grouped.value("RRULE")?.let { parseRecurrenceRule(it, start) }
        val recurrenceId = grouped["RECURRENCE-ID"]?.firstOrNull()?.let {
            parseDateTime(it.value, it.parameters)
        }
        val exceptionDates = grouped["EXDATE"].orEmpty().flatMap { property ->
            property.value.split(',').mapNotNull { value ->
                parseDateTime(value, property.parameters)
            }
        }
        return RawCalendarEvent(
            uid = uid,
            summary = grouped.value("SUMMARY")?.let(::decodeText)?.ifBlank { null } ?: "Sans titre",
            description = grouped.value("DESCRIPTION")?.let(::decodeText).orEmpty(),
            location = grouped.value("LOCATION")?.let(::decodeText).orEmpty(),
            categories = grouped["CATEGORIES"].orEmpty().joinToString(",") { decodeText(it.value) },
            start = start,
            end = end,
            duration = duration,
            recurrenceRule = recurrenceRule,
            exceptionDates = exceptionDates,
            recurrenceId = recurrenceId,
            cancelled = grouped.value("STATUS").equals("CANCELLED", ignoreCase = true)
        )
    }

    private fun parseRecurrenceRule(value: String, start: IcsDateTime): RecurrenceRule? {
        val values = value.split(';').mapNotNull { part ->
            val separator = part.indexOf('=')
            if (separator <= 0) {
                null
            } else {
                part.substring(0, separator).uppercase(Locale.ROOT) to part.substring(separator + 1)
            }
        }.toMap()
        val frequency = values["FREQ"]?.uppercase(Locale.ROOT)?.let {
            try {
                RecurrenceFrequency.valueOf(it)
            } catch (_: IllegalArgumentException) {
                null
            }
        } ?: return null
        return RecurrenceRule(
            frequency = frequency,
            interval = values["INTERVAL"]?.toIntOrNull()?.takeIf { it > 0 } ?: 1,
            count = values["COUNT"]?.toIntOrNull()?.takeIf { it > 0 },
            until = values["UNTIL"]?.let { parseDateTime(it, emptyMap(), start.zoneId) },
            byDay = values["BYDAY"].orEmpty().split(',').mapNotNull(::parseByDay),
            byMonthDay = values["BYMONTHDAY"].orEmpty().split(',').mapNotNull {
                it.toIntOrNull()?.takeIf { day -> day != 0 && day in -31..31 }
            },
            byMonth = values["BYMONTH"].orEmpty().split(',').mapNotNull {
                it.toIntOrNull()?.takeIf { month -> month in 1..12 }
            },
            weekStart = values["WKST"]?.uppercase(Locale.ROOT)?.let(::parseDayOfWeek) ?: DayOfWeek.MONDAY
        )
    }

    private fun parseByDay(value: String): ByDay? {
        val match = BY_DAY_REGEX.matchEntire(value.uppercase(Locale.ROOT)) ?: return null
        val ordinal = match.groupValues[1].toIntOrNull()?.takeIf { it != 0 }
        if (match.groupValues[1].isNotEmpty() && ordinal == null) return null
        val day = parseDayOfWeek(match.groupValues[2]) ?: return null
        return ByDay(day, ordinal)
    }

    private fun parseDayOfWeek(value: String): DayOfWeek? = when (value) {
        "MO" -> DayOfWeek.MONDAY
        "TU" -> DayOfWeek.TUESDAY
        "WE" -> DayOfWeek.WEDNESDAY
        "TH" -> DayOfWeek.THURSDAY
        "FR" -> DayOfWeek.FRIDAY
        "SA" -> DayOfWeek.SATURDAY
        "SU" -> DayOfWeek.SUNDAY
        else -> null
    }

    private fun parseDateTime(
        value: String,
        parameters: Map<String, String>,
        zone: ZoneId = defaultZone
    ): IcsDateTime? {
        val trimmed = value.trim()
        val isDate = parameters["VALUE"]?.equals("DATE", ignoreCase = true) == true ||
            DATE_REGEX.matches(trimmed)
        if (isDate) {
            val date = try {
                LocalDate.parse(trimmed, DateTimeFormatter.BASIC_ISO_DATE)
            } catch (_: DateTimeException) {
                return null
            }
            return IcsDateTime(
                localDateTime = date.atStartOfDay(),
                zoneId = parameters["TZID"]?.let(::parseZone) ?: zone,
                allDay = true
            )
        }
        val utc = trimmed.endsWith("Z", ignoreCase = true)
        val normalized = if (utc) trimmed.dropLast(1) else trimmed
        val localDateTime = DATE_TIME_FORMATTERS.firstNotNullOfOrNull { formatter ->
            try {
                LocalDateTime.parse(normalized, formatter)
            } catch (_: DateTimeException) {
                null
            }
        } ?: return null
        val zoneId = when {
            utc -> ZoneOffset.UTC
            parameters["TZID"] != null -> parseZone(parameters.getValue("TZID"))
            else -> zone
        }
        return IcsDateTime(localDateTime, zoneId, allDay = false)
    }

    private fun parseZone(value: String): ZoneId = try {
        ZoneId.of(value.removeSurrounding("\""))
    } catch (_: Exception) {
        defaultZone
    }

    private fun parseDuration(value: String): Duration? {
        val match = DURATION_REGEX.matchEntire(value.uppercase(Locale.ROOT)) ?: return null
        if (match.groupValues.drop(2).all { it.isEmpty() }) return null
        return try {
            var duration = Duration.ZERO
            if (match.groupValues[2].isNotEmpty()) {
                duration = duration.plus(Duration.ofDays(match.groupValues[2].toLong() * 7))
            }
            if (match.groupValues[3].isNotEmpty()) {
                duration = duration.plus(Duration.ofDays(match.groupValues[3].toLong()))
            }
            if (match.groupValues[4].isNotEmpty()) {
                duration = duration.plus(Duration.ofHours(match.groupValues[4].toLong()))
            }
            if (match.groupValues[5].isNotEmpty()) {
                duration = duration.plus(Duration.ofMinutes(match.groupValues[5].toLong()))
            }
            if (match.groupValues[6].isNotEmpty()) {
                duration = duration.plus(Duration.ofSeconds(match.groupValues[6].toLong()))
            }
            if (match.groupValues[1] == "-") duration.negated() else duration
        } catch (_: Exception) {
            null
        }
    }

    private fun parseProperty(line: String): IcsProperty? {
        val separator = line.indexOf(':')
        if (separator <= 0) return null
        val left = line.substring(0, separator).split(';')
        val parameters = left.drop(1).mapNotNull { part ->
            val equals = part.indexOf('=')
            if (equals <= 0) {
                null
            } else {
                part.substring(0, equals).uppercase(Locale.ROOT) to
                    part.substring(equals + 1).removeSurrounding("\"")
            }
        }.toMap()
        return IcsProperty(
            name = left.first().uppercase(Locale.ROOT),
            parameters = parameters,
            value = line.substring(separator + 1)
        )
    }

    private fun unfoldLines(input: String): List<String> {
        val normalized = input.replace("\r\n", "\n").replace('\r', '\n')
        val result = mutableListOf<String>()
        for (line in normalized.split('\n')) {
            if ((line.startsWith(' ') || line.startsWith('\t')) && result.isNotEmpty()) {
                result[result.lastIndex] = result.last() + line.substring(1)
            } else {
                result += line
            }
        }
        return result
    }

    private fun decodeText(value: String): String {
        val result = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val character = value[index]
            if (character == '\\' && index + 1 < value.length) {
                index++
                when (value[index]) {
                    'n', 'N' -> result.append('\n')
                    else -> result.append(value[index])
                }
            } else {
                result.append(character)
            }
            index++
        }
        return result.toString()
    }

    private fun Map<String, List<IcsProperty>>.value(name: String): String? =
        this[name]?.firstOrNull()?.value

    private companion object {
        val DATE_REGEX = Regex("\\d{8}")
        val BY_DAY_REGEX = Regex("^([+-]?\\d{1,2})?(MO|TU|WE|TH|FR|SA|SU)$")
        val DURATION_REGEX = Regex(
            "^([+-])?P(?:(\\d+)W)?(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?$"
        )
        val DATE_TIME_FORMATTERS = listOf(
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss", Locale.ROOT),
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmm", Locale.ROOT)
        )
    }
}
