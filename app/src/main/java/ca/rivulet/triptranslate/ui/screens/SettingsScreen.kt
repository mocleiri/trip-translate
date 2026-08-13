package ca.rivulet.triptranslate.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.rivulet.triptranslate.BuildConfig
import ca.rivulet.triptranslate.R
import ca.rivulet.triptranslate.translation.HyMt2ModelManager
import ca.rivulet.triptranslate.translation.ModelProfile
import ca.rivulet.triptranslate.tts.TtsEngine
import ca.rivulet.triptranslate.ui.theme.ThemeMode
import ca.rivulet.triptranslate.ui.utils.LanguageUtils
import ca.rivulet.triptranslate.ui.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val availableVoicesEn by viewModel.availableVoicesEn.collectAsStateWithLifecycle()
    val availableVoicesTarget by viewModel.availableVoicesTarget.collectAsStateWithLifecycle()
    val ttsStatusEn by viewModel.ttsStatusEn.collectAsStateWithLifecycle()
    val ttsStatusTarget by viewModel.ttsStatusTarget.collectAsStateWithLifecycle()
    val modelStatus by viewModel.modelStatus.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.title_settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // 1. Language settings (Always English <-> Chinese or Russian)
            SectionHeader("Translation Language")

            LanguageDropdown(
                label = "Target Language (translates with English)",
                selected = settings.targetLanguage,
                languages = LanguageUtils.targetLanguages,
                onSelect = { viewModel.updateTargetLanguage(it) }
            )

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Speech and text translate bidirectionally between English and ${LanguageUtils.displayName(settings.targetLanguage)}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            // 2. TTS Voice & Speech Synthesis settings
            SectionHeader(stringResource(R.string.section_tts))

            val targetLangName = if (settings.targetLanguage.startsWith("ru", ignoreCase = true)) "Russian" else "Chinese"

            VoiceStatusCard(
                languageName = "English",
                status = ttsStatusEn,
                selectedVoice = settings.ttsVoiceFor("en"),
                voices = availableVoicesEn,
                onSelect = { viewModel.updateTtsVoiceEn(it) },
                onPreview = { viewModel.previewVoiceEn() }
            )

            Spacer(modifier = Modifier.height(8.dp))

            VoiceStatusCard(
                languageName = targetLangName,
                status = ttsStatusTarget,
                selectedVoice = settings.ttsVoiceFor(settings.targetLanguage),
                voices = availableVoicesTarget,
                onSelect = { viewModel.updateTtsVoiceTarget(it) },
                onPreview = { viewModel.previewVoiceTarget() }
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = { viewModel.openSystemTtsSettings(context) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Install / Download Voices in System Settings")
            }

            Spacer(modifier = Modifier.height(10.dp))

            SliderSetting(
                label = stringResource(R.string.label_speech_speed),
                value = settings.ttsSpeed,
                valueRange = 0.5f..2.0f,
                onValueChange = { viewModel.updateTtsSpeed(it) }
            )

            SliderSetting(
                label = stringResource(R.string.label_pitch),
                value = settings.ttsPitch,
                valueRange = 0.5f..2.0f,
                onValueChange = { viewModel.updateTtsPitch(it) }
            )

            SliderSetting(
                label = stringResource(R.string.label_tts_volume),
                value = settings.ttsVolume,
                valueRange = 0.1f..1.0f,
                onValueChange = { viewModel.updateTtsVolume(it) }
            )

            Spacer(modifier = Modifier.height(8.dp))

            SwitchSetting(
                label = stringResource(R.string.label_auto_speak),
                checked = settings.autoSpeak,
                onCheckedChange = { viewModel.updateAutoSpeak(it) }
            )

            SwitchSetting(
                label = stringResource(R.string.label_mute_mic_during_tts),
                checked = settings.muteMicDuringTts,
                onCheckedChange = { viewModel.updateMuteMicDuringTts(it) }
            )

            SwitchSetting(
                label = stringResource(R.string.label_duck_audio),
                checked = settings.duckAudio,
                onCheckedChange = { viewModel.updateDuckAudio(it) }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            // 3. Theme
            SectionHeader(stringResource(R.string.section_theme))
            ThemeSelector(
                selected = settings.themeMode,
                onSelect = { viewModel.updateThemeMode(it) }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            // 4. Offline Translation Model
            SectionHeader("Offline Translation Model")
            ModelProfileSetting(
                selectedProfile = settings.modelProfile,
                optimalProfile = viewModel.optimalProfile,
                isLowRam = viewModel.isLowRamDevice,
                modelStatus = modelStatus,
                onSelect = { viewModel.updateModelProfile(it) },
                onDownload = { viewModel.downloadModel() },
                onDelete = { viewModel.deleteDownloadedModels() }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            // 5. Diagnostics
            SectionHeader(stringResource(R.string.section_diagnostics))

            SwitchSetting(
                label = stringResource(R.string.label_record_audio_wav),
                checked = settings.audioDiagnostics,
                onCheckedChange = { viewModel.updateAudioDiagnostics(it) }
            )

            if (settings.audioDiagnostics) {
                val dirPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocumentTree()
                ) { uri ->
                    if (uri != null) {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        )
                        viewModel.updateDiagOutputDir(uri.toString())
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { dirPickerLauncher.launch(null) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.action_choose_output_dir))
                    }
                    if (settings.diagOutputDir.isNotBlank()) {
                        TextButton(onClick = { viewModel.updateDiagOutputDir("") }) {
                            Text(stringResource(R.string.action_reset))
                        }
                    }
                }

                val displayPath = if (settings.diagOutputDir.isBlank()) {
                    stringResource(R.string.diag_default_path, context.packageName)
                } else {
                    val decoded = settings.diagOutputDir.toUri().lastPathSegment
                        ?.replace("primary:", "/storage/emulated/0/")
                        ?: settings.diagOutputDir
                    stringResource(R.string.diag_custom_path, decoded)
                }
                Text(
                    text = displayPath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            // 6. About
            SectionHeader(stringResource(R.string.section_about))
            Text(
                text = stringResource(R.string.label_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 8.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguageDropdown(
    label: String,
    selected: String,
    languages: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = languages.toMap()[selected] ?: selected.uppercase()

    Column {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(4.dp))
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
        ) {
            OutlinedTextField(
                value = "$selectedName (${selected.uppercase()})",
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                languages.forEach { (code, name) ->
                    DropdownMenuItem(
                        text = { Text("$name (${code.uppercase()})") },
                        onClick = {
                            onSelect(code)
                            expanded = false
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VoiceStatusCard(
    languageName: String,
    status: TtsEngine.TtsVoiceStatus,
    selectedVoice: String,
    voices: List<TtsEngine.TtsVoiceInfo>,
    onSelect: (String) -> Unit,
    onPreview: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$languageName Voice (TTS)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                val (statusText, statusColor) = when (status) {
                    TtsEngine.TtsVoiceStatus.INSTALLED -> "Installed (${voices.size.coerceAtLeast(1)} voices)" to MaterialTheme.colorScheme.primary
                    TtsEngine.TtsVoiceStatus.MISSING_DATA -> "Missing voice data" to MaterialTheme.colorScheme.error
                    TtsEngine.TtsVoiceStatus.NOT_SUPPORTED -> "Not supported by TTS engine" to MaterialTheme.colorScheme.error
                    TtsEngine.TtsVoiceStatus.UNKNOWN -> "Checking..." to MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                var expanded by remember { mutableStateOf(false) }
                val currentVoiceName = voices.firstOrNull { it.id == selectedVoice }?.displayName
                    ?: voices.firstOrNull { it.id.isEmpty() }?.displayName
                    ?: stringResource(R.string.tts_voice_default)

                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                    modifier = Modifier.weight(1f),
                ) {
                    OutlinedTextField(
                        value = currentVoiceName,
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                    ) {
                        voices.forEach { voice ->
                            DropdownMenuItem(
                                text = { Text(voice.displayName) },
                                onClick = {
                                    onSelect(voice.id)
                                    expanded = false
                                },
                                contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onPreview,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = stringResource(R.string.action_preview_voice)
                    )
                }
            }
        }
    }
}

@Composable
private fun SliderSetting(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                "%.1f".format(value),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = 5,
        )
    }
}

@Composable
private fun SwitchSetting(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            },
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeSelector(
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        ThemeMode.entries.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = selected == mode,
                onClick = { onSelect(mode) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = ThemeMode.entries.size)
            ) {
                Text(
                    when (mode) {
                        ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                        ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                        ThemeMode.DARK -> stringResource(R.string.theme_dark)
                    }
                )
            }
        }
    }
}

@Composable
private fun ModelProfileSetting(
    selectedProfile: String,
    optimalProfile: ModelProfile,
    isLowRam: Boolean,
    modelStatus: HyMt2ModelManager.DownloadStatus,
    onSelect: (String) -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val activeSelection = when (selectedProfile.uppercase()) {
        "STANDARD" -> ModelProfile.STANDARD
        "COMPACT" -> ModelProfile.COMPACT
        else -> optimalProfile
    }

    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        val detectedText = if (isLowRam) {
            "Device has ≤ 4GB RAM (e.g. Galaxy A15). Fast / Compact (Google ML Kit) is recommended for instant translation and zero memory pressure."
        } else {
            "Device has > 4GB RAM. High Quality (LLM) profile is supported."
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = "Hardware Recommendation",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = detectedText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        ModelProfile.entries.forEach { profile ->
            val isSelected = activeSelection == profile
            val isRecommended = optimalProfile == profile

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = isSelected,
                        onClick = { onSelect(profile.id) }
                    )
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = isSelected,
                    onClick = { onSelect(profile.id) }
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = profile.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (isRecommended) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "(Recommended)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        text = profile.sizeDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Model Download & Status Box directly under Model Selector
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = when (modelStatus) {
                    is HyMt2ModelManager.DownloadStatus.Error -> MaterialTheme.colorScheme.errorContainer
                    is HyMt2ModelManager.DownloadStatus.Ready -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                when (modelStatus) {
                    is HyMt2ModelManager.DownloadStatus.NotDownloaded -> {
                        val downloadLabel = if (activeSelection.isMlKit) {
                            "Download Google ML Kit (~30 MB)"
                        } else {
                            "Download Hy-MT2 (~1.15 GB)"
                        }
                        Text(
                            text = "Model not downloaded for ${activeSelection.displayName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = onDownload,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(downloadLabel)
                        }
                    }
                    is HyMt2ModelManager.DownloadStatus.Downloading -> {
                        val pct = if (modelStatus.total > 0) (modelStatus.downloaded.toFloat() / modelStatus.total * 100).toInt() else 0
                        Text(
                            text = "Downloading ${modelStatus.profile.displayName} ($pct%)...",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { if (modelStatus.total > 0) modelStatus.downloaded.toFloat() / modelStatus.total else 0f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is HyMt2ModelManager.DownloadStatus.Ready -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${activeSelection.displayName} Ready",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            TextButton(onClick = onDelete) {
                                Text("Clear Cache", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    is HyMt2ModelManager.DownloadStatus.Error -> {
                        Text(
                            text = "Download error: ${modelStatus.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FilledTonalButton(
                            onClick = onDownload,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Retry Download")
                        }
                    }
                }
            }
        }
    }
}
