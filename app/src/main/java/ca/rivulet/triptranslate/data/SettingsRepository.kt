package ca.rivulet.triptranslate.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ca.rivulet.triptranslate.audio.AudioCaptureManager
import ca.rivulet.triptranslate.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

data class AppSettings(
    val audioSource: AudioCaptureManager.Source = AudioCaptureManager.Source.MICROPHONE,
    val sourceLanguage: String = "en",
    val targetLanguage: String = "zh",
    val ttsSpeed: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    /** TTS volume relative to system stream volume (0.0–1.0). */
    val ttsVolume: Float = 1.0f,
    val ttsVoice: String = "",
    val ttsVoiceEn: String = "",
    val ttsVoiceZh: String = "",
    val ttsVoiceRu: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val showOriginalText: Boolean = true,
    val showPartialText: Boolean = true,
    val autoSpeak: Boolean = true,
    val muteMicDuringTts: Boolean = false,
    /** Request audio focus with ducking so other apps lower their volume during TTS. */
    val duckAudio: Boolean = false,
    /** Record raw audio to WAV files for debugging (off by default). */
    val audioDiagnostics: Boolean = false,
    /** Custom output directory for diagnostic WAV files (empty = default). */
    val diagOutputDir: String = "",
    /** Offline LLM translation model profile ("AUTO", "STANDARD", "COMPACT"). */
    val modelProfile: String = "AUTO",
) {
    fun ttsVoiceFor(language: String): String {
        val lang = language.lowercase()
        return when {
            lang == "zh" || lang.startsWith("zh-") || lang.startsWith("zh_") ||
            lang == "cmn" || lang.startsWith("cmn-") || lang.startsWith("cmn_") -> {
                if (ttsVoiceZh.isNotBlank()) ttsVoiceZh
                else if (ttsVoice.isNotBlank() && (ttsVoice.contains("zh", ignoreCase = true) || ttsVoice.contains("cmn", ignoreCase = true))) ttsVoice
                else ""
            }
            lang == "ru" || lang.startsWith("ru-") || lang.startsWith("ru_") -> {
                if (ttsVoiceRu.isNotBlank()) ttsVoiceRu
                else if (ttsVoice.isNotBlank() && ttsVoice.contains("ru", ignoreCase = true)) ttsVoice
                else ""
            }
            lang == "en" || lang.startsWith("en-") || lang.startsWith("en_") -> {
                if (ttsVoiceEn.isNotBlank()) ttsVoiceEn
                else if (ttsVoice.isNotBlank() && ttsVoice.contains("en", ignoreCase = true)) ttsVoice
                else ""
            }
            else -> ttsVoice
        }
    }
}

@Singleton
class SettingsRepository @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    companion object {
        private val KEY_AUDIO_SOURCE = stringPreferencesKey("audio_source")
        private val KEY_SOURCE_LANG = stringPreferencesKey("source_language")
        private val KEY_TARGET_LANG = stringPreferencesKey("target_language")
        private val KEY_TTS_SPEED = floatPreferencesKey("tts_speed")
        private val KEY_TTS_PITCH = floatPreferencesKey("tts_pitch")
        private val KEY_TTS_VOLUME = floatPreferencesKey("tts_volume")
        private val KEY_TTS_VOICE = stringPreferencesKey("tts_voice")
        private val KEY_TTS_VOICE_EN = stringPreferencesKey("tts_voice_en")
        private val KEY_TTS_VOICE_ZH = stringPreferencesKey("tts_voice_zh")
        private val KEY_TTS_VOICE_RU = stringPreferencesKey("tts_voice_ru")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_SHOW_ORIGINAL = booleanPreferencesKey("show_original_text")
        private val KEY_SHOW_PARTIAL = booleanPreferencesKey("show_partial_text")
        private val KEY_AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        private val KEY_CONFIGURED_TARGET_LANG = stringPreferencesKey("configured_target_lang")
        private val KEY_MUTE_MIC_DURING_TTS = booleanPreferencesKey("mute_mic_during_tts")
        private val KEY_DUCK_AUDIO = booleanPreferencesKey("duck_audio")
        private val KEY_AUDIO_DIAGNOSTICS = booleanPreferencesKey("audio_diagnostics")
        private val KEY_DIAG_OUTPUT_DIR = stringPreferencesKey("diag_output_dir")
        private val KEY_MODEL_PROFILE = stringPreferencesKey("model_profile")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val legacyVoice = prefs[KEY_TTS_VOICE] ?: ""
        val voiceEn = prefs[KEY_TTS_VOICE_EN] ?: if (legacyVoice.contains("en", ignoreCase = true)) legacyVoice else ""
        val voiceZh = prefs[KEY_TTS_VOICE_ZH] ?: if (legacyVoice.contains("zh", ignoreCase = true) || legacyVoice.contains("cmn", ignoreCase = true)) legacyVoice else ""
        val voiceRu = prefs[KEY_TTS_VOICE_RU] ?: if (legacyVoice.contains("ru", ignoreCase = true)) legacyVoice else ""
        val rawTarget = prefs[KEY_CONFIGURED_TARGET_LANG] ?: prefs[KEY_TARGET_LANG] ?: "zh"
        val configuredTarget = if (rawTarget.startsWith("ru", ignoreCase = true)) "ru" else "zh"
        val rawSource = prefs[KEY_SOURCE_LANG] ?: "en"
        val isSwapped = rawSource.equals(configuredTarget, ignoreCase = true)
        val currentSource = if (isSwapped) configuredTarget else "en"
        val currentTarget = if (isSwapped) "en" else configuredTarget

        AppSettings(
            audioSource = prefs[KEY_AUDIO_SOURCE]?.let {
                try { AudioCaptureManager.Source.valueOf(it) }
                catch (_: Exception) { AudioCaptureManager.Source.MICROPHONE }
            } ?: AudioCaptureManager.Source.MICROPHONE,
            sourceLanguage = currentSource,
            targetLanguage = currentTarget,
            ttsSpeed = prefs[KEY_TTS_SPEED] ?: 1.0f,
            ttsPitch = prefs[KEY_TTS_PITCH] ?: 1.0f,
            ttsVolume = prefs[KEY_TTS_VOLUME] ?: 1.0f,
            ttsVoice = legacyVoice,
            ttsVoiceEn = voiceEn,
            ttsVoiceZh = voiceZh,
            ttsVoiceRu = voiceRu,
            themeMode = prefs[KEY_THEME_MODE]?.let {
                try { ThemeMode.valueOf(it) }
                catch (_: Exception) { ThemeMode.SYSTEM }
            } ?: ThemeMode.SYSTEM,
            showOriginalText = prefs[KEY_SHOW_ORIGINAL] ?: true,
            showPartialText = prefs[KEY_SHOW_PARTIAL] ?: true,
            autoSpeak = prefs[KEY_AUTO_SPEAK] ?: true,
            muteMicDuringTts = prefs[KEY_MUTE_MIC_DURING_TTS] ?: false,
            duckAudio = prefs[KEY_DUCK_AUDIO] ?: true,
            audioDiagnostics = prefs[KEY_AUDIO_DIAGNOSTICS] ?: false,
            diagOutputDir = prefs[KEY_DIAG_OUTPUT_DIR] ?: "",
            modelProfile = prefs[KEY_MODEL_PROFILE] ?: "AUTO",
        )
    }

    suspend fun updateAudioSource(source: AudioCaptureManager.Source) {
        context.dataStore.edit { it[KEY_AUDIO_SOURCE] = source.name }
    }

    suspend fun updateSourceLanguage(lang: String) {
        context.dataStore.edit { prefs ->
            val rawTarget = prefs[KEY_CONFIGURED_TARGET_LANG] ?: prefs[KEY_TARGET_LANG] ?: "zh"
            val configuredTarget = if (rawTarget.startsWith("ru", ignoreCase = true)) "ru" else "zh"
            val newSource = if (lang.equals(configuredTarget, ignoreCase = true)) configuredTarget else "en"
            val newTarget = if (newSource == "en") configuredTarget else "en"
            prefs[KEY_SOURCE_LANG] = newSource
            prefs[KEY_TARGET_LANG] = newTarget
        }
    }

    suspend fun updateTargetLanguage(lang: String) {
        val target = if (lang.startsWith("ru", ignoreCase = true)) "ru" else "zh"
        context.dataStore.edit {
            it[KEY_CONFIGURED_TARGET_LANG] = target
            it[KEY_SOURCE_LANG] = "en"
            it[KEY_TARGET_LANG] = target
        }
    }

    suspend fun toggleLanguageDirection() {
        context.dataStore.edit { prefs ->
            val rawTarget = prefs[KEY_CONFIGURED_TARGET_LANG] ?: prefs[KEY_TARGET_LANG] ?: "zh"
            val configuredTarget = if (rawTarget.startsWith("ru", ignoreCase = true)) "ru" else "zh"
            val currentSource = prefs[KEY_SOURCE_LANG] ?: "en"
            val newSource = if (currentSource.equals("en", ignoreCase = true)) configuredTarget else "en"
            val newTarget = if (newSource.equals("en", ignoreCase = true)) configuredTarget else "en"
            prefs[KEY_SOURCE_LANG] = newSource
            prefs[KEY_TARGET_LANG] = newTarget
        }
    }

    suspend fun setLanguageDirection(source: String, target: String) {
        context.dataStore.edit { prefs ->
            val rawTarget = prefs[KEY_CONFIGURED_TARGET_LANG] ?: prefs[KEY_TARGET_LANG] ?: "zh"
            val configuredTarget = if (rawTarget.startsWith("ru", ignoreCase = true)) "ru" else "zh"
            val resolvedSource = if (source.equals(configuredTarget, ignoreCase = true)) configuredTarget else "en"
            val resolvedTarget = if (resolvedSource.equals("en", ignoreCase = true)) configuredTarget else "en"
            prefs[KEY_SOURCE_LANG] = resolvedSource
            prefs[KEY_TARGET_LANG] = resolvedTarget
        }
    }

    suspend fun updateTtsSpeed(speed: Float) {
        context.dataStore.edit { it[KEY_TTS_SPEED] = speed }
    }

    suspend fun updateTtsPitch(pitch: Float) {
        context.dataStore.edit { it[KEY_TTS_PITCH] = pitch }
    }

    suspend fun updateTtsVolume(volume: Float) {
        context.dataStore.edit { it[KEY_TTS_VOLUME] = volume }
    }

    suspend fun updateTtsVoice(voice: String) {
        context.dataStore.edit { it[KEY_TTS_VOICE] = voice }
    }

    suspend fun updateTtsVoiceEn(voice: String) {
        context.dataStore.edit { it[KEY_TTS_VOICE_EN] = voice }
    }

    suspend fun updateTtsVoiceZh(voice: String) {
        context.dataStore.edit { it[KEY_TTS_VOICE_ZH] = voice }
    }

    suspend fun updateTtsVoiceRu(voice: String) {
        context.dataStore.edit { it[KEY_TTS_VOICE_RU] = voice }
    }

    suspend fun updateTtsVoiceForLanguage(language: String, voice: String) {
        val lang = language.lowercase()
        if (lang == "zh" || lang.startsWith("zh-") || lang.startsWith("zh_") ||
            lang == "cmn" || lang.startsWith("cmn-") || lang.startsWith("cmn_")
        ) {
            updateTtsVoiceZh(voice)
        } else if (lang == "ru" || lang.startsWith("ru-") || lang.startsWith("ru_")) {
            updateTtsVoiceRu(voice)
        } else if (lang == "en" || lang.startsWith("en-") || lang.startsWith("en_")) {
            updateTtsVoiceEn(voice)
        } else {
            updateTtsVoice(voice)
        }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun updateShowOriginalText(show: Boolean) {
        context.dataStore.edit { it[KEY_SHOW_ORIGINAL] = show }
    }

    suspend fun updateShowPartialText(show: Boolean) {
        context.dataStore.edit { it[KEY_SHOW_PARTIAL] = show }
    }

    suspend fun updateAutoSpeak(auto: Boolean) {
        context.dataStore.edit { it[KEY_AUTO_SPEAK] = auto }
    }

    suspend fun updateMuteMicDuringTts(mute: Boolean) {
        context.dataStore.edit { it[KEY_MUTE_MIC_DURING_TTS] = mute }
    }

    suspend fun updateDuckAudio(enabled: Boolean) {
        context.dataStore.edit { it[KEY_DUCK_AUDIO] = enabled }
    }

    suspend fun updateAudioDiagnostics(enabled: Boolean) {
        context.dataStore.edit { it[KEY_AUDIO_DIAGNOSTICS] = enabled }
    }

    suspend fun updateDiagOutputDir(dir: String) {
        context.dataStore.edit { it[KEY_DIAG_OUTPUT_DIR] = dir }
    }

    suspend fun updateModelProfile(profile: String) {
        context.dataStore.edit { it[KEY_MODEL_PROFILE] = profile }
    }

}
