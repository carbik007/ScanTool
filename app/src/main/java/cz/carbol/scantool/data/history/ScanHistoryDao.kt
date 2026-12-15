package cz.carbol.scantool.data.history

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ScanHistoryEntity)

    @Delete
    suspend fun delete(item: ScanHistoryEntity)

    @Query("DELETE FROM scan_history")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM scan_history")
    suspend fun count(): Int

    @Query("DELETE FROM scan_history WHERE id IN (SELECT id FROM scan_history ORDER BY scannedAt ASC LIMIT :amount)")
    suspend fun deleteOldest(amount: Int)

    @Query("SELECT * FROM scan_history ORDER BY scannedAt DESC")
    fun observeAll(): Flow<List<ScanHistoryEntity>>

    @Query("SELECT * FROM scan_history WHERE value LIKE '%' || :query || '%' OR format LIKE '%' || :query || '%' ORDER BY scannedAt DESC")
    fun search(query: String): Flow<List<ScanHistoryEntity>>
}
