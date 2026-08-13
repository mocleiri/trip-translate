package ca.rivulet.triptranslate.data.bookmarks

import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TranslationBookmarkRepository @Inject constructor(private val dao: TranslationBookmarkDao) {
    val bookmarks: Flow<List<TranslationBookmark>> = dao.observeAll()
    suspend fun addFolder(name: String, parentId: Long?) = dao.insert(TranslationBookmark(name = name, parentId = parentId, isFolder = true, sortOrder = System.nanoTime()))
    suspend fun addTranslation(name: String, parentId: Long?, source: String, translated: String, sourceLanguage: String, targetLanguage: String, url: String = "") =
        dao.insert(TranslationBookmark(name = name, parentId = parentId, sourceText = source, translatedText = translated, sourceLanguage = sourceLanguage, targetLanguage = targetLanguage, url = url, sortOrder = System.nanoTime()))
    suspend fun update(bookmark: TranslationBookmark) = dao.update(bookmark)
    suspend fun rename(id: Long, newName: String) = dao.rename(id, newName)
    suspend fun delete(id: Long) = dao.deleteSubtree(id)
}
