package com.cashbalancer.app.scanner

import com.cashbalancer.app.math.AllocationEngine

/**
 * Stage 5: Integer-Cent Financial Reconciliation Solver & Deterministic Self-Healing Passes
 * (ported from `stage5_reconciler.py`).
 */
object ReceiptReconciler {

    private val SUSPECT_LEAK_REGEX = Regex(
        """(%|TIP|GRAT|CASH|TENDER|CHANGE|SAVED|SAVINGS|VISA|MASTERCARD|AMEX|BALANCE|AUTH)""",
        RegexOption.IGNORE_CASE,
    )
    private val DISCOUNT_TOTAL_LABEL_REGEX = Regex(
        """D[IT1][ES]C[O0]UNT\s*T[O0]TAL|T[O0]TAL\s*D[IT1][ES]C[O0]UNT""",
        RegexOption.IGNORE_CASE,
    )

    fun recomputeDraftTotals(draft: ExtractedReceiptDraft) {
        val compSub = draft.items.sumOf { it.amountCents }
        val adjSum = draft.adjustments.sumOf { it.amountCents }
        val compTot = compSub + adjSum

        draft.computedSubtotalCents = compSub
        draft.computedTotalCents = compTot
        draft.subtotalDeltaCents = draft.scannedSubtotalCents?.let { compSub - it }
        draft.reconciliationDeltaCents = draft.scannedTotalCents?.let { compTot - it } ?: 0L
    }

    private fun currentPrimaryDelta(draft: ExtractedReceiptDraft): Long {
        if (draft.scannedTotalCents != null) return draft.reconciliationDeltaCents
        return draft.subtotalDeltaCents ?: 0L
    }

    data class ReconciliationResult(
        val draft: ExtractedReceiptDraft,
        val repairs: List<RepairLogEntry>,
    )

    private data class ModifierRef(
        val parentItem: ExtractedLineItem,
        val modifier: ExtractedModifier,
    )

    fun reconcileAndSelfHeal(
        draft: ExtractedReceiptDraft,
        scanlines: List<ScanlineRow>,
        config: ReceiptPipelineConfig,
    ): ReconciliationResult {
        val repairs = mutableListOf<RepairLogEntry>()
        val lineMap = scanlines.associateBy { it.lineId }
        val cur = draft.currencyCode
        recomputeDraftTotals(draft)

        // --- PASS 1: Subtotal Double-Count Guard ---
        if (config.enablePass1SubtotalGuard && draft.items.size >= 2) {
            val deltaBefore = currentPrimaryDelta(draft)
            val lastItem = draft.items.last()
            val priorSum = draft.items.dropLast(1).sumOf { it.amountCents }

            if (draft.scannedSubtotalCents == null && lastItem.amountCents == priorSum && priorSum > 0L) {
                val removed = draft.items.removeAt(draft.items.lastIndex)
                draft.scannedSubtotalCents = removed.amountCents
                removed.sourceLineIds.forEach { lid ->
                    lineMap[lid]?.let {
                        it.fsmKind = ClassifiedKind.SUBTOTAL
                        it.fsmNote = "repaired_pass1_subtotal_double_count"
                    }
                }
                recomputeDraftTotals(draft)
                repairs.add(
                    RepairLogEntry(
                        passName = "Pass 1: Subtotal Double-Count",
                        description = "Reclassified trailing '${removed.title}' as subtotal.",
                        affectedLineIds = removed.sourceLineIds.toList(),
                        deltaBeforeCents = deltaBefore,
                        deltaAfterCents = currentPrimaryDelta(draft),
                    )
                )
            } else if (
                draft.scannedSubtotalCents != null &&
                draft.subtotalDeltaCents == draft.scannedSubtotalCents &&
                draft.scannedSubtotalCents!! > 0L
            ) {
                val idx = draft.items.indexOfLast { it.amountCents == draft.scannedSubtotalCents }
                if (idx >= 0) {
                    val removed = draft.items.removeAt(idx)
                    removed.sourceLineIds.forEach { lid ->
                        lineMap[lid]?.let {
                            it.fsmKind = ClassifiedKind.SUBTOTAL
                            it.fsmNote = "repaired_pass1_duplicate_subtotal"
                        }
                    }
                    recomputeDraftTotals(draft)
                    repairs.add(
                        RepairLogEntry(
                            passName = "Pass 1: Subtotal Double-Count",
                            description = "Removed duplicate subtotal row '${removed.title}'.",
                            affectedLineIds = removed.sourceLineIds.toList(),
                            deltaBeforeCents = deltaBefore,
                            deltaAfterCents = currentPrimaryDelta(draft),
                        )
                    )
                }
            }
        }

        // --- PASS 1b: Duplicate Summary Discount Total Guard ---
        if (config.enablePass1SubtotalGuard && draft.adjustments.isNotEmpty()) {
            val compSum = draft.items.sumOf { it.itemDiscountCents }
            if (compSum < 0L) {
                val kept = mutableListOf<ExtractedAdjustment>()
                for (adj in draft.adjustments) {
                    if (adj.kind == AdjustmentKind.DISCOUNT && DISCOUNT_TOTAL_LABEL_REGEX.containsMatchIn(adj.label)) {
                        val deltaBefore = currentPrimaryDelta(draft)
                        adj.sourceLineIds.forEach { lid ->
                            lineMap[lid]?.let {
                                it.fsmKind = ClassifiedKind.IGNORE
                                it.fsmNote = "repaired_pass1b_duplicate_discount_total"
                            }
                        }
                        repairs.add(
                            RepairLogEntry(
                                passName = "Pass 1b: Duplicate Discount Summary",
                                description = "Ignored summary discount '${adj.label}' (already applied on items).",
                                affectedLineIds = adj.sourceLineIds.toList(),
                                deltaBeforeCents = deltaBefore,
                                deltaAfterCents = deltaBefore - adj.amountCents,
                            )
                        )
                    } else {
                        kept.add(adj)
                    }
                }
                if (kept.size != draft.adjustments.size) {
                    draft.adjustments.clear()
                    draft.adjustments.addAll(kept)
                    recomputeDraftTotals(draft)
                }
            }
        }

        // --- PASS 2: Tip-Grid / Tender Leak Exclusion ---
        if (config.enablePass2TrapLeak && draft.scannedTotalCents != null && draft.reconciliationDeltaCents > 0L) {
            val surplus = draft.reconciliationDeltaCents
            val suspectItems = draft.items.filterIndexed { idx, it ->
                SUSPECT_LEAK_REGEX.containsMatchIn(it.title) || idx >= (draft.items.size - 3).coerceAtLeast(0)
            }
            val keywordSuspects = suspectItems.filter { SUSPECT_LEAK_REGEX.containsMatchIn(it.title) }
            val matchedSubset = findLeakedSubset(
                keywordSuspects = keywordSuspects,
                allSuspects = suspectItems,
                surplus = surplus,
                subtotalDeltaCents = draft.subtotalDeltaCents,
            )

            if (matchedSubset != null) {
                val deltaBefore = draft.reconciliationDeltaCents
                val dropIds = matchedSubset.map { it.id }.toSet()
                draft.items.removeAll { it.id in dropIds }
                val affected = mutableListOf<String>()
                for (item in matchedSubset) {
                    affected.addAll(item.sourceLineIds)
                    item.sourceLineIds.forEach { lid ->
                        lineMap[lid]?.let {
                            it.fsmKind = ClassifiedKind.IGNORE
                            it.fsmNote = "repaired_pass2_leaked_trap_removed"
                        }
                    }
                }
                recomputeDraftTotals(draft)
                repairs.add(
                    RepairLogEntry(
                        passName = "Pass 2: Trap / Tender Leak Exclusion",
                        description = "Removed leaked footer line(s) matching ${AllocationEngine.formatMinor(surplus, cur)}.",
                        affectedLineIds = affected,
                        deltaBeforeCents = deltaBefore,
                        deltaAfterCents = draft.reconciliationDeltaCents,
                    )
                )
            }
        }

        // --- PASS 3: Inclusive-Modifier Disambiguation ---
        if (config.enablePass3InclusiveModifiers) {
            val targetSurplus = when {
                draft.subtotalDeltaCents != null && draft.subtotalDeltaCents!! > 0L -> draft.subtotalDeltaCents!!
                draft.scannedSubtotalCents == null && draft.scannedTotalCents != null && draft.reconciliationDeltaCents > 0L ->
                    draft.reconciliationDeltaCents
                else -> 0L
            }

            if (targetSurplus > 0L) {
                val modRefs = mutableListOf<ModifierRef>()
                for (it in draft.items) {
                    for (mod in it.modifiers) {
                        if (mod.amountCents > 0L && !mod.isPriceIncludedInParent) {
                            modRefs.add(ModifierRef(parentItem = it, modifier = mod))
                        }
                    }
                }
                if (modRefs.size in 1..16) {
                    val chosenMods = if (modRefs.sumOf { it.modifier.amountCents } == targetSurplus) {
                        modRefs
                    } else {
                        findModifierSubset(modRefs, targetSurplus)
                    }

                    if (chosenMods != null) {
                        val deltaBefore = currentPrimaryDelta(draft)
                        val affected = mutableListOf<String>()
                        for ((parentItem, mod) in chosenMods) {
                            mod.isPriceIncludedInParent = true
                            parentItem.amountCents = (parentItem.amountCents - mod.amountCents).coerceAtLeast(0L)
                            parentItem.confidence = ReviewConfidence.NEEDS_REVIEW
                            parentItem.confidenceReason = "Modifier included in parent price"
                            affected.add(mod.lineId)
                            lineMap[mod.lineId]?.fsmNote = "repaired_pass3_inclusive_modifier"
                        }
                        recomputeDraftTotals(draft)
                        repairs.add(
                            RepairLogEntry(
                                passName = "Pass 3: Inclusive-Modifier Disambiguation",
                                description = "Marked ${chosenMods.size} modifier(s) as included in parent price.",
                                affectedLineIds = affected,
                                deltaBeforeCents = deltaBefore,
                                deltaAfterCents = currentPrimaryDelta(draft),
                            )
                        )
                    }
                }
            }
        }

        // --- PASS 4a: Summary Adjustment Leading-'$' / OCR Digit Repair ---
        if (config.enablePass4OcrDigitRepair && draft.scannedSubtotalCents != null && draft.scannedTotalCents != null) {
            val nonAdjGap = draft.scannedTotalCents!! - draft.scannedSubtotalCents!!
            val adjSum = draft.adjustments.sumOf { it.amountCents }
            val adjDelta = adjSum - nonAdjGap
            if (adjDelta != 0L && draft.adjustments.isNotEmpty()) {
                data class AdjMatch(val adj: ExtractedAdjustment, val row: ScanlineRow, val oldCents: Long, val newCents: Long)
                val matches = mutableListOf<AdjMatch>()
                for (adj in draft.adjustments) {
                    val primaryLid = adj.sourceLineIds.lastOrNull() ?: continue
                    val row = lineMap[primaryLid] ?: continue
                    if (row.amountCents == null || row.alternateAmountsCents.isEmpty()) continue
                    for (altCents in row.alternateAmountsCents) {
                        if (altCents <= 0L) continue
                        if (adj.amountCents - altCents == adjDelta) {
                            matches.add(AdjMatch(adj, row, adj.amountCents, altCents))
                        }
                    }
                }
                if (matches.size == 1) {
                    val m = matches[0]
                    val deltaBefore = currentPrimaryDelta(draft)
                    m.adj.amountCents = m.newCents
                    m.adj.confidence = ReviewConfidence.NEEDS_REVIEW
                    m.adj.confidenceReason = "Auto-adjusted from ${AllocationEngine.formatMinor(m.oldCents, cur)}"
                    m.row.amountCents = m.newCents
                    m.row.fsmNote = "repaired_pass4a_adj_digit_${m.oldCents}_to_${m.newCents}"
                    recomputeDraftTotals(draft)
                    repairs.add(
                        RepairLogEntry(
                            passName = "Pass 4: OCR Single-Digit Candidate Repair",
                            description = "Fixed adjustment '${m.adj.label}' to match total.",
                            affectedLineIds = listOf(m.row.lineId),
                            deltaBeforeCents = deltaBefore,
                            deltaAfterCents = currentPrimaryDelta(draft),
                        )
                    )
                }
            }
        }

        // --- PASS 4b: Impossible Item Price Leading-'$' Strip (item > scannedSubtotal) ---
        if (config.enablePass4OcrDigitRepair && draft.scannedSubtotalCents != null && draft.scannedSubtotalCents!! > 0L) {
            val sub = draft.scannedSubtotalCents!!
            for (item in draft.items) {
                if (item.amountCents <= sub) continue
                val primaryLid = item.sourceLineIds.lastOrNull() ?: continue
                val row = lineMap[primaryLid] ?: continue
                if (row.amountCents == null || row.alternateAmountsCents.isEmpty()) continue
                val viable = row.alternateAmountsCents.filter { it in 1L..sub && it < item.amountCents }
                if (viable.isNotEmpty()) {
                    val oldCents = item.amountCents
                    val newCents = viable.first()
                    val deltaBefore = currentPrimaryDelta(draft)
                    item.amountCents = newCents
                    item.confidence = ReviewConfidence.NEEDS_REVIEW
                    item.confidenceReason = "Check price (was ${AllocationEngine.formatMinor(oldCents, cur)})"
                    row.amountCents = newCents
                    row.fsmNote = "repaired_pass4b_leading_dollar_${oldCents}_to_${newCents}"
                    recomputeDraftTotals(draft)
                    repairs.add(
                        RepairLogEntry(
                            passName = "Pass 4: Leading-'$' Digit Strip",
                            description = "Stripped likely misread '$' prefix on '${item.title}'.",
                            affectedLineIds = listOf(row.lineId),
                            deltaBeforeCents = deltaBefore,
                            deltaAfterCents = currentPrimaryDelta(draft),
                        )
                    )
                }
            }
        }

        // --- PASS 4: OCR Single-Digit Candidate Repair ---
        if (config.enablePass4OcrDigitRepair) {
            val targetDelta = when {
                draft.scannedTotalCents != null && draft.reconciliationDeltaCents != 0L -> draft.reconciliationDeltaCents
                draft.subtotalDeltaCents != null && draft.subtotalDeltaCents != 0L -> draft.subtotalDeltaCents!!
                else -> 0L
            }

            if (targetDelta != 0L) {
                data class ItemMatch(val item: ExtractedLineItem, val row: ScanlineRow, val oldCents: Long, val newCents: Long)
                val matches = mutableListOf<ItemMatch>()
                for (it in draft.items) {
                    val primaryLid = it.sourceLineIds.lastOrNull() ?: continue
                    val row = lineMap[primaryLid] ?: continue
                    val rowAmt = row.amountCents ?: continue
                    if (row.alternateAmountsCents.isEmpty()) continue
                    for (altCents in row.alternateAmountsCents) {
                        if (altCents <= 0L) continue
                        if (rowAmt - altCents == targetDelta) {
                            if (draft.scannedSubtotalCents != null && draft.subtotalDeltaCents == 0L) continue
                            matches.add(ItemMatch(it, row, rowAmt, altCents))
                        }
                    }
                }
                if (matches.size == 1) {
                    val m = matches[0]
                    val deltaBefore = currentPrimaryDelta(draft)
                    m.item.amountCents = m.item.amountCents - m.oldCents + m.newCents
                    m.item.confidence = ReviewConfidence.NEEDS_REVIEW
                    m.item.confidenceReason = "Check price (was ${AllocationEngine.formatMinor(m.oldCents, cur)})"
                    m.row.amountCents = m.newCents
                    m.row.fsmNote = "repaired_pass4_ocr_digit_${m.oldCents}_to_${m.newCents}"
                    recomputeDraftTotals(draft)
                    repairs.add(
                        RepairLogEntry(
                            passName = "Pass 4: OCR Single-Digit Candidate Repair",
                            description = "Substituted OCR digit candidate on '${m.item.title}'.",
                            affectedLineIds = listOf(m.row.lineId),
                            deltaBeforeCents = deltaBefore,
                            deltaAfterCents = currentPrimaryDelta(draft),
                        )
                    )
                }
            }
        }

        // --- Final Confidence State Evaluation ---
        recomputeDraftTotals(draft)
        val hasUnreconciledTotal = draft.scannedTotalCents != null && draft.reconciliationDeltaCents != 0L
        val hasUnreconciledSubOnly =
            draft.scannedTotalCents == null && draft.scannedSubtotalCents != null && draft.subtotalDeltaCents != 0L
        val anyRowNeedsReview =
            draft.items.any { it.confidence == ReviewConfidence.NEEDS_REVIEW } ||
                draft.adjustments.any { it.confidence == ReviewConfidence.NEEDS_REVIEW }

        draft.reconciliationState = when {
            hasUnreconciledTotal || hasUnreconciledSubOnly || draft.items.isEmpty() -> ReconciliationState.UNRECONCILED
            draft.handwrittenTipDetected || anyRowNeedsReview || draft.scannedTotalCents == null -> ReconciliationState.NEEDS_REVIEW
            else -> ReconciliationState.VERIFIED
        }

        return ReconciliationResult(draft = draft, repairs = repairs)
    }

    private fun findLeakedSubset(
        keywordSuspects: List<ExtractedLineItem>,
        allSuspects: List<ExtractedLineItem>,
        surplus: Long,
        subtotalDeltaCents: Long?,
    ): List<ExtractedLineItem>? {
        val pools = listOf(keywordSuspects to true, allSuspects to false)
        for ((pool, isKeywordOnly) in pools) {
            for (i in pool.indices) {
                val single = pool[i]
                if (single.amountCents == surplus) {
                    if (!isKeywordOnly && !SUSPECT_LEAK_REGEX.containsMatchIn(single.title) && subtotalDeltaCents != surplus) {
                        continue
                    }
                    return listOf(single)
                }
            }
            for (i in pool.indices) {
                for (j in i + 1 until pool.size) {
                    val a = pool[i]
                    val b = pool[j]
                    if (a.amountCents + b.amountCents == surplus) {
                        val allKw = SUSPECT_LEAK_REGEX.containsMatchIn(a.title) && SUSPECT_LEAK_REGEX.containsMatchIn(b.title)
                        if (!isKeywordOnly && !allKw && subtotalDeltaCents != surplus) {
                            continue
                        }
                        return listOf(a, b)
                    }
                }
            }
        }
        return null
    }

    private fun findModifierSubset(
        modRefs: List<ModifierRef>,
        targetSurplus: Long,
    ): List<ModifierRef>? {
        val current = mutableListOf<ModifierRef>()
        fun dfs(index: Int, remaining: Long, targetSize: Int): Boolean {
            if (current.size == targetSize) return remaining == 0L
            if (index >= modRefs.size || remaining < 0L) return false
            for (i in index until modRefs.size) {
                val entry = modRefs[i]
                current.add(entry)
                if (dfs(i + 1, remaining - entry.modifier.amountCents, targetSize)) return true
                current.removeAt(current.lastIndex)
            }
            return false
        }
        for (size in 1..modRefs.size) {
            current.clear()
            if (dfs(0, targetSurplus, size)) return current.toList()
        }
        return null
    }
}
