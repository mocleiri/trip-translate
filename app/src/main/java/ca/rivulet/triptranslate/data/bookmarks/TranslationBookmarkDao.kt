package ca.rivulet.triptranslate.data.bookmarks

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TranslationBookmarkDao {
    @Query("SELECT * FROM translation_bookmarks ORDER BY parentId, sortOrder, name COLLATE NOCASE")
    fun observeAll(): Flow<List<TranslationBookmark>>

    @Insert suspend fun insert(bookmark: TranslationBookmark): Long
    @Update suspend fun update(bookmark: TranslationBookmark)
    @Query("DELETE FROM translation_bookmarks WHERE id = :id OR parentId = :id") suspend fun deleteWithChildren(id: Long)
}
