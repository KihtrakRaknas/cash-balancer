package com.cashbalancer.app.scanner

/**
 * Normalized `[0, 1]` point in top-left origin of the upright page image.
 */
data class NormalizedPoint(
    val x: Double,
    val y: Double,
)

/**
 * Normalized `[0, 1]` bounding rectangle in top-left origin of the upright page image.
 */
data class BoundingRegion(
    val pageIndex: Int,
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
)

enum class ReviewConfidence {
    VERIFIED,
    NEEDS_REVIEW,
    MANUAL_EDIT,
}

enum class AdjustmentKind {
    TAX,
    TIP,
    FEE,
    DISCOUNT,
}

enum class ReconciliationState {
    VERIFIED,
    NEEDS_REVIEW,
    UNRECONCILED,
}

enum class CoarseZone {
    HEADER,
    BODY,
    SUMMARY,
    FOOTER,
}

enum class ClassifiedKind {
    ITEM,
    MODIFIER,
    ITEM_DISCOUNT,
    ORDER_DISCOUNT,
    SUBTOTAL,
    TAX,
    TIP,
    FEE,
    TOTAL,
    IGNORE,
}

data class ReceiptPipelineConfig(
    val enableRansacDeskew: Boolean = true,
    val enableMultipageStitch: Boolean = true,
    val enableTrapFilter: Boolean = true,
    val enablePass1SubtotalGuard: Boolean = true,
    val enablePass2TrapLeak: Boolean = true,
    val enablePass3InclusiveModifiers: Boolean = true,
    val enablePass4OcrDigitRepair: Boolean = true,
)

/**
 * Raw OCR token emitted by a platform OCR engine (`VNRecognizeTextRequest` on iOS/macOS,
 * ML Kit Text Recognition v2 on Android, or `tesseract` fallback on Linux/Windows).
 * Coordinates use normalized `[0, 1]` top-left origin.
 */
data class OcrWordToken(
    val text: String,
    val confidence: Double,
    val polygon: List<NormalizedPoint>,
    val bbox: BoundingRegion,
    val topCandidates: List<String> = listOf(text),
)

/**
 * Physical receipt scanline row annotated deterministically by Stages 2–4.
 */
data class ScanlineRow(
    var lineId: String,
    var lineNumber: Int,
    val pageIndex: Int,
    val rawText: String,
    var cleanDescription: String = "",
    val ySkewCorrected: Double,
    val xMin: Double,
    val xMax: Double,
    val confidence: Double,
    val bbox: BoundingRegion,
    // Stage 3 deterministic annotations
    var amountCents: Long? = null,
    var alternateAmountsCents: List<Long> = emptyList(),
    var priceTokenText: String? = null,
    var priceConfidence: Double = 1.0,
    var taxFlag: String? = null,
    var currencyHint: String? = null,
    var quantityExpr: Int? = null,
    var unitPriceCents: Long? = null,
    var weightExpr: String? = null,
    var trapCandidate: Boolean = false,
    var trapReason: String? = null,
    var zone: CoarseZone = CoarseZone.BODY,
    // Stage 4 Tier 2 FSM decision
    var fsmKind: ClassifiedKind = ClassifiedKind.IGNORE,
    var fsmNote: String? = null,
    var parentLineId: String? = null,
)

data class ExtractedModifier(
    val lineId: String,
    val title: String,
    val amountCents: Long = 0L,
    var isPriceIncludedInParent: Boolean = false,
)

data class ExtractedLineItem(
    val id: String,
    val sourceLineIds: MutableList<String> = mutableListOf(),
    var title: String,
    var quantity: Int = 1,
    var unitPriceCents: Long? = null,
    var amountCents: Long,
    var rawAmountCents: Long? = null,
    var itemDiscountCents: Long = 0L,
    val modifiers: MutableList<ExtractedModifier> = mutableListOf(),
    var notes: String? = null,
    var taxFlag: String? = null,
    var rawOcrLine: String? = null,
    var rawOcrPrice: String? = null,
    var confidence: ReviewConfidence = ReviewConfidence.VERIFIED,
    var confidenceReason: String? = null,
    var cropRegion: BoundingRegion? = null,
)

data class ExtractedAdjustment(
    val id: String,
    val sourceLineIds: MutableList<String> = mutableListOf(),
    val kind: AdjustmentKind,
    val label: String,
    var amountCents: Long,
    var confidence: ReviewConfidence = ReviewConfidence.VERIFIED,
    var confidenceReason: String? = null,
    var cropRegion: BoundingRegion? = null,
)

data class RepairLogEntry(
    val passName: String,
    val description: String,
    val affectedLineIds: List<String> = emptyList(),
    val deltaBeforeCents: Long,
    val deltaAfterCents: Long,
)

data class StitchReport(
    val pagesProcessed: Int,
    val duplicatesRemoved: Int = 0,
    val droppedLineTexts: List<String> = emptyList(),
)

/**
 * Canonical extraction draft matching the design doc's `ExtractedReceiptDraft` contract.
 * All monetary fields use exact `Long` (`Int64`) minor units.
 */
data class ExtractedReceiptDraft(
    val receiptId: String,
    val merchantName: String? = null,
    val transactionDateIso: String? = null,
    val currencyCode: String = "USD",
    val items: MutableList<ExtractedLineItem> = mutableListOf(),
    val adjustments: MutableList<ExtractedAdjustment> = mutableListOf(),
    var scannedSubtotalCents: Long? = null,
    var scannedTotalCents: Long? = null,
    var computedSubtotalCents: Long = 0L,
    var computedTotalCents: Long = 0L,
    var subtotalDeltaCents: Long? = null,
    var reconciliationDeltaCents: Long = 0L,
    var reconciliationState: ReconciliationState = ReconciliationState.VERIFIED,
    var handwrittenTipDetected: Boolean = false,
    var extractionTierUsed: Int = 2, // 2 = deterministic fallback, 3 = manual fallback
)

data class ReceiptPipelineResult(
    val draft: ExtractedReceiptDraft,
    val stitchReport: StitchReport,
    val scanlines: List<ScanlineRow>,
    val repairs: List<RepairLogEntry>,
    val skewAngleDeg: Double = 0.0,
    val ocrEngineName: String = "none",
    val fallbackReason: String? = null,
)

/**
 * Optional local-only OCR review metadata stored on `ReceiptDraft` during Step 1 review
 * (never uploaded to the backend).
 */
data class ReceiptExtractionMeta(
    val scannedTotalMinor: Long? = null,
    val scannedSubtotalMinor: Long? = null,
    val reconciliationDeltaMinor: Long = 0L,
    val reconciliationState: ReconciliationState = ReconciliationState.VERIFIED,
    val handwrittenTipDetected: Boolean = false,
    val extractionTierUsed: Int = 2,
    val repairsCount: Int = 0,
    val ocrEngineName: String = "none",
)
