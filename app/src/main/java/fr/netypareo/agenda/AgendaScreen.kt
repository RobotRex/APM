package fr.netypareo.agenda

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AgendaScreen(
    state: AgendaUiState,
    onRefresh: () -> Unit,
    onCategorySelected: (EventCategory?) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissSettings: () -> Unit,
    onUrlInputChanged: (String) -> Unit,
    onSaveSettings: () -> Unit,
    onDeleteCalendar: () -> Unit
) {
    if (state.showSettings) {
        SettingsScreen(
            state = state,
            onDismiss = onDismissSettings,
            onUrlInputChanged = onUrlInputChanged,
            onSave = onSaveSettings,
            onDelete = onDeleteCalendar
        )
    } else {
        AgendaListScreen(
            state = state,
            onRefresh = onRefresh,
            onCategorySelected = onCategorySelected,
            onOpenSettings = onOpenSettings
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AgendaListScreen(
    state: AgendaUiState,
    onRefresh: () -> Unit,
    onCategorySelected: (EventCategory?) -> Unit,
    onOpenSettings: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    TextButton(onClick = onRefresh, enabled = !state.isLoading) {
                        Text(stringResource(R.string.refresh))
                    }
                    TextButton(onClick = onOpenSettings) {
                        Text(stringResource(R.string.settings))
                    }
                }
            )
        }
    ) { innerPadding ->
        if (!state.isConfigured) {
            NotConfiguredContent(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize(),
                onOpenSettings = onOpenSettings
            )
        } else {
            ConfiguredContent(
                state = state,
                onRefresh = onRefresh,
                onCategorySelected = onCategorySelected,
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
            )
        }
    }
}

@Composable
private fun ConfiguredContent(
    state: AgendaUiState,
    onRefresh: () -> Unit,
    onCategorySelected: (EventCategory?) -> Unit,
    modifier: Modifier = Modifier
) {
    val filteredEvents = remember(state.events, state.selectedCategory) {
        state.events.filter { state.selectedCategory == null || it.category == state.selectedCategory }
    }
    Column(modifier) {
        AgendaMetadata(state = state, onRefresh = onRefresh)
        if (state.events.isNotEmpty()) {
            CategoryFilterRow(
                selectedCategory = state.selectedCategory,
                onCategorySelected = onCategorySelected
            )
        }
        when {
            state.isLoading && state.events.isEmpty() -> LoadingContent(Modifier.weight(1f))
            state.error != null && state.events.isEmpty() -> ErrorContent(
                state = state,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f)
            )
            filteredEvents.isEmpty() -> EmptyContent(
                text = stringResource(
                    if (state.events.isEmpty()) R.string.no_events else R.string.no_events_filter
                ),
                modifier = Modifier.weight(1f)
            )
            else -> EventsList(
                events = filteredEvents,
                nextEventId = if (state.selectedCategory == null) {
                    state.events.firstOrNull()?.occurrenceId
                } else {
                    null
                },
                lastUpdated = state.lastUpdated,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun AgendaMetadata(state: AgendaUiState, onRefresh: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.next_30_days),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        state.lastUpdated?.let { updated ->
            Text(
                text = stringResource(
                    R.string.last_updated,
                    updated.format(DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE))
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (state.error != null && state.events.isNotEmpty()) {
            ErrorCard(state = state, onRefresh = onRefresh)
        }
    }
}

@Composable
private fun CategoryFilterRow(
    selectedCategory: EventCategory?,
    onCategorySelected: (EventCategory?) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "all") {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { onCategorySelected(null) },
                label = { Text(stringResource(R.string.all)) }
            )
        }
        items(EventCategory.entries.toList(), key = { it.name }) { category ->
            FilterChip(
                selected = selectedCategory == category,
                onClick = { onCategorySelected(category) },
                label = { Text(categoryLabel(category)) }
            )
        }
    }
}

@Composable
private fun EventsList(
    events: List<AgendaEvent>,
    nextEventId: String?,
    lastUpdated: java.time.ZonedDateTime?,
    modifier: Modifier = Modifier
) {
    val groupedEvents = remember(events) {
        events.groupBy { it.start.toLocalDate() }.toSortedMap()
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        groupedEvents.forEach { (date, dayEvents) ->
            item(key = "day|$date") {
                DayHeader(date = date, lastUpdated = lastUpdated)
            }
            items(items = dayEvents, key = { it.occurrenceId }) { event ->
                EventCard(
                    event = event,
                    isNext = event.occurrenceId == nextEventId
                )
            }
        }
    }
}

@Composable
private fun DayHeader(date: LocalDate, lastUpdated: java.time.ZonedDateTime?) {
    val formatted = date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE))
        .replaceFirstChar { character ->
            if (character.isLowerCase()) character.titlecase(Locale.FRANCE) else character.toString()
        }
    val today = lastUpdated?.toLocalDate()
    val text = when (date) {
        today -> stringResource(R.string.today, formatted)
        today?.plusDays(1) -> stringResource(R.string.tomorrow, formatted)
        else -> formatted
    }
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun EventCard(event: AgendaEvent, isNext: Boolean) {
    val containerColor = if (isNext) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = if (isNext) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CategoryBadge(event.category)
                if (isNext) {
                    Text(
                        text = stringResource(R.string.next_event),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            }
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = eventTimeText(event),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (event.location.isNotBlank()) {
                Text(
                    text = stringResource(R.string.location, event.location),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (event.description.isNotBlank()) {
                Text(
                    text = event.description,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CategoryBadge(category: EventCategory) {
    val color = categoryColor(category)
    Surface(
        color = color.copy(alpha = 0.14f),
        contentColor = color,
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = categoryLabel(category),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun categoryLabel(category: EventCategory): String = when (category) {
    EventCategory.COURSE -> stringResource(R.string.courses)
    EventCategory.TP -> stringResource(R.string.tp)
    EventCategory.MEETING -> stringResource(R.string.meetings)
    EventCategory.OTHER -> stringResource(R.string.other)
}

@Composable
private fun categoryColor(category: EventCategory): Color = when (category) {
    EventCategory.COURSE -> MaterialTheme.colorScheme.primary
    EventCategory.TP -> MaterialTheme.colorScheme.tertiary
    EventCategory.MEETING -> MaterialTheme.colorScheme.secondary
    EventCategory.OTHER -> MaterialTheme.colorScheme.outline
}

@Composable
private fun eventTimeText(event: AgendaEvent): String {
    if (event.allDay) return stringResource(R.string.all_day)
    val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE)
    val start = event.start.format(timeFormatter)
    if (event.end == event.start) return start
    val end = if (event.end.toLocalDate() == event.start.toLocalDate()) {
        event.end.format(timeFormatter)
    } else {
        event.end.format(DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.FRANCE))
    }
    return "$start – $end"
}

@Composable
private fun NotConfiguredContent(modifier: Modifier, onOpenSettings: () -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.not_configured_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.not_configured_body),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onOpenSettings) {
                Text(stringResource(R.string.add_calendar))
            }
        }
    }
}

@Composable
private fun LoadingContent(modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularProgressIndicator()
            Text(stringResource(R.string.syncing))
        }
    }
}

@Composable
private fun EmptyContent(text: String, modifier: Modifier) {
    Box(modifier.padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ErrorContent(
    state: AgendaUiState,
    onRefresh: () -> Unit,
    modifier: Modifier
) {
    Box(modifier.padding(16.dp), contentAlignment = Alignment.Center) {
        ErrorCard(state = state, onRefresh = onRefresh)
    }
}

@Composable
private fun ErrorCard(state: AgendaUiState, onRefresh: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = errorMessage(state),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
            TextButton(onClick = onRefresh, enabled = !state.isLoading) {
                Text(stringResource(R.string.retry))
            }
        }
    }
}

@Composable
private fun errorMessage(state: AgendaUiState): String = when (state.error) {
    AgendaError.NETWORK -> stringResource(R.string.error_network)
    AgendaError.HTTP_ERROR -> stringResource(R.string.error_http, state.httpStatus ?: 0)
    AgendaError.INVALID_CALENDAR -> stringResource(R.string.error_invalid_calendar)
    AgendaError.CALENDAR_TOO_LARGE -> stringResource(R.string.error_too_large)
    AgendaError.INVALID_URL -> stringResource(R.string.error_invalid_url)
    AgendaError.UNKNOWN -> stringResource(R.string.error_unknown)
    null -> ""
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    state: AgendaUiState,
    onDismiss: () -> Unit,
    onUrlInputChanged: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit
) {
    var urlVisible by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.close))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_url_help),
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedTextField(
                value = state.urlInput,
                onValueChange = onUrlInputChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.calendar_url_label)) },
                placeholder = { Text(stringResource(R.string.calendar_url_placeholder)) },
                minLines = 3,
                maxLines = 5,
                isError = state.settingsError,
                visualTransformation = if (urlVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                supportingText = {
                    Text(
                        text = stringResource(
                            if (state.settingsError) {
                                R.string.settings_error_url
                            } else {
                                R.string.storage_help
                            }
                        )
                    )
                }
            )
            TextButton(onClick = { urlVisible = !urlVisible }) {
                Text(stringResource(if (urlVisible) R.string.hide else R.string.show))
            }
            Button(
                onClick = onSave,
                enabled = !state.isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                } else {
                    Text(stringResource(R.string.save_sync))
                }
            }
            if (state.isConfigured) {
                TextButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_dialog_title)) },
            text = { Text(stringResource(R.string.delete_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    }
                ) {
                    Text(stringResource(R.string.confirm_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
