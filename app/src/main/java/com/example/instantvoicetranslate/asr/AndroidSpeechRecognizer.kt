package com.example.instantvoicetranslate.asr

import android.content.Context
import android.content.Intent
import android.os.Bundle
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
import javax.inject.Inject
import javax.inject.Singleton

/** Adapter for Android's on-device/installed speech recognition service. */
@Singleton
class AndroidSpeechRecognizer @Inject constructor(
    @ApplicationContext private val context: Context,
) : SpeechRecognizer {
    companion object {
        private const val TAG = "AndroidSpeechRecognizer"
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

    override suspend fun initialize(modelDir: String, language: String) {
        release()
        if (!PlatformSpeechRecognizer.isRecognitionAvailable(context)) {
            throw IllegalStateException("No Android speech recognition service is available")
        }
        recognizer = PlatformSpeechRecognizer.createSpeechRecognizer(context).also {
            it.setRecognitionListener(listener)
        }
        _currentLanguage.value = language
        _isReady.value = true
    }

    override fun startRecognition(audioFlow: Flow<FloatArray>) {
        val speechRecognizer = recognizer ?: run {
            Log.e(TAG, "startRecognition called before initialize")
            return
        }
        _partialText.value = ""
        speechRecognizer.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag(_currentLanguage.value))
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            },
        )
    }

    override fun stopRecognition() {
        recognizer?.stopListening()
        _partialText.value = ""
    }

    override fun release() {
        recognizer?.destroy()
        recognizer = null
        _isReady.value = false
        _partialText.value = ""
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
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
            if (text.isNotBlank()) _recognizedSegments.tryEmit(text)
        }

        override fun onError(error: Int) {
            Log.w(TAG, "Speech recognition error: $error")
            _partialText.value = ""
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun Bundle?.firstResult(): String =
        this?.getStringArrayList(PlatformSpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()

    private fun languageTag(language: String): String = when (language.lowercase()) {
        "zh" -> "zh-CN"
        else -> language.lowercase().ifBlank { "en-US" }.let { if ('-' in it) it else "$it-US" }
    }
}
