package com.cashbalancer.app.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.ActionChevronLink
import com.cashbalancer.app.components.AvatarStack
import com.cashbalancer.app.components.BottomDock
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
import com.cashbalancer.app.components.InfoBanner
import com.cashbalancer.app.components.InlineReviewedLabel
import com.cashbalancer.app.components.ItemAssignmentCard
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.PaidBySelectorRow
import com.cashbalancer.app.components.PersonAvatar
import com.cashbalancer.app.components.PillBackButton
import com.cashbalancer.app.components.PillTone
import com.cashbalancer.app.components.PrimaryButton
import com.cashbalancer.app.components.ScreenTitleHeader
import com.cashbalancer.app.components.SecondaryOutlineButton
import com.cashbalancer.app.components.SegmentedControl
import com.cashbalancer.app.components.SerratedReceiptCard
import com.cashbalancer.app.components.SheetHeader
import com.cashbalancer.app.components.StatusPill
import com.cashbalancer.app.components.StepHeaderBar
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.ExpenseItem
import com.cashbalancer.app.model.FullBillMode
import com.cashbalancer.app.model.ItemizationMode
import com.cashbalancer.app.model.Participant
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.model.SplitTab
import com.cashbalancer.app.model.SupportedCurrency
import com.cashbalancer.app.model.Transaction
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.MonoFamily
import com.cashbalancer.app.theme.ReceiptMonoFamily
/** Step 3 of 3 (assign items or split full bill) and the confirmation receipt screen. */

/**
 * Step 3 — `03`, `03b`, `03c`, `03d`: Assign items (By Item) or Split full bill (Even / Ratio / Amount).
 */
@Composable
fun ReceiptAssignScreen(state: AppStateHolder) {
    val draft = state.receiptDraft ?: return
    val uid = state.currentUserId
    val boundGroup = draft.groupId.takeIf { it.isNotBlank() }?.let { state.groupById(it) }
    val groupCurrency = boundGroup?.currency ?: draft.newGroupCurrency
    val billCurrency = draft.originalCurrency ?: groupCurrency

    val allEligibleMembers: List<Participant> = boundGroup?.activeMembers ?: draft.newGroupPeople
    val participants: List<Participant> = draft.participantIds.mapNotNull { pid ->
        allEligibleMembers.firstOrNull { it.participantId == pid }
    }
    val isEditingSaved = draft.existingTransactionId != null
    var editingTitleInline by remember(draft.existingTransactionId) { mutableStateOf(false) }
    var showChargesSheet by remember { mutableStateOf(false) }

    val existingSavedExpense = draft.existingTransactionId?.let { txId ->
        boundGroup?.let { g -> state.transactionById(g.groupId, txId) as? Transaction.Expense }
    }
    val previewReviewedBy = when {
        draft.splitTab != SplitTab.BY_ITEM -> emptySet()
        existingSavedExpense != null -> existingSavedExpense.reviewedBy
        uid in draft.participantIds -> setOf(uid)
        else -> emptySet()
    }
    val preview = AllocationEngine.previewDraftAllocation(draft, reviewedBy = previewReviewedBy)

    val evenIncludedSet = remember(draft.participantIds, draft.evenExcludedIds) {
        draft.participantIds.filter { it !in draft.evenExcludedIds }.ifEmpty { draft.participantIds }.toSet()
    }
    val customAssignedSum = participants.sumOf { draft.customAmountsMinor[it.participantId] ?: 0L }
    val customRemaining = draft.totalInGroupCurrencyMinor - customAssignedSum
    val ratioSum = participants.sumOf { draft.ratioWeights[it.participantId] ?: 1L }

    val canSave = when {
        participants.isEmpty() -> false
        draft.splitTab == SplitTab.FULL_BILL && draft.fullBillMode == FullBillMode.EVEN -> evenIncludedSet.isNotEmpty()
        draft.splitTab == SplitTab.FULL_BILL && draft.fullBillMode == FullBillMode.AMOUNT -> customRemaining == 0L
        draft.splitTab == SplitTab.FULL_BILL && draft.fullBillMode == FullBillMode.RATIO -> ratioSum > 0L
        else -> true
    }

    MintScreenContainer {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StepHeaderBar(
                backLabel = if (isEditingSaved) "Cancel" else "People",
                stepLabel = if (isEditingSaved) "Edit receipt" else "Step 3 of 3",
                onBack = { state.popBack() },
            )

            Column {
                if (isEditingSaved) {
                    if (editingTitleInline) {
                        CBTextField(
                            value = draft.title,
                            onValueChange = { state.receiptDraft = draft.copy(title = it.take(60)) },
                            label = "Receipt title",
                            trailing = {
                                Text(
                                    text = "Done",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CBColors.Action,
                                    modifier = Modifier.clickable { editingTitleInline = false },
                                )
                            },
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.clickable { editingTitleInline = true },
                        ) {
                            Text(
                                text = draft.title,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.5).sp,
                                color = CBColors.Ink,
                            )
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Rename receipt",
                                tint = CBColors.TextDisabled,
                                modifier = Modifier.padding(top = 2.dp).size(17.dp),
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (draft.splitTab == SplitTab.BY_ITEM) "Assign items" else "Split full bill",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp,
                        color = CBColors.Ink,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = when {
                        draft.splitTab == SplitTab.BY_ITEM -> "Tap names per item, or switch to Full Bill."
                        draft.fullBillMode == FullBillMode.EVEN -> "Split evenly, by ratio, or by amount."
                        draft.fullBillMode == FullBillMode.RATIO -> "Assign whole-number shares."
                        else -> "Enter exact amounts for each person."
                    },
                    fontSize = 13.5.sp,
                    color = CBColors.TextMuted,
                )
            }

            if (isEditingSaved && boundGroup != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { state.showEditParticipantsSheet = true },
                    shape = RoundedCornerShape(10.dp),
                    color = CBColors.Canvas,
                    border = BorderStroke(1.dp, CBColors.CardBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${participants.size} of ${boundGroup.activeMembers.size} people on this receipt",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CBColors.Ink,
                        )
                        ActionChevronLink(
                            text = "Edit people",
                            fontSizeSp = 12.5f,
                            iconSize = 15.dp,
                        )
                    }
                }
            }

            SegmentedControl(
                options = listOf("By Item", "Full Bill"),
                selectedIndex = if (draft.splitTab == SplitTab.BY_ITEM) 0 else 1,
                onSelect = { idx ->
                    state.setDraftSplitTab(if (idx == 0) SplitTab.BY_ITEM else SplitTab.FULL_BILL)
                },
            )

            if (draft.splitTab == SplitTab.BY_ITEM) {
                draft.items.forEach { item ->
                    ItemAssignmentCard(
                        item = item,
                        participants = participants,
                        currentUserId = uid,
                        currency = billCurrency,
                        useYouLabelForCurrentUser = true,
                        onToggleAssignee = { pid -> state.toggleDraftItemAssignee(item.itemId, pid) },
                        onToggleAll = { selectAll -> state.setAllDraftItemAssignees(item.itemId, selectAll) },
                        onEditItem = { state.openEditDraftItemSheet(item) },
                        onDelete = if (draft.items.size > 1) {
                            { state.deleteDraftItem(item.itemId) }
                        } else null,
                    )
                }

                if (isEditingSaved) {
                    DashedOutlineActionCard(
                        text = "+ Add item",
                        onClick = { state.openNewDraftItemSheet() },
                    )
                }

                // Receipt totals & personal share summary strip (tappable to edit tax/tip/discount)
                val extraChargesMinor = draft.taxMinor + draft.tipMinor - draft.discountMinor
                val myPreviewShare = preview.totalShareMinor[uid] ?: 0L
                val hasUnclaimedItems = draft.items.any { !it.isAssigned }
                CreamCard(
                    contentPadding = 13.dp,
                    onClick = { showChargesSheet = true },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = buildAnnotatedString {
                                    append("Items ${AllocationEngine.formatMinor(draft.itemsSubtotalMinor, billCurrency)}")
                                    append(" \u00b7 Tax/Tip ${AllocationEngine.formatMinor(extraChargesMinor, billCurrency)} ")
                                    withStyle(SpanStyle(color = CBColors.Action, fontWeight = FontWeight.Bold)) {
                                        append("\u00b7 Edit")
                                    }
                                },
                                fontSize = 12.sp,
                                color = CBColors.TextMuted,
                            )
                            if (uid in draft.participantIds) {
                                Text(
                                    text = if (!isEditingSaved && hasUnclaimedItems) {
                                        "Your claimed share: ${AllocationEngine.formatMinor(myPreviewShare, groupCurrency)}"
                                    } else {
                                        "Your current share: ${AllocationEngine.formatMinor(myPreviewShare, groupCurrency)}"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CBColors.Action,
                                )
                            }
                        }
                        Text(
                            text = "Total ${AllocationEngine.formatMinor(draft.totalInGroupCurrencyMinor, groupCurrency)}",
                            fontFamily = MonoFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = CBColors.Ink,
                        )
                    }
                }

                InfoBanner("Tap multiple names (or Everyone) to split an item equally, or leave items unclaimed for friends to claim later.")
            } else {
                // Full Bill (Even / Ratio / Amount) reusing shared FullBillModeSelector & FullBillParticipantSharesList
                SerratedReceiptCard(contentPadding = 16.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("${draft.title} \u00b7 Total", fontSize = 12.5.sp, color = CBColors.TextMuted)
                        Text(
                            text = AllocationEngine.formatMinor(draft.totalInGroupCurrencyMinor, groupCurrency),
                            fontFamily = MonoFamily,
                            fontSize = 33.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = CBColors.Ink,
                        )
                        val subtitle = when (draft.fullBillMode) {
                            FullBillMode.EVEN -> "Items ${AllocationEngine.formatMinor(draft.itemsSubtotalMinor, billCurrency)} \u00b7 Tax ${AllocationEngine.formatMinor(draft.taxMinor, billCurrency)} \u00b7 Tip ${AllocationEngine.formatMinor(draft.tipMinor, billCurrency)}"
                            FullBillMode.RATIO -> "$ratioSum total ${if (ratioSum == 1L) "share" else "shares"}"
                            FullBillMode.AMOUNT -> {
                                val remLabel = if (customRemaining >= 0L) {
                                    "${AllocationEngine.formatMinor(customRemaining, groupCurrency)} left"
                                } else {
                                    "${AllocationEngine.formatMinor(-customRemaining, groupCurrency)} over"
                                }
                                "${AllocationEngine.formatMinor(customAssignedSum, groupCurrency)} assigned \u00b7 $remLabel"
                            }
                        }
                        Text(
                            text = subtitle,
                            fontSize = 12.sp,
                            fontWeight = if (draft.fullBillMode == FullBillMode.AMOUNT) FontWeight.SemiBold else FontWeight.Normal,
                            color = when {
                                draft.fullBillMode == FullBillMode.AMOUNT && customRemaining != 0L -> CBColors.Red
                                draft.fullBillMode == FullBillMode.AMOUNT -> CBColors.Action
                                else -> CBColors.TextSubtle
                            },
                        )
                    }

                    DashedDivider(verticalPadding = 12.dp)

                    FullBillModeSelector(
                        selectedMode = draft.fullBillMode,
                        onSelectMode = { state.setDraftFullBillMode(it) },
                    )

                    Spacer(Modifier.height(12.dp))

                    FullBillParticipantSharesList(
                        participants = participants,
                        currentUserId = uid,
                        mode = draft.fullBillMode,
                        currency = groupCurrency,
                        totalMinorKey = draft.totalInGroupCurrencyMinor,
                        calculatedSharesMinor = preview.totalShareMinor,
                        ratioWeights = draft.ratioWeights,
                        customAmountsMinor = draft.customAmountsMinor,
                        evenIncludedIds = evenIncludedSet,
                        onToggleEvenParticipant = { state.toggleDraftEvenParticipant(it) },
                        useYouLabelForCurrentUser = true,
                        onAdjustRatio = { pid, delta -> state.adjustDraftRatio(pid, delta) },
                        onUpdateCustomAmount = { pid, minor -> state.updateDraftCustomAmount(pid, minor) },
                    )
                }

                InfoBanner("Full Bill splits the receipt total right away while keeping the scanned items visible for reference.")
            }
        }

        val targetGroupName = boundGroup?.name ?: draft.newGroupName.ifBlank { draft.title }
        BottomDock {
            PaidBySelectorRow(
                payerId = draft.payerId,
                currentUserId = uid,
                eligibleMembers = allEligibleMembers,
                onSelectPayer = { state.receiptDraft = draft.copy(payerId = it) },
            )

            PrimaryButton(
                text = if (isEditingSaved) "Save Changes" else "Save to $targetGroupName \u2192",
                enabled = canSave,
                onClick = { state.saveReceiptDraft() },
            )
        }
    }

    EditReceiptChargesSheet(
        visible = showChargesSheet,
        draft = draft,
        currency = billCurrency,
        onDismiss = { showChargesSheet = false },
        onSave = { tax, tip, disc ->
            state.receiptDraft = draft.copy(taxMinor = tax, tipMinor = tip, discountMinor = disc)
            showChargesSheet = false
        },
    )
}

/**
 * Step 4 — `04 Receipt summary.png`: Confirmation screen with animated emerald checkmark!
 */
@Composable
fun ReceiptConfirmationScreen(state: AppStateHolder) {
    val ctx = state.lastSavedReceiptContext ?: return
    val group = state.groupById(ctx.first) ?: return
    val expense = state.transactionById(ctx.first, ctx.second) as? Transaction.Expense ?: return
    val uid = state.currentUserId

    val breakdown = AllocationEngine.calculateExpenseAllocation(
        totalMinor = expense.totalMinor,
        participantIds = expense.participantIds,
        itemizationMode = expense.itemizationMode,
        split = expense.split,
        items = expense.items,
        adjustments = expense.adjustments,
        reviewedBy = expense.reviewedBy,
        rotationSlot = expense.rotationSlot,
    )

    val haptic = LocalHapticFeedback.current
    val circleScale = remember { Animatable(if (state.shouldAnimateCheckmark) 0.55f else 1f) }
    val checkProgress = remember { Animatable(if (state.shouldAnimateCheckmark) 0f else 1f) }

    LaunchedEffect(expense.transactionId) {
        if (state.shouldAnimateCheckmark) {
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            launch {
                circleScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
            launch {
                checkProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 320, delayMillis = 70),
                )
            }
            state.shouldAnimateCheckmark = false
        }
    }

    val myDelta = expense.balanceChangeFor(uid)
    val headlineSub = when {
        myDelta > 0L -> "Saved to ${group.name} \u00b7 ${AllocationEngine.formatMinor(myDelta, group.currency, showPlus = true)} owed to you"
        myDelta < 0L -> "Saved to ${group.name} \u00b7 You owe ${AllocationEngine.formatMinor(-myDelta, group.currency)}"
        else -> "Saved to ${group.name}"
    }

    MintScreenContainer {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Animated Checkmark Badge
            Box(
                modifier = Modifier
                    .scale(circleScale.value)
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(CBColors.Action),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(30.dp)) {
                    val path = Path().apply {
                        moveTo(size.width * 0.14f, size.height * 0.52f)
                        lineTo(size.width * 0.40f, size.height * 0.78f)
                        lineTo(size.width * 0.86f, size.height * 0.24f)
                    }
                    val pm = PathMeasure().apply { setPath(path, false) }
                    val drawn = Path()
                    pm.getSegment(0f, pm.length * checkProgress.value, drawn, true)
                    drawPath(
                        path = drawn,
                        color = CBColors.OnAction,
                        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("All set!", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = CBColors.Ink)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = headlineSub,
                    fontSize = 13.5.sp,
                    color = CBColors.TextMuted,
                    textAlign = TextAlign.Center,
                )
            }

            SerratedReceiptCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${expense.title} \u00b7 ${AllocationEngine.formatMinor(expense.totalMinor, group.currency)}",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = CBColors.Ink,
                    )
                    StatusPill(
                        text = if (expense.resolved) "Resolved" else "Unresolved",
                        tone = if (expense.resolved) PillTone.GREEN else PillTone.AMBER,
                    )
                }

                Spacer(Modifier.height(8.dp))

                expense.participantIds.forEachIndexed { idx, pid ->
                    if (idx > 0) DashedDivider(verticalPadding = 10.dp)
                    val person = group.participantById(pid)
                    val totalShare = breakdown.totalShareMinor[pid] ?: 0L
                    val unclaimedShare = breakdown.unclaimedItemsMinor[pid] ?: 0L
                    val claimedShare = breakdown.claimedItemsMinor[pid] ?: 0L
                    val adjShare = breakdown.adjustmentsMinor[pid] ?: 0L
                    val reviewed = pid in expense.reviewedBy

                    val detailText = when {
                        expense.itemizationMode != ItemizationMode.ALLOCATED -> "Full bill share"
                        unclaimedShare > 0L && adjShare != 0L ->
                            "${AllocationEngine.formatMinor(unclaimedShare, group.currency)} unclaimed + ${AllocationEngine.formatMinor(adjShare, group.currency)} tax/tip"
                        unclaimedShare > 0L ->
                            "Includes ${AllocationEngine.formatMinor(unclaimedShare, group.currency)} unclaimed"
                        adjShare != 0L ->
                            "${AllocationEngine.formatMinor(claimedShare, group.currency)} items + ${AllocationEngine.formatMinor(adjShare, group.currency)} tax/tip"
                        else -> "Claimed items"
                    }

                    val isMe = pid == uid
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
                                size = 34.dp,
                            )
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = if (isMe) "You" else person?.firstName ?: "Member",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CBColors.Ink,
                                    )
                                    if (expense.itemizationMode == ItemizationMode.ALLOCATED) {
                                        if (reviewed) {
                                            InlineReviewedLabel(fontSizeSp = 12f)
                                        } else {
                                            Text(
                                                text = if (person?.placeholder == true) "\u00b7 Invite pending" else "\u00b7 Pending",
                                                fontSize = 12.sp,
                                                lineHeight = 13.sp,
                                                color = CBColors.TextSubtle,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = detailText,
                                    fontSize = 12.sp,
                                    color = if (unclaimedShare > 0L) CBColors.AmberText else CBColors.TextSubtle,
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = AllocationEngine.formatMinor(totalShare, group.currency),
                                fontFamily = MonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                color = CBColors.Ink,
                            )
                            val rightTag = when {
                                pid == expense.primaryPayerId && isMe -> "your share"
                                pid == expense.primaryPayerId -> "paid bill"
                                totalShare > 0L && expense.primaryPayerId == uid -> "owes you"
                                totalShare > 0L && isMe -> "you owe"
                                totalShare > 0L -> "owes ${group.participantById(expense.primaryPayerId)?.firstName ?: "payer"}"
                                else -> ""
                            }
                            if (rightTag.isNotEmpty()) {
                                Text(
                                    text = rightTag,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = when (rightTag) {
                                        "owes you" -> CBColors.Action
                                        "you owe" -> CBColors.Red
                                        else -> CBColors.TextSubtle
                                    },
                                )
                            }
                        }
                    }
                }

                DashedDivider(verticalPadding = 11.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val footerLabel = if (expense.itemizationMode == ItemizationMode.ALLOCATED) {
                        val u = expense.unassignedCount
                        val prefix = if (u == 0) "All items claimed" else "$u ${if (u == 1) "item" else "items"} unclaimed"
                        "$prefix \u00b7 ${expense.reviewedCount}/${expense.participantIds.size} reviewed"
                    } else {
                        "Full bill split across ${expense.participantIds.size} people"
                    }
                    Text(footerLabel, fontSize = 12.sp, color = CBColors.TextSubtle)
                    Surface(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { state.openExpenseInReceiptEditor(group.groupId, expense) },
                        shape = CircleShape,
                        color = CBColors.AvatarGreyBg,
                    ) {
                        Text(
                            text = "Edit",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = CBColors.Ink,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            if (!expense.resolved) {
                InfoBanner(
                    text = "Share the receipt link so friends can claim their items and review their total.",
                    center = true,
                )
            }
        }

        BottomDock {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryOutlineButton(
                    text = "Done",
                    onClick = { state.finishConfirmedReceiptToGroup(group.groupId) },
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = "Share Link",
                    onClick = { state.showShareSheetContext = group.groupId to expense.transactionId },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

