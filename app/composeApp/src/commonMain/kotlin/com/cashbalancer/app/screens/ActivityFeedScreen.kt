package com.cashbalancer.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.ActionChevronLink
import com.cashbalancer.app.components.CreamCard
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.PillBackButton
import com.cashbalancer.app.components.PillTone
import com.cashbalancer.app.components.SerratedReceiptCard
import com.cashbalancer.app.components.StatusPill
import com.cashbalancer.app.components.TransactionSummaryRow
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.model.Transaction
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors

/**
 * Activity Feed screen showing Needs Attention first, followed immediately by Recent Activity
 * without wasted blank vertical dead space, plus an interactive group filter dropdown.
 */
@Composable
fun ActivityFeedScreen(state: AppStateHolder) {
    val activeGroups = state.activeGroups()
    var filterGroupId by remember { mutableStateOf<String?>(null) }
    var filterExpanded by remember { mutableStateOf(false) }

    val selectedGroup = filterGroupId?.let { gid -> activeGroups.firstOrNull { it.groupId == gid } }
    val needsAttention = state.needsAttentionExpenses().filter { (group, _) ->
        selectedGroup == null || group.groupId == selectedGroup.groupId
    }
    val needsAttentionIds = remember(needsAttention) {
        needsAttention.map { it.second.transactionId }.toSet()
    }
    val recentResolved = state.recentActivityTransactions().filter { (group, tx) ->
        (selectedGroup == null || group.groupId == selectedGroup.groupId) &&
            tx.transactionId !in needsAttentionIds
    }

    MintScreenContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillBackButton(state.backLabelFor("Dashboard"), onClick = { state.popBack() })

                Box {
                    Surface(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(CircleShape)
                            .clickable { filterExpanded = true },
                        shape = CircleShape,
                        color = CBColors.Canvas,
                        border = BorderStroke(1.dp, CBColors.CardBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = selectedGroup?.name ?: "All groups",
                                fontSize = 12.5.sp,
                                lineHeight = 14.sp,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = FontWeight.SemiBold,
                                color = CBColors.Ink,
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Filter by group",
                                tint = CBColors.Action,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = filterExpanded,
                        onDismissRequest = { filterExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("All groups", fontWeight = if (selectedGroup == null) FontWeight.Bold else FontWeight.Normal) },
                            trailingIcon = {
                                if (selectedGroup == null) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = CBColors.Action, modifier = Modifier.size(16.dp))
                                }
                            },
                            onClick = {
                                filterGroupId = null
                                filterExpanded = false
                            },
                        )
                        activeGroups.forEach { g ->
                            val active = selectedGroup?.groupId == g.groupId
                            DropdownMenuItem(
                                text = { Text(g.name, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal) },
                                trailingIcon = {
                                    if (active) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = CBColors.Action, modifier = Modifier.size(16.dp))
                                    }
                                },
                                onClick = {
                                    filterGroupId = g.groupId
                                    filterExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            Text(
                text = "Activity Feed",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                color = CBColors.Ink,
            )

            // Top Section — Needs Attention (wraps naturally when 0–2 items, scrolls up to 240.dp when larger)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Needs Attention", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                    StatusPill(
                        text = "${needsAttention.size} open",
                        tone = if (needsAttention.isNotEmpty()) PillTone.AMBER else PillTone.GREEN,
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    SerratedReceiptCard(contentPadding = 15.dp) {
                        if (needsAttention.isEmpty()) {
                            Text(
                                text = "All caught up\u2014no open receipts need attention.",
                                fontSize = 13.5.sp,
                                color = CBColors.TextMuted,
                                modifier = Modifier.padding(vertical = 6.dp),
                            )
                        } else {
                            val uid = state.currentUserId
                            needsAttention.forEachIndexed { idx, (group, exp) ->
                                if (idx > 0) DashedDivider(verticalPadding = 10.dp)
                                val payerName = if (exp.primaryPayerId == uid) {
                                    "You"
                                } else {
                                    group.participantById(exp.primaryPayerId)?.firstName ?: "Member"
                                }
                                val needsMyReview = uid in exp.participantIds && uid !in exp.reviewedBy
                                val waitingNames = exp.participantIds
                                    .filter { it !in exp.reviewedBy && it != uid }
                                    .map { group.participantById(it)?.firstName ?: "Member" }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            state.navigateTo(Screen.TransactionDetail(group.groupId, exp.transactionId))
                                        },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = exp.title,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = CBColors.Ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            StatusPill(
                                                text = if (!exp.resolved) "Unresolved" else "Needs review",
                                                tone = PillTone.AMBER,
                                            )
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        val showDistinctGroup = selectedGroup == null &&
                                            !group.name.equals(exp.title, ignoreCase = true)
                                        if (showDistinctGroup) {
                                            Text(
                                                text = "${group.name} \u00b7 ${exp.occurredAt}",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = CBColors.TextMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        val metaLine = buildAnnotatedString {
                                            append("$payerName paid ${AllocationEngine.formatMinor(exp.totalMinor, group.currency)} \u00b7 ")
                                            if (needsMyReview) {
                                                withStyle(SpanStyle(color = CBColors.AmberText, fontWeight = FontWeight.SemiBold)) {
                                                    append("Your review needed")
                                                }
                                            } else if (waitingNames.isNotEmpty()) {
                                                append("Waiting on ${waitingNames.joinToString(" & ")}")
                                            } else {
                                                append("${exp.reviewedCount}/${exp.participantIds.size} reviewed")
                                            }
                                        }
                                        Text(
                                            text = metaLine,
                                            fontSize = 12.sp,
                                            color = CBColors.TextSubtle,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    ActionChevronLink(
                                        text = "Review",
                                        fontSizeSp = 13f,
                                        iconSize = 15.dp,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Section — Recent Activity (takes all remaining vertical space cleanly)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Recent Activity", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                    Text(
                        text = "${recentResolved.size} ${if (recentResolved.size == 1) "entry" else "entries"}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = CBColors.TextSubtle,
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    CreamCard(contentPadding = 15.dp) {
                        if (recentResolved.isEmpty()) {
                            Text(
                                text = "No recent activity yet.",
                                fontSize = 13.5.sp,
                                color = CBColors.TextMuted,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        } else {
                            recentResolved.forEachIndexed { idx, (group, tx) ->
                                if (idx > 0) DashedDivider(verticalPadding = 10.dp)
                                TransactionSummaryRow(
                                    currentUserId = state.currentUserId,
                                    group = group,
                                    tx = tx,
                                    showGroupName = selectedGroup == null,
                                    showStatusPills = true,
                                    onClick = {
                                        state.navigateTo(Screen.TransactionDetail(group.groupId, tx.transactionId))
                                    },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}
