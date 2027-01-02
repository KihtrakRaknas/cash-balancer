package com.cashbalancer.app.scanner

/**
 * Stage 3: Deterministic Pre-Parser & Integer Minor-Unit Currency Tokenizer
 * (ported from `stage3_preparser.py`).
 *
 * Extracts exact `Long` cents, retail tax flags (`F`/`T`/`N`/`A`/`S`/`TX`/`*`),
 * quantity/weight expressions, OCR digit confusion & leading-`$` misread candidates,
 * trap-zone flags (suggested tip guides, tender lines, loyalty savings), and
 * `HEADER` / `BODY` / `SUMMARY` / `FOOTER` zones.
 */
object ReceiptPreParser {

    // Trailing right-column monetary pattern supporting standard prices, negative formats, and tax flags.
    private val TRAILING_PRICE_REGEX = Regex(
        """(?:^|\s)(\()?\s*(-)?\s*([$#§¥£€])?\s*(\d{1,3}(?:,\d{3})+|\d{1,5})[.,](\d{2})\s*(\))?\s*(-)?(?:\s*(TX|[TFNAXBS*]))?\s*$""",
        RegexOption.IGNORE_CASE,
    )

    private val STANDALONE_QTY_AT_REGEX = Regex(
        """^\s*(\d{1,3})\s*[@xX]\s*\$?\s*(\d{1,4})[.,](\d{2})\s*(?:EA|EACH)?\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val INLINE_QTY_AT_REGEX = Regex(
        """(\d{1,3})\s*@\s*\$?\s*(\d{1,4})[.,](\d{2})""",
        RegexOption.IGNORE_CASE,
    )
    private val WEIGHT_AT_REGEX = Regex(
        """(\d{1,3}[.,]\d{1,3})\s*(LB|LBS|KG|OZ)\s*@\s*\$?\s*(\d{1,4}[.,]\d{2})""",
        RegexOption.IGNORE_CASE,
    )
    private val LEADING_QTY_WITH_X_REGEX = Regex(
        """^\s*(\d{1,2})[xX]\s*([A-Za-z].+)$"""
    )
    private val QTY_TAG_REGEX = Regex(
        """(?:^|\s)(\d{1,2})\s*QTY\s*(?=[A-Za-z])""",
        RegexOption.IGNORE_CASE,
    )
    private val LEADING_QTY_SPACE_REGEX = Regex(
        """^\s*(\d{1,2})\s+([A-Za-z].+)$"""
    )
    private val UNIT_AFTER_NUMBER_REGEX = Regex(
        """^(OZ|FL\s*OZ|LB|LBS|KG|G|ML|L|IN|INCH|PK|PACK|CT|PC|PCS|YR|MG|%)\b""",
        RegexOption.IGNORE_CASE,
    )

    // Trap-zone patterns (FM-3)
    private val TIP_GUIDE_REGEX = Regex(
        """(SUGGESTED\s*(TIP|GRATUITY)|TIP\s*GUIDE|GRATUITY\s*GUIDE|\b(15|18|20|22|25)\s*%?\s*[=:]\s*|TIP\s*PERCENTAGES?\s*ARE\s*BASED|PRICE\s*BEFORE\s*DISCOUNTS?\s*AND\s*TAX)""",
        RegexOption.IGNORE_CASE,
    )
    private val TIP_GUIDE_HEADER_REGEX = Regex(
        """SUGGESTED\s*(TIP|GRATUITY)|TIP\s*GUIDE|GRATUITY\s*GUIDE""",
        RegexOption.IGNORE_CASE,
    )
    private val TIP_GUIDE_CONT_REGEX = Regex(
        """^\s*(TIP|PRICE|BEFORE|DISCOUNT|BASED|CHECK)""",
        RegexOption.IGNORE_CASE,
    )
    private val TENDER_TRAP_REGEX = Regex(
        """(VISA|MASTERCARD|MASTER\s*CARD|AMEX|AMERICAN\s*EXPRESS|DISCOVER|APPLE\s*PAY|DEBIT\s*TENDER|CARD\s*TENDER|CASH\s*TENDERED|AMOUNT\s*TENDERED|GIFT\s*CARD\s*TENDER|CHANGE\s*DUE|CHANGE\s*GIVEN|AUTH\s*CODE|APPROVAL\s*CODE|AID\s*:|CHIP\s*READ|CARD\s*#|\*{3,}\d{3,4}|XXXX\d{3,4})""",
        RegexOption.IGNORE_CASE,
    )
    private val SAVINGS_BANNER_REGEX = Regex(
        """(YOU\s*SAVED|TOTAL\s*SAVINGS|TODAY'?S\s*SAVINGS|MEMBER\s*SAVINGS\s*SUMMARY|POINTS\s*EARNED|REWARD\s*BALANCE|^\s*RE[GS]ULAR\s*PR[IL1]CE\b|^\s*CARD\s*SAV[IL1]N[GSA]{1,2}\b)""",
        RegexOption.IGNORE_CASE,
    )
    private val METADATA_TRAP_REGEX = Regex(
        """(\bTEL\b|PHONE|\(?\d{3}\)?[-.\s]\d{3}[-.\s]\d{4}|CASHIER|SERVER\s*:|REGISTER\s*#|TRANS(ACTION)?\s*#|THANK\s*YOU|CUSTOMER\s*COPY|MERCHANT\s*COPY)""",
        RegexOption.IGNORE_CASE,
    )
    private val ZERO_BALANCE_DUE_REGEX = Regex("""^\s*BALANCE\s*DUE\b""", RegexOption.IGNORE_CASE)

    // Summary anchor keywords tolerant to OCR 0/O, 1/I/L swaps, and dropped spaces
    internal val SUMMARY_ANCHOR_REGEX = Regex(
        """^\s*[^\x00-\x7F*]*\**\s*(PRE\s*[-]?\s*D[IL1T]S?C[O0]UNT\s*SUB\s*[-]?\s*T[O0]TAL|D[IT1L][ES]?C[O0]UNT\s*T[O0]TAL|SUB\s*[-]?\s*T[O0]TAL|SUB\s*TTL|[A-Z]{2}\s*TAX|SALES\s*TAX|STATE\s*TAX|LIQU[O0]R\s*TAX|MEALS?\s*TAX|ALC[O0]H[O0]L\s*TAX|TAX|HST|GST|VAT|TIP|GRATUITY|AUT[O0]\s*[-]?\s*GRAT(UITY)?|SERVICE\s*(CHARGE|FEE)|DELIVERY\s*FEE|KITCHEN\s*APPRECIATION|SURCHARGE|BAG\s*FEE|[O0]RDER\s*DISC[O0]UNT|T[O0]TAL\s*DISC[O0]UNT|GRAND\s*T[O0]TAL|T[O0]TAL\s*AM[O0]UNT|AM[O0]UNT\s*DUE|BALANCE\s*DUE|BALANCE|T[O0]TAL)(?:\b|\d|\s|:|\.|,|$)""",
        RegexOption.IGNORE_CASE,
    )
    private val FINAL_TOTAL_ANCHOR_REGEX = Regex(
        """^\s*[^\x00-\x7F*]*\**\s*(GRAND\s*T[O0]TAL|T[O0]TAL\s*DUE|AM[O0]UNT\s*DUE|BALANCE\s*DUE|BALANCE|T[O0]TAL)(?:\b|\s|:|$)""",
        RegexOption.IGNORE_CASE,
    )
    private val EXCLUDED_TOTAL_PREFIX_REGEX = Regex(
        """^\s*TOTAL\s*(SAVINGS|DISCOUNT|ITEMS|QTY)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val TRAILING_SUMMARY_LINE_REGEX = Regex(
        """^\s*(TIP|GRATUITY|GRAND\s*TOTAL|TOTAL)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val DATE_LIKE_ONLY_REGEX = Regex(
        """^\s*\d{1,2}[/-]\d{1,2}[/-]\d{2,4}(?:\s+\d{1,2}:\d{2}(?::\d{2})?\s*(?:AM|PM)?)?\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val RATE_AT_TAIL_REGEX = Regex("""@\s*\$?$""")

    private val DIGIT_CONFUSIONS = mapOf(
        '8' to listOf('3', '0', '6'),
        '3' to listOf('8', '5'),
        '0' to listOf('8', '6'),
        '6' to listOf('5', '8', '0'),
        '5' to listOf('6', '8', '3'),
        '1' to listOf('7', '4'),
        '7' to listOf('1'),
        '9' to listOf('4', '8'),
        '4' to listOf('9', '1'),
    )

    private data class PriceExtract(
        val amountCents: Long?,
        val leftText: String,
        val tokenText: String?,
        val taxFlag: String?,
        val currencyHint: String?,
        val alternatesCents: List<Long>,
    )

    fun preparseScanlines(
        rows: List<ScanlineRow>,
        config: ReceiptPipelineConfig,
    ): List<ScanlineRow> {
        for (row in rows) {
            row.trapCandidate = false
            row.trapReason = null

            val qtyOnly = STANDALONE_QTY_AT_REGEX.matchEntire(row.rawText)
            if (qtyOnly != null) {
                row.quantityExpr = qtyOnly.groupValues[1].toIntOrNull()
                val ud = qtyOnly.groupValues[2].toLongOrNull() ?: 0L
                val uc = qtyOnly.groupValues[3].toLongOrNull() ?: 0L
                row.unitPriceCents = ud * 100L + uc
                row.cleanDescription = row.rawText.trim()
                continue
            }

            val wtMatch = WEIGHT_AT_REGEX.find(row.rawText)
            if (wtMatch != null) {
                row.weightExpr = "${wtMatch.groupValues[1]} ${wtMatch.groupValues[2].lowercase()} @ $${wtMatch.groupValues[3]}"
            }

            val extracted = extractTrailingPrice(row)
            row.amountCents = extracted.amountCents
            row.cleanDescription = if (extracted.amountCents != null) extracted.leftText else row.rawText.trim()
            row.priceTokenText = extracted.tokenText
            row.taxFlag = extracted.taxFlag
            row.currencyHint = extracted.currencyHint
            row.alternateAmountsCents = extracted.alternatesCents

            val inlineQty = INLINE_QTY_AT_REGEX.find(row.cleanDescription)
            if (inlineQty != null) {
                row.quantityExpr = inlineQty.groupValues[1].toIntOrNull()
                val ud = inlineQty.groupValues[2].toLongOrNull() ?: 0L
                val uc = inlineQty.groupValues[3].toLongOrNull() ?: 0L
                row.unitPriceCents = ud * 100L + uc
            } else if (
                extracted.amountCents != null &&
                extracted.amountCents > 0L &&
                !SUMMARY_ANCHOR_REGEX.containsMatchIn(row.cleanDescription)
            ) {
                val qtyTag = QTY_TAG_REGEX.find(row.cleanDescription)
                val leadX = LEADING_QTY_WITH_X_REGEX.matchEntire(row.cleanDescription)
                if (qtyTag != null) {
                    val qtyVal = qtyTag.groupValues[1].toIntOrNull() ?: 1
                    if (qtyVal in 1..25) {
                        row.quantityExpr = qtyVal
                        val before = row.cleanDescription.substring(0, qtyTag.range.first)
                        val after = row.cleanDescription.substring(qtyTag.range.last + 1)
                        row.cleanDescription = "$before $after".trim()
                    }
                } else if (leadX != null) {
                    val qtyVal = leadX.groupValues[1].toIntOrNull() ?: 1
                    if (qtyVal in 1..25) {
                        row.quantityExpr = qtyVal
                        row.cleanDescription = leadX.groupValues[2].trim()
                    }
                } else {
                    val leadSp = LEADING_QTY_SPACE_REGEX.matchEntire(row.cleanDescription)
                    if (leadSp != null) {
                        val qtyVal = leadSp.groupValues[1].toIntOrNull() ?: 1
                        val rest = leadSp.groupValues[2].trim()
                        if (qtyVal in 1..25 && !UNIT_AFTER_NUMBER_REGEX.containsMatchIn(rest)) {
                            row.quantityExpr = qtyVal
                            row.cleanDescription = rest
                        }
                    }
                }
            }

            if (config.enableTrapFilter) {
                val (isTrap, reason) = detectTrap(row, row.cleanDescription)
                row.trapCandidate = isTrap
                row.trapReason = reason
            }
        }

        // Propagate suggested-tip trap across subsequent lines of the tip guide block
        if (config.enableTrapFilter) {
            var inTipGuide = false
            for (row in rows) {
                if (row.trapReason == "suggested_tip_guide" && TIP_GUIDE_HEADER_REGEX.containsMatchIn(row.rawText)) {
                    inTipGuide = true
                    continue
                }
                if (inTipGuide) {
                    if ('%' in row.rawText || TIP_GUIDE_CONT_REGEX.containsMatchIn(row.rawText)) {
                        row.trapCandidate = true
                        row.trapReason = "suggested_tip_guide"
                    } else {
                        inTipGuide = false
                    }
                }
            }
        }

        // Coarse zone segmentation: HEADER -> BODY -> SUMMARY -> FOOTER
        var firstBodyIdx: Int? = null
        var firstSummaryIdx: Int? = null
        var lastTotalIdx: Int? = null

        for (i in rows.indices) {
            val row = rows[i]
            if (row.trapCandidate) continue
            val isSummaryKw = SUMMARY_ANCHOR_REGEX.containsMatchIn(row.cleanDescription)
            val isFinalTotalKw =
                FINAL_TOTAL_ANCHOR_REGEX.containsMatchIn(row.cleanDescription) &&
                    !EXCLUDED_TOTAL_PREFIX_REGEX.containsMatchIn(row.cleanDescription)
            val upperDesc = row.cleanDescription.uppercase()

            if (isSummaryKw && (row.amountCents != null || "TIP" in upperDesc || "TOTAL" in upperDesc)) {
                if (firstSummaryIdx == null && firstBodyIdx != null) {
                    firstSummaryIdx = i
                }
                if (isFinalTotalKw) {
                    lastTotalIdx = i
                }
            } else if (
                firstBodyIdx == null &&
                ((row.amountCents != null && !isSummaryKw) || row.quantityExpr != null || row.weightExpr != null)
            ) {
                firstBodyIdx = i
            }
        }

        val resolvedFirstBody = firstBodyIdx ?: minOf(rows.size, 2)
        for (i in rows.indices) {
            val row = rows[i]
            row.zone = when {
                i < resolvedFirstBody -> CoarseZone.HEADER
                firstSummaryIdx != null && i >= firstSummaryIdx -> {
                    if (lastTotalIdx != null && i > lastTotalIdx) {
                        if (TRAILING_SUMMARY_LINE_REGEX.containsMatchIn(row.cleanDescription) && !row.trapCandidate) {
                            CoarseZone.SUMMARY
                        } else {
                            CoarseZone.FOOTER
                        }
                    } else {
                        CoarseZone.SUMMARY
                    }
                }
                else -> CoarseZone.BODY
            }
        }

        return rows
    }

    private fun extractTrailingPrice(row: ScanlineRow): PriceExtract {
        val text = row.rawText.trim()
        if (DATE_LIKE_ONLY_REGEX.matches(text) || STANDALONE_QTY_AT_REGEX.matches(text)) {
            return PriceExtract(null, text, null, null, null, emptyList())
        }

        val m = TRAILING_PRICE_REGEX.find(text)
            ?: return PriceExtract(null, text, null, null, null, emptyList())

        val leftText = text.substring(0, m.range.first).trim()
        val tokenStr = m.value.trim()
        val trailingAfter = text.substring(m.range.last + 1).trimStart()
        if ('%' in tokenStr || trailingAfter.startsWith('%')) {
            return PriceExtract(null, text, null, null, null, emptyList())
        }
        if (leftText.isEmpty() && row.xMax < 0.50) {
            return PriceExtract(null, text, null, null, null, emptyList())
        }
        if (RATE_AT_TAIL_REGEX.containsMatchIn(leftText)) {
            return PriceExtract(null, text, null, null, null, emptyList())
        }

        val negOpen = m.groupValues[1].isNotEmpty()
        val negPre = m.groupValues[2].isNotEmpty()
        val currencySym = m.groupValues[3]
        val dollarsRaw = m.groupValues[4].replace(",", "")
        val centsStr = m.groupValues[5]
        val negClose = m.groupValues[6].isNotEmpty()
        val negPost = m.groupValues[7].isNotEmpty()
        val taxFlag = m.groupValues[8].uppercase().ifEmpty { null }

        val isNegative = (negOpen && negClose) || negPre || negPost
        val sign = if (isNegative) -1L else 1L

        val dollarsClean = if (dollarsRaw.length >= 2 && dollarsRaw.startsWith('0')) {
            dollarsRaw.trimStart('0').ifEmpty { "0" }
        } else {
            dollarsRaw
        }
        val dollarsVal = dollarsClean.toLongOrNull() ?: return PriceExtract(null, text, null, null, null, emptyList())
        val centsVal = centsStr.toLongOrNull() ?: return PriceExtract(null, text, null, null, null, emptyList())
        val amountCents = sign * (dollarsVal * 100L + centsVal)

        val alternates = mutableListOf<Long>()
        if (row.priceConfidence < 0.88) {
            alternates.addAll(generateOcrConfusionCents(dollarsClean, centsStr, sign))
        }
        if (currencySym.isEmpty()) {
            val stripAlt = generateLeadingDollarStripCents(dollarsClean, centsStr, sign)
            if (stripAlt != null && stripAlt != amountCents && stripAlt !in alternates) {
                alternates.add(0, stripAlt)
            }
        }

        val currHint = when (currencySym) {
            "$" -> "USD"
            "\u20AC" -> "EUR"
            "\u00A3" -> "GBP"
            else -> null
        }

        return PriceExtract(
            amountCents = amountCents,
            leftText = leftText,
            tokenText = tokenStr,
            taxFlag = taxFlag,
            currencyHint = currHint,
            alternatesCents = alternates,
        )
    }

    private fun generateOcrConfusionCents(
        dollarsRaw: String,
        centsStr: String,
        sign: Long,
    ): List<Long> {
        val combined = dollarsRaw + centsStr
        val baseVal = sign * ((dollarsRaw.toLongOrNull() ?: 0L) * 100L + (centsStr.toLongOrNull() ?: 0L))
        val out = mutableListOf<Long>()
        for (pos in combined.indices) {
            val ch = combined[pos]
            val alts = DIGIT_CONFUSIONS[ch] ?: continue
            for (alt in alts) {
                if (pos == 0 && dollarsRaw.length > 1 && alt == '0') continue
                val mutated = combined.substring(0, pos) + alt + combined.substring(pos + 1)
                val parsed = mutated.toLongOrNull() ?: continue
                val valSigned = sign * parsed
                if (valSigned != baseVal && valSigned !in out) {
                    out.add(valSigned)
                }
            }
        }
        return out
    }

    /**
     * Dot-matrix/thermal receipts often misread a leading `$` as a digit (`$13.00` -> `113.00`).
     */
    private fun generateLeadingDollarStripCents(
        dollarsRaw: String,
        centsStr: String,
        sign: Long,
    ): Long? {
        if (dollarsRaw.length >= 2 && dollarsRaw[0] in charArrayOf('0', '1', '3', '4', '5', '8')) {
            val stripped = dollarsRaw.substring(1)
            val dVal = stripped.toLongOrNull() ?: return null
            val cVal = centsStr.toLongOrNull() ?: return null
            return sign * (dVal * 100L + cVal)
        }
        return null
    }

    private val COMP_ITEM_HINT_REGEX = Regex(
        """^\s*C[O0][MN]P.{0,12}(?:100(?:[.,]0[0xX%]?)?|[IL1]TEM|X[IL1]T)""",
        RegexOption.IGNORE_CASE,
    )

    private data class TrapDetection(
        val isTrap: Boolean,
        val reason: String? = null,
    )

    private fun detectTrap(row: ScanlineRow, leftText: String): TrapDetection {
        val full = row.rawText
        if (COMP_ITEM_HINT_REGEX.containsMatchIn(full)) {
            return TrapDetection(isTrap = false)
        }
        if (full.count { it == '%' } >= 2 || TIP_GUIDE_REGEX.containsMatchIn(full)) {
            return TrapDetection(isTrap = true, reason = "suggested_tip_guide")
        }
        if (SAVINGS_BANNER_REGEX.containsMatchIn(full)) {
            return TrapDetection(isTrap = true, reason = "loyalty_savings_banner")
        }
        if (TENDER_TRAP_REGEX.containsMatchIn(full)) {
            return TrapDetection(isTrap = true, reason = "payment_tender_or_card_metadata")
        }
        if (row.amountCents == null && METADATA_TRAP_REGEX.containsMatchIn(full)) {
            return TrapDetection(isTrap = true, reason = "store_or_receipt_metadata")
        }
        if (ZERO_BALANCE_DUE_REGEX.containsMatchIn(leftText) && row.amountCents == 0L) {
            return TrapDetection(isTrap = true, reason = "zero_post_tender_balance")
        }
        return TrapDetection(isTrap = false)
    }
}
