package com.cashbalancer.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.ActionChevronLink
import com.cashbalancer.app.components.AvatarStack
import com.cashbalancer.app.components.BalanceScaleLogo
import com.cashbalancer.app.components.BottomDock
import com.cashbalancer.app.components.CircleIconButton
import com.cashbalancer.app.components.CreamCard
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.PillTone
import com.cashbalancer.app.components.PrimaryButton
import com.cashbalancer.app.components.SecondaryOutlineButton
import com.cashbalancer.app.components.SerratedReceiptCard
import com.cashbalancer.app.components.StatusPill
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.Group
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.model.Transaction
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.MonoFamily

@Composable
fun DashboardScreen(state: AppStateHolder) {
    val summary = state.overallBalanceSummary()
    val owedToYouMinor = summary.owedToYouMinor
    val youOweMinor = summary.youOweMinor
    val summaryCurrency = summary.currency
    val net = summary.netMinor
    val activeGroups = state.activeGroups()
    val archivedGroups = state.archivedGroups()
    val pendingInvites = state.pendingInvitations()
    val needsAttention = state.needsAttentionExpenses()
    val recentTransactions = state.recentActivityTransactions()

    val displayedGroups = if (state.showArchivedOnDashboard && archivedGroups.isNotEmpty()) {
        archivedGroups
    } else {
        activeGroups
    }

    MintScreenContainer {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Branded Header (Scale logo + Cash Balancer wordmark)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    BalanceScaleLogo(size = 33.dp)
                    Text(
                        text = "Cash Balancer",
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp,
                        color = CBColors.Ink,
                    )
                }
                CircleIconButton(
                    icon = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    onClick = { state.navigateTo(Screen.AppSettings) },
                    size = 38.dp,
                )
            }

            // Overall Balance Card
            CreamCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Overall balance",
                            fontSize = 13.sp,
                            color = CBColors.TextMuted,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = AllocationEngine.formatMinor(net, summaryCurrency, showPlus = net > 0L),
                            fontSize = 29.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.7).sp,
                            color = when {
                                net > 0L -> CBColors.Action
                                net < 0L -> CBColors.Red
                                else -> CBColors.Ink
                            },
                        )
                        Text(
                            text = when {
                                net > 0L -> "owed to you"
                                net < 0L -> "you owe"
                                else -> "All settled"
                            },
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                net > 0L -> CBColors.Action
                                net < 0L -> CBColors.Red
                                else -> CBColors.TextMuted
                            },
                        )
                    }

                    // Vertical dashed divider matching mockup
                    Canvas(
                        modifier = Modifier
                            .width(2.dp)
                            .height(50.dp)
                    ) {
                        drawLine(
                            color = CBColors.DashedLine,
                            start = Offset(size.width / 2f, 0f),
                            end = Offset(size.width / 2f, size.height),
                            strokeWidth = 1.4.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f),
                            cap = StrokeCap.Round,
                        )
                    }

                    Column(
                        modifier = Modifier.padding(start = 15.dp),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row {
                            Text("Owed: ", fontSize = 13.sp, color = CBColors.TextMuted)
                            Text(
                                text = AllocationEngine.formatMinor(owedToYouMinor, summaryCurrency),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (owedToYouMinor > 0L) CBColors.Action else CBColors.TextMuted,
                            )
                        }
                        Row {
                            Text("You owe: ", fontSize = 13.sp, color = CBColors.TextMuted)
                            Text(
                                text = AllocationEngine.formatMinor(youOweMinor, summaryCurrency),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (youOweMinor > 0L) CBColors.Red else CBColors.TextMuted,
                            )
                        }
                    }
                }
            }

            if (activeGroups.isEmpty() && archivedGroups.isEmpty() && pendingInvites.isEmpty()) {
                // Empty state matching `Dashboard empty state with no groups.png`
                Spacer(Modifier.height(4.dp))
                SerratedReceiptCard(contentPadding = 24.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(64.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = CBColors.MintTint,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Group,
                                    contentDescription = null,
                                    tint = CBColors.Ink,
                                    modifier = Modifier.size(31.dp),
                                )
                            }
                        }
                        Text(
                            text = "No groups yet",
                            fontSize = 21.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = CBColors.Ink,
                        )
                        Text(
                            text = "Create a group for roommates, trips, or regulars\u2014or scan a receipt to split one bill right away.",
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = CBColors.TextMuted,
                            textAlign = TextAlign.Center,
                        )
                        DashedDivider(verticalPadding = 6.dp)
                        SecondaryOutlineButton(
                            text = "+ Create a group",
                            onClick = { state.showCreateGroupModal = true },
                        )
                    }
                }
            } else {
                // Slot 2: Needs Attention OR Recent Activity fallback
                if (needsAttention.isNotEmpty()) {
                    val (topGroup, topExpense) = needsAttention.first()
                    val currentUserId = state.currentUserId
                    val payerLabel = if (topExpense.primaryPayerId == currentUserId) {
                        "You"
                    } else {
                        topGroup.participantById(topExpense.primaryPayerId)?.firstName ?: "Member"
                    }
                    val waitingOthers = topExpense.participantIds
                        .filter { it !in topExpense.reviewedBy && it != currentUserId }
                        .map { topGroup.participantById(it)?.firstName ?: "Member" }
                    val needsMyReview = currentUserId in topExpense.participantIds && currentUserId !in topExpense.reviewedBy
                    val footerLeft = when {
                        needsMyReview -> "Your review is needed"
                        waitingOthers.isNotEmpty() -> "Waiting on ${waitingOthers.joinToString(" & ")}"
                        else -> "${topExpense.reviewedCount}/${topExpense.participantIds.size} reviewed"
                    }

                    SectionHeaderRow(
                        title = "Needs Attention",
                        actionText = "See all",
                        onAction = { state.navigateTo(Screen.ActivityFeed) },
                    )

                    SerratedReceiptCard(
                        contentPadding = 14.dp,
                        onClick = { state.navigateTo(Screen.TransactionDetail(topGroup.groupId, topExpense.transactionId)) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = topExpense.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = CBColors.Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "$payerLabel paid ${AllocationEngine.formatMinor(topExpense.totalMinor, topGroup.currency)} \u00b7 ${topExpense.unassignedCount} unclaimed",
                                    fontSize = 12.5.sp,
                                    color = CBColors.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            StatusPill("Unresolved", PillTone.AMBER)
                        }
                        DashedDivider(verticalPadding = 9.dp)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = footerLeft,
                                fontSize = 12.sp,
                                color = if (needsMyReview) CBColors.AmberText else CBColors.TextSubtle,
                                fontWeight = if (needsMyReview) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            ActionChevronLink(
                                text = "Review",
                                fontSizeSp = 12.5f,
                                iconSize = 15.dp,
                            )
                        }
                    }
                } else if (recentTransactions.isNotEmpty()) {
                    SectionHeaderRow(
                        title = "Recent Activity",
                        actionText = "See all",
                        onAction = { state.navigateTo(Screen.ActivityFeed) },
                    )
                    CreamCard(contentPadding = 14.dp) {
                        recentTransactions.take(2).forEachIndexed { idx, (group, tx) ->
                            if (idx > 0) DashedDivider(verticalPadding = 9.dp)
                            RecentTransactionRow(
                                state = state,
                                group = group,
                                tx = tx,
                                onClick = {
                                    if (tx is Transaction.Expense && tx.isReceipt) {
                                        state.navigateTo(Screen.TransactionDetail(group.groupId, tx.transactionId))
                                    } else {
                                        state.navigateTo(Screen.GroupSummary(group.groupId))
                                    }
                                },
                            )
                        }
                    }
                }

                // Slot 3: Groups header + optional Archived switcher
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (state.showArchivedOnDashboard && archivedGroups.isNotEmpty()) "Archived Groups" else "Groups",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = CBColors.Ink,
                        )
                        if (archivedGroups.isNotEmpty()) {
                            Surface(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { state.showArchivedOnDashboard = !state.showArchivedOnDashboard },
                                shape = CircleShape,
                                color = CBColors.MintTint,
                                border = BorderStroke(1.dp, CBColors.MintBorder),
                            ) {
                                Text(
                                    text = if (state.showArchivedOnDashboard) "Show active" else "Archived (${archivedGroups.size})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CBColors.Action,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = "+ New Group",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = CBColors.Action,
                        modifier = Modifier.clickable { state.showCreateGroupModal = true },
                    )
                }

                // Groups Card with Pending Invitations pinned on top
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = CBColors.Canvas,
                    border = BorderStroke(1.dp, CBColors.CardBorder),
                    shadowElevation = 2.dp,
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (!state.showArchivedOnDashboard) {
                            pendingInvites.forEach { invite ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(CBColors.MintTint)
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(CBColors.Action),
                                        )
                                        Text(
                                            text = "PENDING INVITATION",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.6.sp,
                                            color = CBColors.Action,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            AvatarStack(invite.previewMembers, size = 30.dp, ringColor = CBColors.MintTint)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = invite.groupName,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = CBColors.Ink,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "From ${invite.invitedBy.firstName} \u00b7 ${invite.memberCount} people",
                                                    fontSize = 11.5.sp,
                                                    color = CBColors.TextSubtle,
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Surface(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable { state.rejectGroupInvitation(invite) },
                                                shape = CircleShape,
                                                color = CBColors.White,
                                                border = BorderStroke(1.dp, CBColors.CardBorder),
                                            ) {
                                                Text(
                                                    text = "Ignore",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = CBColors.TextMuted,
                                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                                )
                                            }
                                            Surface(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable { state.acceptGroupInvitation(invite) },
                                                shape = CircleShape,
                                                color = CBColors.Action,
                                            ) {
                                                Text(
                                                    text = "Join",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = CBColors.OnAction,
                                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 5.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                if (displayedGroups.isNotEmpty()) {
                                    DashedDivider(color = CBColors.MintBorder, verticalPadding = 0.dp)
                                }
                            }
                        }

                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 3.dp)) {
                            displayedGroups.forEachIndexed { idx, group ->
                                if (idx > 0) DashedDivider(verticalPadding = 0.dp)
                                DashboardGroupRow(
                                    state = state,
                                    group = group,
                                    onClick = { state.navigateTo(Screen.GroupSummary(group.groupId)) },
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        BottomDock {
            PrimaryButton(
                text = "Scan Receipt",
                icon = Icons.Rounded.CropFree,
                onClick = { state.navigateTo(Screen.ReceiptCapture(null)) },
            )
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    actionText: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = CBColors.Ink,
        )
        ActionChevronLink(
            text = actionText,
            onClick = onAction,
            fontSizeSp = 13.5f,
            iconSize = 16.dp,
        )
    }
}

@Composable
private fun DashboardGroupRow(
    state: AppStateHolder,
    group: Group,
    onClick: () -> Unit,
) {
    val others = group.activeMembers.filter { it.participantId != state.currentUserId }
    val memberCount = group.activeMembers.size
    val openCount = state.transactionsForGroup(group.groupId)
        .filterIsInstance<Transaction.Expense>()
        .count { !it.resolved }
    val bal = group.myBalanceMinor

    val metaText = buildAnnotatedString {
        append("$memberCount ${if (memberCount == 1) "person" else "people"}")
        if (openCount > 0) {
            append(" \u00b7 ")
            withStyle(SpanStyle(color = CBColors.AmberText, fontWeight = FontWeight.Bold)) {
                append("$openCount open")
            }
        } else if (group.archived) {
            append(" \u00b7 archived")
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            AvatarStack(others.ifEmpty { group.activeMembers }, size = 28.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.name,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = CBColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = metaText,
                    fontSize = 11.5.sp,
                    color = CBColors.TextSubtle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (bal == 0L) "Settled" else AllocationEngine.formatMinor(bal, group.currency, showPlus = bal > 0L),
            fontFamily = MonoFamily,
            fontSize = if (bal == 0L) 12.5.sp else 14.sp,
            fontWeight = if (bal == 0L) FontWeight.SemiBold else FontWeight.ExtraBold,
            color = when {
                bal > 0L -> CBColors.Action
                bal < 0L -> CBColors.Red
                else -> CBColors.TextSubtle
            },
        )
    }
}

@Composable
fun RecentTransactionRow(
    state: AppStateHolder,
    group: Group,
    tx: Transaction,
    onClick: () -> Unit,
) {
    val uid = state.currentUserId
    when (tx) {
        is Transaction.Expense -> {
            val delta = tx.balanceChangeFor(uid)
            val payerName = if (tx.primaryPayerId == uid) "You" else group.participantById(tx.primaryPayerId)?.firstName ?: "Member"
            val headline = if (!tx.isReceipt && tx.participantIds.size == 1) {
                val targetId = tx.participantIds.first()
                val targetName = if (targetId == uid) "You" else group.participantById(targetId)?.firstName ?: "Member"
                "$payerName \u2192 $targetName"
            } else {
                tx.title
            }
            val sub = if (!tx.isReceipt && tx.participantIds.size == 1) {
                "${tx.title} \u00b7 ${tx.occurredAt}"
            } else {
                "${group.name} \u00b7 ${tx.occurredAt}"
            }
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(headline, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                    Text(sub, fontSize = 12.sp, color = CBColors.TextSubtle)
                }
                Text(
                    text = if (delta != 0L) {
                        AllocationEngine.formatMinor(delta, group.currency, showPlus = delta > 0L)
                    } else {
                        AllocationEngine.formatMinor(tx.totalMinor, group.currency)
                    },
                    fontFamily = MonoFamily,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        delta > 0L -> CBColors.Action
                        delta < 0L -> CBColors.Red
                        else -> CBColors.Ink
                    },
                )
            }
        }
        is Transaction.Settlement -> {
            val fromName = if (tx.fromParticipantId == uid) "You" else group.participantById(tx.fromParticipantId)?.firstName ?: "Member"
            val toName = if (tx.toParticipantId == uid) "You" else group.participantById(tx.toParticipantId)?.firstName ?: "Member"
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("$fromName paid $toName", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                    Text("${tx.paymentMethod} \u00b7 ${tx.occurredAt}", fontSize = 12.sp, color = CBColors.TextSubtle)
                }
                Text(
                    text = AllocationEngine.formatMinor(tx.totalMinor, group.currency),
                    fontFamily = MonoFamily,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = CBColors.Action,
                )
            }
        }
    }
}
