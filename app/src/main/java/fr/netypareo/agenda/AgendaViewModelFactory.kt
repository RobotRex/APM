package fr.netypareo.agenda

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

class AgendaViewModelFactory(context: Context) : ViewModelProvider.Factory {
    private val applicationContext = context.applicationContext

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AgendaViewModel::class.java)) {
            return AgendaViewModel(
                storage = EncryptedCalendarUrlStorage(applicationContext),
                dataSource = NetYpareoAgendaDataSource()
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
