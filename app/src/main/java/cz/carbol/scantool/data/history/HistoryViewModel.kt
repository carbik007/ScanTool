package cz.carbol.scantool.data.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = HistoryRepository(ScanToolDatabase.get(application).historyDao())
    val query = MutableStateFlow("")
    val items = query.flatMapLatest { value ->
        if (value.isBlank()) repository.observeAll() else repository.search(value.trim())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun add(value: String, format: String, limit: Int = 0, autoTrim: Boolean = false) = viewModelScope.launch { repository.add(value, format, limit, autoTrim) }
    fun importCsv(text: String) = viewModelScope.launch {
        val rows = text.lineSequence().drop(1).mapNotNull { line ->
            val p = line.split(';')
            if (p.size < 4) null else ScanHistoryEntity(value = p[1].trim('"'), format = p[2].trim('"'), scannedAt = p[3].toLongOrNull() ?: System.currentTimeMillis())
        }.toList()
        repository.import(rows)
    }
    fun delete(item: ScanHistoryEntity) = viewModelScope.launch { repository.delete(item) }
    fun update(item: ScanHistoryEntity) = viewModelScope.launch { repository.update(item) }
    fun clear() = viewModelScope.launch { repository.clear() }
}
