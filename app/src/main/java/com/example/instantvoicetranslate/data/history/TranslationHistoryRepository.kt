package com.example.instantvoicetranslate.data.history

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TranslationHistoryRepository @Inject constructor(
    private val dao: TranslationHistoryDao,
) {
    val entries: Flow<List<TranslationHistoryEntry>> = dao.observeRecent(200)

    fun observeRecent(limit: Int = 200): Flow<List<TranslationHistoryEntry>> = dao.observeRecent(limit)

    fun search(query: String, limit: Int = 200): Flow<List<TranslationHistoryEntry>> = dao.search(query, limit)

    suspend fun save(source: String, translation: String, sourceLanguage: String, targetLanguage: String) {
        withContext(Dispatchers.IO) {
            dao.insert(
                TranslationHistoryEntry(
                    sourceText = source,
                    translatedText = translation,
                    sourceLanguage = sourceLanguage,
                    targetLanguage = targetLanguage,
                    createdAtEpochMs = System.currentTimeMillis(),
                )
            )
        }
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) { dao.deleteById(id) }

    suspend fun clear() = withContext(Dispatchers.IO) { dao.clear() }

    suspend fun markDeleted(id: Long) = withContext(Dispatchers.IO) { dao.markDeleted(id) }
}

