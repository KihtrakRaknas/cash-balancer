package com.cashbalancer.app.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.ExpenseItem
import com.cashbalancer.app.model.FullBillMode
import com.cashbalancer.app.model.Participant
import com.cashbalancer.app.model.SupportedCurrency
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.MonoFamily

/**
 * Compact `Paid by · You ▾` row shared across `ReceiptAssignScreen` and `AddExpenseSheet`.
 */
@Composable
fun PaidBySelectorRow(
    payerId: String,
    currentUserId: String,
    eligibleMembers: List<Participant>,
    onSelectPayer: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Paid by",
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = CBColors.TextMuted,
        )
        Box {
            Surface(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { menuOpen = true },
                shape = CircleShape,
                color = CBColors.MintTint,
                border = BorderStroke(1.dp, CBColors.SegBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    val payerName = if (payerId == currentUserId) {
                        "You"
                    } else {
                        eligibleMembers.firstOrNull { it.participantId == payerId }?.firstName ?: "You"
                    }
                    Text(payerName, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Choose payer",
                        tint = CBColors.Action,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                eligibleMembers.forEach { m ->
                    DropdownMenuItem(
                        text = { Text(if (m.participantId == currentUserId) "You (${m.firstName})" else m.name) },
                        onClick = {
                            onSelectPayer(m.participantId)
                            menuOpen = false
                        },
                    )
                }
            }
        }
    }
}

/**
 * Icon-labeled `Even | Ratio | Amount` selector shared across `ReceiptAssignScreen` and `AddExpenseSheet`.
 */
@Composable
fun FullBillModeSelector(
    selectedMode: FullBillMode,
    onSelectMode: (FullBillMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        FullBillModeChip(
            label = "Even",
            icon = Icons.Rounded.DragHandle,
            iconSize = 16.dp,
            selected = selectedMode == FullBillMode.EVEN,
            onClick = { onSelectMode(FullBillMode.EVEN) },
            modifier = Modifier.weight(1f),
        )
        FullBillModeChip(
            label = "Ratio",
            icon = Icons.Rounded.PieChart,
            iconSize = 14.5.dp,
            selected = selectedMode == FullBillMode.RATIO,
            onClick = { onSelectMode(FullBillMode.RATIO) },
            modifier = Modifier.weight(1f),
        )
        FullBillModeChip(
            label = "Amount",
            icon = Icons.Rounded.AttachMoney,
            iconSize = 16.5.dp,
            selected = selectedMode == FullBillMode.AMOUNT,
            onClick = { onSelectMode(FullBillMode.AMOUNT) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun FullBillModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 15.dp,
) {
    Surface(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) CBColors.Action else CBColors.CreamInset,
        border = BorderStroke(1.dp, if (selected) CBColors.Action else Color(0xFFDED8CC)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(17.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) CBColors.OnAction else CBColors.AvatarGreen,
                    modifier = Modifier.size(iconSize),
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 12.5.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                softWrap = false,
                fontWeight = FontWeight.Bold,
                color = if (selected) CBColors.OnAction else CBColors.AvatarGreen,
            )
        }
    }
}

/**
 * Shared participant split list supporting `EVEN`, `RATIO` (`− 1 +` steppers), and `AMOUNT` (`CBCurrencyField`).
 * When [onToggleEvenParticipant] is provided in `EVEN` mode, tapping a row toggles inclusion in the equal split.
 */
@Composable
fun FullBillParticipantSharesList(
    participants: List<Participant>,
    currentUserId: String,
    mode: FullBillMode,
    currency: String,
    totalMinorKey: Long,
    calculatedSharesMinor: Map<String, Long>,
    ratioWeights: Map<String, Long>,
    customAmountsMinor: Map<String, Long>,
    onAdjustRatio: (participantId: String, delta: Long) -> Unit,
    onUpdateCustomAmount: (participantId: String, amountMinor: Long) -> Unit,
    evenIncludedIds: Set<String>? = null,
    onToggleEvenParticipant: ((participantId: String) -> Unit)? = null,
    useYouLabelForCurrentUser: Boolean = false,
    avatarSize: Dp = 32.dp,
    dividerPadding: Dp = 9.dp,
) {
    val currencySymbol = SupportedCurrency.fromCode(currency).symbol

    Column(modifier = Modifier.fillMaxWidth()) {
        participants.forEachIndexed { idx, p ->
            if (idx > 0) DashedDivider(verticalPadding = dividerPadding)
            val pid = p.participantId
            val displayName = if (useYouLabelForCurrentUser && pid == currentUserId) "You" else p.firstName
            val share = calculatedSharesMinor[pid] ?: 0L
            val isEvenIncluded = evenIncludedIds == null || pid in evenIncludedIds

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (mode == FullBillMode.EVEN && onToggleEvenParticipant != null) {
                            Modifier.clickable { onToggleEvenParticipant(pid) }
                        } else Modifier
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PersonAvatar(
                        initials = p.initials,
                        color = if (mode == FullBillMode.EVEN && !isEvenIncluded) CBColors.TextDisabled else p.avatarColor,
                        size = avatarSize,
                    )
                    Column {
                        Text(
                            text = displayName,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (mode == FullBillMode.EVEN && !isEvenIncluded) CBColors.TextDisabled else CBColors.Ink,
                        )
                        if (mode == FullBillMode.RATIO) {
                            Text(
                                text = AllocationEngine.formatMinor(share, currency),
                                fontFamily = MonoFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if ((ratioWeights[pid] ?: 0L) > 0L) CBColors.Action else CBColors.TextDisabled,
                            )
                        }
                    }
                }

                when (mode) {
                    FullBillMode.EVEN -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = if (isEvenIncluded) AllocationEngine.formatMinor(share, currency) else "Excluded",
                                fontFamily = MonoFamily,
                                fontSize = if (isEvenIncluded) 14.sp else 12.sp,
                                fontWeight = if (isEvenIncluded) FontWeight.Bold else FontWeight.Medium,
                                color = if (isEvenIncluded) CBColors.Action else CBColors.TextDisabled,
                            )
                            if (onToggleEvenParticipant != null) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isEvenIncluded) CBColors.Action else CBColors.Field)
                                        .border(
                                            1.6.dp,
                                            if (isEvenIncluded) CBColors.Action else CBColors.InputBorder,
                                            RoundedCornerShape(6.dp),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isEvenIncluded) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = CBColors.White,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    FullBillMode.RATIO -> {
                        val w = ratioWeights[pid] ?: 1L
                        Row(
                            modifier = Modifier
                                .height(32.dp)
                                .clip(CircleShape)
                                .background(CBColors.Field)
                                .border(1.dp, CBColors.CardBorder, CircleShape)
                                .padding(horizontal = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable { onAdjustRatio(pid, -1L) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Remove,
                                    contentDescription = "Decrease share",
                                    tint = CBColors.TextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                text = "$w",
                                fontFamily = MonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                lineHeight = 15.sp,
                                textAlign = TextAlign.Center,
                                color = CBColors.Ink,
                                modifier = Modifier.widthIn(min = 18.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable { onAdjustRatio(pid, 1L) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Increase share",
                                    tint = CBColors.Action,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    FullBillMode.AMOUNT -> {
                        var amtStr by remember(pid, totalMinorKey) {
                            mutableStateOf(
                                AllocationEngine.formatMinorPlainInput(
                                    customAmountsMinor[pid] ?: 0L,
                                    currency,
                                )
                            )
                        }
                        CBCurrencyField(
                            value = amtStr,
                            onValueChange = { raw ->
                                amtStr = raw
                                AllocationEngine.parseMajorToMinor(raw, currency)?.let { minor ->
                                    onUpdateCustomAmount(pid, minor)
                                }
                            },
                            currencySymbol = currencySymbol,
                            modifier = Modifier.width(104.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shared item assignment card used in both `ReceiptAssignScreen` (`By Item` tab)
 * and `AddExpenseSheet` (`By Item` tab).
 */
@Composable
fun ItemAssignmentCard(
    item: ExpenseItem,
    participants: List<Participant>,
    currentUserId: String,
    currency: String,
    onToggleAssignee: (participantId: String) -> Unit,
    onToggleAll: ((selectAll: Boolean) -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onEditItem: (() -> Unit)? = null,
    useYouLabelForCurrentUser: Boolean = false,
    compact: Boolean = false,
) {
    CreamCard(
        borderColor = if (item.isAssigned) CBColors.CardBorder else CBColors.AmberCardBorder,
        contentPadding = if (compact) 12.dp else 15.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .then(if (onEditItem != null) Modifier.clickable(onClick = onEditItem) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = item.title,
                    fontSize = if (compact) 14.5.sp else 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = CBColors.Ink,
                )
                if (onEditItem != null) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit item",
                        tint = CBColors.TextDisabled,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = AllocationEngine.formatMinor(item.amountMinor, currency),
                    fontFamily = MonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 14.sp else 15.sp,
                    color = CBColors.Ink,
                    modifier = if (onEditItem != null) Modifier.clickable(onClick = onEditItem) else Modifier,
                )
                if (onDelete != null) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete item",
                        tint = CBColors.TextDisabled,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(onClick = onDelete),
                    )
                }
            }
        }

        Spacer(Modifier.height(if (compact) 8.dp else 10.dp))
        val allSelected = participants.size >= 2 && participants.all { it.participantId in item.assigneeIds }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (onToggleAll != null && participants.size >= 2) {
                Surface(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onToggleAll(!allSelected) },
                    shape = CircleShape,
                    color = if (allSelected) CBColors.Ink else CBColors.MintTint,
                    border = BorderStroke(1.2.dp, if (allSelected) CBColors.Ink else CBColors.MintBorder),
                ) {
                    Text(
                        text = "Everyone",
                        fontSize = if (compact) 12.sp else 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (allSelected) CBColors.OnAction else CBColors.Action,
                        modifier = Modifier.padding(
                            horizontal = if (compact) 11.dp else 12.dp,
                            vertical = if (compact) 5.dp else 6.dp,
                        ),
                    )
                }
            }
            participants.forEach { person ->
                val active = person.participantId in item.assigneeIds
                val chipLabel = if (useYouLabelForCurrentUser && person.participantId == currentUserId) {
                    "You"
                } else {
                    person.firstName
                }
                Surface(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onToggleAssignee(person.participantId) },
                    shape = CircleShape,
                    color = if (active) CBColors.Action else CBColors.Field,
                    border = BorderStroke(1.2.dp, if (active) CBColors.Action else CBColors.InputBorder),
                ) {
                    Text(
                        text = chipLabel,
                        fontSize = if (compact) 12.sp else 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) CBColors.OnAction else CBColors.Ink,
                        modifier = Modifier.padding(
                            horizontal = if (compact) 11.dp else 13.dp,
                            vertical = if (compact) 5.dp else 6.dp,
                        ),
                    )
                }
            }
        }

        Spacer(Modifier.height(if (compact) 6.dp else 9.dp))
        val assignedPeople = participants.filter { it.participantId in item.assigneeIds }
        val nameFor = { p: Participant ->
            if (useYouLabelForCurrentUser && p.participantId == currentUserId) "You" else p.firstName
        }
        val caption = when {
            assignedPeople.size == 1 -> {
                "${nameFor(assignedPeople.first())} \u00b7 ${AllocationEngine.formatMinor(item.amountMinor, currency)}"
            }
            assignedPeople.size > 1 -> {
                val each = item.amountMinor / assignedPeople.size
                "${assignedPeople.joinToString(" & ", transform = nameFor)} \u00b7 ${AllocationEngine.formatMinor(each, currency)} each"
            }
            else -> "Unclaimed \u00b7 shared until someone claims it"
        }
        Text(
            text = caption,
            fontSize = if (compact) 11.5.sp else 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (item.isAssigned) CBColors.Action else CBColors.AmberText,
        )
    }
}
