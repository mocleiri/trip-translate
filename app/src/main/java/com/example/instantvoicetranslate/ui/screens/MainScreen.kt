package com.example.instantvoicetranslate.ui.screens

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.media.projection.MediaProjectionManager
import androidx.core.content.FileProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.instantvoicetranslate.R
import com.example.instantvoicetranslate.audio.AudioCaptureManager
import com.example.instantvoicetranslate.data.ModelStatus
import com.example.instantvoicetranslate.data.TranslationUiState
import com.example.instantvoicetranslate.data.history.TranslationHistoryEntry
import com.example.instantvoicetranslate.ui.utils.LanguageUtils
import com.example.instantvoicetranslate.ui.viewmodel.MainViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.io.File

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
    val partialText by viewModel.partialText.collectAsStateWithLifecycle()
    val segments by viewModel.segments.collectAsStateWithLifecycle()
    val translationHistory by viewModel.translationHistory.collectAsStateWithLifecycle()
    val historySearchQuery by viewModel.historySearchQuery.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val modelStatus by viewModel.modelStatus.collectAsStateWithLifecycle()
    val isTranslationModelLoading by viewModel.isTranslationModelLoading.collectAsStateWithLifecycle()
    val isTranslationModelLoaded by viewModel.isTranslationModelLoaded.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    // MediaProjection consent launcher for system audio.
    // On Android 14+ the MediaProjection must be created inside a foreground
    // service, so we only forward the resultCode + data Intent to the service.
    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.startTranslationWithProjection(result.resultCode, result.data!!)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(viewModel::processImage)
    }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        pendingCameraUri?.takeIf { saved }?.let(viewModel::processImage)
        pendingCameraUri = null
    }

    LaunchedEffect(error) {
        error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier.clickable { viewModel.toggleLanguageDirection() },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = LanguageUtils.displayName(settings.sourceLanguage),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = " \u2192 ",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = LanguageUtils.displayName(settings.targetLanguage),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.action_settings))
                    }
                }
                        )
                    },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (modelStatus is ModelStatus.Ready) {
                FloatingActionButton(
                    onClick = {
                        if (isRunning) {
                            viewModel.stopTranslation()
                        } else if (!isStarting) {
                            if (settings.audioSource == AudioCaptureManager.Source.SYSTEM_AUDIO) {
                                val projectionManager = context.getSystemService(
                                    Context.MEDIA_PROJECTION_SERVICE
                                ) as MediaProjectionManager
                                mediaProjectionLauncher.launch(
                                    projectionManager.createScreenCaptureIntent()
                                )
                            } else {
                                viewModel.startTranslation()
                            }
                        }
                    },
                    containerColor = when {
                        isRunning -> MaterialTheme.colorScheme.error
                        isStarting -> MaterialTheme.colorScheme.surfaceVariant
                        else -> MaterialTheme.colorScheme.primary
                    }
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
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Audio source selector
            AudioSourceSelector(
                selected = settings.audioSource,
                onSelect = { viewModel.updateAudioSource(it) },
                enabled = !isRunning,
            )

            Spacer(modifier = Modifier.height(8.dp))
            if (isProcessingImage) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Extracting and translating photo…")
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledTonalButton(onClick = viewModel::stopImageTranslation) { Text("Stop") }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = { imagePickerLauncher.launch("image/*") },
                        enabled = modelStatus is ModelStatus.Ready && !isRunning && !isStarting,
                        modifier = Modifier.weight(1f),
                    ) { Text("Choose photo") }
                    FilledTonalButton(
                        onClick = {
                            val photoDir = File(context.cacheDir, "ocr-photos").apply { mkdirs() }
                            val photo = File.createTempFile("sign-", ".jpg", photoDir)
                            pendingCameraUri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                photo,
                            )
                            cameraLauncher.launch(pendingCameraUri!!)
                        },
                        enabled = modelStatus is ModelStatus.Ready && !isRunning && !isStarting,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Take photo")
                    }
                }
            }

            imageOcrReview?.let { review ->
                Spacer(modifier = Modifier.height(8.dp))
                ImageOcrReviewPanel(
                    review = review,
                    translating = isProcessingImage,
                    onToggle = viewModel::toggleImageCandidate,
                    onSelectAll = { viewModel.setAllImageCandidates(true) },
                    onDeselectAll = { viewModel.setAllImageCandidates(false) },
                    onToggleChineseOnly = viewModel::toggleChineseOnly,
                    onSelectInBounds = viewModel::selectCandidatesInBounds,
                    onTranslate = viewModel::translateSelectedImageText,
                    onDismiss = viewModel::dismissImageReview,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Model status
            if (modelStatus is ModelStatus.Ready) {
                FilledTonalButton(
                    onClick = { viewModel.loadTranslationModel() },
                    enabled = !isTranslationModelLoading && !isTranslationModelLoaded,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    when {
                        isTranslationModelLoaded -> Text("Translation model loaded")
                        isTranslationModelLoading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Loading translation model...")
                        }
                        else -> Text("Load translation model")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            when (val status = modelStatus) {
                is ModelStatus.NotDownloaded -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                stringResource(R.string.model_not_downloaded),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FilledTonalButton(onClick = { viewModel.downloadModel() }) {
                                Text(stringResource(R.string.model_download_button))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                is ModelStatus.Downloading -> {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                stringResource(R.string.model_downloading),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                status.currentFile,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { status.progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "${(status.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                is ModelStatus.Initializing -> {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                stringResource(R.string.model_initializing),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (status.step.isNotBlank()) {
                                Text(
                                    status.step,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                is ModelStatus.Error -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                stringResource(R.string.model_download_error, status.message),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FilledTonalButton(onClick = { viewModel.downloadModel() }) {
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                ModelStatus.Ready -> { /* Ready, no card needed */ }
            }

            SegmentHistory(
                history = translationHistory,
                pendingSegments = segments.filter { !it.isComplete },
                showOriginal = settings.showOriginalText,
                searchQuery = historySearchQuery,
                onSearchQueryChanged = viewModel::updateHistorySearchQuery,
                onSpeak = viewModel::speakHistory,
                onDelete = viewModel::deleteHistoryEntry,
                onClearAll = viewModel::clearAllHistory,
                modifier = Modifier.weight(1f),
            )

            // Listening indicator / Paused state banner
            AnimatedVisibility(
                visible = isRunning,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (isPaused) {
                        Text(
                            "Translation paused",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = viewModel::resumeTranslation,
                            modifier = Modifier.height(28.dp),
                        ) {
                            Text("Resume", style = MaterialTheme.typography.labelSmall)
                        }
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.status_listening),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(80.dp)) // Space for FAB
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
) {
    val bitmap = review.bitmap
    var scale by remember(bitmap) { mutableStateOf(1f) }
    var pan by remember(bitmap) { mutableStateOf(Offset.Zero) }
    val aspectRatio = remember(bitmap) {
        if (bitmap.height > 0) (bitmap.width.toFloat() / bitmap.height.toFloat()).coerceIn(0.4f, 2.5f) else 1f
    }
    val selectedCount = review.candidates.count { it.selected }

    // Interactive Pull Selection Box state (normalized 0f..1f within container)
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
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    if (cropMode) "Pull corner handles over Chinese text" else "Tap text or use pull box",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "$selectedCount / ${review.candidates.size} selected",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Control Bar: Pull Box Mode Toggle & Chinese Only Filter Toggle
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
                    selected = review.chineseOnly,
                    onClick = onToggleChineseOnly,
                    label = { Text(if (review.chineseOnly) "Chinese Only ✓" else "Chinese Only") },
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspectRatio)
                    .heightIn(max = 340.dp)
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

                        // Semi-transparent highlight inside crop box
                        drawRect(
                            color = Color(0x3300E676),
                            topLeft = Offset(leftPx, topPx),
                            size = Size(rightPx - leftPx, bottomPx - topPx),
                        )

                        // Boundary stroke
                        drawRect(
                            color = Color(0xFF00E676),
                            topLeft = Offset(leftPx, topPx),
                            size = Size(rightPx - leftPx, bottomPx - topPx),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx()),
                        )

                        // 4 corner pull handles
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
    onDelete: (TranslationHistoryEntry) -> Unit,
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

            if (history.isNotEmpty() || searchQuery.isNotEmpty()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChanged,
                    placeholder = { Text("Search translations…", style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChanged("") }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = MaterialTheme.shapes.medium,
                )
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
                                onSpeak = { onSpeak(entry) },
                                onDelete = { onDelete(entry) },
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
    onSpeak: () -> Unit,
    onDelete: () -> Unit,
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
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Speak translation",
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete translation",
                    )
                }
            }
        }
    }
}

@Composable
private fun TextSection(
    label: String,
    text: String,
    placeholder: String,
    textStyle: TextStyle,
    textColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()

    LaunchedEffect(text) {
        if (text.isNotBlank()) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = textColor.copy(alpha = 0.6f),
                modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = 4.dp),
            ) {
                Text(
                    text = text.ifBlank { placeholder },
                    style = textStyle,
                    color = if (text.isBlank()) textColor.copy(alpha = 0.4f) else textColor,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioSourceSelector(
    selected: AudioCaptureManager.Source,
    onSelect: (AudioCaptureManager.Source) -> Unit,
    enabled: Boolean,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = selected == AudioCaptureManager.Source.MICROPHONE,
            onClick = { onSelect(AudioCaptureManager.Source.MICROPHONE) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            enabled = enabled,
            icon = {
                Icon(
                    Icons.Default.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        ) {
            Text(stringResource(R.string.audio_source_microphone))
        }
        SegmentedButton(
            selected = selected == AudioCaptureManager.Source.SYSTEM_AUDIO,
            onClick = { onSelect(AudioCaptureManager.Source.SYSTEM_AUDIO) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            enabled = enabled,
            icon = {
                Icon(
                    Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        ) {
            Text(stringResource(R.string.audio_source_system_audio))
        }
    }
}
