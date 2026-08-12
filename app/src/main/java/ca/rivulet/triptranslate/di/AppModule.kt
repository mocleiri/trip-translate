package ca.rivulet.triptranslate.di

import ca.rivulet.triptranslate.asr.MlKitSpeechRecognizer
import ca.rivulet.triptranslate.asr.SpeechRecognizer
import ca.rivulet.triptranslate.translation.TextTranslator
import ca.rivulet.triptranslate.translation.LlamaCppTranslator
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
    abstract fun bindSpeechRecognizer(impl: MlKitSpeechRecognizer): SpeechRecognizer

    @Binds
    @Singleton
    abstract fun bindTextTranslator(impl: LlamaCppTranslator): TextTranslator
}
