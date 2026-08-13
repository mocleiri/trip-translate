package ca.rivulet.triptranslate.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ca.rivulet.triptranslate.asr.SpeechRecognizer
import ca.rivulet.triptranslate.audio.AudioCaptureManager
import ca.rivulet.triptranslate.data.AppSettings
import ca.rivulet.triptranslate.data.ModelStatus
import ca.rivulet.triptranslate.data.SettingsRepository
import ca.rivulet.triptranslate.data.TranslationUiState
import ca.rivulet.triptranslate.data.bookmarks.TranslationBookmark
import ca.rivulet.triptranslate.data.bookmarks.TranslationBookmarkRepository
import ca.rivulet.triptranslate.data.history.TranslationHistoryEntry
import ca.rivulet.triptranslate.data.history.TranslationHistoryRepository
import ca.rivulet.triptranslate.ocr.OcrTextRecognizer
import ca.rivulet.triptranslate.service.TranslationService
import ca.rivulet.triptranslate.translation.HyMt2ModelManager
import ca.rivulet.triptranslate.translation.LlamaCppEngine
import ca.rivulet.triptranslate.translation.ModelProfile
import ca.rivulet.triptranslate.translation.TextTranslator
import ca.rivulet.triptranslate.tts.TtsEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject

/**
 * Main ViewModel that also performs eager pre-initialization of ASR and TTS
 * so that pressing "Record" starts capturing audio immediately without
 * waiting for model loading or TTS engine init.
 */
@HiltViewModel
class MainViewModel @Inject constructor(
    private val application: Application,
    private val translationUiState: TranslationUiState,
    private val settingsRepository: SettingsRepository,
    private val hyMt2ModelManager: HyMt2ModelManager,
    private val speechRecognizer: SpeechRecognizer,
    private val ttsEngine: TtsEngine,
    private val llamaCppEngine: LlamaCppEngine,
    private val translationHistoryRepository: TranslationHistoryRepository,
    private val bookmarkRepository: TranslationBookmarkRepository,
    private val ocrTextRecognizer: OcrTextRecognizer,
    private val translator: TextTranslator,
) : AndroidViewModel(application) {

    data class ImageOcrCandidate(val id: Int, val text: String, val bounds: Rect, val selected: Boolean)
    data class ImageOcrReview(
        val bitmap: Bitmap,
        val candidates: List<ImageOcrCandidate>,
        val languageFilterOnly: Boolean = false,
        val sourceLanguage: String = "zh",
        val targetLanguage: String = "en",
    ) {
        val chineseOnly: Boolean get() = languageFilterOnly
    }
    data class PdfPagePreview(
        val bitmap: Bitmap,
        val pageIndex: Int,
        val pageCount: Int,
    )

    companion object {
        private const val TAG = "MainViewModel"
        /** Safety timeout: auto-clear isStarting if pipeline never reaches running state. */
        private const val STARTING_TIMEOUT_MS = 30_000L
    }

    val isStarting: StateFlow<Boolean> = translationUiState.isStarting
    val isRunning: StateFlow<Boolean> = translationUiState.isRunning
    val isPaused: StateFlow<Boolean> = translationUiState.isPaused
    val isProcessingImage: StateFlow<Boolean> = translationUiState.isProcessingImage
    private val _imageOcrReview = MutableStateFlow<ImageOcrReview?>(null)
    val imageOcrReview: StateFlow<ImageOcrReview?> = _imageOcrReview.asStateFlow()
    private val _pdfPagePreview = MutableStateFlow<PdfPagePreview?>(null)
    val pdfPagePreview: StateFlow<PdfPagePreview?> = _pdfPagePreview.asStateFlow()
    private val _isRenderingPdf = MutableStateFlow(false)
    val isRenderingPdf: StateFlow<Boolean> = _isRenderingPdf.asStateFlow()
    private var pdfFileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private var imageTranslationJob: Job? = null
    val partialText: StateFlow<String> = translationUiState.partialText
    val originalText: StateFlow<String> = translationUiState.originalText
    val translatedText: StateFlow<String> = translationUiState.translatedText
    val segments = translationUiState.segments

    private val _historySearchQuery = MutableStateFlow("")
    val historySearchQuery: StateFlow<String> = _historySearchQuery.asStateFlow()

    private val _playingHistoryEntryId = MutableStateFlow<Long?>(null)
    val playingHistoryEntryId: StateFlow<Long?> = _playingHistoryEntryId.asStateFlow()
    private var historyPlaybackJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val translationHistory: StateFlow<List<TranslationHistoryEntry>> = _historySearchQuery
        .flatMapLatest { query: String ->
            if (query.isBlank()) {
                translationHistoryRepository.entries
            } else {
                translationHistoryRepository.search(query.trim())
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val bookmarks: StateFlow<List<TranslationBookmark>> = bookmarkRepository.bookmarks
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val error: StateFlow<String?> = translationUiState.error
    val modelStatus: StateFlow<ModelStatus> = combine(
        hyMt2ModelManager.status,
        settingsRepository.settings,
    ) { status, currentSettings ->
        val profile = when (currentSettings.modelProfile.uppercase()) {
            "STANDARD" -> ModelProfile.STANDARD
            "COMPACT" -> ModelProfile.COMPACT
            else -> HyMt2ModelManager.detectOptimalProfile(application)
        }
        when (status) {
            HyMt2ModelManager.DownloadStatus.NotDownloaded -> ModelStatus.NotDownloaded(profile)
            is HyMt2ModelManager.DownloadStatus.Downloading -> ModelStatus.Downloading(
                progress = if (status.total > 0) status.downloaded.toFloat() / status.total else 0f,
                currentFile = status.profile.fileName,
                profile = status.profile,
            )
            HyMt2ModelManager.DownloadStatus.Ready -> ModelStatus.Ready
            is HyMt2ModelManager.DownloadStatus.Error -> ModelStatus.Error(status.message)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ModelStatus.NotDownloaded())

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _isTranslationModelLoading = MutableStateFlow(false)
    val isTranslationModelLoading: StateFlow<Boolean> = _isTranslationModelLoading.asStateFlow()
    private val _isTranslationModelLoadedInternal = MutableStateFlow(llamaCppEngine.isLoaded)
    val isTranslationModelLoaded: StateFlow<Boolean> = combine(
        settingsRepository.settings,
        _isTranslationModelLoadedInternal
    ) { currentSettings, isLoaded ->
        val profile = when (currentSettings.modelProfile.uppercase()) {
            "STANDARD" -> ModelProfile.STANDARD
            "COMPACT" -> ModelProfile.COMPACT
            else -> HyMt2ModelManager.detectOptimalProfile(application)
        }
        if (profile.isMlKit) true else isLoaded
    }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    init {
        preloadPipelineComponents()
        observeSettingsForImageOcr()
    }

    private fun observeSettingsForImageOcr() {
        viewModelScope.launch {
            settingsRepository.settings
                .map { it.sourceLanguage to it.targetLanguage }
                .distinctUntilChanged()
                .collect { (srcLang, tgtLang) ->
                    val review = _imageOcrReview.value
                    if (review != null && (review.sourceLanguage != srcLang || review.targetLanguage != tgtLang)) {
                        reprocessCurrentImage(srcLang, tgtLang)
                    }
                }
        }
    }

    /**
     * Eagerly download ALL models (ASR + punctuation), load them into the
     * recognizer, and initialize the TTS engine -- all in the background.
     * The record button (FAB) only appears when status reaches ModelStatus.Ready,
     * which happens AFTER every step completes.
     *
     * Punctuation model is downloaded in PARALLEL with the ASR model to save time.
     */
    private fun preloadPipelineComponents() {
        viewModelScope.launch {
            val currentSettings = settingsRepository.settings.first()
            val srcLang = currentSettings.sourceLanguage

            if (!speechRecognizer.isReady.value || speechRecognizer.currentLanguage.value != srcLang) {
                try {
                    if (speechRecognizer.isReady.value) {
                        speechRecognizer.release()
                    }
                    speechRecognizer.initialize("", srcLang)
                } catch (e: Exception) {
                    Log.e(TAG, "Android speech recognition unavailable", e)
                }
            }

            val tgtLang = currentSettings.targetLanguage
            val ttsLocale = Locale.forLanguageTag(tgtLang)
            val initialVoice = currentSettings.ttsVoiceFor(tgtLang)
            if (!ttsEngine.isInitialized.value) {
                Log.i(TAG, "Pre-initializing TTS for locale: $ttsLocale")
                ttsEngine.initialize(ttsLocale) {
                    ttsEngine.setVoiceByName(initialVoice, ttsLocale)
                }
            } else {
                ttsEngine.setVoiceByName(initialVoice, ttsLocale)
            }

            // Compact ML Kit language packs are small enough for automatic setup.
            // The 1.15 GB Hy-MT2 model must remain an explicit user download.
            if (hyMt2ModelManager.getActiveProfile().isMlKit) {
                try {
                    hyMt2ModelManager.downloadIfNeeded()
                } catch (e: Exception) {
                    Log.e(TAG, "ML Kit language-pack download failed", e)
                }
            }
        }
    }

    fun downloadModel() {
        viewModelScope.launch {
            hyMt2ModelManager.downloadIfNeeded()
        }
    }

    fun loadTranslationModel() {
        if (_isTranslationModelLoading.value) return
        if (llamaCppEngine.isLoaded) {
            _isTranslationModelLoadedInternal.value = true
            return
        }
        viewModelScope.launch {
            _isTranslationModelLoading.value = true
            try {
                withContext(Dispatchers.IO) {
                    if (!llamaCppEngine.isLoaded) {
                        llamaCppEngine.load(hyMt2ModelManager.downloadIfNeeded())
                    }
                }
                _isTranslationModelLoadedInternal.value = true
            } catch (error: Exception) {
                Log.e(TAG, "Hy-MT2 model load failed", error)
                translationUiState.setError("Translation model load failed: ${error.message}")
            } finally {
                _isTranslationModelLoading.value = false
            }
        }
    }

    fun startTranslation() {
        translationUiState.setStarting(true)
        launchStartingTimeout()
        val intent = Intent(application, TranslationService::class.java).apply {
            action = TranslationService.ACTION_START
            putExtra(
                TranslationService.EXTRA_AUDIO_SOURCE,
                settings.value.audioSource.name
            )
        }
        application.startForegroundService(intent)
    }

    fun startTranslationWithProjection(resultCode: Int, data: Intent) {
        translationUiState.setStarting(true)
        launchStartingTimeout()
        val intent = Intent(application, TranslationService::class.java).apply {
            action = TranslationService.ACTION_START
            putExtra(TranslationService.EXTRA_AUDIO_SOURCE, AudioCaptureManager.Source.SYSTEM_AUDIO.name)
            putExtra(TranslationService.EXTRA_PROJECTION_RESULT_CODE, resultCode)
            putExtra(TranslationService.EXTRA_PROJECTION_DATA, data)
        }
        application.startForegroundService(intent)
    }

    /** Extracts candidate text from a user-selected or camera-captured image for review. */
    fun processImage(uri: Uri) {
        if (translationUiState.isRunning.value || translationUiState.isProcessingImage.value) return
        imageTranslationJob?.cancel()
        _imageOcrReview.value?.bitmap?.takeIf { !it.isRecycled }?.recycle()
        _imageOcrReview.value = null
        translationUiState.setProcessingImage(true)
        viewModelScope.launch {
            var bitmap: Bitmap? = null
            try {
                val currentSettings = settingsRepository.settings.first()
                val loadedBitmap = withContext(Dispatchers.IO) { decodeImage(uri) }
                bitmap = loadedBitmap
                val srcLang = currentSettings.sourceLanguage
                val tgtLang = currentSettings.targetLanguage
                val candidates = withContext(Dispatchers.Default) {
                    ocrTextRecognizer.recognize(loadedBitmap, srcLang)
                        .mapIndexedNotNull { index, block ->
                            val bounds = block.bounds ?: return@mapIndexedNotNull null
                            val text = block.text.trim()
                            if (text.isBlank()) return@mapIndexedNotNull null
                            ImageOcrCandidate(
                                id = index,
                                text = text,
                                bounds = bounds,
                                selected = isTextInLanguage(text, srcLang),
                            )
                        }
                }
                if (candidates.isEmpty()) {
                    translationUiState.setError("No text found in this image")
                    return@launch
                }
                bitmap = null // The review owns this bitmap until it is dismissed or replaced.
                _imageOcrReview.value = ImageOcrReview(
                    bitmap = loadedBitmap,
                    candidates = candidates,
                    languageFilterOnly = false,
                    sourceLanguage = srcLang,
                    targetLanguage = tgtLang,
                )
            } catch (error: Exception) {
                Log.e(TAG, "Image OCR failed", error)
                translationUiState.setError("Image OCR failed: ${error.message}")
            } finally {
                bitmap?.recycle()
                translationUiState.setProcessingImage(false)
            }
        }
    }

    /** Opens a PDF selected through ACTION_OPEN_DOCUMENT and renders its first page. */
    fun openPdf(uri: Uri) {
        if (_isRenderingPdf.value || translationUiState.isProcessingImage.value) return
        viewModelScope.launch {
            _isRenderingPdf.value = true
            try {
                withContext(Dispatchers.IO) {
                    closePdf()
                    val descriptor = application.contentResolver.openFileDescriptor(uri, "r")
                        ?: error("Unable to open this PDF")
                    val renderer = PdfRenderer(descriptor)
                    if (renderer.pageCount == 0) {
                        renderer.close()
                        descriptor.close()
                        error("This PDF has no pages")
                    }
                    pdfFileDescriptor = descriptor
                    pdfRenderer = renderer
                    renderPdfPageInternal(0)
                }
            } catch (error: Exception) {
                Log.e(TAG, "PDF open failed", error)
                translationUiState.setError("PDF open failed: ${error.message}")
            } finally {
                _isRenderingPdf.value = false
            }
        }
    }

    fun showPdfPage(pageIndex: Int) {
        if (_isRenderingPdf.value) return
        viewModelScope.launch {
            _isRenderingPdf.value = true
            try {
                withContext(Dispatchers.IO) { renderPdfPageInternal(pageIndex) }
            } catch (error: Exception) {
                Log.e(TAG, "PDF render failed", error)
                translationUiState.setError("PDF page render failed: ${error.message}")
            } finally {
                _isRenderingPdf.value = false
            }
        }
    }

    /** Copies the displayed PDF page into the established image OCR review flow. */
    fun processCurrentPdfPage() {
        val page = _pdfPagePreview.value ?: return
        val copy = page.bitmap.copy(Bitmap.Config.ARGB_8888, false)
        if (copy == null) {
            translationUiState.setError("Unable to prepare this PDF page for OCR")
            return
        }
        processBitmap(copy)
    }

    fun closePdf() {
        // Do not recycle here: Compose may still be drawing the previous page for a frame.
        // The bitmap becomes collectible after the state reference is cleared.
        _pdfPagePreview.value = null
        pdfRenderer?.close()
        pdfRenderer = null
        pdfFileDescriptor?.close()
        pdfFileDescriptor = null
    }

    private fun renderPdfPageInternal(pageIndex: Int) {
        val renderer = pdfRenderer ?: error("No PDF is open")
        val safePageIndex = pageIndex.coerceIn(0, renderer.pageCount - 1)
        val page = renderer.openPage(safePageIndex)
        val bitmap = try {
            // 2x improves small CJK glyph recognition without retaining an entire PDF in memory.
            Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888).also {
                page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
        } finally {
            page.close()
        }
        _pdfPagePreview.value = PdfPagePreview(bitmap, safePageIndex, renderer.pageCount)
        // Compose can retain the preceding bitmap while producing its next frame. Let GC
        // reclaim it instead of recycling it while Canvas may still reference it.
    }

    private fun processBitmap(loadedBitmap: Bitmap) {
        if (translationUiState.isRunning.value || translationUiState.isProcessingImage.value) {
            loadedBitmap.recycle()
            return
        }
        imageTranslationJob?.cancel()
        _imageOcrReview.value?.bitmap?.takeIf { !it.isRecycled }?.recycle()
        _imageOcrReview.value = null
        translationUiState.setProcessingImage(true)
        viewModelScope.launch {
            var bitmap: Bitmap? = loadedBitmap
            try {
                val currentSettings = settingsRepository.settings.first()
                val srcLang = currentSettings.sourceLanguage
                val tgtLang = currentSettings.targetLanguage
                val candidates = withContext(Dispatchers.Default) {
                    ocrTextRecognizer.recognize(loadedBitmap, srcLang)
                        .mapIndexedNotNull { index, block ->
                            val bounds = block.bounds ?: return@mapIndexedNotNull null
                            val text = block.text.trim()
                            if (text.isBlank()) return@mapIndexedNotNull null
                            ImageOcrCandidate(index, text, bounds, isTextInLanguage(text, srcLang))
                        }
                }
                if (candidates.isEmpty()) {
                    translationUiState.setError("No text found on this page")
                    return@launch
                }
                bitmap = null
                _imageOcrReview.value = ImageOcrReview(
                    bitmap = loadedBitmap,
                    candidates = candidates,
                    sourceLanguage = srcLang,
                    targetLanguage = tgtLang,
                )
            } catch (error: Exception) {
                Log.e(TAG, "Image OCR failed", error)
                translationUiState.setError("Image OCR failed: ${error.message}")
            } finally {
                bitmap?.takeIf { !it.isRecycled }?.recycle()
                translationUiState.setProcessingImage(false)
            }
        }
    }

    /** Re-evaluates OCR candidates on the currently reviewed image when source language changes. */
    fun reprocessCurrentImage(sourceLanguage: String? = null, targetLanguage: String? = null) {
        val review = _imageOcrReview.value ?: return
        val bitmap = review.bitmap
        if (bitmap.isRecycled) return

        viewModelScope.launch {
            try {
                val currentSettings = settingsRepository.settings.first()
                val srcLang = sourceLanguage ?: currentSettings.sourceLanguage
                val tgtLang = targetLanguage ?: if (srcLang == currentSettings.sourceLanguage) currentSettings.targetLanguage else currentSettings.sourceLanguage

                val candidates = withContext(Dispatchers.Default) {
                    ocrTextRecognizer.recognize(bitmap, srcLang)
                        .mapIndexedNotNull { index, block ->
                            val bounds = block.bounds ?: return@mapIndexedNotNull null
                            val text = block.text.trim()
                            if (text.isBlank()) return@mapIndexedNotNull null
                            ImageOcrCandidate(
                                id = index,
                                text = text,
                                bounds = bounds,
                                selected = isTextInLanguage(text, srcLang),
                            )
                        }
                }
                _imageOcrReview.value = ImageOcrReview(
                    bitmap = bitmap,
                    candidates = candidates,
                    languageFilterOnly = review.languageFilterOnly,
                    sourceLanguage = srcLang,
                    targetLanguage = tgtLang,
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to reprocess image OCR for language $sourceLanguage", e)
            }
        }
    }

    fun toggleImageCandidate(id: Int) {
        _imageOcrReview.value = _imageOcrReview.value?.let { review ->
            review.copy(candidates = review.candidates.map { candidate ->
                if (candidate.id == id) candidate.copy(selected = !candidate.selected) else candidate
            })
        }
    }

    /** Changes candidate selection without replacing or reprocessing the reviewed image. */
    fun setAllImageCandidates(selected: Boolean) {
        _imageOcrReview.value = _imageOcrReview.value?.let { review ->
            review.copy(candidates = review.candidates.map { candidate ->
                if (selected && review.languageFilterOnly) {
                    candidate.copy(selected = isTextInLanguage(candidate.text, review.sourceLanguage))
                } else {
                    candidate.copy(selected = selected)
                }
            })
        }
    }

    fun toggleChineseOnly() {
        toggleLanguageFilterOnly()
    }

    fun toggleLanguageFilterOnly() {
        _imageOcrReview.value = _imageOcrReview.value?.let { review ->
            val newFilterOnly = !review.languageFilterOnly
            review.copy(
                languageFilterOnly = newFilterOnly,
                candidates = review.candidates.map { candidate ->
                    if (newFilterOnly) {
                        candidate.copy(selected = candidate.selected && isTextInLanguage(candidate.text, review.sourceLanguage))
                    } else {
                        candidate
                    }
                }
            )
        }
    }

    fun selectCandidatesInBounds(roiBounds: Rect) {
        _imageOcrReview.value = _imageOcrReview.value?.let { review ->
            review.copy(
                candidates = review.candidates.map { candidate ->
                    val intersects = Rect.intersects(candidate.bounds, roiBounds)
                    if (intersects) {
                        if (review.languageFilterOnly) candidate.copy(selected = isTextInLanguage(candidate.text, review.sourceLanguage))
                        else candidate.copy(selected = true)
                    } else {
                        candidate.copy(selected = false)
                    }
                }
            )
        }
    }

    fun translateSelectedImageText() {
        val review = _imageOcrReview.value ?: return
        val selectedRaw = review.candidates.filter { it.selected }.map { it.text }
        val srcLang = review.sourceLanguage
        val tgtLang = review.targetLanguage
        val selectedLines = if (review.languageFilterOnly) {
            if (srcLang.startsWith("zh", ignoreCase = true)) {
                selectedRaw.map { it.extractChineseCharacters() }.filter { it.isNotBlank() }
            } else {
                selectedRaw.filter { isTextInLanguage(it, srcLang) }
            }
        } else {
            selectedRaw
        }
        if (selectedLines.isEmpty() || translationUiState.isProcessingImage.value) {
            if (selectedLines.isEmpty()) translationUiState.setError("Select at least one text line")
            return
        }

        // Dismiss photo review panel immediately so user returns to the stream view
        dismissImageReview()

        // Consolidate all selected lines into a single combined text block
        val consolidatedText = selectedLines.joinToString("\n").trim()

        translationUiState.setProcessingImage(true)
        imageTranslationJob = viewModelScope.launch {
            try {
                translationUiState.updateOriginal(consolidatedText)
                translator.translate(
                    text = consolidatedText,
                    from = srcLang,
                    to = tgtLang,
                    onToken = { partial -> translationUiState.updateSegmentTranslation(consolidatedText, partial) },
                ).onSuccess { translated ->
                    translationUiState.updateTranslated(translated)
                    translationUiState.completeSegment(consolidatedText, translated)
                    translationHistoryRepository.save(
                        consolidatedText, translated, srcLang, tgtLang,
                    )
                    val currentSettings = settingsRepository.settings.first()
                    if (currentSettings.autoSpeak) {
                        val tgtLocale = Locale.forLanguageTag(tgtLang)
                        val voice = currentSettings.ttsVoiceFor(tgtLang)
                        ttsEngine.speak(translated, locale = tgtLocale, voiceName = voice)
                    }
                }.onFailure { error ->
                    Log.e(TAG, "Image translation failed", error)
                    translationUiState.setError("Translation failed: ${error.message}")
                }
            } catch (error: Exception) {
                Log.e(TAG, "Image translation failed", error)
                translationUiState.setError("Image translation failed: ${error.message}")
            } finally {
                translationUiState.setProcessingImage(false)
            }
        }
    }

    fun stopImageTranslation() {
        imageTranslationJob?.cancel()
        translationUiState.setProcessingImage(false)
    }

    fun dismissImageReview() {
        _imageOcrReview.value?.bitmap?.takeIf { !it.isRecycled }?.recycle()
        _imageOcrReview.value = null
    }

    private fun decodeImage(uri: Uri): Bitmap {
        val source = ImageDecoder.createSource(application.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val largestSide = maxOf(info.size.width, info.size.height)
            if (largestSide > 2_048) {
                val scale = 2_048f / largestSide
                decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }

    private fun isTextInLanguage(text: String, language: String): Boolean {
        return if (language.startsWith("zh", ignoreCase = true)) {
            text.containsChinese()
        } else {
            text.any { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' } && !text.containsChinese()
        }
    }

    private fun String.containsChinese(): Boolean = any { it.code in 0x3400..0x9FFF || it.code in 0xF900..0xFAFF }

    private fun String.extractChineseCharacters(): String {
        return filter { char ->
            char.code in 0x3400..0x9FFF ||
            char.code in 0xF900..0xFAFF ||
            char in "，。！？；：“”‘’（）《》、\n "
        }.trim()
    }

    /**
     * Safety net: if the pipeline never reaches running state within the timeout,
     * clear isStarting to unblock the FAB.
     */
    private fun launchStartingTimeout() {
        viewModelScope.launch {
            delay(STARTING_TIMEOUT_MS)
            if (translationUiState.isStarting.value) {
                Log.w(TAG, "Starting timeout reached, clearing isStarting")
                translationUiState.setStarting(false)
            }
        }
    }

    fun stopTranslation() {
        val intent = Intent(application, TranslationService::class.java).apply {
            action = TranslationService.ACTION_STOP
        }
        application.startService(intent)
    }

    fun pauseTranslation() {
        val intent = Intent(application, TranslationService::class.java).apply {
            action = TranslationService.ACTION_PAUSE
        }
        application.startService(intent)
    }

    fun resumeTranslation() {
        val intent = Intent(application, TranslationService::class.java).apply {
            action = TranslationService.ACTION_RESUME
        }
        application.startService(intent)
    }

    /** Replays a saved translation in the language it was originally translated into. */
    fun speakHistory(entry: TranslationHistoryEntry) {
        if (_playingHistoryEntryId.value == entry.id) {
            ttsEngine.stop()
            historyPlaybackJob?.cancel()
            historyPlaybackJob = null
            _playingHistoryEntryId.value = null
            return
        }

        // Replay always starts from the beginning, rather than appending to a
        // prior message or resuming its queued sentences.
        ttsEngine.stop()
        historyPlaybackJob?.cancel()
        _playingHistoryEntryId.value = entry.id
        historyPlaybackJob = viewModelScope.launch {
            ttsEngine.isSpeaking.filter { it }.first()
            ttsEngine.isSpeaking.filter { !it }.first()
            if (_playingHistoryEntryId.value == entry.id) {
                _playingHistoryEntryId.value = null
            }
        }

        val current = settings.value
        val targetLocale = Locale.forLanguageTag(entry.targetLanguage)
        val voice = current.ttsVoiceFor(entry.targetLanguage)
        ttsEngine.initialize(targetLocale) {
            ttsEngine.setSpeechRate(current.ttsSpeed)
            ttsEngine.setPitch(current.ttsPitch)
            ttsEngine.setVolume(current.ttsVolume)
            ttsEngine.setVoiceByName(voice, targetLocale)
            ttsEngine.speak(entry.translatedText, locale = targetLocale, voiceName = voice)
        }
    }

    fun updateHistorySearchQuery(query: String) {
        _historySearchQuery.value = query
    }

    /** Translates text typed by the user using the current language direction. */
    fun translateTypedText(text: String, fromLanguage: String? = null, toLanguage: String? = null) {
        if (text.isBlank() || translationUiState.isProcessingImage.value) return
        viewModelScope.launch {
            val current = settingsRepository.settings.first()
            val from = fromLanguage ?: current.sourceLanguage
            val to = toLanguage ?: current.targetLanguage
            translationUiState.setProcessingImage(true)
            try {
                translationUiState.updateOriginal(text.trim())
                translator.translate(text.trim(), from, to, onToken = { partial ->
                    translationUiState.updateSegmentTranslation(text.trim(), partial)
                }).onSuccess { translated ->
                    translationUiState.updateTranslated(translated)
                    translationUiState.completeSegment(text.trim(), translated)
                    translationHistoryRepository.save(text.trim(), translated, from, to)
                    if (current.autoSpeak && translated.isNotBlank()) {
                        val tgtLocale = if (to.startsWith("ru", ignoreCase = true)) {
                            Locale.forLanguageTag("ru-RU")
                        } else if (to.startsWith("zh", ignoreCase = true)) {
                            Locale.forLanguageTag("zh-CN")
                        } else {
                            Locale.US
                        }
                        ttsEngine.speak(translated, tgtLocale, current.ttsVoiceFor(to))
                    }
                }.onFailure { error -> translationUiState.setError("Translation failed: ${error.message}") }
            } finally {
                translationUiState.setProcessingImage(false)
            }
        }
    }

    fun deleteHistoryEntry(entry: TranslationHistoryEntry) {
        viewModelScope.launch {
            translationHistoryRepository.markDeleted(entry.id)
        }
    }

    fun bookmarkHistoryEntry(entry: TranslationHistoryEntry, name: String, parentId: Long?) {
        val resolvedName = name.ifBlank { entry.translatedText.ifBlank { entry.sourceText } }
        viewModelScope.launch {
            bookmarkRepository.addTranslation(
                resolvedName.trim(),
                parentId,
                entry.sourceText,
                entry.translatedText,
                entry.sourceLanguage,
                entry.targetLanguage,
            )
        }
    }

    fun createCustomPhrase(
        name: String,
        sourceText: String,
        translatedText: String,
        parentId: Long?,
        sourceLanguage: String? = null,
        targetLanguage: String? = null,
    ) {
        if (translatedText.isBlank() && sourceText.isBlank()) return
        viewModelScope.launch {
            val currentSettings = settingsRepository.settings.first()
            val src = sourceLanguage ?: currentSettings.sourceLanguage
            val tgt = targetLanguage ?: currentSettings.targetLanguage
            val bookmarkName = name.ifBlank { translatedText.ifBlank { sourceText } }
            bookmarkRepository.addTranslation(
                bookmarkName.trim(),
                parentId,
                sourceText.trim(),
                translatedText.trim(),
                src,
                tgt,
            )
        }
    }

    fun speakBookmark(bookmark: TranslationBookmark) {
        if (bookmark.translatedText.isBlank()) return
        viewModelScope.launch {
            val currentSettings = settingsRepository.settings.first()
            val tgtLang = bookmark.targetLanguage.ifBlank { currentSettings.targetLanguage }
            val tgtLocale = Locale.forLanguageTag(tgtLang)
            val voice = currentSettings.ttsVoiceFor(tgtLang)
            ttsEngine.speak(bookmark.translatedText, locale = tgtLocale, voiceName = voice)
        }
    }

    fun createBookmarkFolder(name: String, parentId: Long?) {
        if (name.isBlank()) return
        viewModelScope.launch { bookmarkRepository.addFolder(name.trim(), parentId) }
    }

    fun renameBookmark(id: Long, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch { bookmarkRepository.rename(id, newName.trim()) }
    }

    private val _pendingLocationImport = MutableStateFlow<AmapLocationImport?>(null)
    val pendingLocationImport: StateFlow<AmapLocationImport?> = _pendingLocationImport.asStateFlow()

    fun handleIncomingSharedText(rawText: String) {
        if (rawText.isBlank()) return
        val parsed = parseAmapSharedText(rawText)
        val fullIncoming = listOf(parsed.placeName, parsed.address).filter { it.isNotBlank() }.joinToString(", ")
        val isIncomingChinese = fullIncoming.any { it in '\u4e00'..'\u9fa5' }

        val initialImport = parsed.copy(
            chineseLocation = if (isIncomingChinese) fullIncoming else "",
            englishTranslation = if (!isIncomingChinese) fullIncoming else "",
            isTranslating = true
        )
        _pendingLocationImport.value = initialImport

        viewModelScope.launch {
            val srcLang = if (isIncomingChinese) "zh" else "en"
            val tgtLang = if (isIncomingChinese) "en" else "zh"

            val translationResult = translator.translate(fullIncoming, srcLang, tgtLang)
                .getOrNull()?.trim() ?: ""

            if (isIncomingChinese) {
                _pendingLocationImport.value = _pendingLocationImport.value?.copy(
                    chineseLocation = fullIncoming,
                    englishTranslation = translationResult,
                    isTranslating = false
                )
            } else {
                _pendingLocationImport.value = _pendingLocationImport.value?.copy(
                    chineseLocation = translationResult,
                    englishTranslation = fullIncoming,
                    isTranslating = false
                )
            }
        }
    }

    fun confirmLocationImport(
        title: String,
        chineseLocation: String,
        englishTranslation: String,
        folderId: Long?,
        folderName: String = "Amap Places",
        url: String = ""
    ) {
        viewModelScope.launch {
            var targetParentId = folderId
            if (targetParentId == null && folderName.isNotBlank()) {
                val currentBookmarks = bookmarkRepository.bookmarks.first()
                val existingFolder = currentBookmarks.firstOrNull { it.isFolder && it.name.equals(folderName, ignoreCase = true) }
                targetParentId = existingFolder?.id ?: bookmarkRepository.addFolder(folderName, null)
            }

            val resolvedName = title.ifBlank {
                englishTranslation.ifBlank { chineseLocation }
            }
            // In the Phrasebook, translatedText is the target local language (Chinese) to show to locals and speak with TTS,
            // and sourceText is the English meaning for the traveler.
            bookmarkRepository.addTranslation(
                name = resolvedName.trim(),
                parentId = targetParentId,
                source = englishTranslation.trim(),
                translated = chineseLocation.trim(),
                sourceLanguage = "en",
                targetLanguage = "zh",
                url = url.trim(),
            )
            _pendingLocationImport.value = null
        }
    }

    fun dismissLocationImport() {
        _pendingLocationImport.value = null
    }

    private fun parseAmapSharedText(raw: String): AmapLocationImport {
        var text = raw.trim()
        text = text.replace(Regex("^【高德地图】(我分享了一个地点：|我分享了一个位置：|我分享了一个路线：)?"), "")

        val urlRegex = Regex("https?://[\\w\\.-]+(?:/[\\w\\.-]*)*(?:\\?[\\w\\.&=-]*)?")
        val urlMatch = urlRegex.find(text)
        val url = urlMatch?.value ?: ""
        val textWithoutUrl = text.replace(urlRegex, "").trim()

        var placeName = textWithoutUrl
        var address = ""
        if (textWithoutUrl.contains("地址：") || textWithoutUrl.contains("地址:")) {
            val parts = textWithoutUrl.split(Regex("地址[：:]"), limit = 2)
            placeName = parts[0].trim().removeSuffix(",").removeSuffix("，")
            address = parts.getOrNull(1)?.trim() ?: ""
        } else if (textWithoutUrl.contains("\n")) {
            val lines = textWithoutUrl.lines().map { it.trim() }.filter { it.isNotBlank() }
            placeName = lines.firstOrNull() ?: textWithoutUrl
            address = lines.drop(1).joinToString(", ")
        }

        return AmapLocationImport(
            rawText = raw,
            placeName = placeName.ifBlank { "Shared Location" },
            address = address,
            url = url
        )
    }

    fun updateBookmark(bookmark: TranslationBookmark) = viewModelScope.launch { bookmarkRepository.update(bookmark) }
    fun deleteBookmark(id: Long) = viewModelScope.launch { bookmarkRepository.delete(id) }

    fun clearAllHistory() {
        viewModelScope.launch {
            translationHistoryRepository.clear()
        }
    }

    fun updateAudioSource(source: AudioCaptureManager.Source) {
        viewModelScope.launch {
            settingsRepository.updateAudioSource(source)
        }
    }

    fun toggleLanguageDirection() {
        viewModelScope.launch {
            val current = settings.value
            val newSource = current.targetLanguage
            val newTarget = current.sourceLanguage
            settingsRepository.updateSourceLanguage(newSource)
            settingsRepository.updateTargetLanguage(newTarget)
            reprocessCurrentImage(newSource, newTarget)
        }
    }

    fun setLanguageDirection(source: String, target: String) {
        viewModelScope.launch {
            settingsRepository.updateSourceLanguage(source)
            settingsRepository.updateTargetLanguage(target)
            reprocessCurrentImage(source, target)
        }
    }

    /** Speaks an arbitrary text string using TTS configured for the specified language. */
    fun speakText(text: String, languageTag: String) {
        if (text.isBlank()) return
        ttsEngine.stop()
        historyPlaybackJob?.cancel()
        _playingHistoryEntryId.value = null

        val current = settings.value
        val targetLocale = Locale.forLanguageTag(languageTag)
        val voice = current.ttsVoiceFor(languageTag)
        ttsEngine.initialize(targetLocale) {
            ttsEngine.setSpeechRate(current.ttsSpeed)
            ttsEngine.setPitch(current.ttsPitch)
            ttsEngine.setVolume(current.ttsVolume)
            ttsEngine.setVoiceByName(voice, targetLocale)
            ttsEngine.speak(text, locale = targetLocale, voiceName = voice)
        }
    }

    /**
     * Starts translation in the specified direction for Face-to-Face conversation mode.
     */
    fun startFaceToFaceTranslation(fromLanguage: String, toLanguage: String) {
        viewModelScope.launch {
            if (translationUiState.isRunning.value) {
                stopTranslation()
                delay(100)
            }
            if (settings.value.sourceLanguage != fromLanguage || settings.value.targetLanguage != toLanguage) {
                settingsRepository.updateSourceLanguage(fromLanguage)
                settingsRepository.updateTargetLanguage(toLanguage)
            }
            startTranslation()
        }
    }

    fun clearError() {
        translationUiState.setError(null)
    }
}

data class AmapLocationImport(
    val rawText: String,
    val placeName: String,
    val address: String,
    val url: String,
    val chineseLocation: String = "",
    val englishTranslation: String = "",
    val isTranslating: Boolean = false,
)
