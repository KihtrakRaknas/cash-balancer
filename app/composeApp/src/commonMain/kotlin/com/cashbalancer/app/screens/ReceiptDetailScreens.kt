package com.cashbalancer.app.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.ActionChevronLink
import com.cashbalancer.app.components.AmountSummaryRow
import com.cashbalancer.app.components.BottomDock
import com.cashbalancer.app.components.CircleIconButton
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.InlineReviewedLabel
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.PersonAvatar
import com.cashbalancer.app.components.PillBackButton
import com.cashbalancer.app.components.PillTone
import com.cashbalancer.app.components.PrimaryButton
import com.cashbalancer.app.components.SecondaryOutlineButton
import com.cashbalancer.app.components.SerratedReceiptCard
import com.cashbalancer.app.components.StatusPill
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.ItemizationMode
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.model.Transaction
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.MonoFamily

/**
 * Receipt, Simple Expense, and Settlement detail screen:
 * - Itemized receipts (`ALLOCATED` / `INFORMATIONAL`): full item claiming, assigning, review status, photo & share link.
 * - Simple expenses (`NONE`): clean payer + split breakdown and 1-tap `Edit Expense` without receipt-only clutter.
 * - Settlements: clear payment summary with group context and 1-tap `Edit Payment`.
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
                val isReceipt = tx.isReceipt
                val billCurrency = tx.originalCurrency ?: group.currency
                val hasForeignCurrency = tx.originalCurrency != null &&
                    tx.originalTotalMinor != null &&
                    !tx.originalCurrency.equals(group.currency, ignoreCase = true)
                val isAllocated = tx.itemizationMode == ItemizationMode.ALLOCATED
                val payerIsMe = tx.primaryPayerId == uid
                val payerPerson = group.participantById(tx.primaryPayerId)
                val payerLabel = if (payerIsMe) "You" else payerPerson?.firstName ?: "Member"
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
                    // Top Bar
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
                            if (isReceipt) {
                                val (statusText, statusTone) = when {
                                    isAllocated && !tx.resolved -> "Unresolved" to PillTone.AMBER
                                    needsMyReview -> "Needs review" to PillTone.AMBER
                                    else -> "Resolved" to PillTone.GREEN
                                }
                                StatusPill(text = statusText, tone = statusTone)
                                CircleIconButton(
                                    icon = Icons.Rounded.IosShare,
                                    contentDescription = "Share link",
                                    onClick = { state.showShareSheetContext = group.groupId to tx.transactionId },
                                    tint = CBColors.Ink,
                                    size = 34.dp,
                                )
                            }
                            CircleIconButton(
                                icon = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete",
                                onClick = { confirmDelete = true },
                                tint = CBColors.TextMuted,
                                size = 34.dp,
                            )
                        }
                    }

                    // Group context breadcrumb + Title + optional Photo button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            val groupLinkLabel = if (group.name.equals(tx.title, ignoreCase = true)) {
                                "Group: ${group.name}"
                            } else {
                                group.name
                            }
                            ActionChevronLink(
                                text = groupLinkLabel,
                                onClick = { state.navigateTo(Screen.GroupSummary(group.groupId)) },
                                fontSizeSp = 12.5f,
                                iconSize = 14.dp,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tx.title,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.5).sp,
                                color = CBColors.Ink,
                            )
                            val totalText = AllocationEngine.formatMinor(tx.totalMinor, group.currency)
                            val subtitle = when {
                                needsMyReview -> "$payerLabel paid $totalText \u00b7 Needs your review"
                                isAllocated && waitingNames.isNotEmpty() -> "$payerLabel paid $totalText \u00b7 Waiting on ${waitingNames.joinToString(" & ")}"
                                isAllocated -> "$payerLabel paid $totalText \u00b7 All reviewed \u00b7 ${tx.occurredAt}"
                                else -> "$payerLabel paid $totalText \u00b7 ${tx.occurredAt}"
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

                    // Main Breakdown Card
                    SerratedReceiptCard(contentPadding = 16.dp) {
                        if (!isReceipt) {
                            // Clean Paid By summary section for Simple Expenses
                            Text(
                                text = "PAID BY",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp,
                                color = CBColors.TextMuted,
                            )
                            Spacer(Modifier.height(8.dp))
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
                                        initials = payerPerson?.initials ?: "?",
                                        color = payerPerson?.avatarColor ?: CBColors.Action,
                                        size = 32.dp,
                                    )
                                    Column {
                                        Text(
                                            text = if (payerIsMe) "You (${payerPerson?.name ?: "You"})" else payerPerson?.name ?: "Member",
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CBColors.Ink,
                                        )
                                        Text(
                                            text = "Paid full expense \u00b7 ${tx.occurredAt}",
                                            fontSize = 11.5.sp,
                                            color = CBColors.TextSubtle,
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = AllocationEngine.formatMinor(tx.totalMinor, group.currency),
                                        fontFamily = MonoFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp,
                                        color = CBColors.Ink,
                                    )
                                    if (hasForeignCurrency) {
                                        Text(
                                            text = "${AllocationEngine.formatMinor(tx.originalTotalMinor!!, tx.originalCurrency!!)} ${tx.originalCurrency}",
                                            fontFamily = MonoFamily,
                                            fontSize = 11.sp,
                                            color = CBColors.TextSubtle,
                                        )
                                    }
                                }
                            }
                            DashedDivider(verticalPadding = 11.dp)
                        } else if (tx.items.isNotEmpty()) {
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

                            if (hasForeignCurrency) {
                                DashedDivider(verticalPadding = 10.dp)
                                AmountSummaryRow(
                                    label = "Receipt total (${tx.originalCurrency})",
                                    amountText = AllocationEngine.formatMinor(tx.originalTotalMinor!!, tx.originalCurrency!!),
                                )
                                Spacer(Modifier.height(4.dp))
                                AmountSummaryRow(
                                    label = "Converted (${group.currency})",
                                    amountText = AllocationEngine.formatMinor(tx.totalMinor, group.currency),
                                    labelColor = CBColors.Action,
                                    amountColor = CBColors.Action,
                                )
                            }
                            DashedDivider(verticalPadding = 11.dp)
                        }

                        // CURRENT SHARES / SPLIT BREAKDOWN header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isReceipt) "CURRENT SHARES" else "SPLIT BREAKDOWN",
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
                                !isAllocated -> if (pid == tx.primaryPayerId) "Included in split \u00b7 paid bill" else "Included in split"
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
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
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
                                                } else if (person?.placeholder == true) {
                                                    Surface(
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .clickable {
                                                                state.openPlaceholderInviteLink(
                                                                    groupId = group.groupId,
                                                                    participantId = pid,
                                                                    transactionId = tx.transactionId,
                                                                )
                                                            },
                                                        shape = CircleShape,
                                                        color = CBColors.AmberBg,
                                                        border = BorderStroke(1.dp, CBColors.AmberBorder),
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Share,
                                                                contentDescription = "Invite ${person.firstName}",
                                                                tint = CBColors.AmberText,
                                                                modifier = Modifier.size(10.dp),
                                                            )
                                                            Text(
                                                                text = "Invite",
                                                                fontSize = 10.sp,
                                                                lineHeight = 11.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = CBColors.AmberText,
                                                            )
                                                        }
                                                    }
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
                    if (!isReceipt) {
                        PrimaryButton(
                            text = "Edit Expense",
                            icon = Icons.Rounded.Edit,
                            onClick = { state.openEditSimpleExpenseSheet(group.groupId, tx) },
                        )
                    } else {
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
            }

            is Transaction.Settlement -> {
                val fromP = group.participantById(tx.fromParticipantId)
                val toP = group.participantById(tx.toParticipantId)
                val backLabel = state.backLabelFor(currentFallback = group.name)
                val headline = when {
                    tx.fromParticipantId == uid -> "You paid ${toP?.name ?: "Member"}"
                    tx.toParticipantId == uid -> "${fromP?.name ?: "Member"} paid you"
                    else -> "${fromP?.name ?: "Member"} paid ${toP?.name ?: "Member"}"
                }
                val hasForeign = tx.originalCurrency != null &&
                    tx.originalTotalMinor != null &&
                    !tx.originalCurrency.equals(group.currency, ignoreCase = true)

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
                            if (hasForeign) {
                                Text(
                                    text = "Converted from ${AllocationEngine.formatMinor(tx.originalTotalMinor!!, tx.originalCurrency!!)} ${tx.originalCurrency}",
                                    fontFamily = MonoFamily,
                                    fontSize = 12.sp,
                                    color = CBColors.TextSubtle,
                                )
                            }
                            Text(
                                text = headline,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = CBColors.Ink,
                            )
                            DashedDivider(verticalPadding = 8.dp)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Group", fontSize = 13.5.sp, color = CBColors.TextMuted)
                                ActionChevronLink(
                                    text = group.name,
                                    onClick = { state.navigateTo(Screen.GroupSummary(group.groupId)) },
                                    fontSizeSp = 13.5f,
                                    iconSize = 15.dp,
                                )
                            }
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

                BottomDock {
                    PrimaryButton(
                        text = "Edit Payment",
                        icon = Icons.Rounded.Edit,
                        onClick = { state.openEditSettlementSheet(group.groupId, tx) },
                    )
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
