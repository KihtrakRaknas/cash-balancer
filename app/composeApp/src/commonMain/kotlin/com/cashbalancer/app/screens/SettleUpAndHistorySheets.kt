package com.cashbalancer.app.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SwapHoriz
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.BottomSheetOverlay
import com.cashbalancer.app.components.CBCurrencyField
import com.cashbalancer.app.components.CBTextField
import com.cashbalancer.app.components.CircleIconButton
import com.cashbalancer.app.components.CreamCard
import com.cashbalancer.app.components.CurrencyPicker
import com.cashbalancer.app.components.CurrencyPickerStyle
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.FullBillModeSelector
import com.cashbalancer.app.components.FullBillParticipantSharesList
import com.cashbalancer.app.components.ItemAssignmentCard
import com.cashbalancer.app.components.LiquidGlassPill
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.PaidBySelectorRow
import com.cashbalancer.app.components.PersonAvatar
import com.cashbalancer.app.components.PillBackButton
import com.cashbalancer.app.components.PillTone
import com.cashbalancer.app.components.PrimaryButton
import com.cashbalancer.app.components.SegmentedControl
import com.cashbalancer.app.components.SheetHeader
import com.cashbalancer.app.components.SerratedReceiptCard
import com.cashbalancer.app.components.StatusPill
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.Adjustments
import com.cashbalancer.app.model.ExpenseItem
import com.cashbalancer.app.model.FullBillMode
import com.cashbalancer.app.model.Group
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.model.Split
import com.cashbalancer.app.model.SplitTab
import com.cashbalancer.app.model.SupportedCurrency
import com.cashbalancer.app.model.Transaction
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.MonoFamily
import kotlin.math.roundToLong
/** Settle Up payment modal with live balance preview and the Group History activity sheet. */

/**
 * Dedicated Settle Up Sheet (`06 Settle up sheet.png`) with live balance-impact preview.
 */
@Composable
fun SettleUpSheet(state: AppStateHolder) {
    val groupId = state.showSettleUpForGroupId
    val group = groupId?.let { state.groupById(it) }
    val prefill = state.settleUpPrefill
    val uid = state.currentUserId

    val firstOtherId = group?.activeMembers?.firstOrNull { it.participantId != uid }?.participantId ?: uid
    var txCurrency by remember(groupId) { mutableStateOf(group?.currency ?: "USD") }
    var settleFromId by remember(groupId, prefill) {
        mutableStateOf(prefill?.fromParticipantId ?: uid)
    }
    var settleToId by remember(groupId, prefill) {
        mutableStateOf(prefill?.toParticipantId ?: firstOtherId)
    }
    var amountText by remember(groupId, prefill) {
        val initMinor = prefill?.amountMinor
        mutableStateOf(
            if (initMinor != null && initMinor > 0L) {
                AllocationEngine.formatMinorPlainInput(initMinor, group?.currency ?: "USD")
            } else {
                ""
            }
        )
    }
    var paymentMethod by remember(groupId) { mutableStateOf("Venmo") }

    fun syncSuggestedAmount(fromId: String, toId: String) {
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
        onDismiss = {
            state.showSettleUpForGroupId = null
            state.settleUpPrefill = null
        },
    ) {
        if (group != null) {
            val enteredMinor = AllocationEngine.parseMajorToMinor(amountText, txCurrency) ?: 0L
            val fxRate = state.exchangeRate(txCurrency, group.currency)
            val groupTotalMinor = if (txCurrency == group.currency) {
                enteredMinor
            } else {
                (enteredMinor * fxRate).roundToLong().coerceAtLeast(0L)
            }
            val currSpec = SupportedCurrency.fromCode(txCurrency)

            SheetHeader(
                title = "Settle Up",
                subtitle = "Record a payment in ${group.name}",
                titleSizeSp = 21f,
                closeButtonSize = 31.dp,
                onClose = {
                    state.showSettleUpForGroupId = null
                    state.settleUpPrefill = null
                },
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

            // Live balance-impact preview banner matching `06 Settle up sheet.png`
            if (groupTotalMinor > 0L && settleFromId != settleToId) {
                val balancesMap = group.balances.associate { it.participantId to it.amountMinor }
                val previewText = buildSettlementPreviewText(
                    group = group,
                    uid = uid,
                    fromId = settleFromId,
                    toId = settleToId,
                    payMinor = groupTotalMinor,
                    balancesMap = balancesMap,
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(11.dp),
                    color = CBColors.MintBanner,
                    border = BorderStroke(1.dp, CBColors.MintBorder),
                ) {
                    Text(
                        text = previewText,
                        fontSize = 12.sp,
                        lineHeight = 16.5.sp,
                        color = Color(0xFF1D4F35),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    )
                }
            }

            PrimaryButton(
                text = "Record Payment",
                enabled = groupTotalMinor > 0L && settleFromId != settleToId,
                onClick = {
                    state.submitSettlement(
                        groupId = group.groupId,
                        fromParticipantId = settleFromId,
                        toParticipantId = settleToId,
                        totalMinor = groupTotalMinor,
                        paymentMethod = paymentMethod,
                        originalCurrency = txCurrency.takeIf { it != group.currency },
                        originalTotalMinor = enteredMinor.takeIf { txCurrency != group.currency },
                    )
                },
            )
        }
    }
}

private fun buildSettlementPreviewText(
    group: Group,
    uid: String,
    fromId: String,
    toId: String,
    payMinor: Long,
    balancesMap: Map<String, Long>,
): androidx.compose.ui.text.AnnotatedString {
    val cur = group.currency
    // When someone pays `You`, show how much they still owe you (or settled); when `You` pay someone, show your group balance update.
    return if (toId == uid) {
        val payerName = group.participantById(fromId)?.firstName ?: "Member"
        val currentOwedFromPayer = group.paymentObligations
            .firstOrNull { it.fromParticipantId == fromId && it.toParticipantId == uid }
            ?.amountMinor ?: -(balancesMap[fromId] ?: 0L).coerceAtMost(0L)
        val afterOwed = currentOwedFromPayer - payMinor
        val beforeLabel = AllocationEngine.formatMinor(currentOwedFromPayer, cur, showPlus = currentOwedFromPayer > 0L) +
            if (currentOwedFromPayer > 0L) " owed to you" else ""
        val afterLabel = when {
            afterOwed == 0L -> "${AllocationEngine.formatMinor(0L, cur)} settled"
            afterOwed > 0L -> "${AllocationEngine.formatMinor(afterOwed, cur, showPlus = true)} owed to you"
            else -> "${AllocationEngine.formatMinor(afterOwed, cur)} you owe"
        }
        buildAnnotatedString {
            append("$payerName\u2019s balance will go from ")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(beforeLabel) }
            append(" to ")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("$afterLabel.") }
        }
    } else if (fromId == uid) {
        val myBefore = balancesMap[uid] ?: 0L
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
        buildAnnotatedString {
            append("Your group balance will go from ")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(beforeLabel) }
            append(" to ")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("$afterLabel.") }
        }
    } else {
        val fromName = group.participantById(fromId)?.firstName ?: "Member"
        val toName = group.participantById(toId)?.firstName ?: "Member"
        buildAnnotatedString {
            append("Records ")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(AllocationEngine.formatMinor(payMinor, cur))
            }
            append(" from $fromName to $toName.")
        }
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(rec.summary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = CBColors.Ink)
                                val sub = listOfNotNull(rec.detail, rec.createdAt).joinToString(" \u00b7 ")
                                Text(sub, fontSize = 11.5.sp, color = CBColors.TextSubtle)
                            }
                            if (rec.amountMinor != null) {
                                Text(
                                    text = AllocationEngine.formatMinor(rec.amountMinor, rec.currency),
                                    fontFamily = MonoFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CBColors.Ink,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

