package ca.rivulet.triptranslate.translation

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Translation adapter that will host Hy-MT2 GGUF once the native backend is added. */
@Singleton
class LlamaCppTranslator @Inject constructor(
    private val engine: LlamaCppEngine,
    private val modelManager: HyMt2ModelManager,
) : TextTranslator {
    private val _isAvailable = MutableStateFlow(false)
    override val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    suspend fun loadModel(modelFile: File) = withContext(Dispatchers.IO) {
        val activeProfile = modelManager.getActiveProfile()
        engine.load(
            modelFile = modelFile,
            contextSize = activeProfile.defaultContextSize,
            threads = activeProfile.defaultDecodeThreads,
            promptThreads = activeProfile.defaultPromptThreads
        )
        _isAvailable.value = true
    }

    override suspend fun translate(
        text: String,
        from: String,
        to: String,
        previousTranslation: String?,
        onToken: ((String) -> Unit)?
    ): Result<String> = withContext(Dispatchers.Default) {
        val startedAt = SystemClock.elapsedRealtime()
        Log.i(TAG, "Translation start $from->$to inputChars=${text.length} hasPrevious=${!previousTranslation.isNullOrBlank()}")
        val result = runCatching {
            requireSupportedLanguagePair(from, to)
            val activeProfile = modelManager.getActiveProfile()
            val modelFile = modelManager.downloadIfNeeded()
            engine.useExclusive {
                if (!isLoaded) {
                    load(
                        modelFile = modelFile,
                        contextSize = activeProfile.defaultContextSize,
                        threads = activeProfile.defaultDecodeThreads,
                        promptThreads = activeProfile.defaultPromptThreads
                    )
                    _isAvailable.value = true
                }
                val prompt = buildPrompt(text, from, to)
                // Speech segments are short sentences. A bounded response keeps
                // a missed end-of-generation token from blocking the queue for
                // 256 tokens (over 40 seconds on-device).
                val hasNewline = text.contains('\n')
                val raw = if (onToken != null) {
                    val accumulated = StringBuilder()
                    engine.generateWithCachedPrefixStream(prompt.prefix, prompt.suffix, MAX_TRANSLATION_TOKENS) { piece ->
                        accumulated.append(piece)
                        val sanitized = cleanTranslationOutput(accumulated.toString(), hasNewline)
                        if (sanitized.isNotBlank()) {
                            onToken(sanitized)
                        }
                    }
                } else {
                    engine.generateWithCachedPrefix(prompt.prefix, prompt.suffix, MAX_TRANSLATION_TOKENS)
                }
                cleanTranslationOutput(raw, hasNewline)
                    .also { check(it.isNotBlank()) { "llama.cpp returned an empty translation" } }
            }
        }
        result.onSuccess { translation ->
            Log.i(
                TAG,
                "Translation complete outputChars=${translation.length} durationMs=${SystemClock.elapsedRealtime() - startedAt} output=$translation"
            )
        }.onFailure { error ->
            Log.e(TAG, "Translation failed durationMs=${SystemClock.elapsedRealtime() - startedAt}", error)
        }
        result
    }

    fun release() {
        engine.close()
        _isAvailable.value = false
    }

    private fun buildPrompt(text: String, from: String, to: String): PromptParts {
        // Each spoken phrase is translated independently. Including the last
        // result here changes the prompt prefix on every request and prevents
        // the native KV-prefix cache from being reused.
        val instruction = "Translate the following ${displayLanguage(from)} text into " +
            "${displayLanguage(to)}. Output only the translated result without any additional " +
            "explanation.\n\n"
        return PromptParts(
            prefix = "$HY_BEGIN$HY_USER$instruction",
            suffix = "$text$HY_ASSISTANT",
        )
    }

    private fun requireSupportedLanguagePair(from: String, to: String) {
        val source = normalizeLanguage(from)
        val target = normalizeLanguage(to)
        val isEnZh = setOf(source, target) == setOf("en", "zh")
        val isEnRu = setOf(source, target) == setOf("en", "ru")
        require(source != target && (isEnZh || isEnRu)) {
            "Offline translation supports English <-> Chinese and English <-> Russian"
        }
    }

    private fun normalizeLanguage(language: String): String = when (language.lowercase()) {
        "en", "en-us", "en-gb" -> "en"
        "zh", "zh-cn", "zh-hans" -> "zh"
        "ru", "ru-ru" -> "ru"
        else -> language.lowercase()
    }

    private fun displayLanguage(language: String): String = when (language.lowercase()) {
        "en", "en-us", "en-gb" -> "English"
        "zh", "zh-cn", "zh-hans" -> "Chinese"
        "ru", "ru-ru" -> "Russian"
        else -> error("Unsupported language: $language")
    }

    private fun cleanTranslationOutput(raw: String, preserveNewlines: Boolean = false): String {
        var text = raw.trim()
        for (tag in listOf(HY_BEGIN, HY_USER, HY_ASSISTANT, "<｜", "<\uFF5C", "<|")) {
            val idx = text.indexOf(tag)
            if (idx != -1) {
                text = text.substring(0, idx).trim()
            }
        }
        for (marker in listOf("\n\nExplanation:", "\n\nNote:", "\nExplanation:", "\nNote:", "\n\n翻译：", "\n翻译：")) {
            val idx = text.indexOf(marker, ignoreCase = true)
            if (idx != -1) {
                text = text.substring(0, idx).trim()
            }
        }
        if (!preserveNewlines) {
            val newlineIdx = text.indexOf('\n')
            if (newlineIdx != -1) {
                val firstLine = text.substring(0, newlineIdx).trim()
                if (firstLine.isNotBlank()) {
                    text = firstLine
                }
            }
        }
        return text
    }

    private companion object {
        const val TAG = "LlamaCppTranslator"
        const val HY_BEGIN = "<\uFF5Chy_begin\u2581of\u2581sentence\uFF5C>"
        const val HY_USER = "<\uFF5Chy_User\uFF5C>"
        const val HY_ASSISTANT = "<\uFF5Chy_Assistant\uFF5C>"
        const val MAX_TRANSLATION_TOKENS = 128
    }

    private data class PromptParts(val prefix: String, val suffix: String)
}
