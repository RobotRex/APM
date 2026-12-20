package fr.netypareo.agenda

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

enum class AgendaError {
    INVALID_URL,
    NETWORK,
    HTTP_ERROR,
    INVALID_CALENDAR,
    CALENDAR_TOO_LARGE,
    UNKNOWN
}

class AgendaLoadException(
    val error: AgendaError,
    val httpStatus: Int? = null,
    cause: Throwable? = null
) : Exception(cause)

interface AgendaDataSource {
    suspend fun loadEvents(url: String, now: ZonedDateTime): List<AgendaEvent>
}

class NetYpareoAgendaDataSource(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .build()
) : AgendaDataSource {
    override suspend fun loadEvents(url: String, now: ZonedDateTime): List<AgendaEvent> =
        withContext(Dispatchers.IO) {
            val normalizedUrl = CalendarUrlValidator.normalizeOrNull(url)
                ?: throw AgendaLoadException(AgendaError.INVALID_URL)
            try {
                val request = Request.Builder()
                    .url(normalizedUrl)
                    .header("Accept", "text/calendar, text/plain;q=0.9, */*;q=0.1")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw AgendaLoadException(
                            AgendaError.HTTP_ERROR,
                            httpStatus = response.code
                        )
                    }
                    val body = response.body ?: throw AgendaLoadException(AgendaError.INVALID_CALENDAR)
                    val calendar = readCalendar(body.byteStream())
                    val parser = IcsParser(now.zone)
                    val rawEvents = try {
                        parser.parse(calendar)
                    } catch (error: IcsParseException) {
                        throw AgendaLoadException(AgendaError.INVALID_CALENDAR, cause = error)
                    }
                    CalendarExpander().expand(
                        rawEvents = rawEvents,
                        windowStart = now,
                        windowEnd = now.plusDays(30)
                    )
                }
            } catch (error: AgendaLoadException) {
                throw error
            } catch (error: IOException) {
                throw AgendaLoadException(AgendaError.NETWORK, cause = error)
            } catch (error: java.time.DateTimeException) {
                throw AgendaLoadException(AgendaError.INVALID_CALENDAR, cause = error)
            } catch (error: IllegalArgumentException) {
                throw AgendaLoadException(AgendaError.INVALID_URL, cause = error)
            }
        }

    private fun readCalendar(input: java.io.InputStream): String {
        input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                total += count
                if (total > MAX_CALENDAR_BYTES) {
                    throw AgendaLoadException(AgendaError.CALENDAR_TOO_LARGE)
                }
                output.write(buffer, 0, count)
            }
            return output.toString(Charsets.UTF_8.name())
        }
    }

    private companion object {
        const val MAX_CALENDAR_BYTES = 5 * 1024 * 1024
    }
}
