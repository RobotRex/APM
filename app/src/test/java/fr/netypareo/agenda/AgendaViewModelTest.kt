package fr.netypareo.agenda

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AgendaViewModelTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val clock = Clock.fixed(Instant.parse("2026-12-20T07:00:00Z"), zone)
    private lateinit var dispatcher: TestDispatcher

    @Before
    fun setUp() {
        dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadsSavedCalendarOnInit() = runTest(dispatcher) {
        val storage = FakeStorage("https://example.com/calendar.ics")
        val event = testEvent("one")
        val dataSource = FakeDataSource(events = listOf(event))

        val viewModel = AgendaViewModel(storage, dataSource, clock)
        val state = viewModel.uiState.value

        assertTrue(state.isConfigured)
        assertTrue(state.hasLoaded)
        assertFalse(state.isLoading)
        assertEquals(listOf(event), state.events)
        assertEquals(ZonedDateTime.now(clock), state.lastUpdated)
        assertEquals(listOf("https://example.com/calendar.ics"), dataSource.requests)
    }

    @Test
    fun rejectsInvalidUrlWithoutWritingIt() = runTest(dispatcher) {
        val storage = FakeStorage(null)
        val dataSource = FakeDataSource()
        val viewModel = AgendaViewModel(storage, dataSource, clock)

        viewModel.onUrlInputChanged("http://example.com/calendar.ics")
        viewModel.onSaveSettings()

        assertTrue(viewModel.uiState.value.settingsError)
        assertNull(storage.value)
        assertTrue(dataSource.requests.isEmpty())
    }

    @Test
    fun savesValidUrlAndRefreshes() = runTest(dispatcher) {
        val storage = FakeStorage(null)
        val dataSource = FakeDataSource(events = listOf(testEvent("one")))
        val viewModel = AgendaViewModel(storage, dataSource, clock)
        val url = "https://example.com/ical?token=secret"

        viewModel.onOpenSettings()
        viewModel.onUrlInputChanged(url)
        viewModel.onSaveSettings()

        assertEquals(url, storage.value)
        assertEquals(listOf(url), dataSource.requests)
        assertTrue(viewModel.uiState.value.isConfigured)
        assertTrue(viewModel.uiState.value.hasLoaded)
        assertFalse(viewModel.uiState.value.showSettings)
    }

    @Test
    fun deleteClearsLinkAndEvents() = runTest(dispatcher) {
        val storage = FakeStorage("https://example.com/calendar.ics")
        val dataSource = FakeDataSource(events = listOf(testEvent("one")))
        val viewModel = AgendaViewModel(storage, dataSource, clock)

        viewModel.onDeleteCalendar()

        assertNull(storage.value)
        assertFalse(viewModel.uiState.value.isConfigured)
        assertTrue(viewModel.uiState.value.events.isEmpty())
        assertFalse(viewModel.uiState.value.hasLoaded)
    }

    @Test
    fun exposesHttpErrorAndStatus() = runTest(dispatcher) {
        val storage = FakeStorage("https://example.com/calendar.ics")
        val dataSource = FakeDataSource(
            failure = AgendaLoadException(AgendaError.HTTP_ERROR, httpStatus = 503)
        )

        val viewModel = AgendaViewModel(storage, dataSource, clock)
        val state = viewModel.uiState.value

        assertEquals(AgendaError.HTTP_ERROR, state.error)
        assertEquals(503, state.httpStatus)
        assertFalse(state.isLoading)
        assertFalse(state.hasLoaded)
    }

    private fun testEvent(uid: String): AgendaEvent {
        val start = ZonedDateTime.of(2026, 12, 21, 8, 0, 0, 0, zone)
        return AgendaEvent(
            uid = uid,
            title = "Cours",
            description = "",
            location = "",
            start = start,
            end = start.plusHours(2),
            allDay = false,
            category = EventCategory.COURSE
        )
    }

    private class FakeStorage(var value: String?) : CalendarUrlStorage {
        override fun read(): String? = value

        override fun write(url: String) {
            value = url
        }

        override fun clear() {
            value = null
        }
    }

    private class FakeDataSource(
        private val events: List<AgendaEvent> = emptyList(),
        private val failure: AgendaLoadException? = null
    ) : AgendaDataSource {
        val requests = mutableListOf<String>()

        override suspend fun loadEvents(url: String, now: ZonedDateTime): List<AgendaEvent> {
            requests += url
            failure?.let { throw it }
            return events
        }
    }
}
