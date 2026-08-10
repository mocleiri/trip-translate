package com.example.instantvoicetranslate.translation

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Location and basic integrity checks for the Hy-MT2 GGUF used by llama.cpp. */
@Singleton
class HyMt2ModelManager @Inject constructor(
    @ApplicationContext context: Context,
) {
    companion object {
        const val FILE_NAME = "Hy-MT2-1.8B.i1-Q4_0.gguf"
        const val DOWNLOAD_URL =
            "https://huggingface.co/mradermacher/Hy-MT2-1.8B-i1-GGUF/resolve/main/$FILE_NAME"
        private const val MIN_SIZE_BYTES = 900L * 1024L * 1024L
    }

    val modelFile: File = File(File(context.filesDir, "models/llama"), FILE_NAME)
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
    private val _status = MutableStateFlow<DownloadStatus>(DownloadStatus.NotDownloaded)
    val status: StateFlow<DownloadStatus> = _status.asStateFlow()

    init {
        if (isInstalled()) _status.value = DownloadStatus.Ready
    }

    sealed interface DownloadStatus {
        data object NotDownloaded : DownloadStatus
        data class Downloading(val downloaded: Long, val total: Long) : DownloadStatus
        data object Ready : DownloadStatus
        data class Error(val message: String) : DownloadStatus
    }

    fun isInstalled(): Boolean = validate()?.isEmpty() == true

    fun delete() {
        modelFile.delete()
        File(modelFile.parentFile, "$FILE_NAME.download").delete()
        _status.value = DownloadStatus.NotDownloaded
    }

    suspend fun downloadIfNeeded(): File = withContext(Dispatchers.IO) {
        if (isInstalled()) {
            _status.value = DownloadStatus.Ready
            return@withContext modelFile
        }

        modelFile.parentFile?.mkdirs()
        val tempFile = File(modelFile.parentFile, "$FILE_NAME.download")
        val resumeFrom = if (tempFile.exists()) tempFile.length() else 0L
        val request = Request.Builder().url(DOWNLOAD_URL).apply {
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
                            _status.value = DownloadStatus.Downloading(downloaded, total)
                        }
                    }
                }
            }
            check(validateFile(tempFile).isEmpty()) { "Downloaded file is not a valid Hy-MT2 GGUF" }
            if (modelFile.exists()) modelFile.delete()
            check(tempFile.renameTo(modelFile)) { "Could not install downloaded model" }
            _status.value = DownloadStatus.Ready
            modelFile
        } catch (error: Throwable) {
            _status.value = DownloadStatus.Error(error.message ?: "Model download failed")
            throw error
        }
    }

    fun validate(): List<String>? {
        return if (!modelFile.isFile) null else validateFile(modelFile)
    }

    private fun validateFile(file: File): List<String> {
        if (!file.isFile) return listOf("file does not exist")
        if (file.length() < MIN_SIZE_BYTES) return listOf("file is smaller than expected")
        file.inputStream().use { input ->
            val magic = ByteArray(4)
            if (input.read(magic) != 4 || String(magic, Charsets.US_ASCII) != "GGUF") {
                return listOf("missing GGUF header")
            }
        }
        return emptyList()
    }
}
