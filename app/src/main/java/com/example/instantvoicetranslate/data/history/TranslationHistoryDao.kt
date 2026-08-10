package com.example.instantvoicetranslate.data.history

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TranslationHistoryDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entry: TranslationHistoryEntry): Long

    @Query("SELECT * FROM translation_history WHERE deleted = 0 ORDER BY createdAtEpochMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<TranslationHistoryEntry>>

    @Query("""
        SELECT * FROM translation_history 
        WHERE deleted = 0 AND (sourceText LIKE '%' || :query || '%' OR translatedText LIKE '%' || :query || '%')
        ORDER BY createdAtEpochMs DESC 
        LIMIT :limit
    """)
    fun search(query: String, limit: Int = 200): Flow<List<TranslationHistoryEntry>>

    @Query("UPDATE translation_history SET deleted = 1 WHERE id = :id")
    suspend fun markDeleted(id: Long)

    @Query("DELETE FROM translation_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM translation_history")
    suspend fun clear()
}

