package com.example.instantvoicetranslate.service

import android.app.Activity
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.instantvoicetranslate.MainActivity
import com.example.instantvoicetranslate.R
import com.example.instantvoicetranslate.InstantVoiceTranslateApp
import com.example.instantvoicetranslate.asr.SpeechRecognizer
import com.example.instantvoicetranslate.audio.AudioCaptureManager
import com.example.instantvoicetranslate.data.ModelDownloader
import com.example.instantvoicetranslate.data.SettingsRepository
import com.example.instantvoicetranslate.data.TranslationUiState
import com.example.instantvoicetranslate.data.history.TranslationHistoryRepository
import com.example.instantvoicetranslate.capture.captureScreen
import com.example.instantvoicetranslate.ocr.OcrTextRecognizer
import com.example.instantvoicetranslate.translation.TextTranslator
import com.example.instantvoicetranslate.tts.TtsEngine
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class TranslationService : Service() {

    companion object {
        private const val TAG = "TranslationService"
        const val ACTION_START = "com.example.instantvoicetranslate.START"
        const val ACTION_STOP = "com.example.instantvoicetranslate.STOP"
        const val ACTION_PAUSE = "com.example.instantvoicetranslate.PAUSE"
        const val ACTION_RESUME = "com.example.instantvoicetranslate.RESUME"
        const val ACTION_CAPTURE_SCREEN = "com.example.instantvoicetranslate.CAPTURE_SCREEN"
        const val EXTRA_AUDIO_SOURCE = "audio_source"
        const val EXTRA_PROJECTION_RESULT_CODE = "projection_result_code"
        const val EXTRA_PROJECTION_DATA = "projection_data"
        private const val NOTIFICATION_ID = 1
    }

    @Inject lateinit var audioCaptureManager: AudioCaptureManager
    @Inject lateinit var speechRecognizer: SpeechRecognizer
    @Inject lateinit var translator: TextTranslator
    @Inject lateinit var ttsEngine: TtsEngine
    @Inject lateinit var uiState: TranslationUiState
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var modelDownloader: ModelDownloader
    @Inject lateinit var translationHistoryRepository: TranslationHistoryRepository
    @Inject lateinit var ocrTextRecognizer: OcrTextRecognizer

    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var pipelineJob: Job? = null
    private var screenCaptureJob: Job? = null
    private var isPaused = false
    private var currentAudioSource = AudioCaptureManager.Source.MICROPHONE
    private var isScreenCapture = false

    /** Last translated segment, used as context for the next translation. */
    @Volatile
    private var lastTranslatedSegment: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val sourceName = intent.getStringExtra(EXTRA_AUDIO_SOURCE)
                currentAudioSource = try {
                    AudioCaptureManager.Source.valueOf(sourceName ?: "MICROPHONE")
                } catch (_: Exception) {
                    AudioCaptureManager.Source.MICROPHONE
                }
                startPipeline(intent)
            }
            ACTION_CAPTURE_SCREEN -> startScreenCapture(intent)
            ACTION_STOP -> stopPipeline()
            ACTION_PAUSE -> pausePipeline()
            ACTION_RESUME -> resumePipeline()
        }
        return START_STICKY
    }

    private fun startScreenCapture(intent: Intent) {
        if (uiState.isRunning.value || screenCaptureJob?.isActive == true) {
            uiState.setError("Stop voice translation before capturing the screen")
            return
        }
        val resultCode = intent.getIntExtra(EXTRA_PROJECTION_RESULT_CODE, Int.MIN_VALUE)
        @Suppress("DEPRECATION")
        val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
        }
        if (resultCode != Activity.RESULT_OK || data == null) {
            uiState.setError("Screen capture permission not granted")
            return
        }

        isScreenCapture = true
        uiState.setCapturingScreen(true)
        startForegroundNotification()
        screenCaptureJob = serviceScope.launch {
            var projection: android.media.projection.MediaProjection? = null
            try {
                val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                projection = manager.getMediaProjection(resultCode, data)
                    ?: error("Unable to start screen capture")
                val bitmap = withTimeoutOrNull(2_500) { captureScreen(projection, this@TranslationService) }
                    ?: error("Timed out waiting for a screen frame")
                val settings = settingsRepository.settings.first()
                val lines = try {
                    ocrTextRecognizer.recognize(bitmap, settings.sourceLanguage)
                        .map { it.text.trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                } finally {
                    bitmap.recycle()
                }
                if (lines.isEmpty()) {
                    uiState.setError("No ${if (settings.sourceLanguage.startsWith("zh")) "Chinese" else "English"} text found")
                    return@launch
                }

                var previousTranslation: String? = null
                for (line in lines) {
                    uiState.updateOriginal(line)
                    val result = translator.translate(
                        text = line,
                        from = settings.sourceLanguage,
                        to = settings.targetLanguage,
                        previousTranslation = previousTranslation,
                        onToken = { partial -> uiState.updateSegmentTranslation(line, partial) },
                    )
                    result.onSuccess { translated ->
                        previousTranslation = translated
                        uiState.updateTranslated(translated)
                        uiState.completeSegment(line, translated)
                        translationHistoryRepository.save(
                            line,
                            translated,
                            settings.sourceLanguage,
                            settings.targetLanguage,
                        )
                        if (settings.autoSpeak) ttsEngine.speak(translated)
                    }.onFailure { error ->
                        Log.e(TAG, "Screen OCR translation failed", error)
                        uiState.setError("Translation failed: ${error.message}")
                    }
                }
            } catch (error: Exception) {
                Log.e(TAG, "Screen capture failed", error)
                uiState.setError("Screen capture failed: ${error.message}")
            } finally {
                projection?.stop()
                isScreenCapture = false
                uiState.setCapturingScreen(false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun startPipeline(intent: Intent) {
        startForegroundNotification()

        if (currentAudioSource == AudioCaptureManager.Source.SYSTEM_AUDIO) {
            // IMPORTANT: Activity.RESULT_OK == -1, so we must NOT use -1 as the
            // default/sentinel value for getIntExtra(). Use Int.MIN_VALUE instead.
            val resultCode = intent.getIntExtra(EXTRA_PROJECTION_RESULT_CODE, Int.MIN_VALUE)
            @Suppress("DEPRECATION")
            val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
            } else {
                intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
            }
            Log.d(TAG, "MediaProjection consent: resultCode=$resultCode, data=${data != null}")
            if (resultCode != Activity.RESULT_OK || data == null) {
                Log.e(TAG, "Missing or denied MediaProjection consent: resultCode=$resultCode, hasData=${data != null}")
                uiState.setError("System audio: permission not granted")
                stopPipeline()
                return
            }
            val projectionManager =
                getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = try {
                projectionManager.getMediaProjection(resultCode, data)
            } catch (e: Exception) {
                Log.e(TAG, "getMediaProjection() threw an exception", e)
                null
            }
            if (projection == null) {
                Log.e(TAG, "Failed to create MediaProjection")
                uiState.setError("System audio: failed to start capture")
                stopPipeline()
                return
            }
            // Register callback to handle projection being revoked by the system
            projection.registerCallback(object : android.media.projection.MediaProjection.Callback() {
                override fun onStop() {
                    Log.i(TAG, "MediaProjection stopped by system")
                    stopPipeline()
                }
            }, android.os.Handler(mainLooper))
            audioCaptureManager.setMediaProjection(projection)
        }

        // Reset state and clear previous results for this session
        lastTranslatedSegment = null
        uiState.clearTexts()
        uiState.setError(null)

        pipelineJob?.cancel()
        pipelineJob = serviceScope.launch {
            try {
                val settings = settingsRepository.settings.first()

                val srcLang = settings.sourceLanguage

                // Initialize recognizer if needed, or reinitialize if language changed
                val needsInit = !speechRecognizer.isReady.value ||
                        speechRecognizer.currentLanguage.value != srcLang
                if (needsInit) {
                    if (speechRecognizer.isReady.value) {
                        speechRecognizer.release()
                    }
                    speechRecognizer.initialize(
                        "",
                        srcLang
                    )
                }

                // Hy-MT2 is loaded automatically by the active translator.
                val activeTranslator: TextTranslator = translator
                /*
                    try {
                        if (!nllbTranslator.isInitialized) {
                            nllbTranslator.initialize()
                        }
                        nllbTranslator
                    } catch (e: Throwable) {
                        // UnsatisfiedLinkError is an Error, not Exception.
                        // Do NOT fall back to online translator — user explicitly
                        // chose offline mode, so failing with a clear error is
                        // better than silently using an online service.
                        Log.e(TAG, "NLLB init failed, cannot proceed in offline mode", e)
                        uiState.setError("Offline translation unavailable: ${e.message}")
                        stopPipeline()
                        return@launch
                    }
                } else {
                    translator
                }
                */

                // Initialize TTS
                val ttsLocale = Locale.forLanguageTag(settings.targetLanguage)
                ttsEngine.initialize(ttsLocale)
                ttsEngine.setSpeechRate(settings.ttsSpeed)
                ttsEngine.setPitch(settings.ttsPitch)
                ttsEngine.setVolume(settings.ttsVolume)
                ttsEngine.setVoiceByName(settings.ttsVoice)
                ttsEngine.setDuckingEnabled(settings.duckAudio)

                uiState.setRunning(true)
                uiState.setError(null)

                // Android SpeechRecognizer owns the microphone. Do not start a
                // second AudioRecord here; doing so prevents platform recognition
                // callbacks from receiving audio. The Flow is unused by the
                // Android adapter and remains only for interface compatibility.
                audioCaptureManager.diagnostics = null
                speechRecognizer.startRecognition(emptyFlow())

                // Collect partial results -> UI
                launch {
                    speechRecognizer.partialText.collect { text ->
                        uiState.updatePartial(text)
                    }
                }

                // Collect final segments -> sequential translation queue -> TTS -> UI
                // A sequential channel guarantees:
                // 1. Context snapshot accuracy (lastTranslatedSegment is strictly sequential)
                // 2. 100% KV cache hit rate for prompt prefix caching in LlamaCppEngine
                // 3. No thread contention or out-of-order TTS delivery races
                launch {
                    val translationChannel = kotlinx.coroutines.channels.Channel<String>(capacity = kotlinx.coroutines.channels.Channel.BUFFERED)

                    // Producer: collect recognized speech segments
                    launch {
                        speechRecognizer.recognizedSegments.collect { segment ->
                            if (!isPaused && segment.isNotBlank()) {
                                uiState.updateOriginal(segment)
                                Log.i(TAG, "Translation queued inputChars=${segment.length}")
                                translationChannel.send(segment)
                            }
                        }
                    }

                    // Consumer: sequentially translate and speak phrases one at a time
                    for (segment in translationChannel) {
                        if (isPaused) continue
                        val currentSettings = settingsRepository.settings.first()
                        val srcLang = currentSettings.sourceLanguage
                        val tgtLang = currentSettings.targetLanguage
                        val contextSegment = lastTranslatedSegment
                        val startedAt = SystemClock.elapsedRealtime()

                        val result = activeTranslator.translate(
                            text = segment,
                            from = srcLang,
                            to = tgtLang,
                            previousTranslation = contextSegment,
                            onToken = { streamedText ->
                                uiState.updateSegmentTranslation(segment, streamedText)
                            }
                        )
                        result.onSuccess { translated ->
                            Log.i(TAG, "Translation result outputChars=${translated.length} durationMs=${SystemClock.elapsedRealtime() - startedAt}")
                            lastTranslatedSegment = translated
                            uiState.updateTranslated(translated)
                            uiState.completeSegment(segment, translated)
                            translationHistoryRepository.save(segment, translated, srcLang, tgtLang)
                            if (currentSettings.autoSpeak) {
                                ttsEngine.speak(translated)
                            }
                        }.onFailure { error ->
                            Log.e(TAG, "Translation failed durationMs=${SystemClock.elapsedRealtime() - startedAt}", error)
                            uiState.setError("Translation failed: ${error.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Pipeline error", e)
                uiState.setError("Pipeline error: ${e.message}")
                stopPipeline()
            }
        }
    }

    private fun stopPipeline() {
        // Finish translations that were already recognized. Cancelling this
        // job here used to discard the active request and queued segments.
        speechRecognizer.stopRecognition()
        audioCaptureManager.stopCapture()
        audioCaptureManager.releaseMediaProjection()
        audioCaptureManager.diagnostics = null
        ttsEngine.stop()
        uiState.setRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun pausePipeline() {
        isPaused = true
        ttsEngine.stop()
        updateNotification(paused = true)
    }

    private fun resumePipeline() {
        isPaused = false
        updateNotification(paused = false)
    }

    private fun startForegroundNotification() {
        val notification = buildNotification(paused = false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val serviceType = when {
                isScreenCapture -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                else -> when (currentAudioSource) {
                AudioCaptureManager.Source.MICROPHONE ->
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                AudioCaptureManager.Source.SYSTEM_AUDIO ->
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                }
            }
            startForeground(NOTIFICATION_ID, notification, serviceType)
        } else {
            // API 29: FOREGROUND_SERVICE_TYPE_MICROPHONE not available
            if (isScreenCapture || currentAudioSource == AudioCaptureManager.Source.SYSTEM_AUDIO) {
                startForeground(
                    NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun updateNotification(paused: Boolean) {
        val notification = buildNotification(paused)
        val manager = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(paused: Boolean): android.app.Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, TranslationService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )

        // Use FLAG_UPDATE_CURRENT so the PendingIntent action is replaced correctly
        // when toggling between Pause and Resume.
        val pauseResumeIntent = PendingIntent.getService(
            this, 2,
            Intent(this, TranslationService::class.java).apply {
                action = if (paused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val sourceLabel = when (currentAudioSource) {
            AudioCaptureManager.Source.MICROPHONE -> getString(R.string.notification_source_microphone)
            AudioCaptureManager.Source.SYSTEM_AUDIO -> getString(R.string.notification_source_system_audio)
        }
        val title = if (paused) getString(R.string.notification_title_paused) else getString(R.string.notification_title_active)
        val text = if (paused) getString(R.string.notification_text_paused) else getString(R.string.notification_text_active, sourceLabel)

        return NotificationCompat.Builder(this, InstantVoiceTranslateApp.CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_mic_notification)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setUsesChronometer(!paused) // show elapsed time while recording
            .addAction(
                0,
                if (paused) getString(R.string.notification_action_resume) else getString(R.string.notification_action_pause),
                pauseResumeIntent
            )
            .addAction(R.drawable.ic_stop_notification, getString(R.string.notification_action_stop), stopIntent)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        pipelineJob?.cancel()
        serviceScope.cancel()
        ttsEngine.shutdown()
        uiState.setRunning(false)
    }
}
