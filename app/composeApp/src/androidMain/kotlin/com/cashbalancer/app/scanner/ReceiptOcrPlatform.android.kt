package com.cashbalancer.app.scanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min

actual fun platformOcrEngineName(): String = "ML Kit"

actual suspend fun recognizeTextOnPage(
    jpegBytes: ByteArray,
    pageIndex: Int,
): Result<List<OcrWordToken>> {
    val bitmap = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
        ?: return Result.failure(IllegalArgumentException("Could not decode receipt image."))
    val imgW = bitmap.width.coerceAtLeast(1).toDouble()
    val imgH = bitmap.height.coerceAtLeast(1).toDouble()
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    return try {
        suspendCancellableCoroutine { cont ->
            val input = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(input)
                .addOnSuccessListener { visionText ->
                    val tokens = mutableListOf<OcrWordToken>()
                    for (block in visionText.textBlocks) {
                        for (line in block.lines) {
                            val lineConf = line.confidence.toDouble().let { if (it in 0.0..1.0) it else 0.90 }
                            for (el in line.elements) {
                                val text = el.text.trim()
                                val box = el.boundingBox ?: continue
                                if (text.isEmpty()) continue
                                val nx = (box.left / imgW).coerceIn(0.0, 1.0)
                                val ny = (box.top / imgH).coerceIn(0.0, 1.0)
                                val nw = (box.width() / imgW).coerceAtLeast(1e-4)
                                val nh = (box.height() / imgH).coerceAtLeast(1e-4)
                                val poly = el.cornerPoints?.takeIf { it.size == 4 }?.map { pt ->
                                    NormalizedPoint(
                                        x = (pt.x / imgW).coerceIn(0.0, 1.0),
                                        y = (pt.y / imgH).coerceIn(0.0, 1.0),
                                    )
                                } ?: listOf(
                                    NormalizedPoint(nx, ny),
                                    NormalizedPoint(nx + nw, ny),
                                    NormalizedPoint(nx + nw, ny + nh),
                                    NormalizedPoint(nx, ny + nh),
                                )
                                val elConf = el.confidence.toDouble().let { if (it in 0.0..1.0) it else lineConf }
                                tokens.add(
                                    OcrWordToken(
                                        text = text,
                                        confidence = elConf,
                                        polygon = poly,
                                        bbox = BoundingRegion(pageIndex, nx, ny, nw, nh),
                                        topCandidates = listOf(text),
                                    )
                                )
                            }
                        }
                    }
                    if (cont.isActive) cont.resume(Result.success(tokens))
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) cont.resume(Result.failure(err))
                }
        }
    } finally {
        runCatching { recognizer.close() }
        bitmap.recycle()
    }
}

actual fun extractRowCropBitmap(
    jpegBytes: ByteArray,
    region: BoundingRegion,
): ImageBitmap? = runCatching {
    val src = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: return null
    try {
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return null
        val padY = max(0.008, region.height * 0.45)
        val y0 = max(0, ((region.y - padY) * h).toInt())
        val y1 = min(h, ((region.y + region.height + padY) * h).toInt())
        val safeY0 = if (y1 <= y0 + 4) max(0, (region.y * h).toInt() - 10) else y0
        val cropH = (if (y1 <= y0 + 4) 24 else (y1 - safeY0)).coerceIn(1, h - safeY0)
        Bitmap.createBitmap(src, 0, safeY0, w, cropH).asImageBitmap()
    } finally {
        src.recycle()
    }
}.getOrNull()
