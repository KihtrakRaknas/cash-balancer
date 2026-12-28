package com.cashbalancer.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.BottomSheetOverlay
import com.cashbalancer.app.components.CBCurrencyField
import com.cashbalancer.app.components.CurrencyPicker
import com.cashbalancer.app.components.CurrencyPickerStyle
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.PrimaryButton
import com.cashbalancer.app.components.SheetHeader
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.Group
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.model.SupportedCurrency
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.MonoFamily
/** Settle Up payment modal with live balance preview and the Group History activity sheet. */

/**
 * Dedicated Settle Up Sheet (`06 Settle up sheet.png`) with live balance-impact preview.
 */
@Composable
fun SettleUpSheet(state: AppStateHolder) {
    val groupId = state.showSettleUpForGroupId
    val group = groupId?.let { state.groupById(it) }
    val prefill = state.settleUpPrefill
    val editingCtx = state.editingSettlement?.takeIf { it.groupId == groupId }
    val editingSettle = editingCtx?.settlement
    val uid = state.currentUserId

    val firstOtherId = group?.activeMembers?.firstOrNull { it.participantId != uid }?.participantId ?: uid
    var txCurrency by remember(groupId, editingSettle?.transactionId) {
        mutableStateOf(editingSettle?.originalCurrency ?: group?.currency ?: "USD")
    }
    var settleFromId by remember(groupId, prefill, editingSettle?.transactionId) {
        mutableStateOf(editingSettle?.fromParticipantId ?: prefill?.fromParticipantId ?: uid)
    }
    var settleToId by remember(groupId, prefill, editingSettle?.transactionId) {
        mutableStateOf(editingSettle?.toParticipantId ?: prefill?.toParticipantId ?: firstOtherId)
    }
    var amountText by remember(groupId, prefill, editingSettle?.transactionId) {
        val initMinor = editingSettle?.let { it.originalTotalMinor ?: it.totalMinor } ?: prefill?.amountMinor
        val initCurr = editingSettle?.originalCurrency ?: group?.currency ?: "USD"
        mutableStateOf(
            if (initMinor != null && initMinor > 0L) {
                AllocationEngine.formatMinorPlainInput(initMinor, initCurr)
            } else {
                ""
            }
        )
    }
    var paymentMethod by remember(groupId, editingSettle?.transactionId) {
        mutableStateOf(editingSettle?.paymentMethod ?: "Venmo")
    }

    fun syncSuggestedAmount(fromId: String, toId: String) {
        if (editingSettle != null) return
        val g = group ?: return
        val matched = g.paymentObligations.firstOrNull {
            it.fromParticipantId == fromId && it.toParticipantId == toId
        }
        if (matched != null && matched.amountMinor > 0L) {
            txCurrency = g.currency
            amountText = AllocationEngine.formatMinorPlainInput(matched.amountMinor, g.currency)
        }
    }

    BottomSheetOverlay(
        visible = group != null,
        onDismiss = { state.dismissSettleUpSheet() },
    ) {
        if (group != null) {
            val enteredMinor = AllocationEngine.parseMajorToMinor(amountText, txCurrency) ?: 0L
            val fxRate = state.exchangeRate(txCurrency, group.currency)
            val groupTotalMinor = AllocationEngine.convertMinor(
                amountMinor = enteredMinor,
                fromCurrency = txCurrency,
                toCurrency = group.currency,
                majorRate = fxRate,
            ).coerceAtLeast(0L)
            val currSpec = SupportedCurrency.fromCode(txCurrency)

            SheetHeader(
                title = if (editingSettle != null) "Edit Payment" else "Settle Up",
                subtitle = if (editingSettle != null) "Update payment in ${group.name}" else "Record a payment in ${group.name}",
                titleSizeSp = 21f,
                closeButtonSize = 31.dp,
                onClose = { state.dismissSettleUpSheet() },
            )

            CBCurrencyField(
                value = amountText,
                onValueChange = { amountText = it },
                currencySymbol = currSpec.symbol,
                label = "Amount",
                large = true,
                trailing = {
                    CurrencyPicker(
                        selectedCurrency = txCurrency,
                        onSelectCurrency = { txCurrency = it },
                        style = CurrencyPickerStyle.PILL,
                    )
                },
            )

            if (txCurrency != group.currency && enteredMinor > 0L) {
                Text(
                    text = "Converts to ${AllocationEngine.formatMinor(groupTotalMinor, group.currency)} in ${group.currency}",
                    fontSize = 11.5.sp,
                    color = CBColors.Action,
                    fontWeight = FontWeight.Medium,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Who paid?", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    group.activeMembers.forEach { m ->
                        MemberChoiceChip(
                            label = if (m.participantId == uid) "You" else m.firstName,
                            selected = settleFromId == m.participantId,
                            onClick = {
                                val nextFrom = m.participantId
                                val nextTo = if (settleToId == nextFrom) {
                                    group.activeMembers
                                        .firstOrNull { it.participantId != nextFrom }
                                        ?.participantId ?: settleToId
                                } else {
                                    settleToId
                                }
                                settleFromId = nextFrom
                                settleToId = nextTo
                                syncSuggestedAmount(nextFrom, nextTo)
                            },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Paid to", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    group.activeMembers.filter { it.participantId != settleFromId }.forEach { m ->
                        MemberChoiceChip(
                            label = if (m.participantId == uid) "You" else m.firstName,
                            selected = settleToId == m.participantId,
                            onClick = {
                                settleToId = m.participantId
                                syncSuggestedAmount(settleFromId, m.participantId)
                            },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Payment method", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    listOf("Venmo", "Zelle", "Cash", "PayPal").forEach { method ->
                        MemberChoiceChip(
                            label = method,
                            selected = paymentMethod.equals(method, ignoreCase = true),
                            onClick = { paymentMethod = method },
                        )
                    }
                }
            }

            // Live balance-impact preview banner (turns amber when overpaying or paying against direction!)
            if (groupTotalMinor > 0L && settleFromId != settleToId) {
                val balancesMap = group.balances.associate { it.participantId to it.amountMinor }
                val preview = buildSettlementPreview(
                    group = group,
                    uid = uid,
                    fromId = settleFromId,
                    toId = settleToId,
                    payMinor = groupTotalMinor,
                    priorSameDirectionMinor = if (
                        editingSettle != null &&
                        editingSettle.fromParticipantId == settleFromId &&
                        editingSettle.toParticipantId == settleToId
                    ) editingSettle.totalMinor else 0L,
                    balancesMap = balancesMap,
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(11.dp),
                    color = if (preview.isWarning) CBColors.AmberBg else CBColors.MintBanner,
                    border = BorderStroke(1.dp, if (preview.isWarning) CBColors.AmberBorder else CBColors.MintBorder),
                ) {
                    Text(
                        text = preview.message,
                        fontSize = 12.sp,
                        lineHeight = 16.5.sp,
                        color = if (preview.isWarning) Color(0xFF7C4D05) else Color(0xFF1D4F35),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    )
                }
            }

            PrimaryButton(
                text = if (editingSettle != null) "Save Changes" else "Record Payment",
                enabled = groupTotalMinor > 0L && settleFromId != settleToId,
                onClick = {
                    if (editingSettle != null) {
                        state.submitUpdatedSettlement(
                            groupId = group.groupId,
                            existing = editingSettle,
                            fromParticipantId = settleFromId,
                            toParticipantId = settleToId,
                            totalMinor = groupTotalMinor,
                            paymentMethod = paymentMethod,
                            originalCurrency = txCurrency.takeIf { it != group.currency },
                            originalTotalMinor = enteredMinor.takeIf { txCurrency != group.currency },
                        )
                    } else {
                        state.submitSettlement(
                            groupId = group.groupId,
                            fromParticipantId = settleFromId,
                            toParticipantId = settleToId,
                            totalMinor = groupTotalMinor,
                            paymentMethod = paymentMethod,
                            originalCurrency = txCurrency.takeIf { it != group.currency },
                            originalTotalMinor = enteredMinor.takeIf { txCurrency != group.currency },
                        )
                    }
                },
            )
        }
    }
}

private data class SettlementPreviewInfo(
    val message: AnnotatedString,
    val isWarning: Boolean,
)

private fun buildSettlementPreview(
    group: Group,
    uid: String,
    fromId: String,
    toId: String,
    payMinor: Long,
    priorSameDirectionMinor: Long,
    balancesMap: Map<String, Long>,
): SettlementPreviewInfo {
    val cur = group.currency
    val currentObligation = (
        group.paymentObligations
            .firstOrNull { it.fromParticipantId == fromId && it.toParticipantId == toId }
            ?.amountMinor ?: 0L
        ) + priorSameDirectionMinor
    val reverseObligation = group.paymentObligations
        .firstOrNull { it.fromParticipantId == toId && it.toParticipantId == fromId }
        ?.amountMinor ?: 0L

    val isWarning = reverseObligation > 0L || currentObligation == 0L || payMinor > currentObligation

    if (toId == uid) {
        val payerName = group.participantById(fromId)?.firstName ?: "Member"
        if (reverseObligation > 0L) {
            return SettlementPreviewInfo(
                isWarning = true,
                message = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Heads up: ") }
                    append("You currently owe $payerName ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(AllocationEngine.formatMinor(reverseObligation, cur))
                    }
                    append(" \u2014 recording this adds ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(AllocationEngine.formatMinor(payMinor, cur))
                    }
                    append(" more that you\u2019ll owe.")
                },
            )
        }
        val currentOwedFromPayer = currentObligation.takeIf { it > 0L }
            ?: -(balancesMap[fromId] ?: 0L).coerceAtMost(0L)
        val afterOwed = currentOwedFromPayer - payMinor
        val beforeLabel = AllocationEngine.formatMinor(currentOwedFromPayer, cur, showPlus = currentOwedFromPayer > 0L) +
            if (currentOwedFromPayer > 0L) " owed to you" else ""
        val afterLabel = when {
            afterOwed == 0L -> "${AllocationEngine.formatMinor(0L, cur)} settled"
            afterOwed > 0L -> "${AllocationEngine.formatMinor(afterOwed, cur, showPlus = true)} owed to you"
            else -> "${AllocationEngine.formatMinor(afterOwed, cur)} you owe"
        }
        return SettlementPreviewInfo(
            isWarning = afterOwed < 0L || currentOwedFromPayer == 0L,
            message = buildAnnotatedString {
                if (afterOwed < 0L) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Overpayment: ") }
                }
                append("$payerName\u2019s balance will go from ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(beforeLabel) }
                append(" to ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("$afterLabel.") }
            },
        )
    } else if (fromId == uid) {
        val payeeName = group.participantById(toId)?.firstName ?: "Member"
        if (reverseObligation > 0L) {
            return SettlementPreviewInfo(
                isWarning = true,
                message = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Heads up: ") }
                    append("$payeeName currently owes you ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(AllocationEngine.formatMinor(reverseObligation, cur))
                    }
                    append(". Did you mean $payeeName paid you?")
                },
            )
        }
        val myBefore = (balancesMap[uid] ?: 0L) - priorSameDirectionMinor
        val myAfter = myBefore + payMinor
        val beforeLabel = when {
            myBefore < 0L -> "${AllocationEngine.formatMinor(myBefore, cur)} you owe"
            myBefore > 0L -> "${AllocationEngine.formatMinor(myBefore, cur, showPlus = true)} owed to you"
            else -> "${AllocationEngine.formatMinor(0L, cur)} settled"
        }
        val afterLabel = when {
            myAfter == 0L -> "${AllocationEngine.formatMinor(0L, cur)} settled"
            myAfter < 0L -> "${AllocationEngine.formatMinor(myAfter, cur)} you owe"
            else -> "${AllocationEngine.formatMinor(myAfter, cur, showPlus = true)} owed to you"
        }
        return SettlementPreviewInfo(
            isWarning = isWarning,
            message = buildAnnotatedString {
                if (myBefore >= 0L || myAfter > 0L) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Note: ") }
                }
                append("Your group balance will go from ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(beforeLabel) }
                append(" to ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("$afterLabel.") }
            },
        )
    } else {
        val fromName = group.participantById(fromId)?.firstName ?: "Member"
        val toName = group.participantById(toId)?.firstName ?: "Member"
        return SettlementPreviewInfo(
            isWarning = isWarning,
            message = buildAnnotatedString {
                if (reverseObligation > 0L) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Heads up ($toName owes $fromName): ") }
                }
                append("Records ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(AllocationEngine.formatMinor(payMinor, cur))
                }
                append(" from $fromName to $toName.")
            },
        )
    }
}

@Composable
private fun MemberChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) CBColors.Action else CBColors.Field,
        border = BorderStroke(1.2.dp, if (selected) CBColors.Action else CBColors.InputBorder),
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) CBColors.OnAction else CBColors.Ink,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
        )
    }
}

/**
 * Append-only Group Activity History Sheet (`GET /groups/{groupId}/activity`).
 */
@Composable
fun GroupActivityHistorySheet(state: AppStateHolder) {
    val groupId = state.showGroupActivitySheetForId
    val group = groupId?.let { state.groupById(it) }
    val records = groupId?.let { state.activityForGroup(it) }.orEmpty()

    BottomSheetOverlay(
        visible = group != null,
        onDismiss = { state.showGroupActivitySheetForId = null },
    ) {
        if (group != null) {
            SheetHeader(
                title = "Group History",
                subtitle = group.name,
                closeButtonSize = 32.dp,
                onClose = { state.showGroupActivitySheetForId = null },
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (records.isEmpty()) {
                    Text("No history recorded yet.", fontSize = 13.5.sp, color = CBColors.TextMuted)
                } else {
                    records.forEachIndexed { idx, rec ->
                        if (idx > 0) DashedDivider(verticalPadding = 9.dp)
                        val linkedTx = rec.transactionId?.let { state.transactionById(group.groupId, it) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (linkedTx != null) {
                                        Modifier.clickable {
                                            state.showGroupActivitySheetForId = null
                                            state.navigateTo(Screen.TransactionDetail(group.groupId, linkedTx.transactionId))
                                        }
                                    } else Modifier
                                ),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(rec.summary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = CBColors.Ink)
                                val sub = listOfNotNull(
                                    rec.detail?.takeUnless { it.equals(group.name, ignoreCase = true) },
                                    rec.createdAt,
                                ).joinToString(" \u00b7 ")
                                Text(sub, fontSize = 11.5.sp, color = CBColors.TextSubtle)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                if (rec.amountMinor != null) {
                                    Text(
                                        text = AllocationEngine.formatMinor(rec.amountMinor, rec.currency),
                                        fontFamily = MonoFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CBColors.Ink,
                                    )
                                }
                                if (linkedTx != null) {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = "Open transaction",
                                        tint = CBColors.Action,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

