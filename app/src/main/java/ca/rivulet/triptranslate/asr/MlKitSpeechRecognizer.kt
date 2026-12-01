package ca.rivulet.triptranslate.asr

import android.content.Context
import android.util.Log
import com.google.mlkit.genai.common.audio.AudioSource
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.speechrecognition.SpeechRecognition
import com.google.mlkit.genai.speechrecognition.SpeechRecognizer as MlKitPlatformRecognizer
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerRequest
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerResponse
import com.google.mlkit.genai.speechrecognition.speechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.speechRecognizerRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adapter for Google ML Kit GenAI Speech Recognition API in Basic Mode (Offline on-device ASR).
 */
@Singleton
class MlKitSpeechRecognizer @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : SpeechRecognizer {
    companion object {
        private const val TAG = "MlKitSpeechRecognizer"
        private const val NORMAL_RESTART_DELAY_MS = 750L
    }

    private val _partialText = MutableStateFlow("")
    override val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _recognizedSegments = MutableSharedFlow<String>(extraBufferCapacity = 16)
    override val recognizedSegments: SharedFlow<String> = _recognizedSegments.asSharedFlow()

    private val _fatalErrors = MutableSharedFlow<String>(extraBufferCapacity = 1)
    override val fatalErrors: SharedFlow<String> = _fatalErrors.asSharedFlow()

    private val _isReady = MutableStateFlow(false)
    override val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _currentLanguage = MutableStateFlow("en")
    override val currentLanguage: StateFlow<String> = _currentLanguage.asStateFlow()

    private var mlKitRecognizer: MlKitPlatformRecognizer? = null
    private var recognitionJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    @Volatile private var isListening = false

    override suspend fun initialize(modelDir: String, language: String) {
        withContext(Dispatchers.Default) {
            releaseInternal()
            _currentLanguage.value = language

            val targetLocale = speechLocaleFor(language)

            val options = speechRecognizerOptions {
                locale = targetLocale
                preferredMode = SpeechRecognizerOptions.Mode.MODE_BASIC
            }

            val client = SpeechRecognition.getClient(options)
            when (client.checkStatus()) {
                FeatureStatus.AVAILABLE -> {
                    Log.i(TAG, "ML Kit speech model is already available for $targetLocale")
                }
                FeatureStatus.DOWNLOADABLE,
                FeatureStatus.DOWNLOADING -> {
                    Log.i(TAG, "Downloading ML Kit speech model for $targetLocale")
                    client.download().collect { downloadStatus ->
                        when (downloadStatus) {
                            is DownloadStatus.DownloadStarted ->
                                Log.i(TAG, "ML Kit speech model download started for $targetLocale")
                            is DownloadStatus.DownloadProgress ->
                                Log.d(TAG, "ML Kit speech model download in progress for $targetLocale")
                            is DownloadStatus.DownloadCompleted ->
                                Log.i(TAG, "ML Kit speech model download completed for $targetLocale")
                            is DownloadStatus.DownloadFailed ->
                                throw IllegalStateException(
                                    "Could not download the offline speech model for ${targetLocale.displayName}",
                                )
                        }
                    }
                }
                else -> throw IllegalStateException(
                    "Offline speech recognition is unavailable for ${targetLocale.displayName}",
                )
            }
            mlKitRecognizer = client
            _isReady.value = true
            Log.i(TAG, "ML Kit SpeechRecognizer initialized in Basic Mode for locale: $targetLocale")
        }
    }

    override fun startRecognition(audioFlow: Flow<FloatArray>) {
        val recognizer = mlKitRecognizer ?: run {
            Log.e(TAG, "startRecognition called before initialize")
            return
        }

        isListening = true
        _partialText.value = ""
        recognitionJob?.cancel()

        recognitionJob = scope.launch {
            while (isListening) {
                var completedNormally = false
                try {
                    val request = speechRecognizerRequest {
                        audioSource = AudioSource.fromMic()
                    }

                    recognizer.startRecognition(request).collect { response ->
                        if (!isListening) return@collect
                        when (response) {
                            is SpeechRecognizerResponse.PartialTextResponse -> {
                                _partialText.value = response.text
                            }
                            is SpeechRecognizerResponse.FinalTextResponse -> {
                                val text = response.text
                                _partialText.value = ""
                                if (text.isNotBlank()) {
                                    Log.i(TAG, "ML Kit recognized final segment: $text")
                                    _recognizedSegments.tryEmit(text)
                                }
                            }
                            is SpeechRecognizerResponse.ErrorResponse -> {
                                Log.w(TAG, "ML Kit recognition error", response.e)
                                stopForFatalError(response.e)
                            }
                            is SpeechRecognizerResponse.CompletedResponse -> {
                                Log.d(TAG, "ML Kit recognition session completed")
                                _partialText.value = ""
                                completedNormally = true
                            }
                        }
                    }
                } catch (e: Exception) {
                    if (isListening) {
                        Log.e(TAG, "Exception during ML Kit recognition flow", e)
                        stopForFatalError(e)
                    }
                }

                // A completed session can occur after a recognized utterance.
                // Keep continuous listening, but never immediately reopen the
                // microphone and never retry an error that closed the engine.
                if (isListening && completedNormally) {
                    kotlinx.coroutines.delay(NORMAL_RESTART_DELAY_MS)
                } else {
                    break
                }
            }
        }
    }

    override fun stopRecognition() {
        isListening = false
        _partialText.value = ""
        recognitionJob?.cancel()
        recognitionJob = null
        scope.launch(Dispatchers.Default) {
            try {
                mlKitRecognizer?.stopRecognition()
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping ML Kit recognition", e)
            }
        }
    }

    override fun release() {
        isListening = false
        releaseInternal()
    }

    private fun releaseInternal() {
        _isReady.value = false
        _partialText.value = ""
        recognitionJob?.cancel()
        recognitionJob = null
        try {
            mlKitRecognizer?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing ML Kit recognizer", e)
        }
        mlKitRecognizer = null
    }

    private fun stopForFatalError(error: Exception) {
        if (!isListening) return
        isListening = false
        _partialText.value = ""
        _isReady.value = false
        val languageName = speechLocaleFor(_currentLanguage.value).displayName
        val message = "Offline speech recognition is unavailable. Download or enable the $languageName voice typing language pack, then try again."
        Log.e(TAG, "Stopping recognition after fatal ML Kit error: ${error.message}")
        _fatalErrors.tryEmit(message)
        scope.launch(Dispatchers.Default) {
            try {
                mlKitRecognizer?.stopRecognition()
            } catch (stopError: Exception) {
                Log.w(TAG, "Error stopping ML Kit recognizer after fatal error", stopError)
            }
        }
    }

    /** ML Kit Basic mode supports these documented locales for this app. */
    private fun speechLocaleFor(language: String): Locale {
        return when (language.lowercase()) {
            "en", "en-us" -> Locale.US
            "zh", "zh-cn", "zh-hans" -> Locale.forLanguageTag("cmn-Hans-CN")
            "ru", "ru-ru" -> Locale.forLanguageTag("ru-RU")
            else -> Locale.forLanguageTag(language)
        }
    }
}
