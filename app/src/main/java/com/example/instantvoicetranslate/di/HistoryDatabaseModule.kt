package com.example.instantvoicetranslate.di

import android.content.Context
import androidx.room.Room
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
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): TranslationHistoryDatabase =
        Room.databaseBuilder(context, TranslationHistoryDatabase::class.java, "translation-history.db").build()

    @Provides
    fun provideHistoryDao(database: TranslationHistoryDatabase): TranslationHistoryDao =
        database.translationHistoryDao()
}
