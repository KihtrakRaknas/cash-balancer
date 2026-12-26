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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.AvatarStack
import com.cashbalancer.app.components.BottomDock
import com.cashbalancer.app.components.BottomSheetOverlay
import com.cashbalancer.app.components.CBCurrencyField
import com.cashbalancer.app.components.CBTextField
import com.cashbalancer.app.components.CircleIconButton
import com.cashbalancer.app.components.CreamCard
import com.cashbalancer.app.components.CurrencyPickerPill
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.FullBillModeSelector
import com.cashbalancer.app.components.FullBillParticipantSharesList
import com.cashbalancer.app.components.InfoBanner
import com.cashbalancer.app.components.ItemAssignmentCard
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.PaidBySelectorRow
import com.cashbalancer.app.components.PersonAvatar
import com.cashbalancer.app.components.PillBackButton
import com.cashbalancer.app.components.PillTone
import com.cashbalancer.app.components.PrimaryButton
import com.cashbalancer.app.components.SecondaryOutlineButton
import com.cashbalancer.app.components.SegmentedControl
import com.cashbalancer.app.components.SerratedReceiptCard
import com.cashbalancer.app.components.StatusPill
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

/**
 * Step 1 of 3 — Review scanned receipt items, tax, tip, and optional discount.
 * Free of any "Reconciled" badge or spec jargon; shows "Step 1 of 3" consistently with Steps 2 & 3.
 */
@Composable
fun ReceiptExtractionReviewScreen(state: AppStateHolder) {
    val draft = state.receiptDraft ?: return
    val billCurrency = draft.originalCurrency ?: draft.currency
    var showChargesSheet by remember { mutableStateOf(false) }
    var editingTitleInline by remember { mutableStateOf(false) }

    MintScreenContainer {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillBackButton(
                    label = "Retake",
                    onClick = {
                        state.navigateTo(Screen.ReceiptCapture(draft.groupId.ifEmpty { null }), pushBackStack = false)
                    },
                )
                Text(
                    text = "Step 1 of 3",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CBColors.TextMuted,
                )
            }

            // Editable Receipt Title + Currency selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    if (editingTitleInline) {
                        CBTextField(
                            value = draft.title,
                            onValueChange = {
                                state.receiptDraft = draft.copy(
                                    title = it,
                                    newGroupName = if (draft.newGroupName == draft.title) it else draft.newGroupName,
                                )
                            },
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
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Tap any item or charge to edit before continuing",
                        fontSize = 13.sp,
                        color = CBColors.TextMuted,
                    )
                }

                CurrencyPickerPill(
                    selectedCurrency = billCurrency,
                    onSelectCurrency = { state.setDraftOriginalCurrency(it) },
                    tinted = false,
                )
            }

            SerratedReceiptCard(contentPadding = 16.dp) {
                draft.items.forEachIndexed { idx, item ->
                    if (idx > 0) DashedDivider(verticalPadding = 11.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { state.editingDraftItem = item },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            ) {
                                Text(
                                    text = item.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CBColors.Ink,
                                )
                                if (item.needsCheck) {
                                    Text(
                                        text = "\u00b7 check",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = CBColors.AmberText,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit item",
                                    tint = if (item.needsCheck) CBColors.AmberText else CBColors.TextDisabled,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = if (item.needsCheck) Color(0xFFFFFAF0) else CBColors.Field,
                                border = BorderStroke(
                                    1.2.dp,
                                    if (item.needsCheck) Color(0xFFE6C687) else CBColors.InputBorder,
                                ),
                            ) {
                                Text(
                                    text = AllocationEngine.formatMinor(item.amountMinor, billCurrency),
                                    fontFamily = MonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = CBColors.Ink,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }

                        if (item.rawOcrLine != null && item.needsCheck) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(9.dp),
                                color = CBColors.ThermalBottom,
                                border = BorderStroke(1.dp, CBColors.ThermalBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(item.rawOcrLine, fontFamily = ReceiptMonoFamily, fontSize = 12.sp, color = CBColors.ThermalText)
                                    Text(item.rawOcrPrice.orEmpty(), fontFamily = ReceiptMonoFamily, fontSize = 12.sp, color = CBColors.ThermalText)
                                }
                            }
                        }
                    }
                }

                DashedDivider(verticalPadding = 10.dp)
                Text(
                    text = "+ Add missing item",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = CBColors.Action,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val blank = ExpenseItem(
                                itemId = state.newClientId(),
                                title = "Item ${draft.items.size + 1}",
                                amountMinor = 1000L,
                            )
                            state.receiptDraft = draft.copy(items = draft.items + blank)
                            state.editingDraftItem = blank
                        }
                        .padding(vertical = 3.dp),
                )
                DashedDivider(verticalPadding = 10.dp)

                // Sales Tax row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showChargesSheet = true },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Sales Tax", fontSize = 14.sp, color = CBColors.TextMuted)
                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = CBColors.TextDisabled, modifier = Modifier.size(13.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = CBColors.Field,
                        border = BorderStroke(1.1.dp, CBColors.InputBorder),
                    ) {
                        Text(
                            text = AllocationEngine.formatMinor(draft.taxMinor, billCurrency),
                            fontFamily = MonoFamily,
                            fontSize = 13.5.sp,
                            color = CBColors.Ink,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Tip row (dashed editable input box matching `01 Receipt extraction review.png`)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showChargesSheet = true },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Tip", fontSize = 14.sp, color = CBColors.TextMuted)
                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = CBColors.TextDisabled, modifier = Modifier.size(13.dp))
                    }
                    Box(contentAlignment = Alignment.Center) {
                        if (draft.tipMinor == 0L) {
                            Canvas(modifier = Modifier.width(82.dp).height(29.dp)) {
                                drawRoundRect(
                                    color = CBColors.InputBorder,
                                    size = Size(size.width, size.height),
                                    cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx()),
                                    style = Stroke(
                                        width = 1.2.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f),
                                    ),
                                )
                            }
                            Text(
                                text = "+ " + AllocationEngine.formatMinor(0L, billCurrency),
                                fontFamily = MonoFamily,
                                fontSize = 13.5.sp,
                                color = CBColors.TextSubtle,
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = CBColors.Field,
                                border = BorderStroke(1.1.dp, CBColors.InputBorder),
                            ) {
                                Text(
                                    text = AllocationEngine.formatMinor(draft.tipMinor, billCurrency),
                                    fontFamily = MonoFamily,
                                    fontSize = 13.5.sp,
                                    color = CBColors.Ink,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }

                if (draft.discountMinor > 0L) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showChargesSheet = true },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Discount", fontSize = 14.sp, color = CBColors.Action)
                        Text(
                            text = AllocationEngine.formatMinor(-draft.discountMinor, billCurrency),
                            fontFamily = MonoFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CBColors.Action,
                        )
                    }
                }

                DashedDivider(verticalPadding = 12.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Total", fontSize = 16.5.sp, fontWeight = FontWeight.ExtraBold, color = CBColors.Ink)
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = AllocationEngine.formatMinor(draft.billTotalInReceiptCurrencyMinor, billCurrency),
                            fontFamily = MonoFamily,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = CBColors.Ink,
                        )
                        if (draft.originalCurrency != null && draft.originalCurrency != draft.currency) {
                            Text(
                                text = "\u2248 ${AllocationEngine.formatMinor(draft.totalInGroupCurrencyMinor, draft.currency)}",
                                fontFamily = MonoFamily,
                                fontSize = 11.5.sp,
                                color = CBColors.Action,
                            )
                        }
                    }
                }
            }
        }

        val hasExistingGroups = state.activeGroups().isNotEmpty()
        BottomDock {
            PrimaryButton(
                text = if (hasExistingGroups) "Next: Choose Group \u2192" else "Next: Add People \u2192",
                enabled = draft.items.isNotEmpty() && draft.billTotalInReceiptCurrencyMinor > 0L,
                onClick = {
                    val next = if (hasExistingGroups) Screen.ReceiptChooseGroup else Screen.ReceiptCreateGroup
                    state.navigateTo(next)
                },
            )
        }
    }

    // Bottom sheet to edit Sales Tax, Tip, and Discount cleanly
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

@Composable
private fun EditReceiptChargesSheet(
    visible: Boolean,
    draft: com.cashbalancer.app.model.ReceiptDraft,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (Long, Long, Long) -> Unit,
) {
    var taxStr by remember(visible) { mutableStateOf(AllocationEngine.formatMinorPlainInput(draft.taxMinor, currency)) }
    var tipStr by remember(visible) { mutableStateOf(AllocationEngine.formatMinorPlainInput(draft.tipMinor, currency)) }
    var discStr by remember(visible) { mutableStateOf(AllocationEngine.formatMinorPlainInput(draft.discountMinor, currency)) }
    val sym = SupportedCurrency.fromCode(currency).symbol

    BottomSheetOverlay(visible = visible, onDismiss = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Edit tax & tip", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = CBColors.Ink)
            CircleIconButton(Icons.Rounded.Close, "Close", onDismiss, size = 30.dp)
        }
        CBCurrencyField(value = taxStr, onValueChange = { taxStr = it }, currencySymbol = sym, label = "Sales Tax")
        CBCurrencyField(value = tipStr, onValueChange = { tipStr = it }, currencySymbol = sym, label = "Tip")
        CBCurrencyField(value = discStr, onValueChange = { discStr = it }, currencySymbol = sym, label = "General Discount (optional)")

        PrimaryButton(
            text = "Update Charges",
            onClick = {
                val tax = AllocationEngine.parseMajorToMinor(taxStr, currency) ?: draft.taxMinor
                val tip = AllocationEngine.parseMajorToMinor(tipStr, currency) ?: draft.tipMinor
                val disc = AllocationEngine.parseMajorToMinor(discStr, currency) ?: 0L
                onSave(tax, tip, disc)
            },
        )
    }
}

/**
 * Step 2a — `02 Receipt create group prompt.png` (0 groups or "+ Add new people instead").
 */
@Composable
fun ReceiptCreateGroupScreen(state: AppStateHolder) {
    val draft = state.receiptDraft ?: return
    val uid = state.currentUserId
    var search by remember { mutableStateOf("") }
    val directoryContacts = state.directoryContacts()

    val availableContacts = directoryContacts.filter { c ->
        draft.newGroupPeople.none { it.participantId == c.participantId || it.name.equals(c.name, ignoreCase = true) } &&
            (search.isBlank() || c.name.contains(search, ignoreCase = true))
    }

    fun addPersonToDraft(person: Participant) {
        val nextPeople = draft.newGroupPeople + person
        val nextIds = nextPeople.map { it.participantId }
        state.receiptDraft = draft.copy(
            groupId = "",
            newGroupPeople = nextPeople,
            participantIds = nextIds,
        )
    }

    MintScreenContainer {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillBackButton("Review", onClick = { state.popBack() })
                Text("Step 2 of 3", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = CBColors.TextMuted)
            }

            Column {
                Text(
                    text = "Who\u2019s splitting this?",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    color = CBColors.Ink,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Add everyone on this bill so you can split items and track who owes what.",
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    color = CBColors.TextMuted,
                )
            }

            CBTextField(
                value = draft.newGroupName,
                onValueChange = { state.receiptDraft = draft.copy(groupId = "", newGroupName = it) },
                label = "Group name (optional)",
                placeholder = draft.title,
                containerColor = CBColors.Canvas,
            )

            CBTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = "Add from contacts or type name\u2026",
                containerColor = CBColors.Canvas,
                trailing = {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add person",
                        tint = CBColors.Action,
                        modifier = Modifier
                            .size(22.dp)
                            .clickable {
                                val trimmed = search.trim()
                                if (trimmed.isNotEmpty()) {
                                    addPersonToDraft(
                                        Participant(
                                            participantId = state.newClientId(),
                                            name = trimmed,
                                            placeholder = true,
                                            active = true,
                                            avatarColorIndex = draft.newGroupPeople.size % 7,
                                        )
                                    )
                                    search = ""
                                }
                            },
                    )
                },
            )

            if (availableContacts.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    availableContacts.take(5).forEach { contact ->
                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { addPersonToDraft(contact) },
                            shape = CircleShape,
                            color = CBColors.Canvas,
                            border = BorderStroke(1.dp, CBColors.CardBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = CBColors.Action, modifier = Modifier.size(14.dp))
                                Text(contact.firstName, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = CBColors.Ink)
                            }
                        }
                    }
                }
            }

            CreamCard(contentPadding = 15.dp) {
                draft.newGroupPeople.forEachIndexed { idx, person ->
                    if (idx > 0) DashedDivider(verticalPadding = 10.dp)
                    val isMe = person.participantId == uid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                        ) {
                            PersonAvatar(person.initials, person.avatarColor, size = 35.dp)
                            Column {
                                Text(
                                    text = person.name + if (isMe) " (you)" else "",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CBColors.Ink,
                                )
                                Text(
                                    text = when {
                                        isMe -> "Cash Balancer account"
                                        person.placeholder -> "Invite via link"
                                        else -> "From contacts"
                                    },
                                    fontSize = 12.sp,
                                    color = CBColors.TextSubtle,
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            StatusPill(if (isMe) "Included" else "Added", PillTone.GREEN)
                            if (!isMe) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(CBColors.CreamInset)
                                        .border(1.dp, CBColors.CardBorder, CircleShape)
                                        .clickable {
                                            val remaining = draft.newGroupPeople.filterNot { it.participantId == person.participantId }
                                            state.receiptDraft = draft.copy(
                                                newGroupPeople = remaining,
                                                participantIds = remaining.map { it.participantId },
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = CBColors.TextMuted, modifier = Modifier.size(12.dp))
                                }
                            }
                        }
                    }
                }
            }

            InfoBanner("We\u2019ll save these folks as a group so it\u2019s easy to split again later.")
        }

        BottomDock {
            PrimaryButton(
                text = "Next: Assign Items \u2192",
                enabled = draft.newGroupPeople.isNotEmpty(),
                onClick = {
                    state.receiptDraft = draft.copy(
                        groupId = "",
                        participantIds = draft.newGroupPeople.map { it.participantId },
                    )
                    state.navigateTo(Screen.ReceiptAssign)
                },
            )
        }
    }
}

/**
 * Step 2b — `02b Receipt choose existing group.png` ("Which group?" + inline Edit > opening `02c`).
 */
@Composable
fun ReceiptChooseGroupScreen(state: AppStateHolder) {
    val draft = state.receiptDraft ?: return
    val groups = state.activeGroups()
    val uid = state.currentUserId
    val selectedGroupId = draft.groupId.ifEmpty { groups.firstOrNull()?.groupId.orEmpty() }
    val selectedGroup = groups.firstOrNull { it.groupId == selectedGroupId }

    LaunchedEffect(selectedGroupId) {
        if (draft.groupId.isEmpty() && selectedGroup != null) {
            state.receiptDraft = draft.copy(
                groupId = selectedGroup.groupId,
                currency = selectedGroup.currency,
                participantIds = selectedGroup.activeMemberIds,
            )
        }
    }

    MintScreenContainer {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillBackButton("Review", onClick = { state.popBack() })
                Text("Step 2 of 3", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = CBColors.TextMuted)
            }

            Column {
                Text(
                    text = "Which group?",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    color = CBColors.Ink,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Pick an existing group or start a new one for this bill.",
                    fontSize = 13.5.sp,
                    color = CBColors.TextMuted,
                )
            }

            CreamCard(contentPadding = 15.dp) {
                groups.forEachIndexed { idx, group ->
                    if (idx > 0) DashedDivider(verticalPadding = 11.dp)
                    val isSelected = group.groupId == selectedGroupId
                    val others = group.activeMembers.filter { it.participantId != uid }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                state.receiptDraft = draft.copy(
                                    groupId = group.groupId,
                                    currency = group.currency,
                                    participantIds = group.activeMemberIds,
                                )
                            },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(11.dp),
                            ) {
                                AvatarStack(others.ifEmpty { group.activeMembers }, size = 33.dp)
                                Column {
                                    Text(group.name, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                                    val meta = "${group.activeMembers.size} people" +
                                        if (group.myBalanceMinor == 0L) " \u00b7 settled" else ""
                                    Text(meta, fontSize = 12.sp, color = CBColors.TextSubtle)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(23.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) CBColors.Action else Color.Transparent)
                                    .border(1.8.dp, if (isSelected) CBColors.Action else CBColors.InputBorder, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = CBColors.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        }

                        if (isSelected) {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { state.showEditParticipantsSheet = true },
                                shape = RoundedCornerShape(10.dp),
                                color = CBColors.MintTint,
                                border = BorderStroke(1.dp, CBColors.MintBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val includedCount = draft.participantIds.count { pid ->
                                        group.activeMembers.any { it.participantId == pid }
                                    }.coerceAtLeast(1)
                                    Text(
                                        text = "$includedCount of ${group.activeMembers.size} people included",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFF1D4F35),
                                    )
                                    Text(
                                        text = "Edit \u203a",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CBColors.Action,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            DashedOutlineActionCard(
                text = "+ Add new people instead",
                onClick = {
                    val meProfile = state.profile
                    val meParticipant = Participant(
                        participantId = uid,
                        name = meProfile?.name ?: "You",
                        placeholder = false,
                        active = true,
                        hasPhoto = meProfile?.hasPhoto ?: false,
                        avatarColorIndex = meProfile?.avatarColorIndex ?: 0,
                    )
                    state.receiptDraft = draft.copy(
                        groupId = "",
                        newGroupName = draft.title,
                        newGroupPeople = listOf(meParticipant),
                        participantIds = listOf(uid),
                    )
                    state.navigateTo(Screen.ReceiptCreateGroup)
                },
            )
        }

        BottomDock {
            PrimaryButton(
                text = "Next: Assign Items \u2192",
                enabled = draft.participantIds.isNotEmpty(),
                onClick = { state.navigateTo(Screen.ReceiptAssign) },
            )
        }
    }
}

/**
 * Step 2c — `02c Receipt edit group participants sheet.png`.
 */
@Composable
fun EditParticipantsSheet(state: AppStateHolder) {
    val draft = state.receiptDraft
    val group = draft?.groupId?.takeIf { it.isNotBlank() }?.let { state.groupById(it) }
    val uid = state.currentUserId

    BottomSheetOverlay(
        visible = state.showEditParticipantsSheet && draft != null && group != null,
        onDismiss = { state.showEditParticipantsSheet = false },
    ) {
        if (draft != null && group != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column {
                    Text("Who\u2019s on this bill?", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = CBColors.Ink)
                    Text("Uncheck anyone who wasn\u2019t part of this split.", fontSize = 13.sp, color = CBColors.TextMuted)
                }
                CircleIconButton(Icons.Rounded.Close, "Close", { state.showEditParticipantsSheet = false }, size = 30.dp)
            }

            Column {
                group.activeMembers.forEachIndexed { idx, member ->
                    if (idx > 0) DashedDivider(verticalPadding = 9.dp)
                    val checked = member.participantId in draft.participantIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = if (checked) {
                                    if (draft.participantIds.size > 1) draft.participantIds - member.participantId else draft.participantIds
                                } else {
                                    draft.participantIds + member.participantId
                                }
                                state.receiptDraft = draft.copy(participantIds = next)
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                        ) {
                            PersonAvatar(
                                initials = member.initials,
                                color = if (checked) member.avatarColor else CBColors.TextDisabled,
                                size = 34.dp,
                            )
                            Column {
                                Text(
                                    text = member.name + if (member.participantId == uid) " (you)" else "",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (checked) CBColors.Ink else CBColors.TextDisabled,
                                )
                                if (!checked) {
                                    Text("Excluded from this receipt", fontSize = 11.5.sp, color = CBColors.TextSubtle)
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(23.dp)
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
                text = "Apply (${draft.participantIds.size} of ${group.activeMembers.size} people)",
                onClick = { state.showEditParticipantsSheet = false },
            )
        }
    }
}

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

    val preview = AllocationEngine.previewDraftAllocation(draft)

    val customAssignedSum = participants.sumOf { draft.customAmountsMinor[it.participantId] ?: 0L }
    val customRemaining = draft.totalInGroupCurrencyMinor - customAssignedSum
    val ratioSum = participants.sumOf { draft.ratioWeights[it.participantId] ?: 1L }

    val canSave = when {
        participants.isEmpty() -> false
        draft.splitTab == SplitTab.FULL_BILL && draft.fullBillMode == FullBillMode.AMOUNT -> customRemaining == 0L
        draft.splitTab == SplitTab.FULL_BILL && draft.fullBillMode == FullBillMode.RATIO -> ratioSum > 0L
        else -> true
    }

    val isEditingSaved = draft.existingTransactionId != null

    MintScreenContainer {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillBackButton(
                    label = if (isEditingSaved) "Cancel" else "People",
                    onClick = { state.popBack() },
                )
                if (!isEditingSaved) {
                    Text("Step 3 of 3", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = CBColors.TextMuted)
                }
            }

            Column {
                Text(
                    text = if (draft.splitTab == SplitTab.BY_ITEM) "Assign items" else "Split full bill",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    color = CBColors.Ink,
                )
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
                        onToggleAssignee = { pid -> state.toggleDraftItemAssignee(item.itemId, pid) },
                        onDelete = { state.deleteDraftItem(item.itemId) },
                    )
                }

                InfoBanner("Tap multiple names to split an item equally, or leave items unclaimed for friends to claim later.")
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
                        onAdjustRatio = { pid, delta -> state.adjustDraftRatio(pid, delta) },
                        onUpdateCustomAmount = { pid, minor -> state.updateDraftCustomAmount(pid, minor) },
                    )
                }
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

    val circleScale = remember { Animatable(if (state.shouldAnimateCheckmark) 0.55f else 1f) }
    val checkProgress = remember { Animatable(if (state.shouldAnimateCheckmark) 0f else 1f) }

    LaunchedEffect(expense.transactionId) {
        if (state.shouldAnimateCheckmark) {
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
                                        text = person?.firstName ?: "Member",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CBColors.Ink,
                                    )
                                    if (expense.itemizationMode == ItemizationMode.ALLOCATED) {
                                        Text(
                                            text = when {
                                                reviewed -> "\u00b7 Reviewed \u2713"
                                                person?.placeholder == true -> "\u00b7 Invite pending"
                                                else -> "\u00b7 Unreviewed"
                                            },
                                            fontSize = 12.sp,
                                            color = if (reviewed) CBColors.Action else CBColors.TextSubtle,
                                        )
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
                            if (pid != expense.primaryPayerId && totalShare > 0L) {
                                val payerLabel = if (expense.primaryPayerId == uid) "owes you"
                                else "owes ${group.participantById(expense.primaryPayerId)?.firstName ?: "payer"}"
                                Text(payerLabel, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = CBColors.Action)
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
                    onClick = {
                        state.receiptDraft = null
                        state.resetTo(Screen.GroupSummary(group.groupId))
                    },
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
