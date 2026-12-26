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
import com.cashbalancer.app.components.CurrencyPickerPill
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

@Composable
fun GroupSummaryScreen(state: AppStateHolder, groupId: String) {
    val group = state.groupById(groupId) ?: return
    val uid = state.currentUserId
    val myBal = group.myBalanceMinor
    val others = group.activeMembers.filter { it.participantId != uid }
    val txs = state.transactionsForGroup(group.groupId)
    val menuExpanded = state.showAddMenuForGroupId == group.groupId

    val obligationsToMe = group.paymentObligations.filter { it.toParticipantId == uid }
    val obligationsFromMe = group.paymentObligations.filter { it.fromParticipantId == uid }
    val thirdPartyObligations = group.paymentObligations.filter {
        it.fromParticipantId != uid && it.toParticipantId != uid
    }

    MintScreenContainer {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                // Top Navigation Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillBackButton("Dashboard", onClick = { state.popBack() })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircleIconButton(
                            icon = Icons.Rounded.History,
                            contentDescription = "Group history",
                            onClick = { state.showGroupActivitySheetForId = group.groupId },
                            tint = CBColors.TextMuted,
                            size = 35.dp,
                        )
                        CircleIconButton(
                            icon = Icons.Rounded.Edit,
                            contentDescription = "Group settings",
                            onClick = { state.navigateTo(Screen.GroupSettings(group.groupId)) },
                            tint = CBColors.Ink,
                            size = 35.dp,
                        )
                        CircleIconButton(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = "Leave group",
                            onClick = { state.leaveGroup(group.groupId) },
                            tint = CBColors.TextMuted,
                            size = 35.dp,
                        )
                    }
                }

                // Serrated Group Balance Card
                SerratedReceiptCard(contentPadding = 16.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = group.name,
                            fontSize = 13.5.sp,
                            color = CBColors.TextMuted,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = AllocationEngine.formatMinor(myBal, group.currency, showPlus = myBal > 0L),
                            fontSize = 35.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.9).sp,
                            color = when {
                                myBal > 0L -> CBColors.Action
                                myBal < 0L -> CBColors.Red
                                else -> CBColors.Ink
                            },
                        )
                        Text(
                            text = when {
                                myBal > 0L -> "owed to you"
                                myBal < 0L -> "you owe"
                                else -> "all settled"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                myBal > 0L -> CBColors.Action
                                myBal < 0L -> CBColors.Red
                                else -> CBColors.TextMuted
                            },
                        )

                        DashedDivider(verticalPadding = 12.dp)

                        when {
                            obligationsToMe.size >= 2 -> {
                                Text(
                                    text = "Who owes you",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = CBColors.TextMuted,
                                )
                                Spacer(Modifier.height(9.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    obligationsToMe.take(3).forEach { ob ->
                                        val person = group.participantById(ob.fromParticipantId)
                                        if (person != null) {
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(13.dp))
                                                    .clickable { state.openSettleUpFromObligation(group.groupId, ob) },
                                                shape = RoundedCornerShape(13.dp),
                                                color = CBColors.CreamInset,
                                                border = BorderStroke(1.dp, CBColors.CardBorder),
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    PersonAvatar(person.initials, person.avatarColor, size = 36.dp)
                                                    Text(
                                                        text = person.firstName,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = CBColors.Ink,
                                                        maxLines = 1,
                                                    )
                                                    Text(
                                                        text = AllocationEngine.formatMinor(ob.amountMinor, group.currency, showPlus = true),
                                                        fontFamily = MonoFamily,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = CBColors.Action,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            obligationsToMe.size == 1 && obligationsFromMe.isEmpty() -> {
                                val ob = obligationsToMe.first()
                                val person = group.participantById(ob.fromParticipantId)
                                if (person != null) {
                                    SingleObligationCard(
                                        personName = person.name,
                                        initials = person.initials,
                                        avatarColor = person.avatarColor,
                                        subtitle = "${person.firstName} owes you",
                                        formattedAmount = AllocationEngine.formatMinor(ob.amountMinor, group.currency, showPlus = true),
                                        positive = true,
                                        actionLabel = "Record payment",
                                        onClick = { state.openSettleUpFromObligation(group.groupId, ob) },
                                    )
                                }
                            }

                            obligationsFromMe.isNotEmpty() -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    obligationsFromMe.forEach { ob ->
                                        val person = group.participantById(ob.toParticipantId)
                                        if (person != null) {
                                            SingleObligationCard(
                                                personName = person.name,
                                                initials = person.initials,
                                                avatarColor = person.avatarColor,
                                                subtitle = "You owe ${person.firstName}",
                                                formattedAmount = AllocationEngine.formatMinor(-ob.amountMinor, group.currency),
                                                positive = false,
                                                actionLabel = "Settle up",
                                                onClick = { state.openSettleUpFromObligation(group.groupId, ob) },
                                            )
                                        }
                                    }
                                }
                            }

                            thirdPartyObligations.isNotEmpty() -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = "You\u2019re settled \u00b7 Remaining between members",
                                        fontSize = 12.sp,
                                        color = CBColors.TextMuted,
                                        modifier = Modifier.align(Alignment.CenterHorizontally),
                                    )
                                    thirdPartyObligations.forEach { ob ->
                                        val fromP = group.participantById(ob.fromParticipantId)?.firstName ?: "Member"
                                        val toP = group.participantById(ob.toParticipantId)?.firstName ?: "Member"
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text("$fromP owes $toP", fontSize = 12.5.sp, color = CBColors.TextSubtle)
                                            Text(
                                                AllocationEngine.formatMinor(ob.amountMinor, group.currency),
                                                fontFamily = MonoFamily,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = CBColors.Ink,
                                            )
                                        }
                                    }
                                }
                            }

                            else -> {
                                Text(
                                    text = if (others.isEmpty()) "Invite friends to start splitting bills" else "Everyone is settled up",
                                    fontSize = 13.sp,
                                    color = CBColors.TextMuted,
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "ACTIVITY",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.7.sp,
                    color = CBColors.AvatarGreen,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )

                CreamCard(contentPadding = 15.dp) {
                    if (txs.isEmpty()) {
                        Text(
                            text = "No expenses yet. Tap + Add to scan a receipt or add an expense.",
                            fontSize = 13.5.sp,
                            color = CBColors.TextMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                        )
                    } else {
                        txs.forEachIndexed { idx, tx ->
                            if (idx > 0) DashedDivider(verticalPadding = 11.dp)
                            GroupTransactionRow(
                                state = state,
                                groupCurrency = group.currency,
                                group = group,
                                tx = tx,
                                onClick = { state.navigateTo(Screen.TransactionDetail(group.groupId, tx.transactionId)) },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(84.dp))
            }

            // Frosted Scrim when Liquid Glass Add menu is expanded
            androidx.compose.animation.AnimatedVisibility(
                visible = menuExpanded,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(CBColors.Scrim)
                        .clickable { state.showAddMenuForGroupId = null },
                )
            }

            // Floating Liquid Glass Add Menu (`03 Group summary add menu expanded.png` — 3 pills)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = menuExpanded,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LiquidGlassPill(
                            label = "Scan Receipt",
                            icon = Icons.Rounded.CropFree,
                            tinted = false,
                            onClick = {
                                state.showAddMenuForGroupId = null
                                state.navigateTo(Screen.ReceiptCapture(group.groupId))
                            },
                        )
                        LiquidGlassPill(
                            label = "Add Expense",
                            icon = Icons.Rounded.AttachMoney,
                            tinted = false,
                            onClick = {
                                state.showAddMenuForGroupId = null
                                state.openAddExpenseSheet(group.groupId, SplitTab.FULL_BILL)
                            },
                        )
                        LiquidGlassPill(
                            label = "Settle Up",
                            icon = Icons.Rounded.SwapHoriz,
                            tinted = false,
                            onClick = {
                                state.showAddMenuForGroupId = null
                                state.openSettleUpSheet(group.groupId)
                            },
                        )
                    }
                }

                LiquidGlassPill(
                    label = if (menuExpanded) null else "Add",
                    icon = if (menuExpanded) Icons.Rounded.Close else Icons.Rounded.Add,
                    tinted = !menuExpanded,
                    onClick = {
                        state.showAddMenuForGroupId = if (menuExpanded) null else group.groupId
                    },
                )
            }
        }
    }
}

@Composable
private fun SingleObligationCard(
    personName: String,
    initials: String,
    avatarColor: Color,
    subtitle: String,
    formattedAmount: String,
    positive: Boolean,
    actionLabel: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(13.dp),
        color = CBColors.CreamInset,
        border = BorderStroke(1.dp, CBColors.CardBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PersonAvatar(initials, avatarColor, size = 36.dp)
                Column {
                    Text(personName, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                    Text(
                        text = "$subtitle \u00b7 $actionLabel \u203a",
                        fontSize = 11.5.sp,
                        color = if (positive) CBColors.Action else CBColors.TextSubtle,
                    )
                }
            }
            StatusPill(
                text = formattedAmount,
                tone = if (positive) PillTone.GREEN else PillTone.RED,
            )
        }
    }
}

@Composable
private fun GroupTransactionRow(
    state: AppStateHolder,
    groupCurrency: String,
    group: Group,
    tx: Transaction,
    onClick: () -> Unit,
) {
    val uid = state.currentUserId
    when (tx) {
        is Transaction.Expense -> {
            val payerName = if (tx.primaryPayerId == uid) "You" else group.participantById(tx.primaryPayerId)?.firstName ?: "Member"
            val isDirectOneOnOne = !tx.isReceipt && tx.participantIds.size == 1 && tx.participantIds.first() != tx.primaryPayerId

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    if (isDirectOneOnOne) {
                        val recipientId = tx.participantIds.first()
                        val recipientName = if (recipientId == uid) "You" else group.participantById(recipientId)?.firstName ?: "Member"
                        Text(
                            text = "$payerName \u2192 $recipientName",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CBColors.Ink,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tx.title,
                            fontSize = 12.5.sp,
                            color = CBColors.TextSubtle,
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Text(
                                text = tx.title,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = CBColors.Ink,
                            )
                            if (tx.isReceipt) {
                                StatusPill(
                                    text = if (tx.resolved) "Resolved" else "Unresolved",
                                    tone = if (tx.resolved) PillTone.GREEN else PillTone.AMBER,
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        val targets = tx.participantIds
                            .filter { it != tx.primaryPayerId }
                            .take(3)
                            .joinToString(", ") {
                                if (it == uid) "You" else group.participantById(it)?.firstName ?: "Member"
                            }
                        val sub = if (tx.isReceipt) {
                            val who = if (targets.isNotEmpty()) "$payerName \u2192 $targets" else "$payerName paid"
                            "Receipt \u00b7 $who"
                        } else {
                            "$payerName paid \u00b7 Split ${tx.participantIds.size} ways"
                        }
                        Text(text = sub, fontSize = 12.sp, color = CBColors.TextSubtle)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = AllocationEngine.formatMinor(tx.totalMinor, groupCurrency),
                        fontFamily = MonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = CBColors.Ink,
                    )
                    if (tx.originalCurrency != null && tx.originalTotalMinor != null) {
                        Text(
                            text = AllocationEngine.formatMinor(tx.originalTotalMinor, tx.originalCurrency),
                            fontFamily = MonoFamily,
                            fontSize = 11.sp,
                            color = CBColors.TextSubtle,
                        )
                    }
                    Text(text = tx.occurredAt, fontSize = 11.sp, color = CBColors.TextSubtle)
                }
            }
        }

        is Transaction.Settlement -> {
            val fromName = if (tx.fromParticipantId == uid) "You" else group.participantById(tx.fromParticipantId)?.firstName ?: "Member"
            val toName = if (tx.toParticipantId == uid) "You" else group.participantById(tx.toParticipantId)?.firstName ?: "Member"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Text(
                            text = "$fromName paid $toName",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CBColors.Ink,
                        )
                        StatusPill("Payment", PillTone.GREEN)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Via ${tx.paymentMethod}",
                        fontSize = 12.sp,
                        color = CBColors.TextSubtle,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = AllocationEngine.formatMinor(tx.totalMinor, groupCurrency),
                        fontFamily = MonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = CBColors.Action,
                    )
                    Text(text = tx.occurredAt, fontSize = 11.sp, color = CBColors.TextSubtle)
                }
            }
        }
    }
}

/**
 * Combined Add Expense Sheet (`04 Add expense full bill sheet.png` & `05 Add expense by item sheet.png`).
 * Reuses `SegmentedControl("Full Bill", "By Item")`, `CurrencyPickerPill`, `FullBillModeSelector`,
 * `FullBillParticipantSharesList`, `ItemAssignmentCard`, and `PaidBySelectorRow` from `SplitBuilderComponents`.
 */
@Composable
fun AddExpenseSheet(state: AppStateHolder) {
    val groupId = state.showAddExpenseForGroupId
    val group = groupId?.let { state.groupById(it) }
    val uid = state.currentUserId

    var splitTab by remember(groupId, state.addExpenseInitialTab) {
        mutableStateOf(state.addExpenseInitialTab)
    }
    var txCurrency by remember(groupId) { mutableStateOf(group?.currency ?: "USD") }
    var title by remember(groupId) { mutableStateOf("") }
    var payerId by remember(groupId) { mutableStateOf(uid) }

    // Full Bill tab state
    var amountText by remember(groupId) {
        mutableStateOf(AllocationEngine.formatMinorPlainInput(6000L, group?.currency ?: "USD"))
    }
    var fullBillMode by remember(groupId) { mutableStateOf(FullBillMode.EVEN) }
    var evenIncludedIds by remember(groupId) {
        mutableStateOf(group?.activeMemberIds.orEmpty().toSet())
    }
    var ratioWeights by remember(groupId) {
        mutableStateOf(group?.activeMemberIds.orEmpty().associateWith { 1L })
    }
    var customAmountsMinor by remember(groupId) {
        val ids = group?.activeMemberIds.orEmpty()
        mutableStateOf(AllocationEngine.splitEqually(6000L, ids))
    }

    // By Item tab state
    var manualItems by remember(groupId) {
        mutableStateOf(
            listOf(
                ExpenseItem(
                    itemId = state.newClientId(),
                    title = "Entree",
                    amountMinor = 3000L,
                    ratios = mapOf(uid to 1L),
                ),
                ExpenseItem(
                    itemId = state.newClientId(),
                    title = "Shared Platter",
                    amountMinor = 6000L,
                    ratios = emptyMap(),
                ),
            )
        )
    }
    var editingInlineItemId by remember(groupId) { mutableStateOf<String?>(null) }
    var taxMinor by remember(groupId) { mutableStateOf(0L) }
    var tipMinor by remember(groupId) { mutableStateOf(0L) }
    var editingChargesInline by remember(groupId) { mutableStateOf(false) }

    BottomSheetOverlay(
        visible = group != null,
        onDismiss = { state.showAddExpenseForGroupId = null },
    ) {
        if (group != null) {
            val members = group.activeMembers
            val fxRate = state.exchangeRate(txCurrency, group.currency)
            val currSpec = SupportedCurrency.fromCode(txCurrency)

            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column {
                    Text(
                        text = "Add Expense",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp,
                        color = CBColors.Ink,
                    )
                    Text(
                        text = group.name,
                        fontSize = 12.5.sp,
                        color = CBColors.TextMuted,
                    )
                }
                CircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    onClick = { state.showAddExpenseForGroupId = null },
                    size = 31.dp,
                )
            }

            // Two-tab segmented toggle: Full Bill | By Item
            SegmentedControl(
                options = listOf("Full Bill", "By Item"),
                selectedIndex = if (splitTab == SplitTab.FULL_BILL) 0 else 1,
                onSelect = { idx ->
                    splitTab = if (idx == 0) SplitTab.FULL_BILL else SplitTab.BY_ITEM
                },
            )

            if (splitTab == SplitTab.FULL_BILL) {
                val enteredMinor = AllocationEngine.parseMajorToMinor(amountText, txCurrency) ?: 0L
                val groupTotalMinor = if (txCurrency == group.currency) {
                    enteredMinor
                } else {
                    (enteredMinor * fxRate).roundToLong().coerceAtLeast(0L)
                }

                val ratioSum = members.sumOf { ratioWeights[it.participantId] ?: 1L }
                val customSum = members.sumOf { customAmountsMinor[it.participantId] ?: 0L }
                val customRemaining = groupTotalMinor - customSum

                val previewShares = when (fullBillMode) {
                    FullBillMode.EVEN -> AllocationEngine.splitEqually(
                        totalMinor = groupTotalMinor,
                        participantIds = evenIncludedIds.toList(),
                    )
                    FullBillMode.RATIO -> AllocationEngine.allocateByWeights(
                        totalMinor = groupTotalMinor,
                        weights = ratioWeights,
                        participantOrder = members.map { it.participantId },
                    )
                    FullBillMode.AMOUNT -> customAmountsMinor
                }

                val canSaveFullBill = groupTotalMinor > 0L && when (fullBillMode) {
                    FullBillMode.EVEN -> evenIncludedIds.isNotEmpty()
                    FullBillMode.RATIO -> ratioSum > 0L
                    FullBillMode.AMOUNT -> customRemaining == 0L
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 505.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CBCurrencyField(
                        value = amountText,
                        onValueChange = { raw ->
                            amountText = raw
                            val parsed = AllocationEngine.parseMajorToMinor(raw, txCurrency) ?: 0L
                            val nextGroupTotal = if (txCurrency == group.currency) parsed else (parsed * fxRate).roundToLong()
                            if (fullBillMode != FullBillMode.AMOUNT) {
                                customAmountsMinor = AllocationEngine.splitEqually(nextGroupTotal, members.map { it.participantId })
                            }
                        },
                        currencySymbol = currSpec.symbol,
                        label = "Amount",
                        large = true,
                        trailing = {
                            CurrencyPickerPill(
                                selectedCurrency = txCurrency,
                                onSelectCurrency = { txCurrency = it },
                            )
                        },
                    )

                    if (txCurrency != group.currency && enteredMinor > 0L) {
                        Text(
                            text = "Converts to ${AllocationEngine.formatMinor(groupTotalMinor, group.currency)} in ${group.currency} (1 $txCurrency = $fxRate ${group.currency})",
                            fontSize = 11.5.sp,
                            color = CBColors.Action,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    CBTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = "What was it for?",
                        placeholder = "Coffee, concert tickets, groceries\u2026",
                    )

                    val splitHeader = when (fullBillMode) {
                        FullBillMode.EVEN -> "Split \u00b7 ${evenIncludedIds.size} ${if (evenIncludedIds.size == 1) "person" else "people"}"
                        FullBillMode.RATIO -> "Split \u00b7 $ratioSum total ${if (ratioSum == 1L) "share" else "shares"}"
                        FullBillMode.AMOUNT -> {
                            val remStr = if (customRemaining >= 0L) {
                                "${AllocationEngine.formatMinor(customRemaining, group.currency)} left"
                            } else {
                                "${AllocationEngine.formatMinor(-customRemaining, group.currency)} over"
                            }
                            "Split \u00b7 ${AllocationEngine.formatMinor(customSum, group.currency)} assigned \u00b7 $remStr"
                        }
                    }
                    Text(
                        text = splitHeader,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (fullBillMode == FullBillMode.AMOUNT && customRemaining != 0L) CBColors.Red else CBColors.Ink,
                    )

                    FullBillModeSelector(
                        selectedMode = fullBillMode,
                        onSelectMode = { nextMode ->
                            if (nextMode == FullBillMode.AMOUNT && customAmountsMinor.values.sum() != groupTotalMinor) {
                                customAmountsMinor = AllocationEngine.splitEqually(groupTotalMinor, members.map { it.participantId })
                            }
                            fullBillMode = nextMode
                        },
                    )

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = CBColors.CreamInset,
                        border = BorderStroke(1.dp, CBColors.CardBorder),
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            FullBillParticipantSharesList(
                                participants = members,
                                currentUserId = uid,
                                mode = fullBillMode,
                                currency = group.currency,
                                totalMinorKey = groupTotalMinor,
                                calculatedSharesMinor = previewShares,
                                ratioWeights = ratioWeights,
                                customAmountsMinor = customAmountsMinor,
                                evenIncludedIds = evenIncludedIds,
                                onToggleEvenParticipant = { pid ->
                                    evenIncludedIds = if (pid in evenIncludedIds) {
                                        if (evenIncludedIds.size > 1) evenIncludedIds - pid else evenIncludedIds
                                    } else {
                                        evenIncludedIds + pid
                                    }
                                },
                                onAdjustRatio = { pid, delta ->
                                    val cur = ratioWeights[pid] ?: 1L
                                    ratioWeights = ratioWeights + (pid to (cur + delta).coerceIn(0L, 99L))
                                },
                                onUpdateCustomAmount = { pid, minor ->
                                    customAmountsMinor = customAmountsMinor + (pid to minor.coerceAtLeast(0L))
                                },
                                useYouLabelForCurrentUser = true,
                                avatarSize = 28.dp,
                                dividerPadding = 7.dp,
                            )
                        }
                    }
                }

                PaidBySelectorRow(
                    payerId = payerId,
                    currentUserId = uid,
                    eligibleMembers = members,
                    onSelectPayer = { payerId = it },
                )

                PrimaryButton(
                    text = "Save Expense",
                    enabled = canSaveFullBill,
                    onClick = {
                        val cleanTitle = title.trim().ifEmpty { "Shared expense" }
                        val (participantIds, split) = when (fullBillMode) {
                            FullBillMode.EVEN -> {
                                val ids = members.map { it.participantId }.filter { it in evenIncludedIds }
                                ids to Split.Ratios(ids.associateWith { 1L })
                            }
                            FullBillMode.RATIO -> {
                                val positive = ratioWeights.filterValues { it > 0L }
                                positive.keys.toList() to Split.Ratios(positive)
                            }
                            FullBillMode.AMOUNT -> {
                                val positive = customAmountsMinor.filterValues { it > 0L }
                                positive.keys.ifEmpty { members.map { it.participantId } }.toList() to Split.Amounts(customAmountsMinor)
                            }
                        }
                        state.submitSimpleExpense(
                            groupId = group.groupId,
                            title = cleanTitle,
                            totalMinor = groupTotalMinor,
                            payerId = payerId,
                            participantIds = participantIds,
                            split = split,
                            originalCurrency = txCurrency.takeIf { it != group.currency },
                            originalTotalMinor = enteredMinor.takeIf { txCurrency != group.currency },
                        )
                    },
                )
            } else {
                // BY ITEM TAB (`05 Add expense by item sheet.png`)
                val itemsSubtotal = manualItems.sumOf { it.amountMinor }
                val billTotalInTxCurrency = (itemsSubtotal + taxMinor + tipMinor).coerceAtLeast(0L)
                val groupTotalMinor = if (txCurrency == group.currency) {
                    billTotalInTxCurrency
                } else {
                    (billTotalInTxCurrency * fxRate).roundToLong().coerceAtLeast(0L)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 505.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    CBTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = "What was it for?",
                        placeholder = "Dinner at Bistro, grocery run\u2026",
                        trailing = {
                            CurrencyPickerPill(
                                selectedCurrency = txCurrency,
                                onSelectCurrency = { txCurrency = it },
                            )
                        },
                    )

                    manualItems.forEach { item ->
                        if (editingInlineItemId == item.itemId) {
                            InlineManualItemEditor(
                                item = item,
                                currency = txCurrency,
                                onSave = { newName, newAmount ->
                                    manualItems = manualItems.map {
                                        if (it.itemId == item.itemId) {
                                            it.copy(title = newName.ifBlank { it.title }, amountMinor = newAmount)
                                        } else it
                                    }
                                    editingInlineItemId = null
                                },
                                onCancel = { editingInlineItemId = null },
                            )
                        } else {
                            ItemAssignmentCard(
                                item = item,
                                participants = members,
                                currentUserId = uid,
                                currency = txCurrency,
                                useYouLabelForCurrentUser = true,
                                compact = true,
                                onToggleAssignee = { pid ->
                                    manualItems = manualItems.map { cur ->
                                        if (cur.itemId != item.itemId) cur
                                        else {
                                            val next = if (pid in cur.ratios) cur.ratios - pid else cur.ratios + (pid to 1L)
                                            cur.copy(ratios = next)
                                        }
                                    }
                                },
                                onEditItem = { editingInlineItemId = item.itemId },
                                onDelete = if (manualItems.size > 1) {
                                    { manualItems = manualItems.filterNot { it.itemId == item.itemId } }
                                } else null,
                            )
                        }
                    }

                    // Dashed "+ Add item" button matching `05 Add expense by item sheet.png`
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(CBColors.MintTint)
                            .clickable {
                                val added = ExpenseItem(
                                    itemId = state.newClientId(),
                                    title = "Item ${manualItems.size + 1}",
                                    amountMinor = 1500L,
                                )
                                manualItems = manualItems + added
                                editingInlineItemId = added.itemId
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val sw = 1.4.dp.toPx()
                            drawRoundRect(
                                color = CBColors.Action,
                                topLeft = Offset(sw / 2f, sw / 2f),
                                size = Size(size.width - sw, size.height - sw),
                                cornerRadius = CornerRadius(11.dp.toPx(), 11.dp.toPx()),
                                style = Stroke(width = sw, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)),
                            )
                        }
                        Text("+ Add item", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CBColors.Action)
                    }

                    // Tax & Tip · Total summary bar
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .clickable { editingChargesInline = !editingChargesInline },
                        shape = RoundedCornerShape(11.dp),
                        color = CBColors.CreamInset,
                        border = BorderStroke(1.dp, CBColors.CardBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = buildAnnotatedString {
                                        append("Tax ${AllocationEngine.formatMinor(taxMinor, txCurrency)} \u00b7 Tip ${AllocationEngine.formatMinor(tipMinor, txCurrency)} ")
                                        withStyle(SpanStyle(color = CBColors.Action, fontWeight = FontWeight.Bold)) {
                                            append(if (editingChargesInline) "\u00b7 Done" else "\u00b7 Edit")
                                        }
                                    },
                                    fontSize = 12.sp,
                                    color = CBColors.TextMuted,
                                )
                                Text(
                                    text = "Total ${AllocationEngine.formatMinor(billTotalInTxCurrency, txCurrency)}",
                                    fontFamily = MonoFamily,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = CBColors.Ink,
                                )
                            }

                            if (editingChargesInline) {
                                var taxStr by remember { mutableStateOf(AllocationEngine.formatMinorPlainInput(taxMinor, txCurrency)) }
                                var tipStr by remember { mutableStateOf(AllocationEngine.formatMinorPlainInput(tipMinor, txCurrency)) }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CBCurrencyField(
                                        value = taxStr,
                                        onValueChange = {
                                            taxStr = it
                                            AllocationEngine.parseMajorToMinor(it, txCurrency)?.let { m -> taxMinor = m }
                                        },
                                        currencySymbol = currSpec.symbol,
                                        label = "Sales Tax",
                                        modifier = Modifier.weight(1f),
                                    )
                                    CBCurrencyField(
                                        value = tipStr,
                                        onValueChange = {
                                            tipStr = it
                                            AllocationEngine.parseMajorToMinor(it, txCurrency)?.let { m -> tipMinor = m }
                                        },
                                        currencySymbol = currSpec.symbol,
                                        label = "Tip",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }

                PaidBySelectorRow(
                    payerId = payerId,
                    currentUserId = uid,
                    eligibleMembers = members,
                    onSelectPayer = { payerId = it },
                )

                PrimaryButton(
                    text = "Save Expense",
                    enabled = manualItems.isNotEmpty() && groupTotalMinor > 0L,
                    onClick = {
                        val cleanTitle = title.trim().ifEmpty { "Itemized expense" }
                        state.submitManualAllocatedExpense(
                            groupId = group.groupId,
                            title = cleanTitle,
                            totalMinor = groupTotalMinor,
                            payerId = payerId,
                            participantIds = members.map { it.participantId },
                            items = manualItems,
                            adjustments = Adjustments(taxMinor = taxMinor, tipMinor = tipMinor),
                            originalCurrency = txCurrency.takeIf { it != group.currency },
                            originalTotalMinor = billTotalInTxCurrency.takeIf { txCurrency != group.currency },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun InlineManualItemEditor(
    item: ExpenseItem,
    currency: String,
    onSave: (String, Long) -> Unit,
    onCancel: () -> Unit,
) {
    var name by remember(item.itemId) { mutableStateOf(item.title) }
    var priceStr by remember(item.itemId) {
        mutableStateOf(AllocationEngine.formatMinorPlainInput(item.amountMinor, currency))
    }
    val sym = SupportedCurrency.fromCode(currency).symbol

    CreamCard(contentPadding = 12.dp, borderColor = CBColors.Action) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CBTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Item",
                    modifier = Modifier.weight(1.3f),
                )
                CBCurrencyField(
                    value = priceStr,
                    onValueChange = { priceStr = it },
                    currencySymbol = sym,
                    label = "Price",
                    modifier = Modifier.weight(0.9f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Cancel",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CBColors.TextMuted,
                    modifier = Modifier
                        .clickable(onClick = onCancel)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
                Surface(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            val minor = AllocationEngine.parseMajorToMinor(priceStr, currency) ?: item.amountMinor
                            onSave(name.trim(), minor)
                        },
                    shape = CircleShape,
                    color = CBColors.Action,
                ) {
                    Text(
                        text = "Done",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = CBColors.OnAction,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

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
    var amountText by remember(groupId, prefill) {
        val initMinor = prefill?.amountMinor ?: 2500L
        mutableStateOf(AllocationEngine.formatMinorPlainInput(initMinor, group?.currency ?: "USD"))
    }
    var settleFromId by remember(groupId, prefill) {
        mutableStateOf(prefill?.fromParticipantId ?: uid)
    }
    var settleToId by remember(groupId, prefill) {
        mutableStateOf(prefill?.toParticipantId ?: firstOtherId)
    }
    var paymentMethod by remember(groupId) { mutableStateOf("Venmo") }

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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column {
                    Text(
                        text = "Settle Up",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp,
                        color = CBColors.Ink,
                    )
                    Text(
                        text = "Record a payment in ${group.name}",
                        fontSize = 12.5.sp,
                        color = CBColors.TextMuted,
                    )
                }
                CircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    onClick = {
                        state.showSettleUpForGroupId = null
                        state.settleUpPrefill = null
                    },
                    size = 31.dp,
                )
            }

            CBCurrencyField(
                value = amountText,
                onValueChange = { amountText = it },
                currencySymbol = currSpec.symbol,
                label = "Amount",
                large = true,
                trailing = {
                    CurrencyPickerPill(
                        selectedCurrency = txCurrency,
                        onSelectCurrency = { txCurrency = it },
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
                                settleFromId = m.participantId
                                if (settleToId == m.participantId) {
                                    settleToId = group.activeMembers
                                        .firstOrNull { it.participantId != m.participantId }
                                        ?.participantId ?: settleToId
                                }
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
                            onClick = { settleToId = m.participantId },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Payment method", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Group History", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = CBColors.Ink)
                    Text(group.name, fontSize = 12.5.sp, color = CBColors.TextMuted)
                }
                CircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    onClick = { state.showGroupActivitySheetForId = null },
                    size = 32.dp,
                )
            }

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
