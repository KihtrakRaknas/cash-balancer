package com.cashbalancer.app.scanner

import androidx.compose.ui.graphics.ImageBitmap

/**
 * Multiplatform on-device OCR contract (`REC-02`: 100% local, zero external API calls).
 * - iOS: Apple `Vision` (`VNRecognizeTextRequest`, accurate, language correction off)
 * - Desktop (macOS): native Apple `Vision` helper compiled on demand (with `tesseract` CLI fallback on Linux/Windows)
 * - Android: Google ML Kit Text Recognition v2 (on-device)
 */
expect suspend fun recognizeTextOnPage(
    jpegBytes: ByteArray,
    pageIndex: Int,
): Result<List<OcrWordToken>>

/**
 * Extracts a full-width horizontal crop strip around [region] (padded vertically) directly from
 * the upright receipt JPEG bytes for inline review verification.
 */
expect fun extractRowCropBitmap(
    jpegBytes: ByteArray,
    region: BoundingRegion,
): ImageBitmap?

/**
 * Human-readable diagnostic identifier for the active platform OCR engine.
 */
expect fun platformOcrEngineName(): String
