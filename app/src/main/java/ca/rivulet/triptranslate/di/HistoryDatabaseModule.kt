package ca.rivulet.triptranslate.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import ca.rivulet.triptranslate.data.history.TranslationHistoryDao
import ca.rivulet.triptranslate.data.history.TranslationHistoryDatabase
import ca.rivulet.triptranslate.data.bookmarks.TranslationBookmarkDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object HistoryDatabaseModule {
    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE translation_history ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0")
        }
    }
    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS translation_bookmarks (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, parentId INTEGER, name TEXT NOT NULL, sourceText TEXT NOT NULL, translatedText TEXT NOT NULL, sourceLanguage TEXT NOT NULL, targetLanguage TEXT NOT NULL, isFolder INTEGER NOT NULL, sortOrder INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_translation_bookmarks_parentId_sortOrder ON translation_bookmarks (parentId, sortOrder)")
        }
    }
    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE translation_bookmarks ADD COLUMN url TEXT NOT NULL DEFAULT ''")
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): TranslationHistoryDatabase =
        Room.databaseBuilder(context, TranslationHistoryDatabase::class.java, "translation-history.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .build()

    @Provides
    fun provideHistoryDao(database: TranslationHistoryDatabase): TranslationHistoryDao =
        database.translationHistoryDao()

    @Provides
    fun provideBookmarkDao(database: TranslationHistoryDatabase): TranslationBookmarkDao = database.translationBookmarkDao()
}
