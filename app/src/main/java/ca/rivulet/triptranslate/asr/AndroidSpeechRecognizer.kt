package ca.rivulet.triptranslate.asr

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer as PlatformSpeechRecognizer
import android.speech.RecognizerIntent
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

import android.media.AudioManager

import android.os.Build

/** Adapter for Android's on-device/installed speech recognition service. */
@Singleton
class AndroidSpeechRecognizer @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : SpeechRecognizer {
    companion object {
        private const val TAG = "AndroidSpeechRecognizer"
        private const val RESULT_RESTART_DELAY_MS = 750L
        private const val NO_MATCH_RESTART_DELAY_MS = 1_500L
        private const val ERROR_RESTART_DELAY_MS = 3_000L
    }

    private val _partialText = MutableStateFlow("")
    override val partialText: StateFlow<String> = _partialText

    private val _recognizedSegments = MutableSharedFlow<String>(extraBufferCapacity = 16)
    override val recognizedSegments: SharedFlow<String> = _recognizedSegments

    private val _isReady = MutableStateFlow(false)
    override val isReady: StateFlow<Boolean> = _isReady

    private val _currentLanguage = MutableStateFlow("en")
    override val currentLanguage: StateFlow<String> = _currentLanguage

    private var recognizer: PlatformSpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    @Volatile private var listening = false
    @Volatile private var isMutedForRestart = false

    override suspend fun initialize(modelDir: String, language: String) {
        withContext(Dispatchers.Main.immediate) {
            recognizer?.destroy()
            recognizer = null

            val isOnDeviceAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PlatformSpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            } else {
                false
            }
            Log.i(TAG, "On-device offline ASR available: $isOnDeviceAvailable")

            recognizer = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isOnDeviceAvailable -> {
                    Log.i(TAG, "Initializing on-device offline SpeechRecognizer")
                    PlatformSpeechRecognizer.createOnDeviceSpeechRecognizer(context).also {
                        it.setRecognitionListener(listener)
                    }
                }
                PlatformSpeechRecognizer.isRecognitionAvailable(context) -> {
                    Log.i(TAG, "Initializing standard SpeechRecognizer with offline preference")
                    PlatformSpeechRecognizer.createSpeechRecognizer(context).also {
                        it.setRecognitionListener(listener)
                    }
                }
                else -> {
                    throw IllegalStateException("No Android speech recognition service is available")
                }
            }
            _currentLanguage.value = language
            _isReady.value = true
        }
    }

    private fun createRecognitionIntent(): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag(_currentLanguage.value))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra("android.speech.extra.PREFER_OFFLINE", true)
        }
    }

    override fun startRecognition(audioFlow: Flow<FloatArray>) {
        val speechRecognizer = recognizer ?: run {
            Log.e(TAG, "startRecognition called before initialize")
            return
        }
        mainHandler.post {
            listening = true
            _partialText.value = ""
            // The initial start recognition allows the system confirmation beep
            restoreBeepVolume()
            try {
                speechRecognizer.startListening(createRecognitionIntent())
            } catch (error: Throwable) {
                Log.e(TAG, "Could not start Android speech recognition", error)
                _partialText.value = ""
            }
        }
    }

    override fun stopRecognition() {
        listening = false
        restoreBeepVolume()
        mainHandler.post { recognizer?.stopListening() }
        _partialText.value = ""
    }

    override fun release() {
        listening = false
        restoreBeepVolume()
        mainHandler.post {
            recognizer?.destroy()
            recognizer = null
        }
        _isReady.value = false
        _partialText.value = ""
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            // Restore audio stream volume shortly after recognition loop has started
            mainHandler.postDelayed({ restoreBeepVolume() }, 100L)
        }
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onPartialResults(results: Bundle?) {
            _partialText.value = results.firstResult()
        }

        override fun onResults(results: Bundle?) {
            val text = results.firstResult()
            _partialText.value = ""
            val emitted = text.isNotBlank() && _recognizedSegments.tryEmit(text)
            Log.i(TAG, "ASR final result chars=${text.length} emitted=$emitted")
            restartListening(RESULT_RESTART_DELAY_MS)
        }

        override fun onError(error: Int) {
            Log.w(TAG, "Speech recognition error: $error")
            _partialText.value = ""
            restoreBeepVolume()
            val delay = if (error == PlatformSpeechRecognizer.ERROR_NO_MATCH) {
                NO_MATCH_RESTART_DELAY_MS
            } else {
                ERROR_RESTART_DELAY_MS
            }
            restartListening(delay)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun restartListening(delayMs: Long) {
        if (!listening) return
        mainHandler.postDelayed({
            if (!listening) return@postDelayed
            // Mute before background restart so periodic earcons are suppressed
            muteBeepForRestart()
            recognizer?.startListening(createRecognitionIntent())
            // Safety timeout to guarantee unmuting even if onReadyForSpeech is delayed
            mainHandler.postDelayed({ restoreBeepVolume() }, 1200L)
        }, delayMs)
    }

    private fun muteBeepForRestart() {
        if (isMutedForRestart) return
        try {
            audioManager?.let { am ->
                am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0)
                isMutedForRestart = true
            }
        } catch (error: Throwable) {
            Log.w(TAG, "Could not mute stream for ASR restart", error)
        }
    }

    private fun restoreBeepVolume() {
        if (!isMutedForRestart) return
        try {
            audioManager?.let { am ->
                am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0)
                isMutedForRestart = false
            }
        } catch (error: Throwable) {
            Log.w(TAG, "Could not unmute stream after ASR restart", error)
        }
    }

    private fun Bundle?.firstResult(): String =
        this?.getStringArrayList(PlatformSpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()

    private fun languageTag(language: String): String = when (language.lowercase()) {
        "zh", "zh-cn", "zh-hans" -> "zh-CN"
        "ru", "ru-ru" -> "ru-RU"
        "en", "en-us" -> "en-US"
        else -> language.lowercase().ifBlank { "en-US" }.let { if ('-' in it) it else "$it-US" }
    }
}
