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
/** Main group detail screen showing net balance, who owes whom, activity list, and + Add menu. */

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
                            iconSize = 18.dp,
                            tinted = false,
                            onClick = {
                                state.showAddMenuForGroupId = null
                                state.navigateTo(Screen.ReceiptCapture(group.groupId))
                            },
                        )
                        LiquidGlassPill(
                            label = "Add Expense",
                            icon = Icons.Rounded.AttachMoney,
                            iconSize = 20.dp,
                            tinted = false,
                            onClick = {
                                state.showAddMenuForGroupId = null
                                state.openAddExpenseSheet(group.groupId, SplitTab.FULL_BILL)
                            },
                        )
                        LiquidGlassPill(
                            label = "Settle Up",
                            icon = Icons.Rounded.SwapHoriz,
                            iconSize = 20.dp,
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
                    iconSize = 19.dp,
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

