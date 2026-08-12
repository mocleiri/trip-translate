package ca.rivulet.triptranslate.service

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
import ca.rivulet.triptranslate.MainActivity
import ca.rivulet.triptranslate.R
import ca.rivulet.triptranslate.TripTranslateApp
import ca.rivulet.triptranslate.asr.SpeechRecognizer
import ca.rivulet.triptranslate.audio.AudioCaptureManager
import ca.rivulet.triptranslate.data.SettingsRepository
import ca.rivulet.triptranslate.data.TranslationUiState
import ca.rivulet.triptranslate.data.history.TranslationHistoryRepository
import ca.rivulet.triptranslate.translation.TextTranslator
import ca.rivulet.triptranslate.tts.TtsEngine
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class TranslationService : Service() {

    companion object {
        private const val TAG = "TranslationService"
        const val ACTION_START = "ca.rivulet.triptranslate.START"
        const val ACTION_STOP = "ca.rivulet.triptranslate.STOP"
        const val ACTION_PAUSE = "ca.rivulet.triptranslate.PAUSE"
        const val ACTION_RESUME = "ca.rivulet.triptranslate.RESUME"
        const val EXTRA_AUDIO_SOURCE = "audio_source"
        const val EXTRA_PROJECTION_RESULT_CODE = "projection_result_code"
        const val EXTRA_PROJECTION_DATA = "projection_data"
        private const val NOTIFICATION_ID = 1
        private const val INACTIVITY_TIMEOUT_MS = 10 * 60 * 1000L // 10 minutes
    }

    @Inject lateinit var audioCaptureManager: AudioCaptureManager
    @Inject lateinit var speechRecognizer: SpeechRecognizer
    @Inject lateinit var translator: TextTranslator
    @Inject lateinit var ttsEngine: TtsEngine
    @Inject lateinit var uiState: TranslationUiState
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var translationHistoryRepository: TranslationHistoryRepository

    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var pipelineJob: Job? = null
    private var inactivityJob: Job? = null
    private var isPaused = false
    private var currentAudioSource = AudioCaptureManager.Source.MICROPHONE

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
            ACTION_STOP -> stopPipeline()
            ACTION_PAUSE -> pausePipeline()
            ACTION_RESUME -> resumePipeline()
        }
        return START_STICKY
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

                // Active translator (LlamaCppTranslator with Hy-MT2)
                val activeTranslator: TextTranslator = translator

                // Initialize TTS
                val ttsLocale = Locale.forLanguageTag(settings.targetLanguage)
                val initialVoice = settings.ttsVoiceFor(settings.targetLanguage)
                ttsEngine.initialize(ttsLocale) {
                    ttsEngine.setVoiceByName(initialVoice, ttsLocale)
                }
                ttsEngine.setSpeechRate(settings.ttsSpeed)
                ttsEngine.setPitch(settings.ttsPitch)
                ttsEngine.setVolume(settings.ttsVolume)
                ttsEngine.setVoiceByName(initialVoice, ttsLocale)
                ttsEngine.setDuckingEnabled(settings.duckAudio)

                uiState.setRunning(true)
                uiState.setError(null)

                // Android SpeechRecognizer owns the microphone. Do not start a
                // second AudioRecord here; doing so prevents platform recognition
                // callbacks from receiving audio. The Flow is unused by the
                // Android adapter and remains only for interface compatibility.
                audioCaptureManager.diagnostics = null

                // ML Kit closes its engine for non-recoverable issues (for
                // example, a missing offline language pack). Do not leave the
                // foreground service appearing to listen after that happens.
                launch {
                    speechRecognizer.fatalErrors.collect { message ->
                        Log.e(TAG, "Fatal speech recognition error: $message")
                        uiState.setError(message)
                        stopPipeline()
                    }
                }
                speechRecognizer.startRecognition(emptyFlow())
                resetInactivityTimer()

                // Collect partial results -> UI
                launch {
                    speechRecognizer.partialText.collect { text ->
                        uiState.updatePartial(text)
                        if (text.isNotBlank()) {
                            resetInactivityTimer()
                        }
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
                                resetInactivityTimer()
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

                        val tgtLocale = Locale.forLanguageTag(tgtLang)
                        val voiceForTgt = currentSettings.ttsVoiceFor(tgtLang)

                        val ttsEmitter = if (currentSettings.autoSpeak) {
                            ca.rivulet.triptranslate.tts.StreamingTtsEmitter { chunk ->
                                ttsEngine.speak(chunk, locale = tgtLocale, voiceName = voiceForTgt)
                            }
                        } else null

                        val result = activeTranslator.translate(
                            text = segment,
                            from = srcLang,
                            to = tgtLang,
                            previousTranslation = contextSegment,
                            onToken = { streamedText ->
                                uiState.updateSegmentTranslation(segment, streamedText)
                                ttsEmitter?.onStreamedText(streamedText)
                            }
                        )
                        result.onSuccess { translated ->
                            Log.i(TAG, "Translation result outputChars=${translated.length} durationMs=${SystemClock.elapsedRealtime() - startedAt}")
                            lastTranslatedSegment = translated
                            uiState.updateTranslated(translated)
                            uiState.completeSegment(segment, translated)
                            translationHistoryRepository.save(segment, translated, srcLang, tgtLang)
                            ttsEmitter?.onComplete(translated)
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

    private fun resetInactivityTimer() {
        inactivityJob?.cancel()
        inactivityJob = serviceScope.launch {
            delay(INACTIVITY_TIMEOUT_MS)
            if (!isPaused && uiState.isRunning.value) {
                Log.i(TAG, "Inactivity timeout reached (10 min of silence), auto-pausing translation pipeline")
                pausePipeline()
                uiState.setError("Translation paused automatically after 10 minutes of silence")
            }
        }
    }

    private fun stopPipeline() {
        // Finish translations that were already recognized. Cancelling this
        // job here used to discard the active request and queued segments.
        inactivityJob?.cancel()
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
        inactivityJob?.cancel()
        uiState.setPaused(true)
        ttsEngine.stop()
        updateNotification(paused = true)
    }

    private fun resumePipeline() {
        isPaused = false
        uiState.setPaused(false)
        resetInactivityTimer()
        updateNotification(paused = false)
    }

    private fun startForegroundNotification() {
        val notification = buildNotification(paused = false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val serviceType = when (currentAudioSource) {
                AudioCaptureManager.Source.MICROPHONE ->
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                AudioCaptureManager.Source.SYSTEM_AUDIO ->
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
            startForeground(NOTIFICATION_ID, notification, serviceType)
        } else {
            // API 29: FOREGROUND_SERVICE_TYPE_MICROPHONE not available
            if (currentAudioSource == AudioCaptureManager.Source.SYSTEM_AUDIO) {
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

        return NotificationCompat.Builder(this, TripTranslateApp.CHANNEL_ID)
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
