package com.cashbalancer.app.scanner

import com.cashbalancer.app.data.generateClientUuid
import com.cashbalancer.app.model.ExpenseItem
import kotlin.math.abs

/**
 * Orchestrates the Tier 2 deterministic fallback receipt-scanning pipeline (`REC-01`, `REC-02`).
 * All devices currently execute Tier 2 (no local LLM yet), gracefully degrading to Tier 3
 * manual entry if OCR returns no priced items or is unavailable on the host.
 */
object ReceiptFallbackPipeline {

    data class MappedExpenseFields(
        val title: String,
        val occurredAt: String,
        val detectedCurrency: String?,
        val items: List<ExpenseItem>,
        val taxMinor: Long,
        val tipMinor: Long,
        val discountMinor: Long,
        val meta: ReceiptExtractionMeta,
    )

    /**
     * Full 5-stage image pipeline across 1+ upright JPEG pages.
     */
    suspend fun runImagePipeline(
        pages: List<CapturedReceiptImage>,
        defaultCurrency: String = "USD",
        config: ReceiptPipelineConfig = ReceiptPipelineConfig(),
        onStage: (stageIndex: Int) -> Unit = {},
    ): ReceiptPipelineResult {
        onStage(0)
        val perPageScanlines = mutableListOf<List<ScanlineRow>>()
        var primarySkewDeg = 0.0
        var ocrErrorReason: String? = null

        for ((pageIdx, page) in pages.withIndex()) {
            val ocrResult = recognizeTextOnPage(page.jpegBytes, pageIdx)
            val tokens = ocrResult.getOrElse { err ->
                ocrErrorReason = err.message ?: "ocr_unavailable"
                emptyList()
            }
            if (tokens.isNotEmpty()) {
                val clustered = ReceiptScanlineLayout.clusterTokensIntoScanlines(
                    tokens = tokens,
                    pageIndex = pageIdx,
                    imgWidth = page.widthPx,
                    imgHeight = page.heightPx,
                    config = config,
                )
                val rows = clustered.rows
                if (pageIdx == 0) primarySkewDeg = clustered.skewAngleDeg
                // Pre-parse per-page prices temporarily so the multi-page stitcher can compare prices
                ReceiptPreParser.preparseScanlines(rows, config)
                perPageScanlines.add(rows)
            }
        }

        onStage(1)
        val stitched = ReceiptScanlineLayout.stitchMultipageScanlines(
            perPageRows = perPageScanlines,
            enableStitch = config.enableMultipageStitch,
        )
        val stitchedRows = stitched.rows
        val stitchReport = stitched.report
        // Re-run Stage 3 zone segmentation across the unified stitched receipt
        ReceiptPreParser.preparseScanlines(stitchedRows, config)

        onStage(2)
        val rawDraft = ReceiptTier2Parser.parse(
            rows = stitchedRows,
            defaultCurrency = defaultCurrency,
        )
        val reconciled = ReceiptReconciler.reconcileAndSelfHeal(
            draft = rawDraft,
            scanlines = stitchedRows,
            config = config,
        )
        val draft = reconciled.draft
        val repairs = reconciled.repairs

        val fallbackReason = if (draft.items.isEmpty()) {
            draft.extractionTierUsed = 3
            ocrErrorReason ?: "no_items_detected"
        } else {
            null
        }

        return ReceiptPipelineResult(
            draft = draft,
            stitchReport = stitchReport,
            scanlines = stitchedRows,
            repairs = repairs,
            skewAngleDeg = primarySkewDeg,
            ocrEngineName = platformOcrEngineName(),
            fallbackReason = fallbackReason,
        )
    }

    /**
     * Fast deterministic text-only entrypoint preserving leading-space indentation
     * (runs Stages 3–5 for unit tests and cached OCR fixture replay).
     */
    fun runRawTextPipeline(
        rawReceiptText: String,
        defaultCurrency: String = "USD",
        config: ReceiptPipelineConfig = ReceiptPipelineConfig(),
        lowConfidenceLines: Set<Int> = emptySet(),
    ): ReceiptPipelineResult {
        val lines = rawReceiptText.lineSequence()
            .map { it.trimEnd('\r', '\n') }
            .filter { it.isNotBlank() }
            .toList()
        val totalLines = lines.size.coerceAtLeast(1)

        val rows = lines.mapIndexed { zeroIdx, line ->
            val lineNum = zeroIdx + 1
            val leadingSpaces = line.length - line.trimStart(' ').length
            val xMin = (0.06 + leadingSpaces * 0.02).coerceAtMost(0.45)
            val yPos = lineNum.toDouble() / (totalLines + 1).toDouble()
            val conf = if (lineNum in lowConfidenceLines) 0.74 else 0.97
            ScanlineRow(
                lineId = ReceiptScanlineLayout.formatLineId(lineNum),
                lineNumber = lineNum,
                pageIndex = 0,
                rawText = line.trim(),
                ySkewCorrected = yPos,
                xMin = xMin,
                xMax = 0.92,
                confidence = conf,
                priceConfidence = conf,
                bbox = BoundingRegion(
                    pageIndex = 0,
                    x = xMin,
                    y = yPos,
                    width = 0.92 - xMin,
                    height = 0.7 / (totalLines + 1).toDouble(),
                ),
            )
        }

        ReceiptPreParser.preparseScanlines(rows, config)
        val rawDraft = ReceiptTier2Parser.parse(rows, defaultCurrency = defaultCurrency)
        val reconciled = ReceiptReconciler.reconcileAndSelfHeal(rawDraft, rows, config)
        val draft = reconciled.draft
        val repairs = reconciled.repairs
        if (draft.items.isEmpty()) {
            draft.extractionTierUsed = 3
        }

        return ReceiptPipelineResult(
            draft = draft,
            stitchReport = StitchReport(pagesProcessed = 1),
            scanlines = rows,
            repairs = repairs,
            ocrEngineName = "text-fixture",
        )
    }

    /**
     * Maps [ReceiptPipelineResult] cleanly into backend- & OpenAPI-v0.2.0-compatible `ReceiptDraft` fields:
     * - `tax` -> `taxMinor`
     * - `tip` -> `tipMinor`
     * - `discount` -> `discountMinor` (positive minor magnitude)
     * - `fee` (Service Charge, Delivery Fee, Bag Fee, etc.) -> explicit `ExpenseItem`s, since OpenAPI
     *   `Adjustments` only defines `{ taxMinor, tipMinor, discountMinor }`. This guarantees zero lost
     *   cents and exact `itemsSubtotal + taxMinor + tipMinor - discountMinor == totalMinor`.
     * - Client-only OCR metadata (`cropRegion`, `rawOcrLine`, `rawOcrPrice`, `needsCheck`) stays strictly
     *   local on the draft for review UI and is never serialized to the backend.
     */
    fun mapToExpenseFields(result: ReceiptPipelineResult): MappedExpenseFields {
        val draft = result.draft
        val lineItems = mutableListOf<ExpenseItem>()

        for (it in draft.items) {
            val cleanTitle = buildString {
                append(it.title)
                val includedMods = it.modifiers.filter { m -> m.isPriceIncludedInParent && m.amountCents > 0L }
                if (includedMods.isNotEmpty()) {
                    append(" (")
                    append(includedMods.joinToString(", ") { m -> m.title })
                    append(")")
                }
            }
            lineItems.add(
                ExpenseItem(
                    itemId = generateClientUuid(),
                    title = cleanTitle.ifBlank { "Item" },
                    amountMinor = it.amountCents.coerceAtLeast(0L),
                    quantity = it.quantity.coerceIn(1, 99),
                    rawOcrLine = it.rawOcrLine,
                    rawOcrPrice = it.rawOcrPrice,
                    needsCheck = it.confidence == ReviewConfidence.NEEDS_REVIEW,
                    cropRegion = it.cropRegion,
                )
            )
        }

        var taxMinor = 0L
        var tipMinor = 0L
        var discountMinor = 0L

        for (adj in draft.adjustments) {
            when (adj.kind) {
                AdjustmentKind.TAX -> taxMinor += adj.amountCents.coerceAtLeast(0L)
                AdjustmentKind.TIP -> tipMinor += adj.amountCents.coerceAtLeast(0L)
                AdjustmentKind.DISCOUNT -> discountMinor += abs(adj.amountCents)
                AdjustmentKind.FEE -> {
                    if (adj.amountCents > 0L) {
                        lineItems.add(
                            ExpenseItem(
                                itemId = generateClientUuid(),
                                title = adj.label.ifBlank { "Fee" },
                                amountMinor = adj.amountCents,
                                quantity = 1,
                                rawOcrLine = adj.label,
                                rawOcrPrice = null,
                                needsCheck = adj.confidence == ReviewConfidence.NEEDS_REVIEW,
                                cropRegion = adj.cropRegion,
                            )
                        )
                    }
                }
            }
        }

        // Guarantee at least one editable row for Tier 3 manual fallback
        val finalItems = if (lineItems.isEmpty()) {
            listOf(
                ExpenseItem(
                    itemId = generateClientUuid(),
                    title = "Item 1",
                    amountMinor = draft.scannedTotalCents?.coerceAtLeast(100L) ?: 1500L,
                    needsCheck = true,
                )
            )
        } else {
            lineItems
        }

        val effectiveTier = if (lineItems.isEmpty()) 3 else draft.extractionTierUsed
        val effectiveDelta = if (lineItems.isEmpty()) 0L else draft.reconciliationDeltaCents
        val meta = ReceiptExtractionMeta(
            scannedTotalMinor = draft.scannedTotalCents,
            scannedSubtotalMinor = draft.scannedSubtotalCents,
            reconciliationDeltaMinor = effectiveDelta,
            reconciliationState = if (lineItems.isEmpty()) ReconciliationState.UNRECONCILED else draft.reconciliationState,
            handwrittenTipDetected = draft.handwrittenTipDetected,
            extractionTierUsed = effectiveTier,
            repairsCount = result.repairs.size,
            ocrEngineName = result.ocrEngineName,
        )

        return MappedExpenseFields(
            title = draft.merchantName?.takeIf { it.isNotBlank() }?.take(60) ?: "Receipt",
            occurredAt = draft.transactionDateIso ?: "Today",
            detectedCurrency = draft.currencyCode.takeIf { it.isNotBlank() },
            items = finalItems,
            taxMinor = taxMinor,
            tipMinor = tipMinor,
            discountMinor = discountMinor,
            meta = meta,
        )
    }
}
