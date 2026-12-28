package com.cashbalancer.app.math

import com.cashbalancer.app.model.Adjustments
import com.cashbalancer.app.model.Balance
import com.cashbalancer.app.model.ExpenseAllocationBreakdown
import com.cashbalancer.app.model.ExpenseItem
import com.cashbalancer.app.model.FullBillMode
import com.cashbalancer.app.model.ItemizationMode
import com.cashbalancer.app.model.PaymentObligation
import com.cashbalancer.app.model.ReceiptDraft
import com.cashbalancer.app.model.Share
import com.cashbalancer.app.model.Split
import com.cashbalancer.app.model.SplitTab
import com.cashbalancer.app.model.SupportedCurrency
import com.cashbalancer.app.model.Transaction
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

object AllocationEngine {

    private fun minorScale(digits: Int): Double = 10.0.pow(digits)

    /**
     * Converts integer minor units from [fromCurrency] into integer minor units of [toCurrency]
     * using [majorRate] (target major units per 1 source major unit), properly accounting for
     * currencies with different decimal places (for example, 0-decimal `JPY` vs 2-decimal `USD`).
     */
    fun convertMinor(
        amountMinor: Long,
        fromCurrency: String,
        toCurrency: String,
        majorRate: Double,
    ): Long {
        if (fromCurrency.equals(toCurrency, ignoreCase = true)) return amountMinor
        val fromSpec = SupportedCurrency.fromCode(fromCurrency)
        val toSpec = SupportedCurrency.fromCode(toCurrency)
        val majorFrom = amountMinor.toDouble() / minorScale(fromSpec.minorDigits)
        val majorTo = majorFrom * majorRate
        return (majorTo * minorScale(toSpec.minorDigits)).roundToLong()
    }

    /**
     * Computes the implied major-unit exchange rate (`to` major units per 1 `from` major unit)
     * from stored minor-unit totals.
     */
    fun impliedMajorRate(
        fromMinor: Long,
        fromCurrency: String,
        toMinor: Long,
        toCurrency: String,
    ): Double {
        if (fromMinor <= 0L || fromCurrency.equals(toCurrency, ignoreCase = true)) return 1.0
        val fromSpec = SupportedCurrency.fromCode(fromCurrency)
        val toSpec = SupportedCurrency.fromCode(toCurrency)
        val majorFrom = fromMinor.toDouble() / minorScale(fromSpec.minorDigits)
        val majorTo = toMinor.toDouble() / minorScale(toSpec.minorDigits)
        return if (majorFrom > 0.0) majorTo / majorFrom else 1.0
    }

    private fun pow10Long(digits: Int): Long {
        var result = 1L
        repeat(digits.coerceAtLeast(0)) { result *= 10L }
        return result
    }

    /**
     * Exact integer minor-unit formatter honoring ISO 4217 currency precision (0, 2, or 3 decimals).
     */
    fun formatMinor(
        amountMinor: Long,
        currency: String = "USD",
        showPlus: Boolean = false,
        useMinusSign: Boolean = true,
    ): String {
        val spec = SupportedCurrency.fromCode(currency)
        val absVal = abs(amountMinor)
        val sign = when {
            amountMinor < 0 -> if (useMinusSign) "\u2212" else "-"
            amountMinor > 0 && showPlus -> "+"
            else -> ""
        }
        return if (spec.minorDigits == 0) {
            "$sign${spec.symbol}$absVal"
        } else {
            val scale = pow10Long(spec.minorDigits)
            val major = absVal / scale
            val rem = absVal % scale
            val remStr = rem.toString().padStart(spec.minorDigits, '0')
            "$sign${spec.symbol}$major.$remStr"
        }
    }

    /**
     * Backwards-compatible alias for USD cents formatting.
     */
    fun formatCents(
        cents: Long,
        showPlus: Boolean = false,
        useMinusSign: Boolean = true,
    ): String = formatMinor(cents, "USD", showPlus, useMinusSign)

    /**
     * Parses a user-entered currency string (e.g. "12.50", "1500" for JPY, or "1.250" for KWD) into integer minor units.
     */
    fun parseMajorToMinor(raw: String, currency: String = "USD"): Long? {
        val spec = SupportedCurrency.fromCode(currency)
        val cleaned = raw.trim()
            .replace(spec.symbol, "")
            .replace("$", "")
            .replace("\u20AC", "")
            .replace("\u00A3", "")
            .replace("\u00A5", "")
            .replace(",", "")
            .trim()
        if (cleaned.isEmpty()) return 0L

        if (spec.minorDigits == 0) {
            val v = cleaned.toLongOrNull() ?: return null
            return if (v >= 0L) v else null
        }

        val parts = cleaned.split(".")
        if (parts.size > 2) return null
        val major = parts[0].ifEmpty { "0" }.toLongOrNull() ?: return null
        if (major < 0L) return null
        val scale = pow10Long(spec.minorDigits)
        val minorPart = if (parts.size == 1 || parts[1].isEmpty()) {
            0L
        } else {
            val frac = parts[1]
            if (frac.length > spec.minorDigits || !frac.all { it.isDigit() }) return null
            val padded = frac.padEnd(spec.minorDigits, '0')
            padded.toLongOrNull() ?: return null
        }
        return major * scale + minorPart
    }

    fun formatMinorPlainInput(amountMinor: Long, currency: String = "USD"): String {
        val spec = SupportedCurrency.fromCode(currency)
        val absVal = abs(amountMinor)
        return if (spec.minorDigits == 0) {
            "$absVal"
        } else {
            val scale = pow10Long(spec.minorDigits)
            val major = absVal / scale
            val rem = absVal % scale
            val remStr = rem.toString().padStart(spec.minorDigits, '0')
            "$major.$remStr"
        }
    }

    /**
     * Exact non-negative arbitrary-precision integer (base 1e9 limbs) kept local to `commonMain`
     * so allocation math works identically across Desktop, iOS, and Android with zero `Long` overflow.
     */
    private class BigUInt private constructor(val limbs: IntArray) : Comparable<BigUInt> {
        val isZero: Boolean get() = limbs.size == 1 && limbs[0] == 0

        operator fun plus(other: BigUInt): BigUInt {
            val maxLen = maxOf(limbs.size, other.limbs.size)
            val out = IntArray(maxLen + 1)
            var carry = 0L
            for (i in 0 until maxLen) {
                val sum = carry + (if (i < limbs.size) limbs[i].toLong() else 0L) +
                    (if (i < other.limbs.size) other.limbs[i].toLong() else 0L)
                out[i] = (sum % BASE).toInt()
                carry = sum / BASE
            }
            if (carry > 0L) out[maxLen] = carry.toInt()
            return normalize(out)
        }

        operator fun times(other: BigUInt): BigUInt {
            if (isZero || other.isZero) return ZERO
            val out = LongArray(limbs.size + other.limbs.size)
            for (i in limbs.indices) {
                val a = limbs[i].toLong()
                var carry = 0L
                for (j in other.limbs.indices) {
                    val cur = out[i + j] + a * other.limbs[j].toLong() + carry
                    out[i + j] = cur % BASE
                    carry = cur / BASE
                }
                if (carry > 0L) out[i + other.limbs.size] += carry
            }
            var carry = 0L
            val res = IntArray(out.size)
            for (i in out.indices) {
                val cur = out[i] + carry
                res[i] = (cur % BASE).toInt()
                carry = cur / BASE
            }
            return normalize(res)
        }

        fun divRem(divisor: BigUInt): Pair<BigUInt, BigUInt> {
            require(!divisor.isZero) { "Division by zero" }
            if (this < divisor) return ZERO to this
            if (divisor.limbs.size == 1) {
                val d = divisor.limbs[0].toLong()
                val q = IntArray(limbs.size)
                var rem = 0L
                for (i in limbs.lastIndex downTo 0) {
                    val cur = rem * BASE + limbs[i].toLong()
                    q[i] = (cur / d).toInt()
                    rem = cur % d
                }
                return normalize(q) to of(rem)
            }
            var q = ZERO
            var rem = this
            val shifts = ArrayList<BigUInt>()
            val mults = ArrayList<BigUInt>()
            var curD = divisor
            var curM = ONE
            while (curD <= rem) {
                shifts.add(curD)
                mults.add(curM)
                curD = curD + curD
                curM = curM + curM
            }
            for (i in shifts.lastIndex downTo 0) {
                if (shifts[i] <= rem) {
                    rem = rem.subtractAssumingGreaterOrEqual(shifts[i])
                    q = q + mults[i]
                }
            }
            return q to rem
        }

        private fun subtractAssumingGreaterOrEqual(other: BigUInt): BigUInt {
            val out = IntArray(limbs.size)
            var borrow = 0L
            for (i in limbs.indices) {
                var diff = limbs[i].toLong() - borrow - (if (i < other.limbs.size) other.limbs[i].toLong() else 0L)
                if (diff < 0L) {
                    diff += BASE
                    borrow = 1L
                } else {
                    borrow = 0L
                }
                out[i] = diff.toInt()
            }
            return normalize(out)
        }

        fun toLongExact(): Long {
            var res = 0L
            for (i in limbs.lastIndex downTo 0) {
                res = res * BASE + limbs[i].toLong()
            }
            return res
        }

        override fun compareTo(other: BigUInt): Int {
            if (limbs.size != other.limbs.size) return limbs.size.compareTo(other.limbs.size)
            for (i in limbs.lastIndex downTo 0) {
                if (limbs[i] != other.limbs[i]) return limbs[i].compareTo(other.limbs[i])
            }
            return 0
        }

        companion object {
            const val BASE = 1_000_000_000L
            val ZERO = BigUInt(intArrayOf(0))
            val ONE = BigUInt(intArrayOf(1))

            fun of(value: Long): BigUInt {
                if (value <= 0L) return ZERO
                var v = value
                val tmp = ArrayList<Int>(3)
                while (v > 0L) {
                    tmp.add((v % BASE).toInt())
                    v /= BASE
                }
                return BigUInt(tmp.toIntArray())
            }

            fun normalize(arr: IntArray): BigUInt {
                var top = arr.lastIndex
                while (top > 0 && arr[top] == 0) top--
                return BigUInt(if (top == arr.lastIndex) arr else arr.copyOf(top + 1))
            }

            fun gcd(a: BigUInt, b: BigUInt): BigUInt {
                var x = a
                var y = b
                while (!y.isZero) {
                    val t = x.divRem(y).second
                    x = y
                    y = t
                }
                return x
            }

            fun lcm(a: BigUInt, b: BigUInt): BigUInt {
                if (a.isZero || b.isZero) return ZERO
                val g = gcd(a, b)
                return a.divRem(g).first * b
            }
        }
    }

    private fun allocateByBigWeights(
        totalMinor: Long,
        weights: Map<String, BigUInt>,
        participantOrder: List<String>,
        rotationSlot: Int,
    ): Map<String, Long> {
        val canonical = (participantOrder + weights.keys).distinct().sorted()
        val positiveIds = canonical.filter { w -> (weights[w] ?: BigUInt.ZERO) > BigUInt.ZERO }
        if (positiveIds.isEmpty() || totalMinor == 0L) {
            return canonical.associateWith { 0L }
        }

        val sign = if (totalMinor < 0L) -1L else 1L
        val absTotal = BigUInt.of(abs(totalMinor))
        val n = positiveIds.size
        val shift = ((rotationSlot % n) + n) % n
        val rotatedIds = (0 until n).map { idx -> positiveIds[(idx + shift) % n] }

        var totalWeight = BigUInt.ZERO
        for (id in rotatedIds) {
            totalWeight += (weights[id] ?: BigUInt.ZERO)
        }
        if (totalWeight.isZero) return canonical.associateWith { 0L }

        data class Entry(
            val id: String,
            val priorityIndex: Int,
            val floorShare: Long,
            val remainderNum: BigUInt,
        )

        var sumFloor = 0L
        val entries = rotatedIds.mapIndexed { priority, id ->
            val w = weights[id] ?: BigUInt.ZERO
            val (q, r) = (absTotal * w).divRem(totalWeight)
            val floor = q.toLongExact()
            sumFloor += floor
            Entry(id, priority, floor, r)
        }

        val leftover = (abs(totalMinor) - sumFloor).toInt().coerceIn(0, entries.size)
        val ranked = entries.sortedWith(
            compareByDescending<Entry> { it.remainderNum }
                .thenBy { it.priorityIndex }
        )

        val result = canonical.associateWith { 0L }.toMutableMap()
        for (entry in entries) {
            result[entry.id] = entry.floorShare * sign
        }
        for (i in 0 until leftover) {
            val winner = ranked[i].id
            result[winner] = (result[winner] ?: 0L) + sign
        }
        return result
    }

    /**
     * Largest-remainder integer allocation by non-negative weights with deterministic tie rotation.
     *
     * Uses exact arbitrary-precision arithmetic so large bills never overflow `Long`.
     * Consecutive transactions in a group pass incrementing [rotationSlot] values (0, 1, 2, ...),
     * rotating residual cents fairly across participants (`H34, H46`), while re-evaluating the same
     * transaction with its stored [rotationSlot] preserves the exact allocation (`H47`).
     */
    fun allocateByWeights(
        totalMinor: Long,
        weights: Map<String, Long>,
        participantOrder: List<String> = weights.keys.sorted(),
        rotationSlot: Int = 0,
    ): Map<String, Long> = allocateByBigWeights(
        totalMinor = totalMinor,
        weights = weights.mapValues { BigUInt.of(it.value.coerceAtLeast(0L)) },
        participantOrder = participantOrder,
        rotationSlot = rotationSlot,
    )

    /**
     * Equal split convenience wrapper using weight 1 for each participant.
     */
    fun splitEqually(
        totalMinor: Long,
        participantIds: List<String>,
        rotationSlot: Int = 0,
    ): Map<String, Long> {
        val unique = participantIds.distinct()
        return allocateByWeights(
            totalMinor = totalMinor,
            weights = unique.associateWith { 1L },
            participantOrder = unique.sorted(),
            rotationSlot = rotationSlot,
        )
    }

    /**
     * Computes exact shares and breakdown for any OpenAPI expense (`NONE`, `INFORMATIONAL`, or `ALLOCATED`).
     *
     * Rules enforced:
     * - `NONE` / `INFORMATIONAL`: uses top-level `split` (`Split.Ratios` or `Split.Amounts`).
     * - `ALLOCATED`:
     *   - Assigned items split across `item.ratios`.
     *   - Unassigned items (`item.ratios.isEmpty()`) split equally across unreviewed participants,
     *     falling back to all `participantIds` when everyone has reviewed (`ALLOC-01..04`).
     *   - Adjustments (`taxMinor + tipMinor - discountMinor`) distribute proportionally to pre-adjustment
     *     item subtotals (`REC-06`).
     *   - Foreign-currency bills convert exact shares to group currency `totalMinor` before rounding
     *     (`openapi.yaml` ExchangeRate / TransactionCreate).
     */
    fun calculateExpenseAllocation(
        totalMinor: Long,
        participantIds: List<String>,
        itemizationMode: ItemizationMode,
        split: Split?,
        items: List<ExpenseItem>,
        adjustments: Adjustments,
        reviewedBy: Set<String>,
        rotationSlot: Int = 0,
    ): ExpenseAllocationBreakdown {
        val ids = participantIds.distinct()
        if (ids.isEmpty()) {
            return ExpenseAllocationBreakdown(emptyMap(), emptyMap(), emptyMap(), emptyMap())
        }

        if (itemizationMode != ItemizationMode.ALLOCATED) {
            val shares = when (val s = split) {
                is Split.Amounts -> ids.associateWith { s.amountsMinor[it] ?: 0L }
                is Split.Ratios -> allocateByWeights(
                    totalMinor = totalMinor,
                    weights = s.ratios.filterKeys { it in ids },
                    participantOrder = ids.sorted(),
                    rotationSlot = rotationSlot,
                )
                null -> splitEqually(totalMinor, ids, rotationSlot)
            }
            return ExpenseAllocationBreakdown(
                claimedItemsMinor = shares,
                unclaimedItemsMinor = ids.associateWith { 0L },
                adjustmentsMinor = ids.associateWith { 0L },
                totalShareMinor = shares,
            )
        }

        // ALLOCATED mode — accumulate exact rational fractions using LCM denominator (zero premature rounding, zero overflow)
        val unreviewed = ids.filter { it !in reviewedBy }
        val unassignedPool = if (unreviewed.isNotEmpty()) unreviewed else ids

        var commonDen = BigUInt.ONE
        for (item in items) {
            val activeRatios = item.ratios.filter { (pid, w) -> pid in ids && w > 0L }
            val itemDen = if (activeRatios.isNotEmpty()) activeRatios.values.sum() else unassignedPool.size.toLong()
            if (itemDen > 0L) {
                commonDen = BigUInt.lcm(commonDen, BigUInt.of(itemDen))
            }
        }

        val exactClaimed = ids.associateWith { BigUInt.ZERO }.toMutableMap()
        val exactUnclaimed = ids.associateWith { BigUInt.ZERO }.toMutableMap()

        for (item in items) {
            if (item.amountMinor <= 0L) continue
            val activeRatios = item.ratios.filter { (pid, w) -> pid in ids && w > 0L }
            if (activeRatios.isNotEmpty()) {
                val sumW = activeRatios.values.sum()
                val scalePerWeight = commonDen.divRem(BigUInt.of(sumW)).first
                val itemAmt = BigUInt.of(item.amountMinor)
                for ((pid, w) in activeRatios) {
                    val contrib = itemAmt * BigUInt.of(w) * scalePerWeight
                    exactClaimed[pid] = (exactClaimed[pid] ?: BigUInt.ZERO) + contrib
                }
            } else {
                val poolSize = unassignedPool.size.toLong()
                if (poolSize > 0L) {
                    val scalePerPerson = commonDen.divRem(BigUInt.of(poolSize)).first
                    val contrib = BigUInt.of(item.amountMinor) * scalePerPerson
                    for (pid in unassignedPool) {
                        exactUnclaimed[pid] = (exactUnclaimed[pid] ?: BigUInt.ZERO) + contrib
                    }
                }
            }
        }

        val exactSubtotal = ids.associateWith { pid ->
            (exactClaimed[pid] ?: BigUInt.ZERO) + (exactUnclaimed[pid] ?: BigUInt.ZERO)
        }
        val hasPositiveSubtotal = exactSubtotal.values.any { it > BigUInt.ZERO }

        // Convert exact shares directly to group-currency totalMinor before rounding
        val totalShares = if (hasPositiveSubtotal) {
            allocateByBigWeights(
                totalMinor = totalMinor,
                weights = exactSubtotal,
                participantOrder = ids.sorted(),
                rotationSlot = rotationSlot,
            )
        } else {
            splitEqually(totalMinor, ids, rotationSlot)
        }

        // Compute display breakdown in group currency that sums cleanly for each participant
        val itemsBillSum = items.sumOf { it.amountMinor }
        val billTotal = itemsBillSum + adjustments.netAdjustmentMinor
        val claimedBillMinor = items.filter { it.isAssigned }.sumOf { it.amountMinor }
        val unclaimedBillMinor = items.filter { !it.isAssigned }.sumOf { it.amountMinor }
        val claimedGroupTarget = if (billTotal > 0L) {
            (BigUInt.of(claimedBillMinor) * BigUInt.of(totalMinor)).divRem(BigUInt.of(billTotal)).first.toLongExact()
        } else 0L
        val unclaimedGroupTarget = if (billTotal > 0L) {
            (BigUInt.of(unclaimedBillMinor) * BigUInt.of(totalMinor)).divRem(BigUInt.of(billTotal)).first.toLongExact()
        } else 0L

        val claimedRounded = if (exactClaimed.values.any { it > BigUInt.ZERO }) {
            allocateByBigWeights(claimedGroupTarget, exactClaimed, ids.sorted(), rotationSlot)
        } else {
            ids.associateWith { 0L }
        }
        val unclaimedRounded = if (exactUnclaimed.values.any { it > BigUInt.ZERO }) {
            allocateByBigWeights(unclaimedGroupTarget, exactUnclaimed, ids.sorted(), rotationSlot)
        } else {
            ids.associateWith { 0L }
        }
        val adjustmentsRounded = ids.associateWith { pid ->
            (totalShares[pid] ?: 0L) - (claimedRounded[pid] ?: 0L) - (unclaimedRounded[pid] ?: 0L)
        }

        return ExpenseAllocationBreakdown(
            claimedItemsMinor = claimedRounded,
            unclaimedItemsMinor = unclaimedRounded,
            adjustmentsMinor = adjustmentsRounded,
            totalShareMinor = totalShares,
        )
    }

    fun calculateExpenseShares(
        totalMinor: Long,
        participantIds: List<String>,
        itemizationMode: ItemizationMode,
        split: Split?,
        items: List<ExpenseItem>,
        adjustments: Adjustments,
        reviewedBy: Set<String>,
        rotationSlot: Int = 0,
    ): List<Share> {
        val breakdown = calculateExpenseAllocation(
            totalMinor = totalMinor,
            participantIds = participantIds,
            itemizationMode = itemizationMode,
            split = split,
            items = items,
            adjustments = adjustments,
            reviewedBy = reviewedBy,
            rotationSlot = rotationSlot,
        )
        return participantIds.distinct().map { pid ->
            Share(participantId = pid, amountMinor = breakdown.totalShareMinor[pid] ?: 0L)
        }
    }

    /**
     * Live preview breakdown for a [ReceiptDraft] in the 3-step post-scan UI.
     */
    fun previewDraftAllocation(
        draft: ReceiptDraft,
        reviewedBy: Set<String> = emptySet(),
        rotationSlot: Int = 0,
    ): ExpenseAllocationBreakdown {
        val mode = if (draft.splitTab == SplitTab.BY_ITEM) ItemizationMode.ALLOCATED else ItemizationMode.INFORMATIONAL
        val effectiveParticipants = if (draft.splitTab == SplitTab.FULL_BILL && draft.fullBillMode == FullBillMode.EVEN) {
            draft.participantIds.filter { it !in draft.evenExcludedIds }.ifEmpty { draft.participantIds }
        } else {
            draft.participantIds
        }
        val split: Split? = if (draft.splitTab == SplitTab.FULL_BILL) {
            when (draft.fullBillMode) {
                FullBillMode.EVEN -> Split.Ratios(effectiveParticipants.associateWith { 1L })
                FullBillMode.RATIO -> Split.Ratios(
                    draft.participantIds.associateWith { (draft.ratioWeights[it] ?: 1L).coerceAtLeast(0L) }
                )
                FullBillMode.AMOUNT -> Split.Amounts(
                    draft.participantIds.associateWith { draft.customAmountsMinor[it] ?: 0L }
                )
            }
        } else {
            null
        }
        return calculateExpenseAllocation(
            totalMinor = draft.totalInGroupCurrencyMinor,
            participantIds = effectiveParticipants,
            itemizationMode = mode,
            split = split,
            items = draft.items,
            adjustments = Adjustments(
                taxMinor = draft.taxMinor,
                tipMinor = draft.tipMinor,
                discountMinor = draft.discountMinor,
            ),
            reviewedBy = reviewedBy.intersect(effectiveParticipants.toSet()),
            rotationSlot = rotationSlot,
        )
    }

    /**
     * Computes net group balances (`Balance`) across all expenses and settlements.
     * Positive `amountMinor` = owed to this participant; Negative = they owe.
     */
    fun calculateNetBalances(
        memberIds: List<String>,
        transactions: List<Transaction>,
    ): List<Balance> {
        val net = memberIds.distinct().associateWith { 0L }.toMutableMap()

        for (tx in transactions) {
            when (tx) {
                is Transaction.Expense -> {
                    for ((payerId, paid) in tx.payers) {
                        net[payerId] = (net[payerId] ?: 0L) + paid
                    }
                    for (share in tx.shares) {
                        net[share.participantId] = (net[share.participantId] ?: 0L) - share.amountMinor
                    }
                }
                is Transaction.Settlement -> {
                    net[tx.fromParticipantId] = (net[tx.fromParticipantId] ?: 0L) + tx.totalMinor
                    net[tx.toParticipantId] = (net[tx.toParticipantId] ?: 0L) - tx.totalMinor
                }
            }
        }

        return net.entries.map { (id, amt) -> Balance(participantId = id, amountMinor = amt) }
    }

    /**
     * Computes `paymentObligations` according to `Group.settings.simplifyPayments`:
     * - `simplifyPayments == true`: offsets chains across members using deterministic minimum transfers.
     * - `simplifyPayments == false`: nets strictly within each pair of members.
     */
    fun calculatePaymentObligations(
        memberIds: List<String>,
        transactions: List<Transaction>,
        simplifyPayments: Boolean,
    ): List<PaymentObligation> {
        return if (simplifyPayments) {
            val balances = calculateNetBalances(memberIds, transactions)
            simplifyObligationsFromBalances(balances)
        } else {
            calculatePairwiseObligations(memberIds, transactions)
        }
    }

    fun simplifyObligationsFromBalances(balances: List<Balance>): List<PaymentObligation> {
        val debtors = balances
            .filter { it.amountMinor < 0L }
            .sortedBy { it.participantId }
            .map { it.participantId to -it.amountMinor }
            .toMutableList()
        val creditors = balances
            .filter { it.amountMinor > 0L }
            .sortedBy { it.participantId }
            .map { it.participantId to it.amountMinor }
            .toMutableList()

        val obligations = mutableListOf<PaymentObligation>()
        var dIdx = 0
        var cIdx = 0
        while (dIdx < debtors.size && cIdx < creditors.size) {
            val (debtor, debt) = debtors[dIdx]
            val (creditor, credit) = creditors[cIdx]
            val transfer = minOf(debt, credit)
            if (transfer > 0L) {
                obligations.add(
                    PaymentObligation(
                        fromParticipantId = debtor,
                        toParticipantId = creditor,
                        amountMinor = transfer,
                    )
                )
            }
            debtors[dIdx] = debtor to (debt - transfer)
            creditors[cIdx] = creditor to (credit - transfer)
            if (debtors[dIdx].second == 0L) dIdx++
            if (creditors[cIdx].second == 0L) cIdx++
        }
        return obligations
    }

    /**
     * Pairwise netting (`simplifyPayments == false`): nets obligations strictly within each `{A, B}` pair.
     */
    fun calculatePairwiseObligations(
        memberIds: List<String>,
        transactions: List<Transaction>,
    ): List<PaymentObligation> {
        val allIds = (memberIds + transactions.flatMap { tx ->
            when (tx) {
                is Transaction.Expense -> tx.payers.keys + tx.shares.map { it.participantId }
                is Transaction.Settlement -> listOf(tx.fromParticipantId, tx.toParticipantId)
            }
        }).distinct().sorted()

        // pairMatrix[from to to] = raw amount `from` owes `to`
        val raw = mutableMapOf<Pair<String, String>, Long>()

        for (tx in transactions) {
            when (tx) {
                is Transaction.Expense -> {
                    if (tx.payers.size == 1) {
                        val payerId = tx.payers.keys.first()
                        for (share in tx.shares) {
                            if (share.participantId != payerId && share.amountMinor > 0L) {
                                val key = share.participantId to payerId
                                raw[key] = (raw[key] ?: 0L) + share.amountMinor
                            }
                        }
                    } else if (tx.totalMinor > 0L) {
                        // Compute per-transaction net balances (`paid - share`) and match debtors to creditors
                        // so multi-payer pairwise obligations ALWAYS reconcile exactly with every member's net balance.
                        val txIds = (tx.payers.keys + tx.shares.map { it.participantId }).distinct()
                        val txBalances = calculateNetBalances(txIds, listOf(tx))
                        for (ob in simplifyObligationsFromBalances(txBalances)) {
                            val key = ob.fromParticipantId to ob.toParticipantId
                            raw[key] = (raw[key] ?: 0L) + ob.amountMinor
                        }
                    }
                }
                is Transaction.Settlement -> {
                    // `from` paid `to`, offsetting what `from` owed `to` (or creating credit from `to` to `from`)
                    val key = tx.toParticipantId to tx.fromParticipantId
                    raw[key] = (raw[key] ?: 0L) + tx.totalMinor
                }
            }
        }

        val obligations = mutableListOf<PaymentObligation>()
        for (i in allIds.indices) {
            for (j in i + 1 until allIds.size) {
                val a = allIds[i]
                val b = allIds[j]
                val aOwesB = raw[a to b] ?: 0L
                val bOwesA = raw[b to a] ?: 0L
                val diff = aOwesB - bOwesA
                if (diff > 0L) {
                    obligations.add(PaymentObligation(fromParticipantId = a, toParticipantId = b, amountMinor = diff))
                } else if (diff < 0L) {
                    obligations.add(PaymentObligation(fromParticipantId = b, toParticipantId = a, amountMinor = -diff))
                }
            }
        }
        return obligations
    }
}
