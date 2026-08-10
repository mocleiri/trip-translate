package com.example.instantvoicetranslate.asr

import android.content.Context
import android.util.Log
import com.google.mlkit.genai.common.audio.AudioSource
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
    }

    private val _partialText = MutableStateFlow("")
    override val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _recognizedSegments = MutableSharedFlow<String>(extraBufferCapacity = 16)
    override val recognizedSegments: SharedFlow<String> = _recognizedSegments.asSharedFlow()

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

            val targetLocale = when (language.lowercase()) {
                "zh" -> Locale.SIMPLIFIED_CHINESE
                else -> Locale.forLanguageTag(language)
            }

            val options = speechRecognizerOptions {
                locale = targetLocale
                preferredMode = SpeechRecognizerOptions.Mode.MODE_BASIC
            }

            val client = SpeechRecognition.getClient(options)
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
                                _partialText.value = ""
                            }
                            is SpeechRecognizerResponse.CompletedResponse -> {
                                Log.d(TAG, "ML Kit recognition session completed")
                                _partialText.value = ""
                            }
                        }
                    }
                } catch (e: Exception) {
                    if (isListening) {
                        Log.e(TAG, "Exception during ML Kit recognition flow", e)
                        kotlinx.coroutines.delay(500L)
                    }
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
}
