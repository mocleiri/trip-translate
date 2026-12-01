package ca.rivulet.triptranslate.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.media.projection.MediaProjectionManager
import androidx.core.content.FileProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.rivulet.triptranslate.R
import ca.rivulet.triptranslate.audio.AudioCaptureManager
import ca.rivulet.triptranslate.data.ModelStatus
import ca.rivulet.triptranslate.data.TranslationUiState
import ca.rivulet.triptranslate.data.history.TranslationHistoryEntry
import ca.rivulet.triptranslate.data.bookmarks.TranslationBookmark
import ca.rivulet.triptranslate.translation.ModelProfile
import ca.rivulet.triptranslate.ui.utils.LanguageUtils
import ca.rivulet.triptranslate.ui.viewmodel.MainViewModel
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

enum class MainViewMode {
    STREAM,        // Maximized Conversation Stream & Live Voice
    FACE_TO_FACE,  // 2-Way Inverted Travel Conversation
    CAMERA,        // Dedicated Photo OCR & Pull Crop Box
    PDF,           // Imported PDF page OCR
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onNavigateToSettings: () -> Unit,
) {
    val isStarting by viewModel.isStarting.collectAsStateWithLifecycle()
    val isRunning by viewModel.isRunning.collectAsStateWithLifecycle()
    val isPaused by viewModel.isPaused.collectAsStateWithLifecycle()
    val isProcessingImage by viewModel.isProcessingImage.collectAsStateWithLifecycle()
    val imageOcrReview by viewModel.imageOcrReview.collectAsStateWithLifecycle()
    val segments by viewModel.segments.collectAsStateWithLifecycle()
    val partialText by viewModel.partialText.collectAsStateWithLifecycle()
    val translationHistory by viewModel.translationHistory.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val pendingLocationImport by viewModel.pendingLocationImport.collectAsStateWithLifecycle()
    val historySearchQuery by viewModel.historySearchQuery.collectAsStateWithLifecycle()
    val playingHistoryEntryId by viewModel.playingHistoryEntryId.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val modelStatus by viewModel.modelStatus.collectAsStateWithLifecycle()
    val isTranslationModelLoading by viewModel.isTranslationModelLoading.collectAsStateWithLifecycle()
    val isTranslationModelLoaded by viewModel.isTranslationModelLoaded.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var faceToFaceTopLang by rememberSaveable { mutableStateOf<String?>(null) }
    var faceToFaceBottomLang by rememberSaveable { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var currentMode by remember { mutableStateOf(MainViewMode.STREAM) }
    var showBookmarks by remember { mutableStateOf(false) }
    var bookmarkTarget by remember { mutableStateOf<TranslationHistoryEntry?>(null) }
    var typedTranslationRequest by remember { mutableStateOf<TypedTranslationRequest?>(null) }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.startTranslationWithProjection(result.resultCode, result.data!!)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            currentMode = MainViewMode.CAMERA
            viewModel.processImage(it)
        }
    }
    val pdfPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            currentMode = MainViewMode.PDF
            viewModel.openPdf(it)
        }
    }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        pendingCameraUri?.takeIf { saved }?.let {
            currentMode = MainViewMode.CAMERA
            viewModel.processImage(it)
        }
        pendingCameraUri = null
    }

    fun launchCamera() {
        val photoDir = File(context.cacheDir, "ocr-photos").apply { mkdirs() }
        val photo = File.createTempFile("sign-", ".jpg", photoDir)
        pendingCameraUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            photo,
        )
        cameraLauncher.launch(pendingCameraUri!!)
    }

    LaunchedEffect(error) {
        error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = {
                    // Clickable Language Switcher Pill
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.clickable { viewModel.toggleLanguageDirection() }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = LanguageUtils.displayName(settings.sourceLanguage),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = "Swap language direction",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp).size(20.dp),
                            )
                            Text(
                                text = LanguageUtils.displayName(settings.targetLanguage),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                },
                actions = {
                    // Compact Audio Source Selector Chip
                    FilterChip(
                        selected = settings.audioSource == AudioCaptureManager.Source.SYSTEM_AUDIO,
                        onClick = {
                            val next = if (settings.audioSource == AudioCaptureManager.Source.MICROPHONE) {
                                AudioCaptureManager.Source.SYSTEM_AUDIO
                            } else {
                                AudioCaptureManager.Source.MICROPHONE
                            }
                            viewModel.updateAudioSource(next)
                        },
                        label = {
                            Text(
                                if (settings.audioSource == AudioCaptureManager.Source.SYSTEM_AUDIO) "System" else "Mic",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (settings.audioSource == AudioCaptureManager.Source.SYSTEM_AUDIO) {
                                    Icons.Default.Headphones
                                } else {
                                    Icons.Default.Mic
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        modifier = Modifier.padding(end = 4.dp),
                    )

                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.action_settings))
                    }
                    IconButton(onClick = { showBookmarks = true }) {
                        Icon(Icons.Default.Bookmarks, contentDescription = "Open saved phrasebook")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp),
        ) {
            // Mode Pill Selector
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                SegmentedButton(
                    selected = currentMode == MainViewMode.STREAM,
                    onClick = { currentMode = MainViewMode.STREAM },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 4),
                    icon = { Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(16.dp)) }
                ) {
                    Text("Stream", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                }
                SegmentedButton(
                    selected = currentMode == MainViewMode.FACE_TO_FACE,
                    onClick = { currentMode = MainViewMode.FACE_TO_FACE },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 4),
                    icon = { Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(16.dp)) }
                ) {
                    Text("Face-to-Face", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                }
                SegmentedButton(
                    selected = currentMode == MainViewMode.CAMERA,
                    onClick = { currentMode = MainViewMode.CAMERA },
                    shape = SegmentedButtonDefaults.itemShape(index = 2, count = 4),
                    icon = { Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp)) }
                ) {
                    Text("Camera", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                }
                SegmentedButton(
                    selected = currentMode == MainViewMode.PDF,
                    onClick = { currentMode = MainViewMode.PDF },
                    shape = SegmentedButtonDefaults.itemShape(index = 3, count = 4),
                    icon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp)) }
                ) {
                    Text("PDF", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                }
            }

            // Minimal model download/loading indicator (Full controls are in Settings)
            when (val status = modelStatus) {
                is ModelStatus.Downloading -> {
                    val profileName = status.profile?.displayName ?: "translation model"
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                "Downloading $profileName (${(status.progress * 100).toInt()}%)...",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { status.progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                is ModelStatus.Initializing -> {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Initializing offline model…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                ModelStatus.Ready -> {
                    if (!isTranslationModelLoaded) {
                        FilledTonalButton(
                            onClick = { viewModel.loadTranslationModel() },
                            enabled = !isTranslationModelLoading,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        ) {
                            if (isTranslationModelLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Loading model...", style = MaterialTheme.typography.labelSmall)
                            } else {
                                Text("Load translation model into RAM", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                else -> { /* NotDownloaded or Error handled in Settings */ }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Main Content Body According to Active Mode
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (currentMode) {
                    MainViewMode.STREAM -> {
                        StreamModeContent(
                            history = translationHistory,
                            pendingSegments = segments.filter { !it.isComplete },
                            showOriginal = settings.showOriginalText,
                            searchQuery = historySearchQuery,
                            playingHistoryEntryId = playingHistoryEntryId,
                            isRunning = isRunning,
                            isPaused = isPaused,
                            isStarting = isStarting,
                            onSearchQueryChanged = viewModel::updateHistorySearchQuery,
                            onSpeak = viewModel::speakHistory,
                            onDelete = viewModel::deleteHistoryEntry,
                            onBookmark = { bookmarkTarget = it },
                            onClearAll = viewModel::clearAllHistory,
                            onResume = viewModel::resumeTranslation,
                            onToggleMic = {
                                if (isRunning) {
                                    viewModel.stopTranslation()
                                } else if (!isStarting) {
                                    if (settings.audioSource == AudioCaptureManager.Source.SYSTEM_AUDIO) {
                                        val projectionManager = context.getSystemService(
                                            Context.MEDIA_PROJECTION_SERVICE
                                        ) as MediaProjectionManager
                                        mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
                                    } else {
                                        viewModel.startTranslation()
                                    }
                                }
                            },
                            onPickPhoto = { imagePickerLauncher.launch("image/*") },
                            onTakePhoto = { launchCamera() },
                            onTypeText = { typedTranslationRequest = TypedTranslationRequest(settings.sourceLanguage, settings.targetLanguage) },
                        )
                    }

                    MainViewMode.FACE_TO_FACE -> {
                        val currentLangs = setOf(settings.sourceLanguage, settings.targetLanguage)
                        val effectiveBottomLang = if (faceToFaceBottomLang != null && faceToFaceBottomLang in currentLangs && faceToFaceBottomLang != faceToFaceTopLang) {
                            faceToFaceBottomLang!!
                        } else {
                            settings.sourceLanguage
                        }
                        val effectiveTopLang = if (faceToFaceTopLang != null && faceToFaceTopLang in currentLangs && faceToFaceTopLang != effectiveBottomLang) {
                            faceToFaceTopLang!!
                        } else {
                            settings.targetLanguage
                        }

                        FaceToFaceModeContent(
                            topLang = effectiveTopLang,
                            bottomLang = effectiveBottomLang,
                            activeSourceLang = settings.sourceLanguage,
                            history = translationHistory,
                            pendingSegments = segments.filter { !it.isComplete },
                            partialText = partialText,
                            isRunning = isRunning,
                            isStarting = isStarting,
                            onSpeakTop = { text -> viewModel.speakText(text, effectiveTopLang) },
                            onSpeakBottom = { text -> viewModel.speakText(text, effectiveBottomLang) },
                            onStartSpeakTop = {
                                if (isRunning && settings.sourceLanguage.equals(effectiveTopLang, ignoreCase = true)) {
                                    viewModel.stopTranslation()
                                } else if (!isStarting) {
                                    viewModel.startFaceToFaceTranslation(fromLanguage = effectiveTopLang, toLanguage = effectiveBottomLang)
                                }
                            },
                            onStartSpeakBottom = {
                                if (isRunning && settings.sourceLanguage.equals(effectiveBottomLang, ignoreCase = true)) {
                                    viewModel.stopTranslation()
                                } else if (!isStarting) {
                                    viewModel.startFaceToFaceTranslation(fromLanguage = effectiveBottomLang, toLanguage = effectiveTopLang)
                                }
                            },
                            onSwapDirection = {
                                val newBottom = effectiveTopLang
                                val newTop = effectiveBottomLang
                                faceToFaceBottomLang = newBottom
                                faceToFaceTopLang = newTop
                                viewModel.setLanguageDirection(source = newBottom, target = newTop)
                            },
                            onTypeText = { from, to -> typedTranslationRequest = TypedTranslationRequest(from, to) },
                        )
                    }

                    MainViewMode.CAMERA -> {
                        CameraModeContent(
                            imageOcrReview = imageOcrReview,
                            isProcessingImage = isProcessingImage,
                            onPickGallery = { imagePickerLauncher.launch("image/*") },
                            onTakePhoto = { launchCamera() },
                            onToggleCandidate = viewModel::toggleImageCandidate,
                            onSelectAllCandidates = { viewModel.setAllImageCandidates(true) },
                            onDeselectAllCandidates = { viewModel.setAllImageCandidates(false) },
                            onToggleChineseOnly = viewModel::toggleChineseOnly,
                            onSelectInBounds = viewModel::selectCandidatesInBounds,
                            onTranslate = {
                                viewModel.translateSelectedImageText()
                                currentMode = MainViewMode.STREAM
                            },
                            onDismiss = viewModel::dismissImageReview,
                            onStop = viewModel::stopImageTranslation,
                            onSwapDirection = viewModel::toggleLanguageDirection,
                        )
                    }

                    MainViewMode.PDF -> {
                        val pdfPagePreview by viewModel.pdfPagePreview.collectAsStateWithLifecycle()
                        val isRenderingPdf by viewModel.isRenderingPdf.collectAsStateWithLifecycle()
                        PdfModeContent(
                            pdfPagePreview = pdfPagePreview,
                            imageOcrReview = imageOcrReview,
                            isRenderingPdf = isRenderingPdf,
                            isProcessingImage = isProcessingImage,
                            onPickPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                            onShowPage = viewModel::showPdfPage,
                            onRecognizePage = viewModel::processCurrentPdfPage,
                            onClosePdf = viewModel::closePdf,
                            onToggleCandidate = viewModel::toggleImageCandidate,
                            onSelectAllCandidates = { viewModel.setAllImageCandidates(true) },
                            onDeselectAllCandidates = { viewModel.setAllImageCandidates(false) },
                            onToggleChineseOnly = viewModel::toggleChineseOnly,
                            onSelectInBounds = viewModel::selectCandidatesInBounds,
                            onTranslate = {
                                viewModel.translateSelectedImageText()
                                currentMode = MainViewMode.STREAM
                            },
                            onDismissReview = viewModel::dismissImageReview,
                            onStop = viewModel::stopImageTranslation,
                            onSwapDirection = viewModel::toggleLanguageDirection,
                        )
                    }
                }
            }
        }
    }
    bookmarkTarget?.let { entry ->
        BookmarkNameDialog(
            entry = entry,
            folders = bookmarks.filter { it.isFolder },
            onDismiss = { bookmarkTarget = null },
            onSave = { name, parentId ->
                viewModel.bookmarkHistoryEntry(entry, name, parentId)
                bookmarkTarget = null
            },
            onCreateFolder = viewModel::createBookmarkFolder,
        )
    }
    pendingLocationImport?.let { importData ->
        ImportAmapLocationDialog(
            importData = importData,
            folders = bookmarks.filter { it.isFolder },
            onDismiss = viewModel::dismissLocationImport,
            onConfirm = { title, chineseLoc, englishTrans, folderId, folderName, url ->
                viewModel.confirmLocationImport(title, chineseLoc, englishTrans, folderId, folderName, url)
            },
            onCreateFolder = viewModel::createBookmarkFolder,
        )
    }
    if (showBookmarks) {
        PhrasebookBottomSheet(
            bookmarks = bookmarks,
            onDismiss = { showBookmarks = false },
            onSpeak = viewModel::speakBookmark,
            onCreateFolder = viewModel::createBookmarkFolder,
            onCreateCustomPhrase = viewModel::createCustomPhrase,
            onRename = viewModel::renameBookmark,
            onUpdate = viewModel::updateBookmark,
            onDelete = viewModel::deleteBookmark,
        )
    }
    typedTranslationRequest?.let { request ->
        TypedTranslationDialog(
            sourceLanguage = request.sourceLanguage,
            targetLanguage = request.targetLanguage,
            onDismiss = { typedTranslationRequest = null },
            onTranslate = { text, from, to -> viewModel.translateTypedText(text, from, to); typedTranslationRequest = null },
        )
    }
}

private data class TypedTranslationRequest(val sourceLanguage: String, val targetLanguage: String)

/** Mode 1: Maximized Stream Mode with Floating Bottom Action Dock. */
@Composable
private fun StreamModeContent(
    history: List<TranslationHistoryEntry>,
    pendingSegments: List<TranslationUiState.Segment>,
    showOriginal: Boolean,
    searchQuery: String,
    playingHistoryEntryId: Long?,
    isRunning: Boolean,
    isPaused: Boolean,
    isStarting: Boolean,
    onSearchQueryChanged: (String) -> Unit,
    onSpeak: (TranslationHistoryEntry) -> Unit,
    onDelete: (TranslationHistoryEntry) -> Unit,
    onBookmark: (TranslationHistoryEntry) -> Unit,
    onClearAll: () -> Unit,
    onResume: () -> Unit,
    onToggleMic: () -> Unit,
    onPickPhoto: () -> Unit,
    onTakePhoto: () -> Unit,
    onTypeText: () -> Unit,
) {
    var searchVisible by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (searchVisible) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChanged,
                    placeholder = { Text("Search translations…", style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = "Search", modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        IconButton(onClick = {
                            onSearchQueryChanged("")
                            searchVisible = false
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Close search", modifier = Modifier.size(16.dp))
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    shape = MaterialTheme.shapes.medium,
                )
            }

            // Maximized Translation Context View
            SegmentHistory(
                history = history,
                pendingSegments = pendingSegments,
                showOriginal = showOriginal,
                searchQuery = searchQuery,
                onSearchQueryChanged = onSearchQueryChanged,
                onSpeak = onSpeak,
                playingHistoryEntryId = playingHistoryEntryId,
                onDelete = onDelete,
                onBookmark = onBookmark,
                onClearAll = onClearAll,
                modifier = Modifier.weight(1f),
            )

            // Paused / Inactivity Notification Banner
            AnimatedVisibility(
                visible = isRunning && isPaused,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut() + slideOutVertically(),
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Auto-paused due to inactivity",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        FilledTonalButton(onClick = onResume, modifier = Modifier.height(28.dp)) {
                            Text("Resume", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(72.dp)) // Space for floating bottom dock
        }

        // Modern Floating Action Dock
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                // Photo button
                IconButton(onClick = onPickPhoto) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = "Pick photo",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onTypeText) {
                    Icon(Icons.Default.Edit, contentDescription = "Type text to translate")
                }

                // Primary Mic FAB
                FloatingActionButton(
                    onClick = onToggleMic,
                    containerColor = when {
                        isRunning -> MaterialTheme.colorScheme.error
                        isStarting -> MaterialTheme.colorScheme.surfaceVariant
                        else -> MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(56.dp)
                ) {
                    when {
                        isStarting -> CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        isRunning -> Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = stringResource(R.string.action_stop),
                        )
                        else -> Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = stringResource(R.string.action_start),
                        )
                    }
                }

                // Search Toggle button
                IconButton(onClick = { searchVisible = !searchVisible }) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search history",
                        tint = if (searchVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Mode 2: Face-to-Face Travel Split Conversation Mode with Swipeable Turn History. */
@Composable
private fun FaceToFaceModeContent(
    topLang: String,
    bottomLang: String,
    activeSourceLang: String,
    history: List<TranslationHistoryEntry>,
    pendingSegments: List<TranslationUiState.Segment>,
    partialText: String,
    isRunning: Boolean,
    isStarting: Boolean,
    onSpeakTop: (String) -> Unit,
    onSpeakBottom: (String) -> Unit,
    onStartSpeakTop: () -> Unit,
    onStartSpeakBottom: () -> Unit,
    onSwapDirection: () -> Unit,
    onTypeText: (String, String) -> Unit,
) {
    // Room queries order by createdAtEpochMs DESC (index 0 is newest).
    // Chronological order (reversed) ensures lastOrNull() is the newest turn.
    val chronologicalHistory = remember(history) { history.reversed() }

    val latestPending = pendingSegments.lastOrNull()
    val hasActiveSpeech = isRunning && (partialText.isNotBlank() || latestPending != null)

    val (topLiveText, bottomLiveText) = when {
        hasActiveSpeech && activeSourceLang.equals(topLang, ignoreCase = true) -> {
            val top = if (partialText.isNotBlank()) partialText else latestPending?.source
            val bottom = latestPending?.translation
            Pair(top, bottom)
        }
        hasActiveSpeech && activeSourceLang.equals(bottomLang, ignoreCase = true) -> {
            val bottom = if (partialText.isNotBlank()) partialText else latestPending?.source
            val top = latestPending?.translation
            Pair(top, bottom)
        }
        else -> Pair(null, null)
    }

    // Independent browsing history indices for Top and Bottom cards.
    // null means "Latest / Live turn" (chronologicalHistory.lastOrNull()).
    var topHistoryIndex by rememberSaveable(chronologicalHistory.size) { mutableStateOf<Int?>(null) }
    var bottomHistoryIndex by rememberSaveable(chronologicalHistory.size) { mutableStateOf<Int?>(null) }

    val safeTopIndex = topHistoryIndex?.takeIf { it in chronologicalHistory.indices }
    val safeBottomIndex = bottomHistoryIndex?.takeIf { it in chronologicalHistory.indices }

    val topSelectedEntry = safeTopIndex?.let { chronologicalHistory[it] } ?: chronologicalHistory.lastOrNull()
    val bottomSelectedEntry = safeBottomIndex?.let { chronologicalHistory[it] } ?: chronologicalHistory.lastOrNull()

    // Replay from Top card: speaks the translation in bottomLang to the bottom person and updates bottom card
    val handleReplayFromTop: () -> Unit = {
        val entry = topSelectedEntry
        if (entry != null) {
            val textForBottom = if (entry.sourceLanguage.equals(bottomLang, ignoreCase = true)) {
                entry.sourceText
            } else {
                entry.translatedText
            }
            val entryIdx = chronologicalHistory.indexOfFirst { it.id == entry.id }
            if (entryIdx != -1) {
                bottomHistoryIndex = entryIdx
            }
            onSpeakBottom(textForBottom)
        }
    }

    // Replay from Bottom card: speaks the translation in topLang to the top person and updates top card
    val handleReplayFromBottom: () -> Unit = {
        val entry = bottomSelectedEntry
        if (entry != null) {
            val textForTop = if (entry.sourceLanguage.equals(topLang, ignoreCase = true)) {
                entry.sourceText
            } else {
                entry.translatedText
            }
            val entryIdx = chronologicalHistory.indexOfFirst { it.id == entry.id }
            if (entryIdx != -1) {
                topHistoryIndex = entryIdx
            }
            onSpeakTop(textForTop)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // TOP CARD: Rotated 180° for the person sitting across from you
        FaceToFaceCard(
            language = topLang,
            cardColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            buttonColor = MaterialTheme.colorScheme.secondary,
            history = chronologicalHistory,
            historyIndex = safeTopIndex,
            onHistoryIndexChanged = { topHistoryIndex = it },
            liveText = topLiveText,
            isThisCardSpeaking = isRunning && activeSourceLang.equals(topLang, ignoreCase = true),
            isOtherCardSpeaking = hasActiveSpeech && activeSourceLang.equals(bottomLang, ignoreCase = true),
            onStartStopSpeak = onStartSpeakTop,
            onReplay = handleReplayFromTop,
            onTypeText = { onTypeText(topLang, bottomLang) },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer { rotationZ = 180f },
        )

        // Center Split Divider & Direction Swap
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            HorizontalDivider(modifier = Modifier.weight(1f))
            IconButton(onClick = onSwapDirection) {
                Icon(
                    imageVector = Icons.Default.SwapVert,
                    contentDescription = "Swap speaker direction",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            HorizontalDivider(modifier = Modifier.weight(1f))
        }

        // BOTTOM CARD: Your perspective (0° rotation)
        FaceToFaceCard(
            language = bottomLang,
            cardColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            buttonColor = MaterialTheme.colorScheme.primary,
            history = chronologicalHistory,
            historyIndex = safeBottomIndex,
            onHistoryIndexChanged = { bottomHistoryIndex = it },
            liveText = bottomLiveText,
            isThisCardSpeaking = isRunning && activeSourceLang.equals(bottomLang, ignoreCase = true),
            isOtherCardSpeaking = hasActiveSpeech && activeSourceLang.equals(topLang, ignoreCase = true),
            onStartStopSpeak = onStartSpeakBottom,
            onReplay = handleReplayFromBottom,
            onTypeText = { onTypeText(bottomLang, topLang) },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun FaceToFaceCard(
    language: String,
    cardColor: Color,
    contentColor: Color,
    buttonColor: Color,
    history: List<TranslationHistoryEntry>,
    historyIndex: Int?,
    onHistoryIndexChanged: (Int?) -> Unit,
    liveText: String?,
    isThisCardSpeaking: Boolean,
    isOtherCardSpeaking: Boolean,
    onStartStopSpeak: () -> Unit,
    onReplay: () -> Unit,
    onTypeText: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val selectedEntry = historyIndex?.let { history.getOrNull(it) } ?: history.lastOrNull()
    val historyText = selectedEntry?.let { entry ->
        if (entry.sourceLanguage.equals(language, ignoreCase = true)) entry.sourceText else entry.translatedText
    }

    val displayText = when {
        liveText != null && historyIndex == null -> liveText
        isOtherCardSpeaking && historyIndex == null -> LanguageUtils.translatingLabel(language)
        else -> historyText ?: LanguageUtils.promptLabel(language)
    }

    val canReplay = selectedEntry != null &&
        displayText.isNotBlank() &&
        displayText != LanguageUtils.promptLabel(language) &&
        displayText != LanguageUtils.translatingLabel(language) &&
        displayText != "Speak to begin…" &&
        displayText != "Translating…"

    var dragOffset by remember { mutableFloatStateOf(0f) }

    Card(
        colors = CardDefaults.cardColors(containerColor = cardColor),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .pointerInput(history.size, historyIndex) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (history.isNotEmpty()) {
                            val currentIndex = historyIndex ?: (history.size - 1)
                            if (dragOffset > 40f) {
                                // Drag right: go back to older turn
                                onHistoryIndexChanged((currentIndex - 1).coerceAtLeast(0))
                            } else if (dragOffset < -40f) {
                                // Drag left: advance to newer turn
                                if (currentIndex >= history.size - 1) {
                                    onHistoryIndexChanged(null)
                                } else {
                                    onHistoryIndexChanged(currentIndex + 1)
                                }
                            }
                        }
                        dragOffset = 0f
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        dragOffset += dragAmount
                    }
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Header Row: Language label, history turn navigator (‹ 2/5 ›), Replay/Speaker button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    LanguageUtils.displayName(language).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = contentColor.copy(alpha = 0.7f),
                )

                // Conversation history pagination indicator and controls
                if (history.isNotEmpty()) {
                    val currentTurn = (historyIndex ?: (history.size - 1)) + 1
                    val isLatest = historyIndex == null || historyIndex == history.size - 1
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val current = historyIndex ?: (history.size - 1)
                                onHistoryIndexChanged((current - 1).coerceAtLeast(0))
                            },
                            enabled = currentTurn > 1,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Older turn",
                                tint = if (currentTurn > 1) contentColor else contentColor.copy(alpha = 0.3f),
                                modifier = Modifier.size(16.dp),
                            )
                        }

                        Text(
                            text = if (isLatest && history.size > 1) "$currentTurn/${history.size} (Latest)" else "$currentTurn/${history.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor.copy(alpha = 0.8f),
                            fontWeight = FontWeight.SemiBold,
                        )

                        IconButton(
                            onClick = {
                                val current = historyIndex ?: (history.size - 1)
                                if (current >= history.size - 1) {
                                    onHistoryIndexChanged(null)
                                } else {
                                    onHistoryIndexChanged(current + 1)
                                }
                            },
                            enabled = !isLatest,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Newer turn",
                                tint = if (!isLatest) contentColor else contentColor.copy(alpha = 0.3f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                // Replay Button: Speaks translation to other person and updates other person's screen
                IconButton(
                    onClick = onReplay,
                    enabled = canReplay,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Replay translation to other speaker",
                        tint = if (canReplay) contentColor else contentColor.copy(alpha = 0.3f),
                    )
                }
            }

            // Spoken / Translated text with smooth AnimatedContent transition
            AnimatedContent(
                targetState = displayText,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "faceToFaceText",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 8.dp)
            ) { targetText ->
                val textScrollState = rememberScrollState()
                SelectionContainer {
                    Text(
                        text = targetText,
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp),
                        fontWeight = FontWeight.Bold,
                        color = contentColor,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth().verticalScroll(textScrollState),
                    )
                }
            }

            // Action Row: Speak / Stop Button + optional Edit / Keyboard / Pencil button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onStartStopSpeak,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isThisCardSpeaking) MaterialTheme.colorScheme.error else buttonColor
                    )
                ) {
                    Icon(
                        if (isThisCardSpeaking) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (isThisCardSpeaking) LanguageUtils.stopLabel(language) else LanguageUtils.speakLabel(language),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (onTypeText != null) {
                    FilledTonalIconButton(
                        onClick = onTypeText,
                        modifier = Modifier.size(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Type text to translate",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

/** Mode 3: Dedicated Camera / Photo OCR Mode with Pull Selection Box. */
@Composable
private fun CameraModeContent(
    imageOcrReview: MainViewModel.ImageOcrReview?,
    isProcessingImage: Boolean,
    onPickGallery: () -> Unit,
    onTakePhoto: () -> Unit,
    onToggleCandidate: (Int) -> Unit,
    onSelectAllCandidates: () -> Unit,
    onDeselectAllCandidates: () -> Unit,
    onToggleChineseOnly: () -> Unit,
    onSelectInBounds: (android.graphics.Rect) -> Unit,
    onTranslate: () -> Unit,
    onDismiss: () -> Unit,
    onStop: () -> Unit,
    onSwapDirection: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (isProcessingImage) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Extracting and translating text…", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(onClick = onStop) { Text("Stop") }
            }
        }

        if (imageOcrReview != null) {
            ImageOcrReviewPanel(
                review = imageOcrReview,
                translating = isProcessingImage,
                onToggle = onToggleCandidate,
                onSelectAll = onSelectAllCandidates,
                onDeselectAll = onDeselectAllCandidates,
                onToggleChineseOnly = onToggleChineseOnly,
                onSelectInBounds = onSelectInBounds,
                onTranslate = onTranslate,
                onDismiss = onDismiss,
                onSwapDirection = onSwapDirection,
            )
        } else {
            // No image selected: Clean photo action cards
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Card(
                    onClick = onTakePhoto,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Row(
                        modifier = Modifier.padding(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                "Take Photo with Camera",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                "Instant translation of signs, menus, and text",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                            )
                        }
                    }
                }

                Card(
                    onClick = onPickGallery,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                "Choose from Photo Gallery",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "Select an existing photo or screenshot",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Imports a PDF, lets the user browse rendered pages, then reuses the photo OCR review UI. */
@Composable
private fun PdfModeContent(
    pdfPagePreview: MainViewModel.PdfPagePreview?,
    imageOcrReview: MainViewModel.ImageOcrReview?,
    isRenderingPdf: Boolean,
    isProcessingImage: Boolean,
    onPickPdf: () -> Unit,
    onShowPage: (Int) -> Unit,
    onRecognizePage: () -> Unit,
    onClosePdf: () -> Unit,
    onToggleCandidate: (Int) -> Unit,
    onSelectAllCandidates: () -> Unit,
    onDeselectAllCandidates: () -> Unit,
    onToggleChineseOnly: () -> Unit,
    onSelectInBounds: (android.graphics.Rect) -> Unit,
    onTranslate: () -> Unit,
    onDismissReview: () -> Unit,
    onStop: () -> Unit,
    onSwapDirection: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (imageOcrReview != null) {
            if (isProcessingImage) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Recognizing PDF text…", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledTonalButton(onClick = onStop) { Text("Stop") }
                }
            }
            ImageOcrReviewPanel(
                review = imageOcrReview,
                translating = isProcessingImage,
                onToggle = onToggleCandidate,
                onSelectAll = onSelectAllCandidates,
                onDeselectAll = onDeselectAllCandidates,
                onToggleChineseOnly = onToggleChineseOnly,
                onSelectInBounds = onSelectInBounds,
                onTranslate = onTranslate,
                onDismiss = onDismissReview,
                onSwapDirection = onSwapDirection,
            )
            return
        }

        if (pdfPagePreview == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(52.dp))
                Spacer(modifier = Modifier.height(12.dp))
                Text("Translate a PDF page", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Choose a PDF, swipe to the page you need, then recognize its text.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onPickPdf, enabled = !isRenderingPdf) { Text("Choose PDF") }
            }
            return
        }

        val page = pdfPagePreview
        var scale by remember(page.pageIndex) { mutableFloatStateOf(1f) }
        var pan by remember(page.pageIndex) { mutableStateOf(Offset.Zero) }
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Page ${page.pageIndex + 1} of ${page.pageCount}",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Card(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .pointerInput(page.pageIndex, isRenderingPdf) {
                        detectTransformGestures { _, panChange, zoomChange, _ ->
                            val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                            val maxPanX = (size.width * (newScale - 1f)) / 2f
                            val maxPanY = (size.height * (newScale - 1f)) / 2f
                            scale = newScale
                            pan = if (newScale > 1f) {
                                Offset(
                                    (pan.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                    (pan.y + panChange.y).coerceIn(-maxPanY, maxPanY),
                                )
                            } else {
                                Offset.Zero
                            }
                        }
                    },
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Image(
                        bitmap = page.bitmap.asImageBitmap(),
                        contentDescription = "PDF page ${page.pageIndex + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = pan.x
                                translationY = pan.y
                            },
                    )
                    if (isRenderingPdf) CircularProgressIndicator()
                    if (scale > 1f) {
                        FilledTonalButton(
                            onClick = {
                                scale = 1f
                                pan = Offset.Zero
                            },
                            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                        ) { Text("Reset zoom") }
                    }
                }
            }
            Text(
                "Pinch to zoom • Drag to pan",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { onShowPage(page.pageIndex - 1) },
                    enabled = page.pageIndex > 0 && !isRenderingPdf,
                    modifier = Modifier.weight(1f),
                ) { Text("Previous") }
                OutlinedButton(
                    onClick = { onShowPage(page.pageIndex + 1) },
                    enabled = page.pageIndex < page.pageCount - 1 && !isRenderingPdf,
                    modifier = Modifier.weight(1f),
                ) { Text("Next") }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onRecognizePage,
                    enabled = !isRenderingPdf && !isProcessingImage,
                    modifier = Modifier.weight(1f),
                ) { Text("Recognize text") }
                OutlinedButton(onClick = onClosePdf, enabled = !isRenderingPdf, modifier = Modifier.weight(1f)) {
                    Text("Close")
                }
            }
        }
    }
}

private enum class CropHandle { NONE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, CENTER }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImageOcrReviewPanel(
    review: MainViewModel.ImageOcrReview,
    translating: Boolean,
    onToggle: (Int) -> Unit,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit,
    onToggleChineseOnly: () -> Unit,
    onSelectInBounds: (android.graphics.Rect) -> Unit,
    onTranslate: () -> Unit,
    onDismiss: () -> Unit,
    onSwapDirection: () -> Unit,
) {
    val bitmap = review.bitmap
    var scale by remember(bitmap) { mutableStateOf(1f) }
    var pan by remember(bitmap) { mutableStateOf(Offset.Zero) }
    val aspectRatio = remember(bitmap) {
        if (bitmap.height > 0) (bitmap.width.toFloat() / bitmap.height.toFloat()).coerceIn(0.4f, 2.5f) else 1f
    }
    val selectedCount = review.candidates.count { it.selected }

    var cropMode by remember { mutableStateOf(false) }
    var boxLeft by remember(bitmap) { mutableStateOf(0.15f) }
    var boxTop by remember(bitmap) { mutableStateOf(0.25f) }
    var boxRight by remember(bitmap) { mutableStateOf(0.85f) }
    var boxBottom by remember(bitmap) { mutableStateOf(0.75f) }
    var activeHandle by remember { mutableStateOf(CropHandle.NONE) }

    fun updateSelectionFromBox() {
        val roi = android.graphics.Rect(
            (boxLeft.coerceAtLeast(0f) * bitmap.width).toInt(),
            (boxTop.coerceAtLeast(0f) * bitmap.height).toInt(),
            (boxRight.coerceAtMost(1f) * bitmap.width).toInt(),
            (boxBottom.coerceAtMost(1f) * bitmap.height).toInt(),
        )
        onSelectInBounds(roi)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        // A PDF page plus its OCR controls can exceed the available height on phones.
        // Keep the action row reachable instead of letting it be clipped at the bottom.
        Column(
            modifier = Modifier
                .padding(12.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            val sourceDisplayName = LanguageUtils.displayName(review.sourceLanguage)
            val targetDisplayName = LanguageUtils.displayName(review.targetLanguage)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Clickable Language Direction Badge
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    modifier = Modifier.clickable { onSwapDirection() }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = sourceDisplayName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = "Swap language direction",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp).size(16.dp),
                        )
                        Text(
                            text = targetDisplayName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }

                Text(
                    "$selectedCount / ${review.candidates.size} selected",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                if (cropMode) "Pull corner handles over $sourceDisplayName text" else "Tap text or pull box to select $sourceDisplayName",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Pull Box Mode & Language Filter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = cropMode,
                    onClick = {
                        cropMode = !cropMode
                        if (cropMode) {
                            scale = 1f
                            pan = Offset.Zero
                            updateSelectionFromBox()
                        }
                    },
                    label = { Text(if (cropMode) "Pull Box Active" else "Pull Selection Box") },
                )

                FilterChip(
                    selected = review.languageFilterOnly,
                    onClick = onToggleChineseOnly,
                    label = { Text(if (review.languageFilterOnly) "$sourceDisplayName Only ✓" else "$sourceDisplayName Only") },
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspectRatio)
                    .heightIn(max = 240.dp)
                    .clipToBounds()
                    .pointerInput(cropMode, review.candidates, scale, pan) {
                        if (!cropMode) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.2f) {
                                        scale = 1f
                                        pan = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                    }
                                },
                                onTap = { tap ->
                                    val transformedX = (tap.x - size.width / 2f - pan.x) / scale + size.width / 2f
                                    val transformedY = (tap.y - size.height / 2f - pan.y) / scale + size.height / 2f
                                    val scaleX = bitmap.width.toFloat() / size.width
                                    val scaleY = bitmap.height.toFloat() / size.height
                                    review.candidates.lastOrNull { candidate ->
                                        candidate.bounds.contains((transformedX * scaleX).toInt(), (transformedY * scaleY).toInt())
                                    }?.let { onToggle(it.id) }
                                }
                            )
                        }
                    }
                    .pointerInput(cropMode, bitmap) {
                        if (!cropMode) {
                            detectTransformGestures { _, panChange, zoomChange, _ ->
                                val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                                scale = newScale
                                val maxPanX = (size.width * (newScale - 1f)) / 2f
                                val maxPanY = (size.height * (newScale - 1f)) / 2f
                                pan = if (newScale > 1f) {
                                    Offset(
                                        (pan.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                        (pan.y + panChange.y).coerceIn(-maxPanY, maxPanY),
                                    )
                                } else {
                                    Offset.Zero
                                }
                            }
                        } else {
                            detectDragGestures(
                                onDragStart = { startPos ->
                                    val w = size.width.toFloat()
                                    val h = size.height.toFloat()
                                    val touchThreshold = 45f

                                    val tl = Offset(boxLeft * w, boxTop * h)
                                    val tr = Offset(boxRight * w, boxTop * h)
                                    val bl = Offset(boxLeft * w, boxBottom * h)
                                    val br = Offset(boxRight * w, boxBottom * h)

                                    activeHandle = when {
                                        (startPos - tl).getDistance() <= touchThreshold -> CropHandle.TOP_LEFT
                                        (startPos - tr).getDistance() <= touchThreshold -> CropHandle.TOP_RIGHT
                                        (startPos - bl).getDistance() <= touchThreshold -> CropHandle.BOTTOM_LEFT
                                        (startPos - br).getDistance() <= touchThreshold -> CropHandle.BOTTOM_RIGHT
                                        startPos.x in (boxLeft * w)..(boxRight * w) && startPos.y in (boxTop * h)..(boxBottom * h) -> CropHandle.CENTER
                                        else -> CropHandle.NONE
                                    }
                                },
                                onDragEnd = {
                                    activeHandle = CropHandle.NONE
                                    updateSelectionFromBox()
                                },
                                onDragCancel = {
                                    activeHandle = CropHandle.NONE
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val w = size.width.toFloat()
                                    val h = size.height.toFloat()
                                    val dx = dragAmount.x / w
                                    val dy = dragAmount.y / h

                                    when (activeHandle) {
                                        CropHandle.TOP_LEFT -> {
                                            boxLeft = (boxLeft + dx).coerceIn(0f, boxRight - 0.05f)
                                            boxTop = (boxTop + dy).coerceIn(0f, boxBottom - 0.05f)
                                        }
                                        CropHandle.TOP_RIGHT -> {
                                            boxRight = (boxRight + dx).coerceIn(boxLeft + 0.05f, 1f)
                                            boxTop = (boxTop + dy).coerceIn(0f, boxBottom - 0.05f)
                                        }
                                        CropHandle.BOTTOM_LEFT -> {
                                            boxLeft = (boxLeft + dx).coerceIn(0f, boxRight - 0.05f)
                                            boxBottom = (boxBottom + dy).coerceIn(boxTop + 0.05f, 1f)
                                        }
                                        CropHandle.BOTTOM_RIGHT -> {
                                            boxRight = (boxRight + dx).coerceIn(boxLeft + 0.05f, 1f)
                                            boxBottom = (boxBottom + dy).coerceIn(boxTop + 0.05f, 1f)
                                        }
                                        CropHandle.CENTER -> {
                                            val bw = boxRight - boxLeft
                                            val bh = boxBottom - boxTop
                                            val newLeft = (boxLeft + dx).coerceIn(0f, 1f - bw)
                                            val newTop = (boxTop + dy).coerceIn(0f, 1f - bh)
                                            boxLeft = newLeft
                                            boxTop = newTop
                                            boxRight = newLeft + bw
                                            boxBottom = newTop + bh
                                        }
                                        CropHandle.NONE -> {}
                                    }
                                    updateSelectionFromBox()
                                }
                            )
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = pan.x
                            translationY = pan.y
                        }
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Photo text preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val scaleX = size.width / bitmap.width
                        val scaleY = size.height / bitmap.height
                        review.candidates.forEach { candidate ->
                            val color = if (candidate.selected) Color(0xDD2E7D32) else Color(0x99F57C00)
                            drawRect(
                                color = color,
                                topLeft = Offset(candidate.bounds.left * scaleX, candidate.bounds.top * scaleY),
                                size = Size(candidate.bounds.width() * scaleX, candidate.bounds.height() * scaleY),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
                            )
                        }
                    }
                }

                // Interactive Crop Overlay with 4 Corner Pull Knobs
                if (cropMode) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val leftPx = boxLeft * w
                        val topPx = boxTop * h
                        val rightPx = boxRight * w
                        val bottomPx = boxBottom * h

                        drawRect(
                            color = Color(0x3300E676),
                            topLeft = Offset(leftPx, topPx),
                            size = Size(rightPx - leftPx, bottomPx - topPx),
                        )

                        drawRect(
                            color = Color(0xFF00E676),
                            topLeft = Offset(leftPx, topPx),
                            size = Size(rightPx - leftPx, bottomPx - topPx),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx()),
                        )

                        val handleRadius = 9.dp.toPx()
                        val handleColor = Color(0xFF00E676)
                        val handleBorder = Color.White

                        val corners = listOf(
                            Offset(leftPx, topPx),
                            Offset(rightPx, topPx),
                            Offset(leftPx, bottomPx),
                            Offset(rightPx, bottomPx),
                        )

                        corners.forEach { center ->
                            drawCircle(color = handleBorder, radius = handleRadius + 2.dp.toPx(), center = center)
                            drawCircle(color = handleColor, radius = handleRadius, center = center)
                        }
                    }
                }

                if (!cropMode && scale > 1.1f) {
                    Text(
                        "${String.format(java.util.Locale.US, "%.1fx", scale)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .graphicsLayer { alpha = 0.8f }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !translating,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                ) {
                    Text(
                        "Discard",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (selectedCount == 0) onSelectAll() else onDeselectAll()
                    },
                    enabled = !translating,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                ) {
                    Text(
                        if (selectedCount == 0) "Select all" else "Deselect",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    onClick = onTranslate,
                    enabled = !translating && selectedCount > 0,
                    modifier = Modifier.weight(1.3f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text(
                        "Translate ($selectedCount)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SegmentHistory(
    history: List<TranslationHistoryEntry>,
    pendingSegments: List<TranslationUiState.Segment>,
    showOriginal: Boolean,
    searchQuery: String,
    onSearchQueryChanged: (String) -> Unit,
    onSpeak: (TranslationHistoryEntry) -> Unit,
    playingHistoryEntryId: Long?,
    onDelete: (TranslationHistoryEntry) -> Unit,
    onBookmark: (TranslationHistoryEntry) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    var showClearConfirmation by remember { mutableStateOf(false) }

    LaunchedEffect(history.size, pendingSegments.size) {
        val totalCount = history.size + pendingSegments.size
        if (totalCount > 0 && !listState.isScrollInProgress) {
            listState.animateScrollToItem(totalCount - 1)
        }
    }

    if (showClearConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearConfirmation = false },
            title = { Text("Clear Translation History") },
            text = { Text("Are you sure you want to delete all translation history entries? This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearAll()
                        showClearConfirmation = false
                    }
                ) {
                    Text("Clear All", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmation = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.label_translation),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f),
                )
                if (history.isNotEmpty() || searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { showClearConfirmation = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Clear all history",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (history.isEmpty() && pendingSegments.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (searchQuery.isNotEmpty()) "No translations matching \"$searchQuery\""
                        else stringResource(R.string.placeholder_translation),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.4f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val groupedHistory = history.asReversed()
                        .groupBy { entry ->
                            Instant.ofEpochMilli(entry.createdAtEpochMs)
                                .atZone(ZoneId.systemDefault())
                                .toLocalDate()
                        }

                    groupedHistory.forEach { (day, entries) ->
                        item(key = "header_${day}") {
                            Text(
                                text = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }

                        items(entries, key = { it.id }) { entry ->
                            HistoryEntry(
                                entry = entry,
                                showOriginal = showOriginal,
                                isSpeaking = entry.id == playingHistoryEntryId,
                                onSpeak = { onSpeak(entry) },
                                onDelete = { onDelete(entry) },
                                onBookmark = { onBookmark(entry) },
                            )
                        }
                    }

                    items(pendingSegments) { segment ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                if (showOriginal) {
                                    Text(
                                        segment.source,
                                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                                }
                                Text(
                                    segment.translation ?: "Translating…",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (segment.translation == null) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryEntry(
    entry: TranslationHistoryEntry,
    showOriginal: Boolean,
    isSpeaking: Boolean,
    onSpeak: () -> Unit,
    onDelete: () -> Unit,
    onBookmark: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(12.dp)) {
            if (showOriginal) {
                Text(
                    entry.sourceText,
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    entry.translatedText,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onSpeak) {
                    Icon(
                        imageVector = if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isSpeaking) "Stop playback" else "Speak translation",
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete translation",
                    )
                }
                IconButton(onClick = onBookmark) {
                    Icon(Icons.Default.BookmarkBorder, contentDescription = "Bookmark translation")
                }
            }
        }
    }
}

@Composable
private fun TypedTranslationDialog(
    sourceLanguage: String,
    targetLanguage: String,
    onDismiss: () -> Unit,
    onTranslate: (String, String, String) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val initialClipboardText = remember { clipboard.getText()?.text.orEmpty() }
    var text by remember { mutableStateOf(initialClipboardText) }
    var detectedSource by remember(sourceLanguage, targetLanguage) {
        mutableStateOf(detectTypedLanguage(initialClipboardText, sourceLanguage, targetLanguage))
    }
    var automaticDetection by remember { mutableStateOf(true) }
    val detectedTarget = if (detectedSource.equals(sourceLanguage, ignoreCase = true)) targetLanguage else sourceLanguage
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Type or paste text") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        if (automaticDetection) {
                            detectedSource = detectTypedLanguage(it, sourceLanguage, targetLanguage)
                        }
                    },
                    label = { Text("Text to translate") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        "${LanguageUtils.displayName(detectedSource)} → ${LanguageUtils.displayName(detectedTarget)}",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    IconButton(onClick = {
                        automaticDetection = false
                        detectedSource = if (detectedSource.equals(sourceLanguage, ignoreCase = true)) targetLanguage else sourceLanguage
                    }) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = "Switch translation direction")
                    }
                }
                Text(
                    if (automaticDetection) "Language detected automatically" else "Direction selected manually",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onTranslate(text, detectedSource, detectedTarget) }, enabled = text.isNotBlank()) { Text("Translate") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun detectTypedLanguage(text: String, primaryLang: String, secondaryLang: String): String {
    if (text.isBlank()) return primaryLang
    val hasCyrillic = text.any { it.code in 0x0400..0x04FF || it.code in 0x0500..0x052F }
    val hasChinese = text.any { it.code in 0x3400..0x9FFF || it.code in 0xF900..0xFAFF }
    return when {
        hasChinese -> "zh"
        hasCyrillic -> "ru"
        else -> primaryLang
    }
}

/** Smart Save dialog for bookmarking a translation from history. */
@Composable
private fun BookmarkNameDialog(
    entry: TranslationHistoryEntry,
    folders: List<TranslationBookmark>,
    onDismiss: () -> Unit,
    onSave: (String, Long?) -> Unit,
    onCreateFolder: (String, Long?) -> Unit,
) {
    val defaultName = entry.translatedText.ifBlank { entry.sourceText }
    var name by remember(entry.id) { mutableStateOf(defaultName) }
    var parentId by remember { mutableStateOf<Long?>(null) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }

    if (showCreateFolderDialog) {
        CreateFolderDialog(
            parentId = parentId,
            onDismiss = { showCreateFolderDialog = false },
            onCreate = { folderName ->
                onCreateFolder(folderName, parentId)
                showCreateFolderDialog = false
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Save to Phrasebook")
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = entry.translatedText,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        if (entry.sourceText.isNotBlank()) {
                            Text(
                                text = entry.sourceText,
                                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Phrase Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    "Folder",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = parentId == null,
                        onClick = { parentId = null },
                        label = { Text("Top Level") },
                        leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    folders.forEach { folder ->
                        FilterChip(
                            selected = parentId == folder.id,
                            onClick = { parentId = folder.id },
                            label = { Text(folder.name, maxLines = 1) },
                            leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    OutlinedButton(
                        onClick = { showCreateFolderDialog = true },
                        modifier = Modifier.height(32.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Folder", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim().ifBlank { defaultName }, parentId) },
                enabled = name.isNotBlank() || defaultName.isNotBlank()
            ) {
                Text("Save Phrase")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/** Rich Travel Phrasebook Modal Bottom Sheet with TTS, Flashcards, Search, and Folders. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhrasebookBottomSheet(
    bookmarks: List<TranslationBookmark>,
    onDismiss: () -> Unit,
    onSpeak: (TranslationBookmark) -> Unit,
    onCreateFolder: (String, Long?) -> Unit,
    onCreateCustomPhrase: (String, String, String, Long?, String?, String?) -> Unit,
    onRename: (Long, String) -> Unit,
    onUpdate: (TranslationBookmark) -> Unit,
    onDelete: (Long) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

    var searchQuery by remember { mutableStateOf("") }
    var expandedFolderIds by remember { mutableStateOf(setOf<Long>()) }

    var movingItem by remember { mutableStateOf<TranslationBookmark?>(null) }
    var renamingItem by remember { mutableStateOf<TranslationBookmark?>(null) }
    var flashcardItem by remember { mutableStateOf<TranslationBookmark?>(null) }
    var deletingItem by remember { mutableStateOf<TranslationBookmark?>(null) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showCreatePhraseDialog by remember { mutableStateOf(false) }

    val totalPhrases = bookmarks.count { !it.isFolder }
    val totalFolders = bookmarks.count { it.isFolder }

    // Dialogs
    if (showCreateFolderDialog) {
        CreateFolderDialog(
            parentId = null,
            onDismiss = { showCreateFolderDialog = false },
            onCreate = { name ->
                onCreateFolder(name, null)
                showCreateFolderDialog = false
            }
        )
    }

    if (showCreatePhraseDialog) {
        CreateCustomPhraseDialog(
            folders = bookmarks.filter { it.isFolder },
            onDismiss = { showCreatePhraseDialog = false },
            onCreate = { name, srcText, tgtText, parentId ->
                onCreateCustomPhrase(name, srcText, tgtText, parentId, null, null)
                showCreatePhraseDialog = false
            }
        )
    }

    renamingItem?.let { item ->
        RenameBookmarkDialog(
            item = item,
            onDismiss = { renamingItem = null },
            onRename = { newName ->
                onRename(item.id, newName)
                renamingItem = null
            }
        )
    }

    deletingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            title = { Text(if (item.isFolder) "Delete Folder?" else "Delete Saved Phrase?") },
            text = {
                Text(
                    if (item.isFolder) "Deleting \"${item.name}\" will also delete all phrases inside it. This cannot be undone."
                    else "Are you sure you want to delete \"${item.name}\"?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDelete(item.id)
                        deletingItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) { Text("Cancel") }
            }
        )
    }

    movingItem?.let { item ->
        val descendants = remember(bookmarks, item.id) {
            buildSet {
                var frontier = setOf(item.id)
                while (frontier.isNotEmpty()) {
                    addAll(frontier)
                    frontier = bookmarks.filter { it.parentId in frontier }.map { it.id }.toSet()
                }
            }
        }
        BookmarkMoveDialog(
            item = item,
            folders = bookmarks.filter { it.isFolder && it.id !in descendants },
            onDismiss = { movingItem = null },
            onMove = { parentId ->
                onUpdate(item.copy(parentId = parentId, sortOrder = System.nanoTime()))
                movingItem = null
            }
        )
    }

    flashcardItem?.let { bookmark ->
        BookmarkFlashcardDialog(
            bookmark = bookmark,
            onDismiss = { flashcardItem = null },
            onSpeak = { onSpeak(bookmark) }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        modifier = Modifier.fillMaxWidth().heightIn(min = 500.dp, max = 750.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Bookmarks,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            "Travel Phrasebook",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "$totalPhrases saved phrases • $totalFolders folders",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close phrasebook")
                }
            }

            // Action Row: Add Custom Phrase / Add Folder
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = { showCreatePhraseDialog = true },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Phrase", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = { showCreateFolderDialog = true },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New Folder", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                }
            }

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search saved phrases…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                shape = RoundedCornerShape(12.dp)
            )

            // Content List
            val matches = if (searchQuery.isBlank()) {
                bookmarks
            } else {
                bookmarks.filter {
                    it.name.contains(searchQuery, ignoreCase = true) ||
                    it.sourceText.contains(searchQuery, ignoreCase = true) ||
                    it.translatedText.contains(searchQuery, ignoreCase = true)
                }
            }

            if (bookmarks.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.BookmarkBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "No saved phrases yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "Bookmark translations from the stream or add custom phrases for travel.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 32.dp, vertical = 4.dp),
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    // Recursive hierarchy builder
                    fun renderBranch(parentId: Long?, depth: Int) {
                        val children = matches.filter { it.parentId == parentId }
                        val folders = children.filter { it.isFolder }
                        val phrases = children.filter { !it.isFolder }

                        // 1. Folders first
                        folders.forEach { folder ->
                            val childCount = bookmarks.count { it.parentId == folder.id && !it.isFolder }
                            val isExpanded = searchQuery.isNotBlank() || expandedFolderIds.contains(folder.id)

                            item(key = "folder_${folder.id}") {
                                FolderHeaderCard(
                                    folder = folder,
                                    childCount = childCount,
                                    isExpanded = isExpanded,
                                    depth = depth,
                                    onToggleExpand = {
                                        expandedFolderIds = if (expandedFolderIds.contains(folder.id)) {
                                            expandedFolderIds - folder.id
                                        } else {
                                            expandedFolderIds + folder.id
                                        }
                                    },
                                    onAddPhrase = {
                                        showCreatePhraseDialog = true
                                    },
                                    onRename = { renamingItem = folder },
                                    onMove = { movingItem = folder },
                                    onDelete = { deletingItem = folder },
                                )
                            }

                            if (isExpanded) {
                                renderBranch(folder.id, depth + 1)
                            }
                        }

                        // 2. Phrases
                        phrases.forEach { phrase ->
                            item(key = "phrase_${phrase.id}") {
                                PhraseCard(
                                    phrase = phrase,
                                    depth = depth,
                                    onSpeak = { onSpeak(phrase) },
                                    onShowCard = { flashcardItem = phrase },
                                    onCopy = {
                                        val copyText = phrase.translatedText.ifBlank { phrase.sourceText }
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                        clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("phrase", copyText))
                                        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                                    },
                                    onRename = { renamingItem = phrase },
                                    onMove = { movingItem = phrase },
                                    onDelete = { deletingItem = phrase },
                                )
                            }
                        }
                    }

                    renderBranch(null, 0)
                }
            }
        }
    }
}

@Composable
private fun FolderHeaderCard(
    folder: TranslationBookmark,
    childCount: Int,
    isExpanded: Boolean,
    depth: Int,
    onToggleExpand: () -> Unit,
    onAddPhrase: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (depth * 14).dp)
            .clickable(onClick = onToggleExpand)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    if (isExpanded) Icons.Default.FolderOpen else Icons.Default.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    modifier = Modifier.padding(2.dp)
                ) {
                    Text(
                        text = "$childCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleExpand, modifier = Modifier.size(28.dp)) {
                    Icon(
                        if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse" else "Expand",
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Folder options", modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Add phrase here") },
                            leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                            onClick = { menuOpen = false; onAddPhrase() }
                        )
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = { menuOpen = false; onRename() }
                        )
                        DropdownMenuItem(
                            text = { Text("Move") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null) },
                            onClick = { menuOpen = false; onMove() }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete folder", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menuOpen = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}

/** Checks if text contains common Chinese or Latin street, hotel, station, or address keywords. */
private fun isLikelyAddress(text: String): Boolean {
    if (text.isBlank()) return false
    val trimmed = text.trim()
    val chineseLocationKeywords = listOf(
        "路", "街", "号", "道", "市", "区", "省", "巷", "弄", "大厦", "酒店", "饭店",
        "站", "门", "院", "广场", "村", "楼", "桥", "庄", "机场", "地铁", "宾馆", "胡同",
        "中心", "公园", "大学", "中学", "小学", "医院", "银行", "馆", "城", "商场", "公馆"
    )
    if (chineseLocationKeywords.any { trimmed.contains(it) }) return true

    val englishLocationKeywords = listOf(
        "street", "road", "avenue", "ave", "blvd", "boulevard", "lane", "drive",
        "st.", "rd.", "hotel", "station", "airport", "subway", "building", "square",
        "plaza", "hospital", "university", "district", "center", "centre", "tower"
    )
    val lower = trimmed.lowercase()
    return englishLocationKeywords.any { lower.contains(it) }
}

private fun extractChineseCity(text: String): String? {
    val cities = listOf(
        "上海", "北京", "广州", "深圳", "杭州", "南京", "苏州", "成都", "重庆",
        "武汉", "西安", "天津", "长沙", "青岛", "厦门", "昆明", "三亚", "海口",
        "哈尔滨", "大连", "沈阳", "济南", "福州", "郑州", "石家庄", "合肥", "南昌",
        "贵阳", "南宁", "兰州", "银川", "西宁", "乌鲁木齐", "拉萨", "呼和浩特",
        "香港", "澳门", "台北", "高雄", "无锡", "常州", "宁波", "温州", "绍兴",
        "金华", "嘉兴", "台州", "佛山", "东莞", "珠海", "中山", "惠州", "江门",
        "烟台", "潍坊", "威海", "洛阳", "开封", "桂林", "丽江", "大理", "黄山"
    )
    return cities.firstOrNull { text.contains(it) }
}

/** Opens an address in Amap (高德地图) native app, with fallback to web browser and generic geo intent. */
private fun openInAmap(context: Context, address: String, shareUrl: String? = null) {
    val cleanAddress = address.trim()
    val encoded = Uri.encode(cleanAddress)

    // 1. If we have a direct Amap share URL (e.g. https://s.amap.com/... or https://gaode.com/...)
    if (!shareUrl.isNullOrBlank() && (shareUrl.startsWith("http://") || shareUrl.startsWith("https://"))) {
        val urlAmapIntent = Intent(Intent.ACTION_VIEW, Uri.parse(shareUrl.trim())).apply {
            setPackage("com.autonavi.minimap")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            if (urlAmapIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(urlAmapIntent)
                return
            }
        } catch (e: Exception) {
            // Fall through
        }

        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(shareUrl.trim())).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(browserIntent)
            return
        } catch (e: Exception) {
            // Fall through
        }
    }

    if (cleanAddress.isBlank()) return

    // 2. Try Amap native app POI search intent with detected city to bypass local GPS bias
    val detectedCity = extractChineseCity(cleanAddress)
    val cityParam = if (detectedCity != null) "&city=" + Uri.encode(detectedCity) else ""
    val amapPoiUri = "androidamap://poi?sourceApplication=TripTranslate&keywords=$encoded$cityParam&dev=0"
    val amapPoiIntent = Intent(Intent.ACTION_VIEW, Uri.parse(amapPoiUri)).apply {
        setPackage("com.autonavi.minimap")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        if (amapPoiIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(amapPoiIntent)
            return
        }
    } catch (e: Exception) {
        // Fall through
    }

    // 3. Try Amap native app Geo/Address intent
    val amapGeoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("androidamap://viewGeo?sourceApplication=TripTranslate&addr=$encoded&dev=0")).apply {
        setPackage("com.autonavi.minimap")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        if (amapGeoIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(amapGeoIntent)
            return
        }
    } catch (e: Exception) {
        // Fall through
    }

    // 4. Fallback to Amap Web search (searches China map directly without local GPS radius bias)
    val webAmapIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://uri.amap.com/search?keyword=$encoded")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(webAmapIntent)
        return
    } catch (e: Exception) {
        // Fall through
    }

    // 5. Fallback to generic geo URI with explicit country anchor
    try {
        val queryWithCountry = if (cleanAddress.any { it in '\u4e00'..'\u9fa5' } && !cleanAddress.contains("中国")) {
            "$cleanAddress, China"
        } else {
            cleanAddress
        }
        val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(queryWithCountry))).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(geoIntent)
    } catch (e: Exception) {
        Toast.makeText(context, "Could not open map", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun PhraseCard(
    phrase: TranslationBookmark,
    depth: Int,
    onSpeak: () -> Unit,
    onShowCard: () -> Unit,
    onCopy: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }

    val isAddress = isLikelyAddress(phrase.translatedText) || isLikelyAddress(phrase.sourceText) || isLikelyAddress(phrase.name)
    val addressQuery = if (isLikelyAddress(phrase.translatedText)) phrase.translatedText
    else if (isLikelyAddress(phrase.sourceText)) phrase.sourceText
    else phrase.translatedText.ifBlank { phrase.name }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (depth * 14).dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Main Phrase Text
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = phrase.translatedText.ifBlank { phrase.name },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (phrase.sourceText.isNotBlank()) {
                        Text(
                            text = phrase.sourceText,
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }

                // Language Badge
                if (phrase.sourceLanguage.isNotBlank() && phrase.targetLanguage.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.padding(start = 6.dp)
                    ) {
                        Text(
                            text = "${phrase.sourceLanguage.uppercase()} ➔ ${phrase.targetLanguage.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Play Audio
                    FilledTonalButton(
                        onClick = onSpeak,
                        modifier = Modifier.height(32.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Speak", style = MaterialTheme.typography.labelSmall)
                    }

                    // Open in Amap (promoted if detected as address)
                    if (isAddress) {
                        FilledTonalButton(
                            onClick = { openInAmap(context, addressQuery, phrase.url) },
                            modifier = Modifier.height(32.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Icon(Icons.Default.Place, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Amap", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }

                    // Show Card
                    OutlinedButton(
                        onClick = onShowCard,
                        modifier = Modifier.height(32.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Icon(Icons.Default.Fullscreen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Show", style = MaterialTheme.typography.labelSmall)
                    }

                    // Copy
                    IconButton(onClick = onCopy, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(16.dp))
                    }
                }

                // 3-dot Menu
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Phrase options", modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Open in Amap") },
                            leadingIcon = { Icon(Icons.Default.Place, contentDescription = null) },
                            onClick = { menuOpen = false; openInAmap(context, addressQuery, phrase.url) }
                        )
                        DropdownMenuItem(
                            text = { Text("Edit / Rename") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = { menuOpen = false; onRename() }
                        )
                        DropdownMenuItem(
                            text = { Text("Move to folder") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null) },
                            onClick = { menuOpen = false; onMove() }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menuOpen = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}

/** Full-screen high-contrast flashcard to show directly to locals (taxi drivers, waitstaff). */
@Composable
private fun BookmarkFlashcardDialog(
    bookmark: TranslationBookmark,
    onDismiss: () -> Unit,
    onSpeak: () -> Unit,
) {
    val context = LocalContext.current
    val addressQuery = if (isLikelyAddress(bookmark.translatedText)) bookmark.translatedText
    else if (isLikelyAddress(bookmark.sourceText)) bookmark.sourceText
    else bookmark.translatedText.ifBlank { bookmark.name }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Show to Local", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = bookmark.translatedText.ifBlank { bookmark.name },
                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            textAlign = TextAlign.Center,
                        )
                        if (bookmark.sourceText.isNotBlank()) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f))
                            Text(
                                text = bookmark.sourceText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onSpeak,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Speak", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = { openInAmap(context, addressQuery, bookmark.url) },
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(Icons.Default.Place, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Amap", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun CreateFolderDialog(
    parentId: Long?,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Folder") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Folder name (e.g. Taxi, Food)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.trim()) },
                enabled = name.isNotBlank()
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun RenameBookmarkDialog(
    item: TranslationBookmark,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    var name by remember(item.id) { mutableStateOf(item.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (item.isFolder) "Rename Folder" else "Rename Phrase") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onRename(name.trim()) },
                enabled = name.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CreateCustomPhraseDialog(
    folders: List<TranslationBookmark>,
    onDismiss: () -> Unit,
    onCreate: (String, String, String, Long?) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var translatedText by remember { mutableStateOf("") }
    var sourceText by remember { mutableStateOf("") }
    var parentId by remember { mutableStateOf<Long?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom Phrase") },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = translatedText,
                    onValueChange = {
                        translatedText = it
                        if (title.isBlank()) title = it
                    },
                    label = { Text("Translated Phrase (Foreign)") },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                )
                OutlinedTextField(
                    value = sourceText,
                    onValueChange = { sourceText = it },
                    label = { Text("Original Meaning (English)") },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Display Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                )
                Text("Folder", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = parentId == null,
                        onClick = { parentId = null },
                        label = { Text("Top Level") }
                    )
                    folders.forEach { folder ->
                        FilterChip(
                            selected = parentId == folder.id,
                            onClick = { parentId = folder.id },
                            label = { Text(folder.name) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title.trim(), sourceText.trim(), translatedText.trim(), parentId) },
                enabled = translatedText.isNotBlank() || sourceText.isNotBlank()
            ) {
                Text("Add Phrase")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun BookmarkMoveDialog(
    item: TranslationBookmark,
    folders: List<TranslationBookmark>,
    onDismiss: () -> Unit,
    onMove: (Long?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move \"${item.name}\"") },
        text = {
            Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                Text(
                    "Select destination folder:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).clickable { onMove(null) }
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Top Level (Root)", fontWeight = FontWeight.Bold)
                    }
                }
                folders.forEach { folder ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).clickable { onMove(folder.id) }
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(folder.name)
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {},
    )
}

@Composable
private fun ImportAmapLocationDialog(
    importData: ca.rivulet.triptranslate.ui.viewmodel.AmapLocationImport,
    folders: List<TranslationBookmark>,
    onDismiss: () -> Unit,
    onConfirm: (title: String, chineseLocation: String, englishTranslation: String, folderId: Long?, folderName: String, url: String) -> Unit,
    onCreateFolder: (String, Long?) -> Unit,
) {
    val context = LocalContext.current
    var chineseLocation by remember(importData.chineseLocation) {
        mutableStateOf(importData.chineseLocation)
    }
    var englishTranslation by remember(importData.englishTranslation) {
        mutableStateOf(importData.englishTranslation)
    }
    var title by remember(importData.englishTranslation, importData.chineseLocation) {
        val initialTitle = importData.englishTranslation.ifBlank { importData.chineseLocation }
        mutableStateOf(initialTitle)
    }
    var selectedFolderId by remember { mutableStateOf<Long?>(null) }
    var folderName by remember { mutableStateOf("Amap Places") }
    var showCreateFolderDialog by remember { mutableStateOf(false) }

    LaunchedEffect(folders) {
        val amapFolder = folders.firstOrNull { it.name.equals("Amap Places", ignoreCase = true) }
        if (amapFolder != null && selectedFolderId == null) {
            selectedFolderId = amapFolder.id
        }
    }

    if (showCreateFolderDialog) {
        CreateFolderDialog(
            parentId = null,
            onDismiss = { showCreateFolderDialog = false },
            onCreate = { newFolderName ->
                onCreateFolder(newFolderName, null)
                showCreateFolderDialog = false
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Import Amap Location")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (importData.isTranslating) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Translating location name…", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Display Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = chineseLocation,
                    onValueChange = { chineseLocation = it },
                    label = { Text("Chinese Address (Show & Speak)") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = englishTranslation,
                    onValueChange = { englishTranslation = it },
                    label = { Text("English Translation") },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    "Folder",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = selectedFolderId == null && folderName == "Amap Places",
                        onClick = {
                            selectedFolderId = null
                            folderName = "Amap Places"
                        },
                        label = { Text("📁 Amap Places (Auto)") }
                    )
                    FilterChip(
                        selected = selectedFolderId == null && folderName.isBlank(),
                        onClick = {
                            selectedFolderId = null
                            folderName = ""
                        },
                        label = { Text("Top Level") }
                    )
                    folders.forEach { folder ->
                        FilterChip(
                            selected = selectedFolderId == folder.id,
                            onClick = {
                                selectedFolderId = folder.id
                                folderName = ""
                            },
                            label = { Text(folder.name) }
                        )
                    }
                }

                if (chineseLocation.isNotBlank() || importData.url.isNotBlank()) {
                    OutlinedButton(
                        onClick = { openInAmap(context, chineseLocation, importData.url) },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    ) {
                        Icon(Icons.Default.Place, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Preview in Amap")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(title, chineseLocation, englishTranslation, selectedFolderId, folderName, importData.url)
                },
                enabled = chineseLocation.isNotBlank() || englishTranslation.isNotBlank()
            ) {
                Text("Save to Phrasebook")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
