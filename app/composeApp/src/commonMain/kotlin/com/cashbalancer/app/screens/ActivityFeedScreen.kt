package com.cashbalancer.app.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.CreamCard
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.PillBackButton
import com.cashbalancer.app.components.PillTone
import com.cashbalancer.app.components.SerratedReceiptCard
import com.cashbalancer.app.components.StatusPill
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.model.Transaction
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.MonoFamily

/**
 * 50/50 vertical split Activity Feed matching `spec/screens/activity-feed/Activity feed.png`:
 * - Top half: Needs Attention (unresolved receipts across all groups)
 * - Bottom half: Recent Activity (resolved receipts, expenses, and settlements across all groups)
 */
@Composable
fun ActivityFeedScreen(state: AppStateHolder) {
    val needsAttention = state.needsAttentionExpenses()
    val recentResolved = state.recentActivityTransactions().filter { (_, tx) ->
        !(tx is Transaction.Expense && !tx.resolved)
    }

    MintScreenContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillBackButton("Dashboard", onClick = { state.popBack() })
                Text(
                    text = "All groups",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CBColors.TextMuted,
                )
            }

            Text(
                text = "Activity Feed",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                color = CBColors.Ink,
            )

            // Top Half — Needs Attention (50%)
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
                    Text("Needs Attention", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                    StatusPill(
                        text = "${needsAttention.size} open",
                        tone = if (needsAttention.isNotEmpty()) PillTone.AMBER else PillTone.GREEN,
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    SerratedReceiptCard(contentPadding = 15.dp) {
                        if (needsAttention.isEmpty()) {
                            Text(
                                text = "All caught up\u2014no open receipts need attention.",
                                fontSize = 13.5.sp,
                                color = CBColors.TextMuted,
                                modifier = Modifier.padding(vertical = 10.dp),
                            )
                        } else {
                            needsAttention.forEachIndexed { idx, (group, exp) ->
                                if (idx > 0) DashedDivider(verticalPadding = 10.dp)
                                val payerName = if (exp.primaryPayerId == state.currentUserId) {
                                    state.profile?.firstName ?: "You"
                                } else {
                                    group.participantById(exp.primaryPayerId)?.firstName ?: "Member"
                                }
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
                                            )
                                            StatusPill("Unresolved", PillTone.AMBER)
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "$payerName paid ${AllocationEngine.formatMinor(exp.totalMinor, group.currency)} \u00b7 ${exp.reviewedCount}/${exp.participantIds.size} reviewed",
                                            fontSize = 12.sp,
                                            color = CBColors.TextSubtle,
                                        )
                                    }
                                    Text(
                                        text = "Review \u203a",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CBColors.Action,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Half — Recent Activity (50%)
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
                    Text("Latest", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = CBColors.TextSubtle)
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
                                val uid = state.currentUserId
                                when (tx) {
                                    is Transaction.Expense -> {
                                        val delta = tx.balanceChangeFor(uid)
                                        val payerName = if (tx.primaryPayerId == uid) "You" else group.participantById(tx.primaryPayerId)?.firstName ?: "Member"
                                        val isDirect = !tx.isReceipt && tx.participantIds.size == 1
                                        val headline = if (isDirect) {
                                            val targetId = tx.participantIds.first()
                                            val targetName = if (targetId == uid) "You" else group.participantById(targetId)?.firstName ?: "Member"
                                            "$payerName \u2192 $targetName"
                                        } else {
                                            tx.title
                                        }
                                        val sub = if (isDirect) {
                                            "${tx.title} \u00b7 ${group.name}"
                                        } else if (tx.isReceipt) {
                                            "Receipt \u00b7 Resolved \u00b7 ${tx.reviewedCount}/${tx.participantIds.size} reviewed"
                                        } else {
                                            "${tx.participantIds.size} people \u00b7 ${group.name}"
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    state.navigateTo(Screen.TransactionDetail(group.groupId, tx.transactionId))
                                                },
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text(headline, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                                                Text(sub, fontSize = 12.sp, color = CBColors.TextSubtle)
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = if (isDirect && delta != 0L) {
                                                        AllocationEngine.formatMinor(delta, group.currency, showPlus = delta > 0L)
                                                    } else {
                                                        AllocationEngine.formatMinor(tx.totalMinor, group.currency)
                                                    },
                                                    fontFamily = MonoFamily,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = when {
                                                        isDirect && delta > 0L -> CBColors.Action
                                                        isDirect && delta < 0L -> CBColors.Red
                                                        else -> CBColors.Ink
                                                    },
                                                )
                                                Text(tx.occurredAt, fontSize = 11.sp, color = CBColors.TextSubtle)
                                            }
                                        }
                                    }

                                    is Transaction.Settlement -> {
                                        val fromName = if (tx.fromParticipantId == uid) "You" else group.participantById(tx.fromParticipantId)?.firstName ?: "Member"
                                        val toName = if (tx.toParticipantId == uid) "You" else group.participantById(tx.toParticipantId)?.firstName ?: "Member"
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    state.navigateTo(Screen.TransactionDetail(group.groupId, tx.transactionId))
                                                },
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text("$fromName paid $toName", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                                                Text("${tx.paymentMethod} \u00b7 ${group.name}", fontSize = 12.sp, color = CBColors.TextSubtle)
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = AllocationEngine.formatMinor(tx.totalMinor, group.currency),
                                                    fontFamily = MonoFamily,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = CBColors.Action,
                                                )
                                                Text(tx.occurredAt, fontSize = 11.sp, color = CBColors.TextSubtle)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
