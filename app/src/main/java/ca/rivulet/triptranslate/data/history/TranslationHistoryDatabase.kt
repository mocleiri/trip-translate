package ca.rivulet.triptranslate.data.history

import androidx.room.Database
import androidx.room.RoomDatabase
import ca.rivulet.triptranslate.data.bookmarks.TranslationBookmark
import ca.rivulet.triptranslate.data.bookmarks.TranslationBookmarkDao

@Database(entities = [TranslationHistoryEntry::class, TranslationBookmark::class], version = 3, exportSchema = false)
abstract class TranslationHistoryDatabase : RoomDatabase() {
    abstract fun translationHistoryDao(): TranslationHistoryDao
    abstract fun translationBookmarkDao(): TranslationBookmarkDao
}
