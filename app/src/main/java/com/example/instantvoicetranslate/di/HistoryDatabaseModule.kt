package com.example.instantvoicetranslate.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.instantvoicetranslate.data.history.TranslationHistoryDao
import com.example.instantvoicetranslate.data.history.TranslationHistoryDatabase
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
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("ALTER TABLE translation_history ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0")
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): TranslationHistoryDatabase =
        Room.databaseBuilder(context, TranslationHistoryDatabase::class.java, "translation-history.db")
            .addMigrations(MIGRATION_1_2)
            .build()

    @Provides
    fun provideHistoryDao(database: TranslationHistoryDatabase): TranslationHistoryDao =
        database.translationHistoryDao()
}
