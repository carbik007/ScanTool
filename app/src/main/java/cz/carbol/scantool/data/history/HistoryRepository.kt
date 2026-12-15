package cz.carbol.scantool.data.history

import kotlinx.coroutines.flow.Flow

class HistoryRepository(private val dao: ScanHistoryDao) {
    fun observeAll(): Flow<List<ScanHistoryEntity>> = dao.observeAll()
    fun search(query: String): Flow<List<ScanHistoryEntity>> = dao.search(query)
    suspend fun add(value: String, format: String, limit: Int = 0, autoTrim: Boolean = false) {
        dao.insert(ScanHistoryEntity(value = value, format = format))
        if (autoTrim && limit > 0) {
            val overflow = dao.count() - limit
            if (overflow > 0) dao.deleteOldest(overflow)
        }
    }
    suspend fun import(items: List<ScanHistoryEntity>) { items.forEach { dao.insert(it.copy(id = 0)) } }
    suspend fun delete(item: ScanHistoryEntity) = dao.delete(item)
    suspend fun update(item: ScanHistoryEntity) = dao.insert(item)
    suspend fun clear() = dao.clear()
}
