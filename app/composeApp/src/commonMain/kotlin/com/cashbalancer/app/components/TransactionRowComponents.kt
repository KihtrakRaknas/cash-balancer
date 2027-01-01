package com.cashbalancer.app.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.Group
import com.cashbalancer.app.model.Transaction
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.MonoFamily

/**
 * Shared transaction row used across `DashboardScreen` (Recent Activity),
 * `ActivityFeedScreen`, and `GroupSummaryScreen`.
 *
 * Always displays the expense title (never ambiguous `A -> B` arrow headlines that look like
 * Venmo settlements), plain-English payer/split context, and the signed-in user's personal
 * balance impact (`+$56.25` lent / `-$24.00` owed / settled).
 */
@Composable
fun TransactionSummaryRow(
    currentUserId: String,
    group: Group,
    tx: Transaction,
    onClick: () -> Unit,
    showGroupName: Boolean = false,
    showStatusPills: Boolean = true,
    modifier: Modifier = Modifier,
) {
    when (tx) {
        is Transaction.Expense -> {
            val delta = tx.balanceChangeFor(currentUserId)
            val payerName = if (tx.primaryPayerId == currentUserId) {
                "You"
            } else {
                group.participantById(tx.primaryPayerId)?.firstName ?: "Member"
            }
            val totalFormatted = AllocationEngine.formatMinor(tx.totalMinor, group.currency)
            val foreignBadge = if (tx.originalCurrency != null && tx.originalTotalMinor != null && tx.originalCurrency != group.currency) {
                " (${AllocationEngine.formatMinor(tx.originalTotalMinor, tx.originalCurrency)})"
            } else {
                ""
            }

            val splitContext = when {
                !tx.isReceipt && tx.participantIds.size == 1 && tx.participantIds.first() != tx.primaryPayerId -> {
                    val targetId = tx.participantIds.first()
                    val targetName = if (targetId == currentUserId) {
                        "you"
                    } else {
                        group.participantById(targetId)?.firstName ?: "member"
                    }
                    "$payerName paid $totalFormatted$foreignBadge for $targetName"
                }
                tx.isReceipt -> {
                    "$payerName paid $totalFormatted$foreignBadge \u00b7 ${tx.reviewedCount}/${tx.participantIds.size} reviewed"
                }
                else -> {
                    "$payerName paid $totalFormatted$foreignBadge \u00b7 ${tx.participantIds.size} people"
                }
            }

            val needsMyReview = tx.isReceipt && currentUserId in tx.participantIds && currentUserId !in tx.reviewedBy

            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = tx.title,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CBColors.Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (showStatusPills && tx.isReceipt) {
                            val pillLabel = when {
                                !tx.resolved -> "${tx.unassignedCount} unassigned"
                                needsMyReview -> "Needs review"
                                else -> null
                            }
                            if (pillLabel != null) {
                                StatusPill(text = pillLabel, tone = PillTone.AMBER)
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    if (showGroupName) {
                        Text(
                            text = "${group.name} \u00b7 ${tx.occurredAt}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CBColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = splitContext,
                            fontSize = 12.sp,
                            color = CBColors.TextSubtle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = "$splitContext \u00b7 ${tx.occurredAt}",
                            fontSize = 12.sp,
                            color = CBColors.TextSubtle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = when {
                            delta != 0L -> AllocationEngine.formatMinor(delta, group.currency, showPlus = delta > 0L)
                            else -> totalFormatted
                        },
                        fontFamily = MonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = when {
                            delta > 0L -> CBColors.Action
                            delta < 0L -> CBColors.Red
                            else -> CBColors.TextMuted
                        },
                    )
                    val rightCaption = when {
                        delta > 0L -> "owed to you"
                        delta < 0L -> "you owe"
                        currentUserId !in tx.participantIds && tx.primaryPayerId != currentUserId -> "not involved"
                        else -> "settled"
                    }
                    Text(
                        text = rightCaption,
                        fontSize = 11.sp,
                        color = CBColors.TextSubtle,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        is Transaction.Settlement -> {
            val fromName = if (tx.fromParticipantId == currentUserId) {
                "You"
            } else {
                group.participantById(tx.fromParticipantId)?.firstName ?: "Member"
            }
            val toName = if (tx.toParticipantId == currentUserId) {
                "you"
            } else {
                group.participantById(tx.toParticipantId)?.firstName ?: "Member"
            }
            val foreignBadge = if (tx.originalCurrency != null && tx.originalTotalMinor != null && tx.originalCurrency != group.currency) {
                " (${AllocationEngine.formatMinor(tx.originalTotalMinor, tx.originalCurrency)})"
            } else {
                ""
            }
            val subtitle = if (showGroupName) {
                "${group.name} \u00b7 Via ${tx.paymentMethod}$foreignBadge \u00b7 ${tx.occurredAt}"
            } else {
                "Via ${tx.paymentMethod}$foreignBadge \u00b7 ${tx.occurredAt}"
            }

            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "$fromName paid $toName",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CBColors.Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (showStatusPills) {
                            StatusPill("Payment", PillTone.GREEN)
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = CBColors.TextSubtle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = AllocationEngine.formatMinor(tx.totalMinor, group.currency),
                        fontFamily = MonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = CBColors.Action,
                    )
                    Text(
                        text = "settled",
                        fontSize = 11.sp,
                        color = CBColors.TextSubtle,
                    )
                }
            }
        }
    }
}
