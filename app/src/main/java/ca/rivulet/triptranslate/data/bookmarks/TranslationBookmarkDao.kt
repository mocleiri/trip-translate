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

    @Query("UPDATE translation_bookmarks SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("""
        WITH RECURSIVE subtree(id) AS (
            SELECT id FROM translation_bookmarks WHERE id = :rootId
            UNION ALL
            SELECT b.id FROM translation_bookmarks b JOIN subtree ON b.parentId = subtree.id
        )
        DELETE FROM translation_bookmarks WHERE id IN (SELECT id FROM subtree)
    """)
    suspend fun deleteSubtree(rootId: Long)
}
