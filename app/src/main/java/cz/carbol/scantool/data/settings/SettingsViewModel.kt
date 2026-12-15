package cz.carbol.scantool.data.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SettingsRepository(application)
    val settings = repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    fun update(transform: (AppSettings) -> AppSettings) = viewModelScope.launch { repository.update(transform(settings.value)) }
    fun replace(settings: AppSettings) = viewModelScope.launch { repository.update(settings) }
    fun reset() = viewModelScope.launch { repository.reset() }
}
