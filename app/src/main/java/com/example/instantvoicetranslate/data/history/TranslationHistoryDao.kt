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

    @Query("SELECT * FROM translation_history ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<TranslationHistoryEntry>>

    @Query("DELETE FROM translation_history")
    suspend fun clear()
}
