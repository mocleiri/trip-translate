package ca.rivulet.triptranslate.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.rivulet.triptranslate.data.AppSettings
import ca.rivulet.triptranslate.data.SettingsRepository
import ca.rivulet.triptranslate.translation.HyMt2ModelManager
import ca.rivulet.triptranslate.translation.ModelProfile
import ca.rivulet.triptranslate.tts.TtsEngine
import ca.rivulet.triptranslate.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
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

    val availableVoicesTarget: StateFlow<List<TtsEngine.TtsVoiceInfo>> = combine(
        settings,
        ttsEngine.isInitialized
    ) { currentSettings, isInitialized ->
        val locale = if (currentSettings.targetLanguage.startsWith("ru", ignoreCase = true)) {
            Locale.forLanguageTag("ru-RU")
        } else {
            Locale.forLanguageTag("zh-CN")
        }
        if (isInitialized) {
            ttsEngine.getAvailableVoices(locale)
        } else {
            listOf(TtsEngine.TtsVoiceInfo(id = "", displayName = "System Default", locale = locale.toLanguageTag()))
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        listOf(TtsEngine.TtsVoiceInfo(id = "", displayName = "System Default", locale = "zh-CN"))
    )

    val ttsStatusEn: StateFlow<TtsEngine.TtsVoiceStatus> = combine(
        settings,
        ttsEngine.isInitialized
    ) { _, isInitialized ->
        if (isInitialized) ttsEngine.checkVoiceStatus(Locale.US)
        else TtsEngine.TtsVoiceStatus.UNKNOWN
    }.stateIn(viewModelScope, SharingStarted.Eagerly, TtsEngine.TtsVoiceStatus.UNKNOWN)

    val ttsStatusTarget: StateFlow<TtsEngine.TtsVoiceStatus> = combine(
        settings,
        ttsEngine.isInitialized
    ) { currentSettings, isInitialized ->
        val locale = if (currentSettings.targetLanguage.startsWith("ru", ignoreCase = true)) {
            Locale.forLanguageTag("ru-RU")
        } else {
            Locale.forLanguageTag("zh-CN")
        }
        if (isInitialized) ttsEngine.checkVoiceStatus(locale)
        else TtsEngine.TtsVoiceStatus.UNKNOWN
    }.stateIn(viewModelScope, SharingStarted.Eagerly, TtsEngine.TtsVoiceStatus.UNKNOWN)

    fun updateTargetLanguage(lang: String) {
        viewModelScope.launch {
            val normalized = if (lang.startsWith("ru", ignoreCase = true)) "ru" else "zh"
            settingsRepository.updateTargetLanguage(normalized)
        }
    }

    fun updateTtsVoiceEn(voice: String) {
        viewModelScope.launch {
            settingsRepository.updateTtsVoiceEn(voice)
            ttsEngine.setVoiceByName(voice, Locale.US)
        }
    }

    fun updateTtsVoiceTarget(voice: String) {
        viewModelScope.launch {
            val tgt = settings.value.targetLanguage
            val locale = if (tgt.startsWith("ru", ignoreCase = true)) Locale.forLanguageTag("ru-RU") else Locale.forLanguageTag("zh-CN")
            settingsRepository.updateTtsVoiceForLanguage(tgt, voice)
            ttsEngine.setVoiceByName(voice, locale)
        }
    }

    fun previewVoiceEn(customSample: String? = null) {
        val current = settings.value
        val sample = customSample ?: "Hello, this is a test of the English speech synthesis voice."
        val locale = Locale.US
        val voiceName = current.ttsVoiceFor("en")
        preview(sample, locale, voiceName, current)
    }

    fun previewVoiceTarget(customSample: String? = null) {
        val current = settings.value
        val isRu = current.targetLanguage.startsWith("ru", ignoreCase = true)
        val locale = if (isRu) Locale.forLanguageTag("ru-RU") else Locale.forLanguageTag("zh-CN")
        val sample = customSample ?: if (isRu) {
            "Здравствуйте, это проверка синтеза русской речи."
        } else {
            "你好，这是中文语音合成测试。"
        }
        val voiceName = current.ttsVoiceFor(if (isRu) "ru" else "zh")
        preview(sample, locale, voiceName, current)
    }

    private fun preview(sampleText: String, locale: Locale, voiceName: String, current: AppSettings) {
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

    fun openSystemTtsSettings(ctx: Context) {
        try {
            val intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            ctx.startActivity(intent)
        } catch (_: Exception) {
            try {
                val intent = Intent("com.android.settings.TTS_SETTINGS").apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                ctx.startActivity(intent)
            } catch (_: Exception) {
                val intent = Intent(Settings.ACTION_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                ctx.startActivity(intent)
            }
        }
    }

    fun downloadModel() {
        viewModelScope.launch {
            modelManager.downloadIfNeeded()
        }
    }

    fun deleteDownloadedModels() {
        viewModelScope.launch {
            modelManager.delete()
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

    fun updateAutoSpeak(auto: Boolean) {
        viewModelScope.launch { settingsRepository.updateAutoSpeak(auto) }
    }

    fun updateMuteMicDuringTts(mute: Boolean) {
        viewModelScope.launch { settingsRepository.updateMuteMicDuringTts(mute) }
    }

    fun updateDuckAudio(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateDuckAudio(enabled) }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.updateThemeMode(mode) }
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
        }
    }
}
