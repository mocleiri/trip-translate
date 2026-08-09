package com.example.instantvoicetranslate.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Captures one complete display frame and releases every capture resource before returning. */
suspend fun captureScreen(projection: MediaProjection, context: Context): Bitmap? {
    val metrics = DisplayMetrics()
    @Suppress("DEPRECATION")
    (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
    val width = metrics.widthPixels
    val height = metrics.heightPixels
    val thread = HandlerThread("ScreenOcrCapture").apply { start() }
    val handler = Handler(thread.looper)
    val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
    val projectionCallback = object : MediaProjection.Callback() {}
    projection.registerCallback(projectionCallback, handler)
    var display: android.hardware.display.VirtualDisplay? = null
    return try {
        display = projection.createVirtualDisplay(
            "InstantVoiceTranslateScreenOcr",
            width,
            height,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler,
        )
        awaitFrame(reader, handler)
    } finally {
        reader.setOnImageAvailableListener(null, null)
        display?.release()
        reader.close()
        projection.unregisterCallback(projectionCallback)
        thread.quitSafely()
    }
}

private suspend fun awaitFrame(reader: ImageReader, handler: Handler): Bitmap? =
    suspendCancellableCoroutine { continuation ->
        reader.setOnImageAvailableListener({ source ->
            val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
            val bitmap = try {
                image.toBitmap()
            } finally {
                image.close()
            }
            if (continuation.isActive) continuation.resume(bitmap)
        }, handler)
        continuation.invokeOnCancellation {
            reader.setOnImageAvailableListener(null, null)
        }
    }

private fun Image.toBitmap(): Bitmap {
    val plane = planes[0]
    val pixelStride = plane.pixelStride
    val rowPadding = plane.rowStride - pixelStride * width
    val paddedWidth = width + rowPadding / pixelStride
    val padded = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
    padded.copyPixelsFromBuffer(plane.buffer)
    return if (paddedWidth == width) padded else Bitmap.createBitmap(padded, 0, 0, width, height).also {
        padded.recycle()
    }
}
