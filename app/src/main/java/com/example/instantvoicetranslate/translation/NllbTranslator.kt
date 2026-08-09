package com.example.instantvoicetranslate.translation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Temporary compatibility shell while llama.cpp replaces the NLLB backend. */
@Singleton
class NllbTranslator @Inject constructor() : TextTranslator {
    private val _isAvailable = MutableStateFlow(false)
    override val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    val isInitialized: Boolean = false

    suspend fun initialize() {
        throw IllegalStateException("NLLB/ONNX translation has been removed; llama.cpp is not integrated yet")
    }

    override suspend fun translate(
        text: String,
        from: String,
        to: String,
        previousTranslation: String?,
        onToken: ((String) -> Unit)?
    ): Result<String> {
        return Result.failure(IllegalStateException("Offline translation is unavailable until llama.cpp is integrated"))
    }

    fun release() = Unit
}
