package com.cashbalancer.app.scanner

import com.cashbalancer.app.data.generateClientUuid
import com.cashbalancer.app.math.AllocationEngine
import kotlin.math.abs

/**
 * Stage 4 (Tier 2 Zero-LLM Fallback): Deterministic Heuristic Finite-State Machine Parser
 * (ported from `stage4_tier2_fsm.py`).
 */
object ReceiptTier2Parser {

    private val YMD_REGEX = Regex("""(?<!\d)(20\d{2})[-/](0?[1-9]|1[0-2])[-/](0?[1-9]|[12]\d|3[01])(?!\d)""")
    private val MDY4_REGEX = Regex("""(?<!\d)(0?[1-9]|1[0-2])[/-](0?[1-9]|[12]\d|3[01])[/-](20\d{2})""")
    private val MDY2_REGEX = Regex("""(?<!\d)(0?[1-9]|1[0-2])[/-](0?[1-9]|[12]\d|3[01])[/-](\d{2})(?!\d)""")
    private val MON_DY_REGEX = Regex(
        """\b(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*\.?\s+(\d{1,2}),?\s+(20\d{2})""",
        RegexOption.IGNORE_CASE,
    )
    private val MONTH_MAP = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
    )

    private val ADDRESS_OR_META_REGEX = Regex(
        """(^\s*\d{2,5}\s+[A-Za-z]|\b\d{1,5}\s*[A-Z0-9.]+\s+(ST|STREET|AVE|AVENUE|BLVD|RD|ROAD|DR|DRIVE|LN|WAY|HWY)\b|\b[A-Z]{2}\s+\d{5}(-\d{4})?\b|\(?\d{3}\)?[-.\s]*\d{3}[-.\s]*\d{4}|(WELCOME|RECEIPT|INVOICE|[O0]RDER\s*#|TABLE\s*#|SERVER|CASHIER|GUEST|CHK|CHECK\s*#)|www\.|\.com\b)""",
        RegexOption.IGNORE_CASE,
    )
    private val MODIFIER_PREFIX_REGEX = Regex(
        """^(\+|-\s*[A-Za-z]|ADD\b|EXTRA\b|NO\b|SUB\b|SIDE\b|W/|WITH\b|LIGHT\b|MOD\b|OPT\b)""",
        RegexOption.IGNORE_CASE,
    )
    private val BLANK_TIP_REGEX = Regex(
        """^\s*(TIP|GRATUITY|ADD\s*TIP)\b[\s:${'$'}_.\-]*$""",
        RegexOption.IGNORE_CASE,
    )
    private val COMP_ITEM_REGEX = Regex(
        """^\s*C[O0][MN]P.{0,12}(?:100(?:[.,]0[0xX%]?)?|[IL1]TEM|X[IL1]T)""",
        RegexOption.IGNORE_CASE,
    )
    private val TIP_DISCLAIMER_REGEX = Regex(
        """\b(TIP\s*PERCENT|PERCENTAGES?\s*ARE|BASED\s*ON\s*THE|SUGGESTED|BEFORE\s*DISCOUNT)""",
        RegexOption.IGNORE_CASE,
    )
    private val DEPT_HEADER_REGEX = Regex(
        """^\s*(?:GROCERY|GROCERIES|PRODUCE|DELI|BAKED\s*GOODS|BAKERY|MEAT|SEAFOOD|DAIRY|FROZEN|REFRIG(?:/FROZEN|\s+FROZEN)?|LIQUOR|WINE|BEER|BEVERAGES?|MISCELLANEOUS|MISC|HOUSEHOLD|HEALTH\s*/?\s*BEAUTY|PHARMACY|FLORAL|PET\s*CARE)\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val PRE_DISCOUNT_SUB_REGEX = Regex(
        """^\s*PRE\s*[-]?\s*D[IL1T]S?C[O0]UNT\s*SUB""",
        RegexOption.IGNORE_CASE,
    )
    private val DISCOUNT_TOTAL_REGEX = Regex(
        """^\s*D[IT1L][ES]?C[O0]UNT\s*T[O0]TAL\b""",
        RegexOption.IGNORE_CASE,
    )
    private val STATE_TAX_REGEX = Regex("""^[A-Z]{2}\s*TAX\b""")
    private val TRAILING_STORE_NUM_REGEX = Regex("""\s+#\d+\s*$""")
    private val TRAILING_INLINE_QTY_REGEX = Regex("""\s*\(?\d+\s*@\s*\$?\d+[.,]\d{2}\)?\s*$""")
    private val RATE_SUFFIX_REGEX = Regex("""\d+(?:[.,]\d+)?\s*%.*$""")
    private val NON_ALPHA_REGEX = Regex("[^A-Z\\s]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val ALPHA_PAIR_REGEX = Regex("[A-Za-z]{2}")

    fun parse(
        rows: List<ScanlineRow>,
        receiptId: String = "rcpt_${generateClientUuid().replace("-", "").take(10)}",
        defaultCurrency: String = "USD",
    ): ExtractedReceiptDraft {
        val merchant = extractMerchantName(rows)
        val isoDate = extractIsoDate(rows)
        val detectedCurrency = detectCurrencyCode(rows, defaultCurrency)

        for (r in rows) {
            if (r.zone == CoarseZone.HEADER) {
                r.fsmKind = ClassifiedKind.IGNORE
                r.fsmNote = "header_metadata"
            }
        }

        val bodyPricedXs = rows
            .filter { it.zone == CoarseZone.BODY && it.amountCents != null && it.amountCents!! > 0L && !it.trapCandidate }
            .map { it.xMin }
        val bodyLeftX = percentile(bodyPricedXs, 0.25) ?: 0.08

        val items = mutableListOf<ExtractedLineItem>()
        val adjustments = mutableListOf<ExtractedAdjustment>()
        var scannedSubtotal: Long? = null
        var scannedTotal: Long? = null
        var sawTenderAfterTotal = false
        var handwrittenTip = false

        var pendingQtyRow: ScanlineRow? = null
        var currentItem: ExtractedLineItem? = null

        for (row in rows) {
            if (row.zone == CoarseZone.HEADER) continue

            if (row.trapCandidate) {
                row.fsmKind = ClassifiedKind.IGNORE
                row.fsmNote = "trap:${row.trapReason}"
                if (row.trapReason == "payment_tender_or_card_metadata" && scannedTotal != null) {
                    sawTenderAfterTotal = true
                }
                if (row.zone == CoarseZone.BODY && row.trapReason == "loyalty_savings_banner") {
                    currentItem = null
                }
                continue
            }

            val summaryKind = classifySummaryLine(row)
            val isSummaryOrBoundary =
                row.zone == CoarseZone.SUMMARY ||
                    row.zone == CoarseZone.FOOTER ||
                    ((summaryKind == ClassifiedKind.SUBTOTAL ||
                        summaryKind == ClassifiedKind.TAX ||
                        summaryKind == ClassifiedKind.TOTAL) && row.amountCents != null)

            if (isSummaryOrBoundary) {
                if (summaryKind == ClassifiedKind.SUBTOTAL && row.amountCents != null) {
                    row.fsmKind = ClassifiedKind.SUBTOTAL
                    scannedSubtotal = row.amountCents
                    currentItem = null
                    continue
                }

                if (summaryKind == ClassifiedKind.TIP) {
                    row.fsmKind = ClassifiedKind.TIP
                    if (row.amountCents == null) {
                        handwrittenTip = true
                        row.fsmNote = "blank_or_handwritten_tip_line"
                    } else if (row.amountCents != 0L) {
                        adjustments.add(
                            ExtractedAdjustment(
                                id = "adj_${row.lineId}",
                                sourceLineIds = mutableListOf(row.lineId),
                                kind = AdjustmentKind.TIP,
                                label = cleanItemTitle(row.cleanDescription),
                                amountCents = row.amountCents!!,
                                confidence = if (row.priceConfidence < 0.85) ReviewConfidence.NEEDS_REVIEW else ReviewConfidence.VERIFIED,
                                cropRegion = row.bbox,
                            )
                        )
                    }
                    continue
                }

                if (
                    summaryKind == ClassifiedKind.TAX ||
                    summaryKind == ClassifiedKind.FEE ||
                    summaryKind == ClassifiedKind.ORDER_DISCOUNT
                ) {
                    val amt = row.amountCents
                    if (amt != null && amt != 0L) {
                        row.fsmKind = summaryKind
                        val adjKind = when (summaryKind) {
                            ClassifiedKind.TAX -> AdjustmentKind.TAX
                            ClassifiedKind.FEE -> AdjustmentKind.FEE
                            else -> AdjustmentKind.DISCOUNT
                        }
                        val signedCents = if (adjKind == AdjustmentKind.DISCOUNT) -abs(amt) else amt
                        adjustments.add(
                            ExtractedAdjustment(
                                id = "adj_${row.lineId}",
                                sourceLineIds = mutableListOf(row.lineId),
                                kind = adjKind,
                                label = cleanItemTitle(row.cleanDescription),
                                amountCents = signedCents,
                                confidence = if (row.priceConfidence < 0.85) ReviewConfidence.NEEDS_REVIEW else ReviewConfidence.VERIFIED,
                                cropRegion = row.bbox,
                            )
                        )
                    } else {
                        row.fsmKind = ClassifiedKind.IGNORE
                    }
                    continue
                }

                if (summaryKind == ClassifiedKind.TOTAL) {
                    val amt = row.amountCents
                    if (amt == null) {
                        handwrittenTip = true
                        row.fsmKind = ClassifiedKind.TOTAL
                        row.fsmNote = "blank_or_handwritten_total_line"
                        continue
                    }
                    val descUp = row.cleanDescription.uppercase()
                    val isPostTenderBalance = sawTenderAfterTotal && ("DUE" in descUp || "BALANCE" in descUp)
                    if (isPostTenderBalance) {
                        row.fsmKind = ClassifiedKind.IGNORE
                        row.fsmNote = "post_tender_remaining_balance_ignored"
                    } else {
                        row.fsmKind = ClassifiedKind.TOTAL
                        scannedTotal = amt
                    }
                    continue
                }

                if (summaryKind == ClassifiedKind.IGNORE) {
                    row.fsmKind = ClassifiedKind.IGNORE
                    row.fsmNote = "informational_summary_line_ignored"
                    continue
                }

                if (row.zone == CoarseZone.FOOTER || row.amountCents == null) {
                    row.fsmKind = ClassifiedKind.IGNORE
                    row.fsmNote = "unmatched_footer_text"
                    continue
                }
            }

            // --- BODY FSM ---
            // 1. Standalone qty/weight expression waiting for the next priced item
            if (row.amountCents == null && (row.quantityExpr != null || row.weightExpr != null)) {
                pendingQtyRow = row
                row.fsmKind = ClassifiedKind.MODIFIER
                row.fsmNote = "pending_qty_or_weight_prefix"
                continue
            }

            // 1b. OCR-tolerant 100% comp line attached to preceding item
            if (currentItem != null && COMP_ITEM_REGEX.containsMatchIn(row.cleanDescription)) {
                val parentId = currentItem.sourceLineIds.first()
                row.fsmKind = ClassifiedKind.ITEM_DISCOUNT
                row.parentLineId = parentId
                row.fsmNote = "comp_100pct_of_$parentId"
                val compCents = -currentItem.amountCents
                if (currentItem.rawAmountCents == null) {
                    currentItem.rawAmountCents = currentItem.amountCents
                }
                currentItem.itemDiscountCents += compCents
                currentItem.amountCents = 0L
                currentItem.sourceLineIds.add(row.lineId)
                val noteLabel = "Comped 100% (-${AllocationEngine.formatMinor(abs(compCents), detectedCurrency)})"
                currentItem.notes = currentItem.notes?.let { "$it; $noteLabel" } ?: noteLabel
                continue
            }

            // 2. Negative priced line in BODY -> Item Discount or Order Discount
            val amt = row.amountCents
            if (amt != null && amt < 0L) {
                val discAbs = abs(amt)
                if (currentItem != null && discAbs <= currentItem.amountCents) {
                    val parentId = currentItem.sourceLineIds.first()
                    row.fsmKind = ClassifiedKind.ITEM_DISCOUNT
                    row.parentLineId = parentId
                    row.fsmNote = "attached_discount_to_$parentId"
                    if (currentItem.rawAmountCents == null) {
                        currentItem.rawAmountCents = currentItem.amountCents
                    }
                    currentItem.itemDiscountCents += amt
                    currentItem.amountCents = (currentItem.amountCents + amt).coerceAtLeast(0L)
                    currentItem.sourceLineIds.add(row.lineId)
                    val noteLabel = "Discount: ${cleanItemTitle(row.cleanDescription)} (-${AllocationEngine.formatMinor(discAbs, detectedCurrency)})"
                    currentItem.notes = currentItem.notes?.let { "$it; $noteLabel" } ?: noteLabel
                } else {
                    row.fsmKind = ClassifiedKind.ORDER_DISCOUNT
                    adjustments.add(
                        ExtractedAdjustment(
                            id = "adj_${row.lineId}",
                            sourceLineIds = mutableListOf(row.lineId),
                            kind = AdjustmentKind.DISCOUNT,
                            label = cleanItemTitle(row.cleanDescription),
                            amountCents = amt,
                            cropRegion = row.bbox,
                        )
                    )
                }
                continue
            }

            // 3. Positive priced line in BODY -> Indented Modifier OR New Line Item
            if (amt != null && amt > 0L) {
                val refLeftX = currentItem?.cropRegion?.x ?: bodyLeftX
                val isIndented = (row.xMin - refLeftX) >= 0.035
                val hasModPrefix = MODIFIER_PREFIX_REGEX.containsMatchIn(row.cleanDescription)
                val parentBaseCents = currentItem?.let { it.rawAmountCents ?: it.amountCents } ?: 0L

                if (
                    currentItem != null &&
                    pendingQtyRow == null &&
                    (hasModPrefix || (isIndented && amt < parentBaseCents))
                ) {
                    val parentId = currentItem.sourceLineIds.first()
                    row.fsmKind = ClassifiedKind.MODIFIER
                    row.parentLineId = parentId
                    row.fsmNote = "priced_modifier_of_$parentId"
                    val modTitle = cleanItemTitle(row.cleanDescription)
                    currentItem.modifiers.add(
                        ExtractedModifier(
                            lineId = row.lineId,
                            title = modTitle,
                            amountCents = amt,
                            isPriceIncludedInParent = false,
                        )
                    )
                    if (currentItem.rawAmountCents == null) {
                        currentItem.rawAmountCents = currentItem.amountCents
                    }
                    currentItem.amountCents += amt
                    currentItem.sourceLineIds.add(row.lineId)
                    continue
                }

                // New purchasable line item
                row.fsmKind = ClassifiedKind.ITEM
                var qty = row.quantityExpr ?: 1
                var unitCents = row.unitPriceCents
                val sourceIds = mutableListOf(row.lineId)
                var notes = row.weightExpr

                val pending = pendingQtyRow
                if (pending != null) {
                    if (pending.quantityExpr != null) {
                        qty = pending.quantityExpr!!
                        unitCents = pending.unitPriceCents
                    }
                    if (pending.weightExpr != null) {
                        notes = pending.weightExpr
                    }
                    pending.parentLineId = row.lineId
                    pending.fsmNote = "qty_prefix_for_${row.lineId}"
                    sourceIds.add(0, pending.lineId)
                    pendingQtyRow = null
                }

                val lowConf = row.priceConfidence < 0.85
                val newItem = ExtractedLineItem(
                    id = "item_${row.lineId}",
                    sourceLineIds = sourceIds,
                    title = cleanItemTitle(row.cleanDescription),
                    quantity = qty,
                    unitPriceCents = unitCents,
                    amountCents = amt,
                    taxFlag = row.taxFlag,
                    notes = notes,
                    rawOcrLine = row.cleanDescription.ifBlank { row.rawText },
                    rawOcrPrice = row.priceTokenText,
                    confidence = if (lowConf) ReviewConfidence.NEEDS_REVIEW else ReviewConfidence.VERIFIED,
                    confidenceReason = if (lowConf) "Check price" else null,
                    cropRegion = row.bbox,
                )
                items.add(newItem)
                currentItem = newItem
                continue
            }

            // 4. Unpriced text line in BODY -> Modifier note if indented/prefixed, else ignore
            if (DEPT_HEADER_REGEX.matches(row.cleanDescription)) {
                row.fsmKind = ClassifiedKind.IGNORE
                row.fsmNote = "department_header"
                continue
            }
            val refLeftX = currentItem?.cropRegion?.x ?: bodyLeftX
            val isIndented = (row.xMin - refLeftX) >= 0.030
            val hasModPrefix = MODIFIER_PREFIX_REGEX.containsMatchIn(row.cleanDescription)
            if (currentItem != null && (isIndented || hasModPrefix)) {
                val parentId = currentItem.sourceLineIds.first()
                row.fsmKind = ClassifiedKind.MODIFIER
                row.parentLineId = parentId
                row.fsmNote = "unpriced_modifier_of_$parentId"
                currentItem.modifiers.add(
                    ExtractedModifier(
                        lineId = row.lineId,
                        title = cleanItemTitle(row.cleanDescription),
                        amountCents = 0L,
                        isPriceIncludedInParent = true,
                    )
                )
                currentItem.sourceLineIds.add(row.lineId)
            } else {
                row.fsmKind = ClassifiedKind.IGNORE
                row.fsmNote = "unpriced_body_text"
            }
        }

        return ExtractedReceiptDraft(
            receiptId = receiptId,
            merchantName = merchant,
            transactionDateIso = isoDate,
            currencyCode = detectedCurrency,
            items = items,
            adjustments = adjustments,
            scannedSubtotalCents = scannedSubtotal,
            scannedTotalCents = scannedTotal,
            handwrittenTipDetected = handwrittenTip,
            extractionTierUsed = 2,
        )
    }

    private fun detectCurrencyCode(rows: List<ScanlineRow>, defaultCurrency: String): String {
        val counts = mutableMapOf<String, Int>()
        for (r in rows) {
            val h = r.currencyHint ?: continue
            counts[h] = (counts[h] ?: 0) + 1
        }
        return counts.maxByOrNull { it.value }?.key ?: defaultCurrency
    }

    private fun classifySummaryLine(row: ScanlineRow): ClassifiedKind? {
        val desc = row.cleanDescription.trim()
        if (desc.isEmpty()) return null
        if (TIP_DISCLAIMER_REGEX.containsMatchIn(desc)) return ClassifiedKind.IGNORE
        if (BLANK_TIP_REGEX.matches(desc) && row.amountCents == null) return ClassifiedKind.TIP
        if (PRE_DISCOUNT_SUB_REGEX.containsMatchIn(desc)) return ClassifiedKind.IGNORE
        if (DISCOUNT_TOTAL_REGEX.containsMatchIn(desc)) return ClassifiedKind.ORDER_DISCOUNT

        if (fuzzyHasKeyword(desc, listOf("SUBTOTAL", "SUB TOTAL", "SUB TTL"))) {
            return ClassifiedKind.SUBTOTAL
        }
        val alphaNorm = MULTI_SPACE_REGEX.replace(normalizeOcrAlpha(desc), " ").trim()
        if (
            fuzzyHasKeyword(
                desc,
                listOf("SALES TAX", "STATE TAX", "LIQUOR TAX", "MEAL TAX", "MEALS TAX", "ALCOHOL TAX", "CITY TAX", "COUNTY TAX", "TAX", "HST", "GST", "VAT"),
            ) || STATE_TAX_REGEX.containsMatchIn(alphaNorm)
        ) {
            return ClassifiedKind.TAX
        }
        if (fuzzyHasKeyword(desc, listOf("AUTO GRATUITY", "AUTO GRAT", "GRATUITY", "TIP AMOUNT", "TIP"))) {
            return ClassifiedKind.TIP
        }
        if (
            fuzzyHasKeyword(
                desc,
                listOf("SERVICE CHARGE", "SERVICE FEE", "DELIVERY FEE", "BAG FEE", "KITCHEN APPRECIATION", "HEALTH MANDATE", "REGULATORY FEE", "SURCHARGE"),
            )
        ) {
            return ClassifiedKind.FEE
        }
        if (fuzzyHasKeyword(desc, listOf("ORDER DISCOUNT", "TOTAL DISCOUNT", "PROMO", "PROMOTION", "DISCOUNT", "REWARD"))) {
            return ClassifiedKind.ORDER_DISCOUNT
        }
        if (fuzzyHasKeyword(desc, listOf("GRAND TOTAL", "TOTAL AMOUNT", "TOTAL DUE", "AMOUNT DUE", "BALANCE DUE", "BALANCE", "TOTAL"))) {
            return ClassifiedKind.TOTAL
        }
        return null
    }

    private data class MerchantCandidate(
        val score: Double,
        val name: String,
    )

    private fun extractMerchantName(rows: List<ScanlineRow>): String? {
        val headerRows = rows.filter { it.zone == CoarseZone.HEADER && !it.trapCandidate }.take(6)
        val candidates = mutableListOf<MerchantCandidate>()
        for ((idx, row) in headerRows.withIndex()) {
            val txt = row.cleanDescription.trim(' ', '*', '=', '-', '_', '#')
            if (txt.length < 2 || !ALPHA_PAIR_REGEX.containsMatchIn(txt)) continue
            if (ADDRESS_OR_META_REGEX.containsMatchIn(txt)) continue
            if (containsDate(txt)) continue
            val score = row.bbox.height * 100.0 - idx * 0.4
            candidates.add(MerchantCandidate(score = score, name = txt))
        }
        if (candidates.isEmpty()) return null
        val bestRaw = candidates.maxByOrNull { it.score }!!.name
        val stripped = TRAILING_STORE_NUM_REGEX.replace(bestRaw, "").trim()
        return stripped.ifEmpty { bestRaw }
    }

    private fun extractIsoDate(rows: List<ScanlineRow>): String? {
        val ordered = rows.filter { it.zone == CoarseZone.HEADER } + rows.filter { it.zone != CoarseZone.HEADER }
        for (row in ordered) {
            val txt = row.rawText
            YMD_REGEX.find(txt)?.let { m ->
                val y = m.groupValues[1].toIntOrNull() ?: return@let
                val mo = m.groupValues[2].toIntOrNull() ?: return@let
                val d = m.groupValues[3].toIntOrNull() ?: return@let
                if (isValidDate(y, mo, d)) return formatIsoDate(y, mo, d)
            }
            MDY4_REGEX.find(txt)?.let { m ->
                val mo = m.groupValues[1].toIntOrNull() ?: return@let
                val d = m.groupValues[2].toIntOrNull() ?: return@let
                val y = m.groupValues[3].toIntOrNull() ?: return@let
                if (isValidDate(y, mo, d)) return formatIsoDate(y, mo, d)
            }
            MDY2_REGEX.find(txt)?.let { m ->
                val mo = m.groupValues[1].toIntOrNull() ?: return@let
                val d = m.groupValues[2].toIntOrNull() ?: return@let
                val y2 = m.groupValues[3].toIntOrNull() ?: return@let
                val y = if (y2 < 80) 2000 + y2 else 1900 + y2
                if (isValidDate(y, mo, d)) return formatIsoDate(y, mo, d)
            }
            MON_DY_REGEX.find(txt)?.let { m ->
                val monKey = m.groupValues[1].take(3).lowercase()
                val mo = MONTH_MAP[monKey] ?: return@let
                val d = m.groupValues[2].toIntOrNull() ?: return@let
                val y = m.groupValues[3].toIntOrNull() ?: return@let
                if (isValidDate(y, mo, d)) return formatIsoDate(y, mo, d)
            }
        }
        return null
    }

    private fun containsDate(text: String): Boolean =
        YMD_REGEX.containsMatchIn(text) ||
            MDY4_REGEX.containsMatchIn(text) ||
            MDY2_REGEX.containsMatchIn(text) ||
            MON_DY_REGEX.containsMatchIn(text)

    private fun isValidDate(year: Int, month: Int, day: Int): Boolean {
        if (month !in 1..12 || day !in 1..31) return false
        val maxDays = when (month) {
            2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
        return day <= maxDays
    }

    private fun formatIsoDate(y: Int, m: Int, d: Int): String =
        "${y.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"

    private fun normalizeOcrAlpha(text: String): String {
        val noRate = RATE_SUFFIX_REGEX.replace(text.uppercase(), "")
        val mapped = noRate.replace('0', 'O').replace('1', 'I')
        return NON_ALPHA_REGEX.replace(mapped, " ")
    }

    private fun levenshteinLe1(a: String, b: String): Boolean {
        if (a == b) return true
        val la = a.length
        val lb = b.length
        if (abs(la - lb) > 1) return false
        if (la == lb) {
            var diffs = 0
            for (i in 0 until la) {
                if (a[i] != b[i]) {
                    diffs++
                    if (diffs > 1) return false
                }
            }
            return true
        }
        val shorter = if (la < lb) a else b
        val longer = if (la < lb) b else a
        var i = 0
        var j = 0
        var diffs = 0
        while (i < shorter.length && j < longer.length) {
            if (shorter[i] == longer[j]) {
                i++
                j++
            } else {
                diffs++
                if (diffs > 1) return false
                j++
            }
        }
        return true
    }

    private fun fuzzyHasKeyword(text: String, targets: List<String>): Boolean {
        val normCompact = MULTI_SPACE_REGEX.replace(normalizeOcrAlpha(text), " ").trim()
        val spaceless = normCompact.replace(" ", "")
        for (t in targets) {
            val tNoSpace = t.replace(" ", "")
            if (normCompact.startsWith(t) || spaceless.startsWith(tNoSpace)) return true
        }
        val words = normCompact.split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return false
        val firstWord = words[0]
        val firstTwo = if (words.size >= 2) "${words[0]} ${words[1]}" else firstWord
        for (t in targets) {
            val tNoSpace = t.replace(" ", "")
            if (' ' in t) {
                if (levenshteinLe1(firstTwo, t)) return true
                if (spaceless.length >= tNoSpace.length && levenshteinLe1(spaceless.take(tNoSpace.length), tNoSpace)) {
                    return true
                }
            } else if (firstWord.length >= 3 && t.length >= 3 && levenshteinLe1(firstWord, t)) {
                return true
            }
        }
        return false
    }

    private fun cleanItemTitle(rawDesc: String): String {
        val collapsed = MULTI_SPACE_REGEX.replace(rawDesc, " ").trim(' ', '-', '*', '\u2022')
        return TRAILING_INLINE_QTY_REGEX.replace(collapsed, "").trim().ifEmpty { "Unnamed Item" }
    }

    private fun percentile(values: List<Double>, p: Double): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        if (sorted.size == 1) return sorted[0]
        val pos = p.coerceIn(0.0, 1.0) * (sorted.size - 1)
        val lo = pos.toInt()
        val hi = (lo + 1).coerceAtMost(sorted.lastIndex)
        val frac = pos - lo
        return sorted[lo] + (sorted[hi] - sorted[lo]) * frac
    }
}
