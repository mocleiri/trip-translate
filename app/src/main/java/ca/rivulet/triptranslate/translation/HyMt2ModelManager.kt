package ca.rivulet.triptranslate.translation

import android.app.ActivityManager
import android.content.Context
import ca.rivulet.triptranslate.data.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Hardware-adaptive translation model profiles.
 */
enum class ModelProfile(
    val id: String,
    val fileName: String,
    val downloadUrl: String,
    val minSizeBytes: Long,
    val defaultContextSize: Int,
    val defaultDecodeThreads: Int,
    val defaultPromptThreads: Int,
    val displayName: String,
    val sizeDescription: String,
    val isMlKit: Boolean = false,
) {
    STANDARD(
        id = "STANDARD",
        fileName = "Hy-MT2-1.8B.i1-Q4_0.gguf",
        downloadUrl = "https://huggingface.co/mradermacher/Hy-MT2-1.8B-i1-GGUF/resolve/main/Hy-MT2-1.8B.i1-Q4_0.gguf",
        minSizeBytes = 900L * 1024L * 1024L,
        defaultContextSize = 512,
        defaultDecodeThreads = 4,
        defaultPromptThreads = 6,
        displayName = "High Quality (LLM)",
        sizeDescription = "Hy-MT2 1.8B (~1.15 GB) • For 6GB+ RAM devices",
        isMlKit = false,
    ),
    COMPACT(
        id = "COMPACT",
        fileName = "google-mlkit-translate",
        downloadUrl = "",
        minSizeBytes = 0L,
        defaultContextSize = 0,
        defaultDecodeThreads = 0,
        defaultPromptThreads = 0,
        displayName = "Fast / Compact (Google ML Kit)",
        sizeDescription = "Google ML Kit (~30 MB) • Instant translation for ≤ 4GB devices",
        isMlKit = true,
    );

    companion object {
        fun fromId(id: String): ModelProfile = when (id.uppercase()) {
            "COMPACT" -> COMPACT
            "STANDARD" -> STANDARD
            else -> COMPACT
        }
    }
}

/** Location, hardware adaptation, and integrity checks for the translation backends. */
@Singleton
class HyMt2ModelManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val mlKitTranslatorProvider: Provider<MlKitTranslator>,
) {
    companion object {
        fun isLowRamDevice(context: Context): Boolean {
            val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            actManager?.getMemoryInfo(memInfo)
            val totalGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
            return totalGb <= 4.5 || actManager?.isLowRamDevice == true
        }

        fun detectOptimalProfile(context: Context): ModelProfile {
            return if (isLowRamDevice(context)) ModelProfile.COMPACT else ModelProfile.STANDARD
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val _status = MutableStateFlow<DownloadStatus>(DownloadStatus.NotDownloaded)
    val status: StateFlow<DownloadStatus> = _status.asStateFlow()

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        managerScope.launch {
            settingsRepository.settings.collect {
                if (_status.value !is DownloadStatus.Downloading) {
                    refreshStatus()
                }
            }
        }
    }

    suspend fun refreshStatus(): DownloadStatus = withContext(Dispatchers.IO) {
        val profile = getActiveProfile()
        val installed = isInstalled(profile)
        val newStatus = if (installed) DownloadStatus.Ready else DownloadStatus.NotDownloaded
        if (_status.value !is DownloadStatus.Downloading) {
            _status.value = newStatus
        }
        newStatus
    }

    sealed interface DownloadStatus {
        data object NotDownloaded : DownloadStatus
        data class Downloading(val downloaded: Long, val total: Long, val profile: ModelProfile) : DownloadStatus
        data object Ready : DownloadStatus
        data class Error(val message: String) : DownloadStatus
    }

    fun getModelFile(profile: ModelProfile): File =
        File(File(context.filesDir, "models/llama"), profile.fileName)

    suspend fun getActiveProfile(): ModelProfile {
        val pref = settingsRepository.settings.first().modelProfile
        return when (pref.uppercase()) {
            "STANDARD" -> ModelProfile.STANDARD
            "COMPACT" -> ModelProfile.COMPACT
            else -> detectOptimalProfile(context)
        }
    }

    suspend fun isInstalled(profile: ModelProfile): Boolean {
        val targetLang = settingsRepository.settings.first().targetLanguage
        return if (profile.isMlKit) {
            mlKitTranslatorProvider.get().isModelDownloaded("en", targetLang)
        } else {
            validate(profile)?.isEmpty() == true
        }
    }

    suspend fun isInstalled(): Boolean =
        isInstalled(getActiveProfile())

    suspend fun delete(profile: ModelProfile) = withContext(Dispatchers.IO) {
        if (profile.isMlKit) {
            mlKitTranslatorProvider.get().deleteModels()
        } else {
            val file = getModelFile(profile)
            file.delete()
            File(file.parentFile, "${profile.fileName}.download").delete()
        }
        _status.value = DownloadStatus.NotDownloaded
    }

    suspend fun delete() {
        for (profile in ModelProfile.entries) {
            delete(profile)
        }
    }

    suspend fun downloadIfNeeded(): File = withContext(Dispatchers.IO) {
        val profile = getActiveProfile()
        val targetFile = getModelFile(profile)

        if (isInstalled(profile)) {
            _status.value = DownloadStatus.Ready
            return@withContext targetFile
        }

        if (profile.isMlKit) {
            val targetLang = settingsRepository.settings.first().targetLanguage
            _status.value = DownloadStatus.Downloading(10L, 30L, profile)
            try {
                mlKitTranslatorProvider.get().downloadModelIfNeeded("en", targetLang)
                _status.value = DownloadStatus.Downloading(20L, 30L, profile)
                mlKitTranslatorProvider.get().downloadModelIfNeeded(targetLang, "en")
                _status.value = DownloadStatus.Ready
                return@withContext targetFile
            } catch (error: Throwable) {
                _status.value = DownloadStatus.Error(error.message ?: "Google ML Kit model download failed")
                throw error
            }
        }

        targetFile.parentFile?.mkdirs()
        val tempFile = File(targetFile.parentFile, "${profile.fileName}.download")
        val resumeFrom = if (tempFile.exists()) tempFile.length() else 0L
        val request = Request.Builder().url(profile.downloadUrl).apply {
            if (resumeFrom > 0L) header("Range", "bytes=$resumeFrom-")
        }.build()

        try {
            client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "Model download failed: HTTP ${response.code}" }
                val append = resumeFrom > 0L && response.code == 206
                val startingBytes = if (append) resumeFrom else 0L
                if (!append && tempFile.exists()) tempFile.delete()
                val body = response.body
                val total = body.contentLength().let { if (it > 0) it + startingBytes else -1L }
                FileOutputStream(tempFile, append).use { output ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(1024 * 1024)
                        var downloaded = startingBytes
                        var count: Int
                        while (input.read(buffer).also { count = it } != -1) {
                            output.write(buffer, 0, count)
                            downloaded += count
                            _status.value = DownloadStatus.Downloading(downloaded, total, profile)
                        }
                    }
                }
            }
            check(validateFile(tempFile, profile.minSizeBytes).isEmpty()) { "Downloaded file is not a valid Hy-MT2 GGUF" }
            if (targetFile.exists()) targetFile.delete()
            check(tempFile.renameTo(targetFile)) { "Could not install downloaded model" }
            _status.value = DownloadStatus.Ready
            targetFile
        } catch (error: Throwable) {
            _status.value = DownloadStatus.Error(error.message ?: "Model download failed")
            throw error
        }
    }

    fun validate(profile: ModelProfile): List<String>? {
        val file = getModelFile(profile)
        return if (!file.isFile) null else validateFile(file, profile.minSizeBytes)
    }

    private fun validateFile(file: File, minSizeBytes: Long): List<String> {
        if (!file.isFile) return listOf("file does not exist")
        if (file.length() < minSizeBytes) return listOf("file is smaller than expected")
        file.inputStream().use { input ->
            val magic = ByteArray(4)
            if (input.read(magic) != 4 || String(magic, Charsets.US_ASCII) != "GGUF") {
                return listOf("missing GGUF header")
            }
        }
        return emptyList()
    }
}
