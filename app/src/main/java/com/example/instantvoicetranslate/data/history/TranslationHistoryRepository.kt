package com.example.instantvoicetranslate.data.history

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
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

    private var saveCounter = 0

    init {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                pruneStaleEntries()
            } catch (_: Exception) {
                // Best-effort cleanup on startup
            }
        }
    }

    suspend fun pruneStaleEntries(daysToKeep: Int = 30, maxCount: Int = 500): Int = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - (daysToKeep * 24L * 60L * 60L * 1000L)
        dao.pruneStaleEntries(cutoff, maxCount)
    }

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
            if (++saveCounter % 25 == 0) {
                try {
                    pruneStaleEntries()
                } catch (_: Exception) {
                    // Best-effort background pruning
                }
            }
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) { dao.clear() }

    suspend fun markDeleted(id: Long) = withContext(Dispatchers.IO) { dao.markDeleted(id) }
}
