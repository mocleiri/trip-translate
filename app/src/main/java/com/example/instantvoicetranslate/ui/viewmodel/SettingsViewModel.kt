package com.example.instantvoicetranslate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.instantvoicetranslate.data.AppSettings
import com.example.instantvoicetranslate.data.SettingsRepository
import com.example.instantvoicetranslate.tts.TtsEngine
import com.example.instantvoicetranslate.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val ttsEngine: TtsEngine,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val availableVoices: StateFlow<List<TtsEngine.TtsVoiceInfo>> = combine(
        settings,
        ttsEngine.isInitialized
    ) { currentSettings, isInitialized ->
        val locale = Locale.forLanguageTag(currentSettings.targetLanguage)
        if (isInitialized) {
            ttsEngine.getAvailableVoices(locale)
        } else {
            listOf(TtsEngine.TtsVoiceInfo(id = "", displayName = "System Default", locale = locale.toLanguageTag()))
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        listOf(TtsEngine.TtsVoiceInfo(id = "", displayName = "System Default", locale = "en"))
    )

    fun updateTtsVoice(voice: String) {
        viewModelScope.launch {
            settingsRepository.updateTtsVoice(voice)
            ttsEngine.setVoiceByName(voice)
        }
    }

    fun previewTtsVoice(customSample: String? = null) {
        val current = settings.value
        val locale = Locale.forLanguageTag(current.targetLanguage)
        val sampleText = customSample ?: when (current.targetLanguage.lowercase()) {
            "zh", "zh-cn", "zh-tw", "zh-hans", "zh-hant" -> "你好，这是中文语音测试。"
            "ru" -> "Привет, это образец синтеза речи."
            "es" -> "Hola, esta es una prueba de voz."
            "fr" -> "Bonjour, ceci est un test vocal."
            "de" -> "Hallo, dies ist ein Sprachtest."
            "ja" -> "こんにちは、これは音声テストです。"
            "ko" -> "안녕하세요, 음성 테스트입니다."
            else -> "Hello, this is a test of the speech synthesis voice."
        }
        if (!ttsEngine.isInitialized.value) {
            ttsEngine.initialize(locale) {
                ttsEngine.preview(
                    text = sampleText,
                    voiceName = current.ttsVoice,
                    rate = current.ttsSpeed,
                    pitch = current.ttsPitch,
                    volume = current.ttsVolume,
                )
            }
        } else {
            ttsEngine.preview(
                text = sampleText,
                voiceName = current.ttsVoice,
                rate = current.ttsSpeed,
                pitch = current.ttsPitch,
                volume = current.ttsVolume,
            )
        }
    }

    fun updateTtsSpeed(speed: Float) {
        viewModelScope.launch { settingsRepository.updateTtsSpeed(speed) }
    }

    fun updateTtsPitch(pitch: Float) {
        viewModelScope.launch { settingsRepository.updateTtsPitch(pitch) }
    }

    fun updateTtsVolume(volume: Float) {
        viewModelScope.launch { settingsRepository.updateTtsVolume(volume) }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.updateThemeMode(mode) }
    }

    fun updateShowOriginalText(show: Boolean) {
        viewModelScope.launch { settingsRepository.updateShowOriginalText(show) }
    }

    fun updateShowPartialText(show: Boolean) {
        viewModelScope.launch { settingsRepository.updateShowPartialText(show) }
    }

    fun updateAutoSpeak(auto: Boolean) {
        viewModelScope.launch { settingsRepository.updateAutoSpeak(auto) }
    }

    fun updateSourceLanguage(lang: String) {
        viewModelScope.launch {
            val normalized = if (lang == "zh") "zh" else "en"
            settingsRepository.updateSourceLanguage(normalized)
            settingsRepository.updateTargetLanguage(if (normalized == "en") "zh" else "en")
        }
    }

    fun updateTargetLanguage(lang: String) {
        viewModelScope.launch {
            val normalized = if (lang == "zh") "zh" else "en"
            settingsRepository.updateTargetLanguage(normalized)
            settingsRepository.updateSourceLanguage(if (normalized == "en") "zh" else "en")
        }
    }

    fun updateMuteMicDuringTts(mute: Boolean) {
        viewModelScope.launch { settingsRepository.updateMuteMicDuringTts(mute) }
    }

    fun updateDuckAudio(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateDuckAudio(enabled) }
    }

    fun updateAudioDiagnostics(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateAudioDiagnostics(enabled) }
    }

    fun updateDiagOutputDir(dir: String) {
        viewModelScope.launch { settingsRepository.updateDiagOutputDir(dir) }
    }
}
