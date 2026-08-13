package ca.rivulet.triptranslate.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.rivulet.triptranslate.data.AppSettings
import ca.rivulet.triptranslate.data.SettingsRepository
import ca.rivulet.triptranslate.tts.TtsEngine
import ca.rivulet.triptranslate.ui.theme.ThemeMode
import android.content.Context
import ca.rivulet.triptranslate.translation.HyMt2ModelManager
import ca.rivulet.triptranslate.translation.ModelProfile
import dagger.hilt.android.qualifiers.ApplicationContext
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
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val ttsEngine: TtsEngine,
    private val modelManager: HyMt2ModelManager,
) : ViewModel() {

    val isLowRamDevice: Boolean = HyMt2ModelManager.isLowRamDevice(context)
    val optimalProfile: ModelProfile = HyMt2ModelManager.detectOptimalProfile(context)
    val modelStatus = modelManager.status

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val availableVoicesEn: StateFlow<List<TtsEngine.TtsVoiceInfo>> = combine(
        settings,
        ttsEngine.isInitialized
    ) { _, isInitialized ->
        val locale = Locale.US
        if (isInitialized) {
            ttsEngine.getAvailableVoices(locale)
        } else {
            listOf(TtsEngine.TtsVoiceInfo(id = "", displayName = "System Default", locale = "en-US"))
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        listOf(TtsEngine.TtsVoiceInfo(id = "", displayName = "System Default", locale = "en-US"))
    )

    val availableVoicesZh: StateFlow<List<TtsEngine.TtsVoiceInfo>> = combine(
        settings,
        ttsEngine.isInitialized
    ) { _, isInitialized ->
        val locale = Locale.forLanguageTag("zh-CN")
        if (isInitialized) {
            ttsEngine.getAvailableVoices(locale)
        } else {
            listOf(TtsEngine.TtsVoiceInfo(id = "", displayName = "System Default", locale = "zh-CN"))
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        listOf(TtsEngine.TtsVoiceInfo(id = "", displayName = "System Default", locale = "zh-CN"))
    )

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
            val targetLang = settings.value.targetLanguage
            settingsRepository.updateTtsVoiceForLanguage(targetLang, voice)
            val locale = Locale.forLanguageTag(targetLang)
            ttsEngine.setVoiceByName(voice, locale)
        }
    }

    fun updateTtsVoiceEn(voice: String) {
        viewModelScope.launch {
            settingsRepository.updateTtsVoiceEn(voice)
            ttsEngine.setVoiceByName(voice, Locale.US)
        }
    }

    fun updateTtsVoiceZh(voice: String) {
        viewModelScope.launch {
            settingsRepository.updateTtsVoiceZh(voice)
            ttsEngine.setVoiceByName(voice, Locale.forLanguageTag("zh-CN"))
        }
    }

    fun previewTtsVoice(customSample: String? = null) {
        val current = settings.value
        previewVoice(current.targetLanguage, customSample)
    }

    fun previewVoice(language: String, customSample: String? = null) {
        val current = settings.value
        val isZh = language.startsWith("zh", ignoreCase = true) || language.startsWith("cmn", ignoreCase = true)
        val locale = if (isZh) Locale.forLanguageTag("zh-CN") else Locale.US
        val voiceName = current.ttsVoiceFor(if (isZh) "zh" else "en")
        val sampleText = customSample ?: if (isZh) {
            "你好，这是中文语音测试。"
        } else {
            "Hello, this is a test of the English speech synthesis voice."
        }

        if (!ttsEngine.isInitialized.value) {
            ttsEngine.initialize(locale) {
                ttsEngine.preview(
                    text = sampleText,
                    locale = locale,
                    voiceName = voiceName,
                    rate = current.ttsSpeed,
                    pitch = current.ttsPitch,
                    volume = current.ttsVolume,
                )
            }
        } else {
            ttsEngine.preview(
                text = sampleText,
                locale = locale,
                voiceName = voiceName,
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

    fun updateModelProfile(profile: String) {
        viewModelScope.launch {
            settingsRepository.updateModelProfile(profile)
            // Download the small offline language packs as soon as Compact is selected.
            // Large LLM downloads deliberately remain opt-in from the main screen.
            if (ModelProfile.fromId(profile).isMlKit) {
                try {
                    modelManager.downloadIfNeeded()
                } catch (_: Exception) {
                    // The main screen exposes the retry state and error message.
                }
            }
        }
    }

    fun deleteDownloadedModels() {
        viewModelScope.launch { modelManager.delete() }
    }
}
