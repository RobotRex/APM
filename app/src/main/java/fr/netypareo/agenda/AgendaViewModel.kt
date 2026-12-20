package fr.netypareo.agenda

import java.time.Clock
import java.time.ZonedDateTime
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AgendaUiState(
    val isConfigured: Boolean = false,
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
    val events: List<AgendaEvent> = emptyList(),
    val selectedCategory: EventCategory? = null,
    val error: AgendaError? = null,
    val httpStatus: Int? = null,
    val lastUpdated: ZonedDateTime? = null,
    val showSettings: Boolean = false,
    val urlInput: String = "",
    val settingsError: Boolean = false
)

class AgendaViewModel(
    private val storage: CalendarUrlStorage,
    private val dataSource: AgendaDataSource,
    private val clock: Clock = Clock.systemDefaultZone()
) : ViewModel() {
    private val mutableState = MutableStateFlow(AgendaUiState())
    val uiState: StateFlow<AgendaUiState> = mutableState.asStateFlow()
    private var refreshJob: Job? = null

    init {
        val configured = storage.read() != null
        mutableState.value = mutableState.value.copy(isConfigured = configured)
        if (configured) refresh()
    }

    fun refresh() {
        val url = storage.read()
        if (url == null) {
            mutableState.update { it.copy(isConfigured = false, isLoading = false) }
            return
        }
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            mutableState.update {
                it.copy(isConfigured = true, isLoading = true, error = null, httpStatus = null)
            }
            try {
                val now = ZonedDateTime.now(clock)
                val events = dataSource.loadEvents(url, now)
                ensureActive()
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        hasLoaded = true,
                        events = events,
                        lastUpdated = now,
                        error = null,
                        httpStatus = null
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: AgendaLoadException) {
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        error = error.error,
                        httpStatus = error.httpStatus
                    )
                }
            } catch (_: Exception) {
                mutableState.update {
                    it.copy(isLoading = false, error = AgendaError.UNKNOWN, httpStatus = null)
                }
            }
        }
    }

    fun onCategorySelected(category: EventCategory?) {
        mutableState.update { it.copy(selectedCategory = category) }
    }

    fun onOpenSettings() {
        mutableState.update {
            it.copy(
                showSettings = true,
                urlInput = storage.read().orEmpty(),
                settingsError = false
            )
        }
    }

    fun onDismissSettings() {
        mutableState.update { it.copy(showSettings = false, settingsError = false) }
    }

    fun onUrlInputChanged(value: String) {
        mutableState.update { it.copy(urlInput = value, settingsError = false) }
    }

    fun onSaveSettings() {
        val current = mutableState.value
        val normalized = CalendarUrlValidator.normalizeOrNull(current.urlInput)
        if (normalized == null) {
            mutableState.update { it.copy(settingsError = true) }
            return
        }
        storage.write(normalized)
        mutableState.update {
            it.copy(
                isConfigured = true,
                showSettings = false,
                urlInput = "",
                settingsError = false
            )
        }
        refresh()
    }

    fun onDeleteCalendar() {
        refreshJob?.cancel()
        storage.clear()
        mutableState.value = AgendaUiState()
    }
}
