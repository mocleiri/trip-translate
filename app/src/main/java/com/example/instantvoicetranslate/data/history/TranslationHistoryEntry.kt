package com.example.instantvoicetranslate.data.history

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "translation_history",
    indices = [
        Index(value = ["createdAtEpochMs"]),
        Index(value = ["sourceLanguage", "targetLanguage"]),
    ],
)
data class TranslationHistoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceText: String,
    val translatedText: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    val createdAtEpochMs: Long,
    val deleted: Boolean = false,
)
