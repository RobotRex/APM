package fr.netypareo.agenda

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val factory = AgendaViewModelFactory(applicationContext)
        setContent {
            NetYpareoTheme {
                val viewModel: AgendaViewModel = viewModel(factory = factory)
                val state by viewModel.uiState.collectAsState()
                AgendaScreen(
                    state = state,
                    onRefresh = viewModel::refresh,
                    onCategorySelected = viewModel::onCategorySelected,
                    onOpenSettings = viewModel::onOpenSettings,
                    onDismissSettings = viewModel::onDismissSettings,
                    onUrlInputChanged = viewModel::onUrlInputChanged,
                    onSaveSettings = viewModel::onSaveSettings,
                    onDeleteCalendar = viewModel::onDeleteCalendar
                )
            }
        }
    }
}
