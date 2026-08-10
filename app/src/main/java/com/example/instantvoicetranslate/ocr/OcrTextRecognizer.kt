package com.example.instantvoicetranslate.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrTextBlock(
    val text: String,
    val bounds: Rect?,
    val confidence: Float?,
)

/** On-device ML Kit OCR, routed to Chinese or Latin recognition by source language. */
@Singleton
class OcrTextRecognizer @Inject constructor() {
    private val latinRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val chineseRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    suspend fun recognize(bitmap: Bitmap, sourceLanguage: String): List<OcrTextBlock> {
        val recognizer = if (sourceLanguage.startsWith("zh", ignoreCase = true)) {
            chineseRecognizer
        } else {
            latinRecognizer
        }
        val result = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        return result.textBlocks.flatMap { block ->
            block.lines.flatMap { line ->
                if (line.elements.isNotEmpty()) {
                    line.elements.map { element ->
                        OcrTextBlock(
                            text = element.text.trim(),
                            bounds = element.boundingBox ?: line.boundingBox,
                            confidence = element.confidence ?: line.confidence,
                        )
                    }
                } else {
                    listOf(
                        OcrTextBlock(
                            text = line.text.trim(),
                            bounds = line.boundingBox,
                            confidence = line.confidence,
                        )
                    )
                }
            }
        }.filter { it.text.isNotBlank() }
    }

}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { result ->
        if (continuation.isActive) continuation.resume(result)
    }
    addOnFailureListener { error ->
        if (continuation.isActive) continuation.resumeWithException(error)
    }
    addOnCanceledListener { continuation.cancel() }
}
