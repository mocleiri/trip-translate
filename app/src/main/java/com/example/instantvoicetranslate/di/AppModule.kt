package com.example.instantvoicetranslate.di

import com.example.instantvoicetranslate.asr.AndroidSpeechRecognizer
import com.example.instantvoicetranslate.asr.SpeechRecognizer
import com.example.instantvoicetranslate.translation.TextTranslator
import com.example.instantvoicetranslate.translation.LlamaCppTranslator
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {

    @Binds
    @Singleton
    abstract fun bindSpeechRecognizer(impl: AndroidSpeechRecognizer): SpeechRecognizer

    @Binds
    @Singleton
    abstract fun bindTextTranslator(impl: LlamaCppTranslator): TextTranslator
}
