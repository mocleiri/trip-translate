package ca.rivulet.triptranslate.translation

import android.os.SystemClock
import android.util.Log
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Fast, lightweight on-device translation using Google ML Kit.
 * Uses compact neural models (~30 MB per language pack) requiring minimal RAM (<50 MB)
 * and providing ~20-50 ms translation latency on budget devices.
 */
@Singleton
class MlKitTranslator @Inject constructor() : TextTranslator {

    private val _isAvailable = MutableStateFlow(true)
    override val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private val translators = ConcurrentHashMap<String, Translator>()
    private val modelManager = RemoteModelManager.getInstance()

    private fun getTranslator(from: String, to: String): Translator {
        val sourceLang = mapToMlKitLanguage(from)
        val targetLang = mapToMlKitLanguage(to)
        val key = "$sourceLang->$targetLang"
        return translators.getOrPut(key) {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(sourceLang)
                .setTargetLanguage(targetLang)
                .build()
            Translation.getClient(options)
        }
    }

    suspend fun isModelDownloaded(from: String, to: String): Boolean = withContext(Dispatchers.IO) {
        val sourceLang = mapToMlKitLanguage(from)
        val targetLang = mapToMlKitLanguage(to)
        val sourceModel = TranslateRemoteModel.Builder(sourceLang).build()
        val targetModel = TranslateRemoteModel.Builder(targetLang).build()

        val sourceDownloaded = isSingleModelDownloaded(sourceModel)
        val targetDownloaded = isSingleModelDownloaded(targetModel)
        sourceDownloaded && targetDownloaded
    }

    private suspend fun isSingleModelDownloaded(model: TranslateRemoteModel): Boolean =
        suspendCancellableCoroutine { cont ->
            modelManager.isModelDownloaded(model)
                .addOnSuccessListener { downloaded -> cont.resume(downloaded) }
                .addOnFailureListener { error ->
                    Log.w(TAG, "Failed to check model download status for ${model.language}", error)
                    cont.resume(false)
                }
        }

    suspend fun downloadModelIfNeeded(from: String = "en", to: String = "zh"): Unit = withContext(Dispatchers.IO) {
        val translator = getTranslator(from, to)
        val conditions = DownloadConditions.Builder().build()
        suspendCancellableCoroutine { cont ->
            translator.downloadModelIfNeeded(conditions)
                .addOnSuccessListener {
                    _isAvailable.value = true
                    cont.resume(Unit)
                }
                .addOnFailureListener { error ->
                    Log.e(TAG, "ML Kit translation model download failed for $from->$to", error)
                    cont.resumeWithException(error)
                }
        }
    }

    suspend fun deleteModels(): Unit = withContext(Dispatchers.IO) {
        for (lang in listOf(TranslateLanguage.ENGLISH, TranslateLanguage.CHINESE)) {
            val model = TranslateRemoteModel.Builder(lang).build()
            suspendCancellableCoroutine<Unit> { cont ->
                modelManager.deleteDownloadedModel(model)
                    .addOnSuccessListener { cont.resume(Unit) }
                    .addOnFailureListener { cont.resume(Unit) }
            }
        }
        translators.values.forEach { it.close() }
        translators.clear()
    }

    override suspend fun translate(
        text: String,
        from: String,
        to: String,
        previousTranslation: String?,
        onToken: ((String) -> Unit)?
    ): Result<String> = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext Result.success("")
        val startedAt = SystemClock.elapsedRealtime()
        runCatching {
            val translator = getTranslator(from, to)
            // Ensure model is ready
            downloadModelIfNeeded(from, to)
            val result = suspendCancellableCoroutine<String> { cont ->
                translator.translate(text)
                    .addOnSuccessListener { translatedText ->
                        cont.resume(translatedText)
                    }
                    .addOnFailureListener { error ->
                        cont.resumeWithException(error)
                    }
            }
            onToken?.invoke(result)
            Log.i(TAG, "ML Kit translation complete durationMs=${SystemClock.elapsedRealtime() - startedAt} output=$result")
            result
        }.onFailure { error ->
            Log.e(TAG, "ML Kit translation failed durationMs=${SystemClock.elapsedRealtime() - startedAt}", error)
        }
    }

    private fun mapToMlKitLanguage(lang: String): String = when (lang.lowercase()) {
        "en", "en-us", "en-gb" -> TranslateLanguage.ENGLISH
        "zh", "zh-cn", "zh-hans", "cmn", "cmn-cn" -> TranslateLanguage.CHINESE
        "ru", "ru-ru" -> TranslateLanguage.RUSSIAN
        "es", "es-es" -> TranslateLanguage.SPANISH
        "fr", "fr-fr" -> TranslateLanguage.FRENCH
        "ja", "ja-jp" -> TranslateLanguage.JAPANESE
        "ko", "ko-kr" -> TranslateLanguage.KOREAN
        "de", "de-de" -> TranslateLanguage.GERMAN
        else -> TranslateLanguage.fromLanguageTag(lang) ?: TranslateLanguage.ENGLISH
    }

    fun close() {
        translators.values.forEach { it.close() }
        translators.clear()
    }

    companion object {
        private const val TAG = "MlKitTranslator"
    }
}
