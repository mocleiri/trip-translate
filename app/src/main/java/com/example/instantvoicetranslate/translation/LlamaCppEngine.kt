package com.example.instantvoicetranslate.translation

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Small Kotlin/JNI boundary for the future llama.cpp Android backend.
 *
 * Native loading is deliberately lazy: builds without the native artifact stay
 * installable, while callers receive a useful error instead of a startup crash.
 */
@Singleton
class LlamaCppEngine @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "LlamaCppEngine"
        private const val LIBRARY = "llama-android"
    }

    private var nativeHandle: Long = 0L
    private var nativeLoaded = false
    private val engineLock = ReentrantLock()

    val isLoaded: Boolean
        get() = engineLock.withLock { nativeHandle != 0L }

    /**
     * The S25 FE has 6 performance cores (1x Cortex-X4 + 5x Cortex-A720) and 4
     * efficiency cores (Cortex-A520). Using 4 threads for token generation
     * (decode) avoids synchronization stalls on the slower Little cores while
     * leaving cores free for ASR, TTS, and UI. Prompt evaluation uses 6 performance
     * threads for compute-intensive batch processing.
     */
    fun load(modelFile: File, contextSize: Int = 512, threads: Int = 4, promptThreads: Int = 6) {
        engineLock.withLock {
            require(modelFile.isFile) { "GGUF model does not exist: ${modelFile.absolutePath}" }
            loadNativeLibrary()
            check(nativeLoaded) { "llama.cpp native library is unavailable" }
            check(nativeHandle == 0L) { "A llama.cpp model is already loaded" }
            val nativeLibDir = context.applicationInfo.nativeLibraryDir
            nativeHandle = nativeLoad(
                modelFile.absolutePath,
                nativeLibDir,
                contextSize,
                threads,
                promptThreads,
            )
            check(nativeHandle != 0L) { "llama.cpp failed to load ${modelFile.name}" }
        }
    }

    fun generate(prompt: String, maxTokens: Int = 256): String {
        return engineLock.withLock {
            generateLocked(prompt, maxTokens)
        }
    }

    /** Clears the KV cache so every translation is an independent request. */
    fun reset() {
        engineLock.withLock {
            check(nativeHandle != 0L) { "No llama.cpp model is loaded" }
            nativeReset(nativeHandle)
        }
    }

    fun close() {
        engineLock.withLock {
            if (nativeHandle != 0L) {
                nativeFree(nativeHandle)
                nativeHandle = 0L
            }
        }
    }

    fun <T> useExclusive(block: LlamaCppEngine.() -> T): T = engineLock.withLock { block() }

    fun generateAfterReset(prompt: String, maxTokens: Int = 256): String = engineLock.withLock {
        check(nativeHandle != 0L) { "No llama.cpp model is loaded" }
        nativeReset(nativeHandle)
        generateLocked(prompt, maxTokens)
    }

    fun interface TokenCallback {
        fun onToken(piece: String)
    }

    /**
     * Keeps a fixed prompt prefix in the native KV cache. The suffix is still
     * an independent request: native code removes the previous suffix and its
     * generated tokens before evaluating the next one.
     */
    fun generateWithCachedPrefix(prefix: String, suffix: String, maxTokens: Int = 256): String = engineLock.withLock {
        check(nativeHandle != 0L) { "No llama.cpp model is loaded" }
        require(prefix.isNotBlank() && suffix.isNotBlank()) { "Prompt prefix and suffix must not be blank" }
        nativeGenerateWithCachedPrefix(nativeHandle, prefix, suffix, maxTokens)
    }

    /**
     * Streams generated tokens in real-time via [onToken] while maintaining
     * prompt prefix caching in the native KV cache.
     */
    fun generateWithCachedPrefixStream(
        prefix: String,
        suffix: String,
        maxTokens: Int = 256,
        onToken: (String) -> Unit,
    ): String = engineLock.withLock {
        check(nativeHandle != 0L) { "No llama.cpp model is loaded" }
        require(prefix.isNotBlank() && suffix.isNotBlank()) { "Prompt prefix and suffix must not be blank" }
        nativeGenerateWithCachedPrefixStream(nativeHandle, prefix, suffix, maxTokens, TokenCallback { onToken(it) })
    }

    private fun generateLocked(prompt: String, maxTokens: Int): String {
        check(nativeHandle != 0L) { "No llama.cpp model is loaded" }
        require(prompt.isNotBlank()) { "Prompt must not be blank" }
        return nativeGenerate(nativeHandle, prompt, maxTokens)
    }

    private fun loadNativeLibrary() {
        if (nativeLoaded) return
        try {
            System.loadLibrary(LIBRARY)
            nativeLoaded = true
        } catch (error: UnsatisfiedLinkError) {
            Log.e(TAG, "llama.cpp native library is not packaged", error)
        }
    }

    private external fun nativeLoad(
        path: String,
        nativeLibDir: String,
        contextSize: Int,
        threads: Int,
        promptThreads: Int,
    ): Long
    private external fun nativeGenerate(handle: Long, prompt: String, maxTokens: Int): String
    private external fun nativeGenerateWithCachedPrefix(
        handle: Long,
        prefix: String,
        suffix: String,
        maxTokens: Int,
    ): String
    private external fun nativeGenerateWithCachedPrefixStream(
        handle: Long,
        prefix: String,
        suffix: String,
        maxTokens: Int,
        callback: TokenCallback,
    ): String
    private external fun nativeReset(handle: Long)
    private external fun nativeFree(handle: Long)
}
