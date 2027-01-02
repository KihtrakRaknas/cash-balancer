@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.cashbalancer.app.scanner

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.refTo
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.CoreGraphics.CGImageCreateWithImageInRect
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSData
import platform.Foundation.create
import platform.ImageIO.kCGImagePropertyOrientationUp
import platform.UIKit.UIImage
import platform.UIKit.UIImagePNGRepresentation
import platform.Vision.VNImageRequestHandler
import platform.Vision.VNRecognizeTextRequest
import platform.Vision.VNRecognizedText
import platform.Vision.VNRecognizedTextObservation
import platform.Vision.VNRequestTextRecognitionLevelAccurate
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.posix.QOS_CLASS_USER_INITIATED
import platform.posix.memcpy
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min

actual fun platformOcrEngineName(): String = "Apple Vision"

actual suspend fun recognizeTextOnPage(
    jpegBytes: ByteArray,
    pageIndex: Int,
): Result<List<OcrWordToken>> = suspendCancellableCoroutine { cont ->
    dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INITIATED.toLong(), 0u)) {
        val result = runCatching {
            val nsData = jpegBytes.toNSData()
            val uiImage = UIImage.imageWithData(nsData)
                ?: throw IllegalArgumentException("Could not decode receipt image.")
            val cgImage = uiImage.CGImage
                ?: throw IllegalArgumentException("Missing CGImage backing.")

            val request = VNRecognizeTextRequest()
            request.recognitionLevel = VNRequestTextRecognitionLevelAccurate
            request.usesLanguageCorrection = false
            request.minimumTextHeight = 0.008f

            val handler = VNImageRequestHandler(
                cGImage = cgImage,
                orientation = kCGImagePropertyOrientationUp,
                options = emptyMap<Any?, Any>(),
            )
            handler.performRequests(listOf(request), error = null)

            val tokens = mutableListOf<OcrWordToken>()
            val obsList = request.results.orEmpty()
            for (rawObs in obsList) {
                val obs = rawObs as? VNRecognizedTextObservation ?: continue
                val cands = obs.topCandidates(3uL).mapNotNull { it as? VNRecognizedText }
                val top = cands.firstOrNull() ?: continue
                val candStrings = cands.map { it.string.trim() }.filter { it.isNotEmpty() }
                if (candStrings.isEmpty()) continue

                val (bx, by, bw, bh) = obs.boundingBox.useContents {
                    listOf(origin.x, origin.y, size.width, size.height)
                }
                val tl = obs.topLeft.useContents { NormalizedPoint(x, 1.0 - y) }
                val tr = obs.topRight.useContents { NormalizedPoint(x, 1.0 - y) }
                val br = obs.bottomRight.useContents { NormalizedPoint(x, 1.0 - y) }
                val bl = obs.bottomLeft.useContents { NormalizedPoint(x, 1.0 - y) }

                val nx = bx.coerceIn(0.0, 1.0)
                val ny = (1.0 - (by + bh)).coerceIn(0.0, 1.0)
                val nw = bw.coerceAtLeast(1e-4)
                val nh = bh.coerceAtLeast(1e-4)

                tokens.add(
                    OcrWordToken(
                        text = candStrings.first(),
                        confidence = top.confidence.toDouble().coerceIn(0.0, 1.0),
                        polygon = listOf(tl, tr, br, bl),
                        bbox = BoundingRegion(
                            pageIndex = pageIndex,
                            x = nx,
                            y = ny,
                            width = nw,
                            height = nh,
                        ),
                        topCandidates = candStrings,
                    )
                )
            }
            tokens
        }
        if (cont.isActive) {
            cont.resume(result)
        }
    }
}

actual fun extractRowCropBitmap(
    jpegBytes: ByteArray,
    region: BoundingRegion,
): ImageBitmap? = runCatching {
    val uiImage = UIImage.imageWithData(jpegBytes.toNSData()) ?: return null
    val cgImage = uiImage.CGImage ?: return null
    val w = CGImageGetWidth(cgImage).toDouble()
    val h = CGImageGetHeight(cgImage).toDouble()
    if (w <= 0.0 || h <= 0.0) return null

    val padY = max(0.008, region.height * 0.45)
    val y0 = max(0.0, (region.y - padY) * h)
    val y1 = min(h, (region.y + region.height + padY) * h)
    val safeY0 = if (y1 <= y0 + 4.0) max(0.0, region.y * h - 10.0) else y0
    val cropH = if (y1 <= y0 + 4.0) min(h - safeY0, 24.0) else (y1 - safeY0)

    val rect = CGRectMake(0.0, safeY0, w, cropH)
    val cropped = CGImageCreateWithImageInRect(cgImage, rect) ?: return null
    try {
        val croppedUi = UIImage.imageWithCGImage(cropped)
        val pngData = UIImagePNGRepresentation(croppedUi) ?: return null
        val pngBytes = pngData.toByteArray()
        org.jetbrains.skia.Image.makeFromEncoded(pngBytes).toComposeImageBitmap()
    } finally {
        CGImageRelease(cropped)
    }
}.getOrNull()

private fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData()
    else usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = size.toULong())
    }

private fun NSData.toByteArray(): ByteArray {
    val len = length.toInt()
    if (len <= 0) return ByteArray(0)
    val ptr = bytes ?: return ByteArray(0)
    val out = ByteArray(len)
    out.usePinned { pinned ->
        memcpy(pinned.addressOf(0), ptr, length)
    }
    return out
}
