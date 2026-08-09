package com.example.instantvoicetranslate.data.history

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [TranslationHistoryEntry::class], version = 1, exportSchema = true)
abstract class TranslationHistoryDatabase : RoomDatabase() {
    abstract fun translationHistoryDao(): TranslationHistoryDao
}
