package com.example.instantvoicetranslate.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * TTS engine with a sequential queue for streaming translation.
 *
 * All segments are spoken in order without skipping. New utterances are
 * appended to the Android TTS internal queue (QUEUE_ADD) so nothing is lost.
 * The queue processor waits for each utterance to finish before dequeuing
 * the next one, keeping [isSpeaking] accurate for feedback-loop prevention.
 *
 * Long translated segments are automatically split into individual sentences
 * so that TTS can begin speaking the first sentence while synthesizing the rest.
 */
@Singleton
class TtsEngine @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "TtsEngine"
        private const val UTTERANCE_TIMEOUT_MS = 30_000L

        /**
         * Matches sentence-ending punctuation (.!?) followed by whitespace.
         * Uses a fixed-length lookbehind (single char) which is safe for Java regex.
         */
        private val SENTENCE_SPLIT_REGEX =
            Regex("""(?<=[.!?])\s+""")
    }

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    private var tts: TextToSpeech? = null
    private val utteranceId = AtomicInteger(0)
    private var currentDeferred: CompletableDeferred<Unit>? = null

    // --- Volume & audio ducking ---
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var volume = 1.0f
    private var duckingEnabled = true
    private var audioFocusRequest: AudioFocusRequest? = null

    /**
     * Unlimited channel: all segments are queued and spoken in order.
     * Nothing is dropped — every translated segment will be read aloud.
     */
    private val speechQueue = Channel<String>(Channel.UNLIMITED)
    private var queueScope: CoroutineScope? = null

    fun initialize(locale: Locale = Locale.US, onReady: (() -> Unit)? = null) {
        // If already initialized with a working engine, just update locale
        if (_isInitialized.value && tts != null) {
            applyLocale(locale)
            onReady?.invoke()
            return
        }

        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                applyLocale(locale)

                // Use USAGE_ASSISTANT so that TTS audio is NOT captured by
                // MediaProjection (AudioPlaybackCapture). Android automatically
                // excludes USAGE_ASSISTANT from playback capture, preventing
                // the ASR model from hearing its own translated speech output.
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )

                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        currentDeferred?.complete(Unit)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        currentDeferred?.complete(Unit)
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        Log.e(TAG, "TTS error: $errorCode")
                        currentDeferred?.complete(Unit)
                    }
                })

                _isInitialized.value = true
                startQueueProcessor()
                onReady?.invoke()
                Log.i(TAG, "TTS initialized with locale: $locale")
            } else {
                Log.e(TAG, "TTS initialization failed with status: $status")
            }
        }
    }

    /**
     * Splits text into sentences and enqueues each one separately.
     * This allows Android TTS to begin speaking the first sentence
     * while synthesizing subsequent ones, reducing perceived latency.
     */
    fun speak(text: String) {
        if (text.isBlank()) return
        val sentences = splitIntoSentences(text)
        for (sentence in sentences) {
            speechQueue.trySend(sentence)
        }
    }

    fun stop() {
        tts?.stop()
        _isSpeaking.value = false
        releaseAudioFocus()
        currentDeferred?.complete(Unit)
        // Drain the queue
        while (speechQueue.tryReceive().isSuccess) { /* discard */ }
    }

    fun setSpeechRate(rate: Float) {
        tts?.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
    }

    fun setPitch(pitch: Float) {
        tts?.setPitch(pitch.coerceIn(0.5f, 2.0f))
    }

    data class TtsVoiceInfo(
        val id: String,
        val displayName: String,
        val locale: String,
        val isNetwork: Boolean = false,
    )

    fun getAvailableVoices(locale: Locale): List<TtsVoiceInfo> {
        val targetLang = locale.language.lowercase()
        val targetCountry = locale.country.lowercase()
        val systemDefault = TtsVoiceInfo(id = "", displayName = "System Default", locale = locale.toLanguageTag())

        val engine = tts ?: return listOf(systemDefault)
        val matchedVoices = try {
            engine.voices?.filter { voice ->
                val vLocale = voice.locale
                vLocale.language.equals(targetLang, ignoreCase = true) &&
                    (targetCountry.isEmpty() || vLocale.country.isEmpty() || vLocale.country.equals(targetCountry, ignoreCase = true)) &&
                    !voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            }?.sortedBy { it.name } ?: emptyList()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query TTS voices", e)
            emptyList()
        }

        var voiceCounter = 1
        val voiceInfos = matchedVoices.map { voice ->
            val gender = when {
                voice.features.any { it.contains("gender=male", ignoreCase = true) || it.contains("male", ignoreCase = true) } -> "Male"
                voice.features.any { it.contains("gender=female", ignoreCase = true) || it.contains("female", ignoreCase = true) } -> "Female"
                voice.name.contains("_m", ignoreCase = true) || voice.name.contains("-male", ignoreCase = true) -> "Male"
                voice.name.contains("_f", ignoreCase = true) || voice.name.contains("-female", ignoreCase = true) -> "Female"
                else -> null
            }
            val connection = if (voice.isNetworkConnectionRequired) "Online" else "Offline"
            val label = buildString {
                append("Voice $voiceCounter")
                if (gender != null) append(" ($gender)")
                append(" • $connection")
            }
            voiceCounter++
            TtsVoiceInfo(
                id = voice.name,
                displayName = label,
                locale = voice.locale.toLanguageTag(),
                isNetwork = voice.isNetworkConnectionRequired,
            )
        }

        return listOf(systemDefault) + voiceInfos
    }

    private var currentVoiceName: String = ""

    fun setVoiceByName(voiceName: String) {
        currentVoiceName = voiceName
        val engine = tts ?: return
        if (voiceName.isBlank()) {
            return
        }
        try {
            val targetVoice = engine.voices?.firstOrNull { it.name == voiceName }
            if (targetVoice != null) {
                engine.voice = targetVoice
                Log.i(TAG, "Selected TTS voice: ${targetVoice.name}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not set TTS voice: $voiceName", e)
        }
    }

    fun preview(text: String, voiceName: String, rate: Float, pitch: Float, volume: Float) {
        setSpeechRate(rate)
        setPitch(pitch)
        setVolume(volume)
        setVoiceByName(voiceName)
        speak(text)
    }

    fun setVolume(vol: Float) {
        volume = vol.coerceIn(0.0f, 1.0f)
    }

    fun setDuckingEnabled(enabled: Boolean) {
        duckingEnabled = enabled
        if (!enabled) releaseAudioFocus()
    }

    /** Releases Android TTS and audio resources when the owning component is destroyed. */
    fun shutdown() {
        stop()
        queueScope?.cancel()
        queueScope = null
        tts?.shutdown()
        tts = null
        _isInitialized.value = false
    }

    private fun applyLocale(locale: Locale) {
        val result = tts?.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA ||
            result == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            Log.w(TAG, "Language $locale is not supported; falling back to English")
            val fallbackResult = tts?.setLanguage(Locale.US)
            if (fallbackResult == TextToSpeech.LANG_MISSING_DATA ||
                fallbackResult == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                Log.e(TAG, "English TTS language is not available")
            }
        }
        if (currentVoiceName.isNotBlank()) {
            setVoiceByName(currentVoiceName)
        }
    }

    private fun requestAudioFocus() {
        if (!duckingEnabled) return
        if (audioFocusRequest != null) return // already held

        val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .build()

        val result = audioManager.requestAudioFocus(focusRequest)
        if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            audioFocusRequest = focusRequest
            Log.d(TAG, "Audio focus acquired (ducking)")
        } else {
            Log.w(TAG, "Audio focus request denied: $result")
        }
    }

    private fun releaseAudioFocus() {
        audioFocusRequest?.let { request ->
            audioManager.abandonAudioFocusRequest(request)
            audioFocusRequest = null
            Log.d(TAG, "Audio focus released")
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun startQueueProcessor() {
        queueScope?.cancel()
        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        queueScope = scope

        scope.launch {
            for (text in speechQueue) {
                requestAudioFocus()
                _isSpeaking.value = true
                try {
                    speakAndWait(text)
                } finally {
                    if (speechQueue.isEmpty) {
                        _isSpeaking.value = false
                        releaseAudioFocus()
                    }
                }
            }
        }
    }

    private suspend fun speakAndWait(text: String) {
        val engine = tts ?: return
        val id = "utterance_${utteranceId.getAndIncrement()}"
        val deferred = CompletableDeferred<Unit>()
        currentDeferred = deferred

        // Ensure voice is applied if specified
        if (currentVoiceName.isNotBlank()) {
            setVoiceByName(currentVoiceName)
        }

        // QUEUE_ADD appends to the TTS queue — nothing is interrupted or lost.
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume)
        }
        engine.speak(text, TextToSpeech.QUEUE_ADD, params, id)

        withTimeoutOrNull(UTTERANCE_TIMEOUT_MS.milliseconds) {
            deferred.await()
        } ?: run {
            Log.w(TAG, "TTS utterance timed out: $id")
            _isSpeaking.value = false
        }
    }

    /**
     * Splits text into individual sentences by sentence-ending punctuation.
     * Returns a list with at least one element (the original text if no split points found).
     */
    private fun splitIntoSentences(text: String): List<String> {
        val sentences = SENTENCE_SPLIT_REGEX.split(text)
            .map { it.trim() }
            .filter { it.isNotBlank() }

        return sentences.ifEmpty { listOf(text) }
    }
}
