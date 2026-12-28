package com.cashbalancer.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.AmountSummaryRow
import com.cashbalancer.app.components.BottomDock
import com.cashbalancer.app.components.BottomSheetOverlay
import com.cashbalancer.app.components.CBCurrencyField
import com.cashbalancer.app.components.CBTextField
import com.cashbalancer.app.components.CircleIconButton
import com.cashbalancer.app.components.DangerOutlineButton
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.InlineReviewedLabel
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.PersonAvatar
import com.cashbalancer.app.components.PillBackButton
import com.cashbalancer.app.components.PillTone
import com.cashbalancer.app.components.PrimaryButton
import com.cashbalancer.app.components.SecondaryOutlineButton
import com.cashbalancer.app.components.SerratedReceiptCard
import com.cashbalancer.app.components.SheetHeader
import com.cashbalancer.app.components.StatusPill
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.ItemizationMode
import com.cashbalancer.app.model.SupportedCurrency
import com.cashbalancer.app.model.Transaction
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.MonoFamily
import com.cashbalancer.app.theme.ReceiptMonoFamily

/**
 * Redesigned Receipt & Transaction Detail screen matching:
 * - `spec/screens/receipt-detail/01 Reopened receipt detail.png` (already reviewed / waiting state)
 * - `spec/screens/receipt-detail/01b Receipt detail needs your review.png` (unreviewed participant state)
 */
@Composable
fun TransactionDetailScreen(
    state: AppStateHolder,
    groupId: String,
    transactionId: String,
) {
    val group = state.groupById(groupId) ?: return
    val tx = state.transactionById(groupId, transactionId) ?: return
    val uid = state.currentUserId
    var confirmDelete by remember(transactionId) { mutableStateOf(false) }

    MintScreenContainer {
        when (tx) {
            is Transaction.Expense -> {
                val billCurrency = tx.originalCurrency ?: group.currency
                val isAllocated = tx.itemizationMode == ItemizationMode.ALLOCATED
                val payerIsMe = tx.primaryPayerId == uid
                val payerLabel = if (payerIsMe) {
                    "You"
                } else {
                    group.participantById(tx.primaryPayerId)?.firstName ?: "Member"
                }
                val amParticipant = uid in tx.participantIds
                val canClaimOrAssign = isAllocated && (amParticipant || uid in group.activeMemberIds)
                val reviewedByMe = uid in tx.reviewedBy
                val needsMyReview = isAllocated && amParticipant && !reviewedByMe
                val waitingNames = tx.participantIds
                    .filter { it !in tx.reviewedBy && it != uid }
                    .map { group.participantById(it)?.firstName ?: "Member" }
                val unclaimedItems = if (isAllocated) tx.items.filter { !it.isAssigned } else emptyList()
                val unreviewedPool = tx.participantIds.filter { it !in tx.reviewedBy }
                val effectivePool = if (unreviewedPool.isNotEmpty()) unreviewedPool else tx.participantIds

                val breakdown = AllocationEngine.calculateExpenseAllocation(
                    totalMinor = tx.totalMinor,
                    participantIds = tx.participantIds,
                    itemizationMode = tx.itemizationMode,
                    split = tx.split,
                    items = tx.items,
                    adjustments = tx.adjustments,
                    reviewedBy = tx.reviewedBy,
                    rotationSlot = tx.rotationSlot,
                )

                val myDelta = tx.balanceChangeFor(uid)
                val backLabel = state.backLabelFor(currentFallback = "Dashboard", avoidTitle = tx.title)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    // Top Bar: real source back pill + status pill + delete icon (only payer/reviewed)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PillBackButton(backLabel, onClick = { state.popBack() })
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            StatusPill(
                                text = if (isAllocated && !tx.resolved) "Unresolved" else "Resolved",
                                tone = if (isAllocated && !tx.resolved) PillTone.AMBER else PillTone.GREEN,
                            )
                            CircleIconButton(
                                icon = Icons.Rounded.IosShare,
                                contentDescription = "Share link",
                                onClick = { state.showShareSheetContext = group.groupId to tx.transactionId },
                                tint = CBColors.Ink,
                                size = 34.dp,
                            )
                            CircleIconButton(
                                icon = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete",
                                onClick = { confirmDelete = true },
                                tint = CBColors.TextMuted,
                                size = 34.dp,
                            )
                        }
                    }

                    // Title + action-oriented subtitle + optional Photo button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = tx.title,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.5).sp,
                                color = CBColors.Ink,
                            )
                            val subtitle = when {
                                needsMyReview -> "$payerLabel paid ${AllocationEngine.formatMinor(tx.totalMinor, group.currency)} \u00b7 Needs your review"
                                isAllocated && waitingNames.isNotEmpty() -> "$payerLabel paid ${AllocationEngine.formatMinor(tx.totalMinor, group.currency)} \u00b7 Waiting on ${waitingNames.joinToString(" & ")}"
                                isAllocated -> "$payerLabel paid ${AllocationEngine.formatMinor(tx.totalMinor, group.currency)} \u00b7 All reviewed"
                                else -> "$payerLabel paid ${AllocationEngine.formatMinor(tx.totalMinor, group.currency)} \u00b7 ${tx.occurredAt}"
                            }
                            Text(
                                text = subtitle,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = CBColors.TextMuted,
                            )
                        }

                        if (tx.hasReceiptImage) {
                            Surface(
                                modifier = Modifier
                                    .height(30.dp)
                                    .clip(CircleShape)
                                    .clickable { state.showReceiptImagePreviewForTitle = tx.title },
                                shape = CircleShape,
                                color = CBColors.Canvas,
                                border = BorderStroke(1.dp, CBColors.CardBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                        contentDescription = null,
                                        tint = CBColors.Action,
                                        modifier = Modifier.size(13.5.dp),
                                    )
                                    Text(
                                        text = "Photo",
                                        fontSize = 12.sp,
                                        lineHeight = 13.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        fontWeight = FontWeight.Bold,
                                        color = CBColors.Ink,
                                    )
                                }
                            }
                        }
                    }

                    // Action-oriented next-step callout banner for Allocated receipts
                    if (isAllocated && (needsMyReview || unclaimedItems.isNotEmpty() || waitingNames.isNotEmpty())) {
                        val isAmber = needsMyReview
                        val calloutText = when {
                            needsMyReview -> buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Your turn: ") }
                                append("Tap ")
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Claim") }
                                append(" on items you had\u2014or ")
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Assign") }
                                append(" to split items for others\u2014then tap ")
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Mark Reviewed") }
                                append(".")
                            }
                            unclaimedItems.isNotEmpty() -> {
                                val itemName = unclaimedItems.first().title
                                val othersText = waitingNames.joinToString(" & ").ifEmpty { "everyone" }
                                buildAnnotatedString {
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                        append("Nothing left for you to review. ")
                                    }
                                    append("Remind $othersText to claim ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(itemName) }
                                    append(", or tap ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Assign") }
                                    append(" to split it for them now.")
                                }
                            }
                            else -> buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("All items claimed. ") }
                                append("Waiting on ${waitingNames.joinToString(" & ")} to confirm their review.")
                            }
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isAmber) CBColors.AmberBg else CBColors.MintBanner,
                            border = BorderStroke(1.dp, if (isAmber) CBColors.AmberBorder else CBColors.MintBorder),
                        ) {
                            Text(
                                text = calloutText,
                                fontSize = 12.5.sp,
                                lineHeight = 17.5.sp,
                                color = if (isAmber) Color(0xFF7C4D05) else Color(0xFF1D4F35),
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                            )
                        }
                    }

                    // Unified Serrated Receipt Card (Items + Sales Tax/Tip + Current Shares)
                    SerratedReceiptCard(contentPadding = 16.dp) {
                        if (tx.items.isNotEmpty()) {
                            tx.items.forEachIndexed { idx, item ->
                                if (idx > 0) DashedDivider(verticalPadding = 10.dp)
                                val iClaimed = uid in item.assigneeIds
                                val claimNames = item.assigneeIds.mapNotNull { pid ->
                                    if (pid == uid) "You" else group.participantById(pid)?.firstName
                                }
                                val poolNames = effectivePool.map { pid ->
                                    if (pid == uid) "You" else group.participantById(pid)?.firstName ?: "Member"
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (canClaimOrAssign) {
                                                Modifier.clickable {
                                                    state.assignItemContext = Triple(group.groupId, tx.transactionId, item.itemId)
                                                }
                                            } else Modifier
                                        ),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                        Text(
                                            text = item.title,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CBColors.Ink,
                                        )
                                        if (isAllocated) {
                                            val subLabel = when {
                                                claimNames.size > 1 -> {
                                                    val each = item.amountMinor / claimNames.size
                                                    val eachFmt = AllocationEngine.formatMinor(each, billCurrency)
                                                    "Split by ${claimNames.joinToString(", ")} ($eachFmt ea.)"
                                                }
                                                claimNames.size == 1 -> "Claimed by ${claimNames.first()}"
                                                effectivePool.isNotEmpty() -> {
                                                    val each = item.amountMinor / effectivePool.size
                                                    val eachFmt = AllocationEngine.formatMinor(each, billCurrency)
                                                    "Unclaimed \u00b7 split on ${poolNames.joinToString(" & ")} ($eachFmt ea.)"
                                                }
                                                else -> "Unclaimed"
                                            }
                                            Text(
                                                text = subLabel,
                                                fontSize = 11.5.sp,
                                                lineHeight = 15.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (claimNames.isNotEmpty()) CBColors.Action else CBColors.AmberText,
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (canClaimOrAssign) {
                                            // Assign-to-anyone pill available to ALL members (creator or not, reviewed or not)
                                            Surface(
                                                modifier = Modifier
                                                    .height(24.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        state.assignItemContext = Triple(group.groupId, tx.transactionId, item.itemId)
                                                    },
                                                shape = CircleShape,
                                                color = if (!item.isAssigned) CBColors.AmberBg else CBColors.CreamInset,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (!item.isAssigned) CBColors.AmberBorder else CBColors.CardBorder,
                                                ),
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(horizontal = 8.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = "Assign",
                                                        fontSize = 10.5.sp,
                                                        lineHeight = 12.sp,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (!item.isAssigned) CBColors.AmberText else CBColors.TextMuted,
                                                    )
                                                }
                                            }

                                            // 1-tap self-claim pill
                                            val pillLabel = when {
                                                iClaimed && item.assigneeIds.size > 1 -> "Shared"
                                                iClaimed -> "Mine"
                                                item.isAssigned -> "+ Split"
                                                else -> "Claim"
                                            }
                                            Surface(
                                                modifier = Modifier
                                                    .height(24.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        state.toggleClaimItemOnSavedExpense(group.groupId, tx, item.itemId, uid)
                                                    },
                                                shape = CircleShape,
                                                color = if (iClaimed) CBColors.Action else CBColors.MintTint,
                                                border = BorderStroke(1.dp, if (iClaimed) CBColors.Action else CBColors.MintBorder),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 9.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                ) {
                                                    Text(
                                                        text = pillLabel,
                                                        fontSize = 11.sp,
                                                        lineHeight = 12.sp,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (iClaimed) CBColors.OnAction else CBColors.Action,
                                                    )
                                                    if (iClaimed) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = CBColors.OnAction,
                                                            modifier = Modifier.size(12.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Text(
                                            text = AllocationEngine.formatMinor(item.amountMinor, billCurrency),
                                            fontFamily = MonoFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp,
                                            color = CBColors.Ink,
                                        )
                                    }
                                }
                            }

                            if (!tx.adjustments.isEmpty) {
                                DashedDivider(verticalPadding = 10.dp)
                                if (tx.adjustments.taxMinor > 0L) {
                                    AmountSummaryRow(
                                        label = "Sales Tax",
                                        amountText = AllocationEngine.formatMinor(tx.adjustments.taxMinor, billCurrency),
                                    )
                                }
                                if (tx.adjustments.tipMinor > 0L) {
                                    Spacer(Modifier.height(5.dp))
                                    AmountSummaryRow(
                                        label = "Tip",
                                        amountText = AllocationEngine.formatMinor(tx.adjustments.tipMinor, billCurrency),
                                    )
                                }
                                if (tx.adjustments.discountMinor > 0L) {
                                    Spacer(Modifier.height(5.dp))
                                    AmountSummaryRow(
                                        label = "Discount",
                                        amountText = AllocationEngine.formatMinor(-tx.adjustments.discountMinor, billCurrency),
                                        labelColor = CBColors.Action,
                                        amountColor = CBColors.Action,
                                    )
                                }
                            }
                            DashedDivider(verticalPadding = 11.dp)
                        }

                        // CURRENT SHARES header with clear net balance headline
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "CURRENT SHARES",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp,
                                color = CBColors.TextMuted,
                            )
                            val netLabel = when {
                                myDelta > 0L -> "${AllocationEngine.formatMinor(myDelta, group.currency, showPlus = true)} OWED TO YOU"
                                myDelta < 0L -> "YOU OWE ${AllocationEngine.formatMinor(-myDelta, group.currency)}"
                                else -> "SETTLED"
                            }
                            Text(
                                text = netLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = when {
                                    myDelta > 0L -> CBColors.Action
                                    myDelta < 0L -> CBColors.Red
                                    else -> CBColors.TextMuted
                                },
                            )
                        }

                        Spacer(Modifier.height(9.dp))

                        tx.participantIds.forEachIndexed { idx, pid ->
                            if (idx > 0) Spacer(Modifier.height(9.dp))
                            val person = group.participantById(pid)
                            val isMe = pid == uid
                            val totalShare = breakdown.totalShareMinor[pid] ?: 0L
                            val claimedPart = breakdown.claimedItemsMinor[pid] ?: 0L
                            val unclaimedPart = breakdown.unclaimedItemsMinor[pid] ?: 0L
                            val adjPart = breakdown.adjustmentsMinor[pid] ?: 0L
                            val personReviewed = pid in tx.reviewedBy

                            val breakdownLine = when {
                                !isAllocated -> if (pid == tx.primaryPayerId) "Paid bill" else "Full bill share"
                                unclaimedPart > 0L && adjPart != 0L ->
                                    "${AllocationEngine.formatMinor(unclaimedPart, group.currency)} unclaimed + ${AllocationEngine.formatMinor(adjPart, group.currency)} tax/tip"
                                unclaimedPart > 0L ->
                                    "Includes ${AllocationEngine.formatMinor(unclaimedPart, group.currency)} unclaimed"
                                adjPart != 0L ->
                                    "${AllocationEngine.formatMinor(claimedPart, group.currency)} items + ${AllocationEngine.formatMinor(adjPart, group.currency)} tax/tip"
                                else -> "Claimed items"
                            }

                            val rightTagText = when {
                                pid == tx.primaryPayerId && isMe -> "your share"
                                pid == tx.primaryPayerId -> "paid bill"
                                payerIsMe && totalShare > 0L -> "owes you"
                                isMe && totalShare > 0L -> "you owe"
                                totalShare > 0L -> "owes $payerLabel"
                                else -> ""
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    PersonAvatar(
                                        initials = person?.initials ?: "?",
                                        color = person?.avatarColor ?: CBColors.AvatarSlate,
                                        size = 32.dp,
                                    )
                                    Column {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = if (isMe) "You" else person?.name ?: "Member",
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = CBColors.Ink,
                                            )
                                            if (isAllocated) {
                                                if (personReviewed) {
                                                    InlineReviewedLabel(fontSizeSp = 11f)
                                                } else {
                                                    Text(
                                                        text = if (isMe) "\u00b7 Not reviewed" else "\u00b7 Pending",
                                                        fontSize = 11.sp,
                                                        lineHeight = 12.sp,
                                                        fontWeight = if (isMe) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (isMe) CBColors.AmberText else CBColors.TextSubtle,
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = breakdownLine,
                                            fontSize = 11.5.sp,
                                            color = if (unclaimedPart > 0L) CBColors.AmberText else CBColors.TextSubtle,
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = AllocationEngine.formatMinor(totalShare, group.currency),
                                        fontFamily = MonoFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        color = CBColors.Ink,
                                    )
                                    if (rightTagText.isNotEmpty()) {
                                        Text(
                                            text = rightTagText,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                rightTagText == "owes you" -> CBColors.Action
                                                rightTagText == "you owe" -> CBColors.Red
                                                else -> CBColors.TextSubtle
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // State-aware bottom dock
                BottomDock {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (needsMyReview) {
                            SecondaryOutlineButton(
                                text = if (tx.items.isNotEmpty()) "Edit Items" else "Edit Split",
                                onClick = { state.openExpenseInReceiptEditor(group.groupId, tx) },
                                modifier = Modifier.weight(0.95f),
                            )
                            PrimaryButton(
                                text = "Mark Reviewed",
                                icon = Icons.Rounded.Check,
                                onClick = { state.markExpenseReviewedByMe(group.groupId, tx) },
                                modifier = Modifier.weight(1.25f),
                            )
                        } else {
                            SecondaryOutlineButton(
                                text = if (tx.items.isNotEmpty()) "Edit Items" else "Edit Split",
                                onClick = { state.openExpenseInReceiptEditor(group.groupId, tx) },
                                modifier = Modifier.weight(0.95f),
                            )
                            PrimaryButton(
                                text = if (isAllocated && (unclaimedItems.isNotEmpty() || waitingNames.isNotEmpty())) {
                                    "Remind & Share"
                                } else {
                                    "Share Link"
                                },
                                icon = if (isAllocated && (unclaimedItems.isNotEmpty() || waitingNames.isNotEmpty())) {
                                    Icons.Rounded.IosShare
                                } else null,
                                onClick = { state.showShareSheetContext = group.groupId to tx.transactionId },
                                modifier = Modifier.weight(1.25f),
                            )
                        }
                    }
                }
            }

            is Transaction.Settlement -> {
                val fromP = group.participantById(tx.fromParticipantId)
                val toP = group.participantById(tx.toParticipantId)
                val backLabel = state.backLabelFor(currentFallback = group.name)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PillBackButton(backLabel, onClick = { state.popBack() })
                        CircleIconButton(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete payment",
                            onClick = { confirmDelete = true },
                            tint = CBColors.TextMuted,
                            size = 34.dp,
                        )
                    }

                    SerratedReceiptCard(contentPadding = 20.dp) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StatusPill("Settlement Payment", PillTone.GREEN)
                            Text(
                                text = AllocationEngine.formatMinor(tx.totalMinor, group.currency),
                                fontFamily = MonoFamily,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = CBColors.Action,
                            )
                            Text(
                                text = "${fromP?.name ?: "Member"} paid ${toP?.name ?: "Member"}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = CBColors.Ink,
                            )
                            DashedDivider(verticalPadding = 8.dp)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Payment method", fontSize = 13.5.sp, color = CBColors.TextMuted)
                                Text(tx.paymentMethod, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = CBColors.Ink)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Date", fontSize = 13.5.sp, color = CBColors.TextMuted)
                                Text(tx.occurredAt, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = CBColors.Ink)
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        val deleteTitle = when (tx) {
            is Transaction.Expense -> "Delete ${tx.title}?"
            is Transaction.Settlement -> "Delete this payment?"
        }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = CBColors.Canvas,
            title = {
                Text(deleteTitle, fontWeight = FontWeight.ExtraBold, color = CBColors.Ink)
            },
            text = {
                Text(
                    text = "This removes it from ${group.name} and updates everyone\u2019s balances.",
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    color = CBColors.TextMuted,
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Cancel", color = CBColors.Ink, fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        state.deleteSavedTransaction(group.groupId, tx)
                    },
                ) {
                    Text("Delete", color = CBColors.Red, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

/**
 * Quick bottom sheet launched by tapping `Assign` on an unclaimed item inside `TransactionDetailScreen`.
 * Lets the user assign an item directly to one or more people (e.g., Bob & Jordan) without leaving the page.
 */
@Composable
fun AssignItemSheet(state: AppStateHolder) {
    val ctx = state.assignItemContext
    val group = ctx?.let { state.groupById(it.first) }
    val expense = ctx?.let { state.transactionById(it.first, it.second) as? Transaction.Expense }
    val item = ctx?.let { expense?.items?.firstOrNull { i -> i.itemId == it.third } }
    val uid = state.currentUserId

    var selectedIds by remember(ctx) { mutableStateOf(item?.assigneeIds ?: emptySet()) }

    BottomSheetOverlay(
        visible = group != null && expense != null && item != null,
        onDismiss = { state.assignItemContext = null },
    ) {
        if (group != null && expense != null && item != null) {
            val billCurrency = expense.originalCurrency ?: group.currency
            val formattedPrice = AllocationEngine.formatMinor(item.amountMinor, billCurrency)
            val subtitleText = if (selectedIds.isEmpty()) {
                "$formattedPrice \u00b7 Leave empty to keep unclaimed"
            } else {
                val perPersonAmount = item.amountMinor / selectedIds.size
                "$formattedPrice \u00b7 ${AllocationEngine.formatMinor(perPersonAmount, billCurrency)} each (${selectedIds.size} selected)"
            }
            val eligibleIds = (expense.participantIds + group.activeMemberIds).distinct()
            val allSelected = eligibleIds.size >= 2 && eligibleIds.all { it in selectedIds }

            SheetHeader(
                title = "Assign ${item.title}",
                subtitle = subtitleText,
                onClose = { state.assignItemContext = null },
            )

            if (eligibleIds.size >= 2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                selectedIds = if (allSelected) emptySet() else eligibleIds.toSet()
                            },
                        shape = CircleShape,
                        color = if (allSelected) CBColors.Ink else CBColors.MintTint,
                        border = BorderStroke(1.dp, if (allSelected) CBColors.Ink else CBColors.MintBorder),
                    ) {
                        Text(
                            text = if (allSelected) "Clear all" else "Select everyone",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (allSelected) CBColors.OnAction else CBColors.Action,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                    if (selectedIds.isNotEmpty() && !allSelected) {
                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { selectedIds = emptySet() },
                            shape = CircleShape,
                            color = CBColors.CreamInset,
                            border = BorderStroke(1.dp, CBColors.CardBorder),
                        ) {
                            Text(
                                text = "Unclaim",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CBColors.TextMuted,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            Column {
                eligibleIds.forEachIndexed { idx, pid ->
                    if (idx > 0) DashedDivider(verticalPadding = 8.dp)
                    val person = group.participantById(pid)
                    val checked = pid in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedIds = if (checked) selectedIds - pid else selectedIds + pid
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PersonAvatar(
                                initials = person?.initials ?: "?",
                                color = if (checked) person?.avatarColor ?: CBColors.Action else CBColors.TextDisabled,
                                size = 33.dp,
                            )
                            Text(
                                text = if (pid == uid) "You (${person?.firstName ?: "You"})" else person?.name ?: "Member",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (checked) CBColors.Ink else CBColors.TextMuted,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (checked) CBColors.Action else CBColors.Field)
                                .border(1.8.dp, if (checked) CBColors.Action else CBColors.InputBorder, RoundedCornerShape(7.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (checked) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = CBColors.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            PrimaryButton(
                text = if (selectedIds.isEmpty()) "Keep Unclaimed" else "Save Assignment",
                onClick = {
                    state.updateItemAssigneesOnSavedExpense(group.groupId, expense, item.itemId, selectedIds)
                },
            )
        }
    }
}

@Composable
fun ShareReceiptSheet(state: AppStateHolder) {
    val ctx = state.showShareSheetContext
    val group = ctx?.let { state.groupById(it.first) }
    val expense = ctx?.let { state.transactionById(it.first, it.second) as? Transaction.Expense }
    val clipboard = LocalClipboardManager.current

    BottomSheetOverlay(
        visible = group != null && expense != null,
        onDismiss = { state.showShareSheetContext = null },
    ) {
        if (group != null && expense != null) {
            val shortToken = expense.transactionId.takeLast(7)
            val shareUrl = "https://cashbalancer.app/r/$shortToken"

            SheetHeader(
                title = "Share receipt",
                subtitle = "${expense.title} \u00b7 ${AllocationEngine.formatMinor(expense.totalMinor, group.currency)}",
                onClose = { state.showShareSheetContext = null },
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = CBColors.Field,
                border = BorderStroke(1.dp, CBColors.CardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    val matrix = listOf(
                        1, 0, 1, 0, 1,
                        0, 1, 1, 1, 0,
                        1, 1, 0, 1, 1,
                        0, 1, 0, 0, 1,
                        1, 0, 1, 1, 0,
                    )
                    Surface(
                        modifier = Modifier.size(130.dp),
                        shape = RoundedCornerShape(13.dp),
                        color = CBColors.Canvas,
                        border = BorderStroke(2.dp, CBColors.Ink),
                    ) {
                        Canvas(modifier = Modifier.padding(13.dp)) {
                            val cell = size.width / 5f
                            val gap = cell * 0.18f
                            for (r in 0..4) {
                                for (c in 0..4) {
                                    if (matrix[r * 5 + c] == 1) {
                                        drawRoundRect(
                                            color = CBColors.Ink,
                                            topLeft = Offset(c * cell + gap / 2f, r * cell + gap / 2f),
                                            size = Size(cell - gap, cell - gap),
                                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = CBColors.MintTint) {
                        Text(
                            text = shareUrl.removePrefix("https://"),
                            fontFamily = ReceiptMonoFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CBColors.Action,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryOutlineButton(
                    text = "Copy Link",
                    onClick = {
                        clipboard.setText(AnnotatedString(shareUrl))
                        state.showShareSheetContext = null
                        state.showToast("Link copied to clipboard")
                    },
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = "iMessage",
                    onClick = {
                        clipboard.setText(AnnotatedString(shareUrl))
                        state.showShareSheetContext = null
                        state.showToast("Receipt link ready to share")
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            Text(
                text = "Participants can view this receipt, claim their items, and mark their share reviewed.",
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = CBColors.TextSubtle,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun EditReceiptItemSheet(state: AppStateHolder) {
    val item = state.editingDraftItem
    val draft = state.receiptDraft
    val billCurrency = draft?.originalCurrency ?: draft?.currency ?: "USD"
    val sym = SupportedCurrency.fromCode(billCurrency).symbol

    var title by remember(item?.itemId) { mutableStateOf(item?.title.orEmpty()) }
    var priceText by remember(item?.itemId) {
        mutableStateOf(item?.let { AllocationEngine.formatMinorPlainInput(it.amountMinor, billCurrency) }.orEmpty())
    }

    BottomSheetOverlay(
        visible = item != null,
        onDismiss = { state.editingDraftItem = null },
    ) {
        if (item != null) {
            SheetHeader(
                title = "Edit item",
                onClose = { state.editingDraftItem = null },
            )

            if (item.rawOcrLine != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = CBColors.ThermalBottom,
                    border = BorderStroke(1.dp, CBColors.ThermalBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(item.rawOcrLine, fontFamily = ReceiptMonoFamily, fontSize = 12.5.sp, color = CBColors.ThermalText)
                        Text(item.rawOcrPrice.orEmpty(), fontFamily = ReceiptMonoFamily, fontSize = 12.5.sp, color = CBColors.ThermalText)
                    }
                }
            }

            CBTextField(
                value = title,
                onValueChange = { title = it },
                label = "Item name",
                placeholder = "Shared Platter",
            )

            CBCurrencyField(
                value = priceText,
                onValueChange = { priceText = it },
                currencySymbol = sym,
                label = "Price",
                large = true,
            )

            if (item.quantity > 1) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .clickable { state.unrollDraftItem(item) },
                    shape = RoundedCornerShape(11.dp),
                    color = CBColors.MintTint,
                    border = BorderStroke(1.dp, CBColors.MintBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Split ${item.quantity}x qty into separate items",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CBColors.Action,
                        )
                        Text(
                            text = "Unroll \u203a",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = CBColors.Action,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DangerOutlineButton(
                    text = "Delete",
                    onClick = {
                        state.deleteDraftItem(item.itemId)
                        state.editingDraftItem = null
                    },
                    modifier = Modifier.weight(0.42f),
                )
                PrimaryButton(
                    text = "Save Item",
                    onClick = {
                        val minor = AllocationEngine.parseMajorToMinor(priceText, billCurrency) ?: item.amountMinor
                        state.updateDraftItem(
                            item.copy(
                                title = title.trim().ifEmpty { item.title },
                                amountMinor = minor,
                                needsCheck = false,
                            )
                        )
                        state.editingDraftItem = null
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun ReceiptPhotoPreviewSheet(state: AppStateHolder) {
    val receiptTitle = state.showReceiptImagePreviewForTitle
    val matchedPair = remember(receiptTitle, state.revision) {
        if (receiptTitle == null) null
        else {
            val currentDetail = state.currentScreen as? com.cashbalancer.app.model.Screen.TransactionDetail
            val fromDetail = currentDetail?.let { d ->
                val g = state.groupById(d.groupId)
                val exp = state.transactionById(d.groupId, d.transactionId) as? Transaction.Expense
                if (g != null && exp != null) g to exp else null
            }
            fromDetail ?: state.recentActivityTransactions()
                .mapNotNull { (g, tx) -> (tx as? Transaction.Expense)?.let { g to it } }
                .firstOrNull { (_, exp) -> exp.title == receiptTitle }
        }
    }

    BottomSheetOverlay(
        visible = receiptTitle != null,
        onDismiss = { state.showReceiptImagePreviewForTitle = null },
    ) {
        if (receiptTitle != null) {
            SheetHeader(
                title = "Receipt Photo",
                subtitle = matchedPair?.let { (g, exp) -> "${g.name} \u00b7 ${exp.occurredAt}" },
                onClose = { state.showReceiptImagePreviewForTitle = null },
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFFAF7F0),
                border = BorderStroke(1.dp, CBColors.ThermalBorder),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Text(
                        text = receiptTitle.uppercase(),
                        fontFamily = ReceiptMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = CBColors.ThermalText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DashedDivider(color = CBColors.ThermalBorder, verticalPadding = 4.dp)

                    val expense = matchedPair?.second
                    val currency = expense?.originalCurrency ?: matchedPair?.first?.currency ?: "USD"
                    if (expense != null && expense.items.isNotEmpty()) {
                        expense.items.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = (item.rawOcrLine ?: item.title).uppercase(),
                                    fontFamily = ReceiptMonoFamily,
                                    fontSize = 12.5.sp,
                                    color = CBColors.ThermalText,
                                )
                                Text(
                                    text = item.rawOcrPrice ?: AllocationEngine.formatMinorPlainInput(item.amountMinor, currency),
                                    fontFamily = ReceiptMonoFamily,
                                    fontSize = 12.5.sp,
                                    color = CBColors.ThermalText,
                                )
                            }
                        }
                        DashedDivider(color = CBColors.ThermalBorder, verticalPadding = 4.dp)
                        if (expense.adjustments.taxMinor > 0L) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("TAX", fontFamily = ReceiptMonoFamily, fontSize = 12.sp, color = CBColors.ThermalText)
                                Text(
                                    AllocationEngine.formatMinorPlainInput(expense.adjustments.taxMinor, currency),
                                    fontFamily = ReceiptMonoFamily,
                                    fontSize = 12.sp,
                                    color = CBColors.ThermalText,
                                )
                            }
                        }
                        if (expense.adjustments.tipMinor > 0L) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("TIP", fontFamily = ReceiptMonoFamily, fontSize = 12.sp, color = CBColors.ThermalText)
                                Text(
                                    AllocationEngine.formatMinorPlainInput(expense.adjustments.tipMinor, currency),
                                    fontFamily = ReceiptMonoFamily,
                                    fontSize = 12.sp,
                                    color = CBColors.ThermalText,
                                )
                            }
                        }
                        val displayTotal = expense.originalTotalMinor ?: expense.totalMinor
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("TOTAL", fontFamily = ReceiptMonoFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = CBColors.ThermalText)
                            Text(
                                AllocationEngine.formatMinorPlainInput(displayTotal, currency),
                                fontFamily = ReceiptMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = CBColors.ThermalText,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "SCANNED ON-DEVICE \u00b7 THANK YOU",
                            fontFamily = ReceiptMonoFamily,
                            fontSize = 10.5.sp,
                            color = CBColors.TextSubtle,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text(
                            text = "Original thermal scan attached to this expense.",
                            fontFamily = ReceiptMonoFamily,
                            fontSize = 12.sp,
                            color = CBColors.ThermalText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
