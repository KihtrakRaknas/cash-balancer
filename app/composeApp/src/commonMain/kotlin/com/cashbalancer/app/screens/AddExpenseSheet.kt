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
/** Combined Add Expense bottom sheet (Full Bill and By Item tabs) with inline item editing. */

/**
 * Combined Add Expense Sheet (`04 Add expense full bill sheet.png` & `05 Add expense by item sheet.png`).
 * Reuses `SegmentedControl("Full Bill", "By Item")`, `CurrencyPicker`, `FullBillModeSelector`,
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
            SheetHeader(
                title = "Add Expense",
                subtitle = group.name,
                titleSizeSp = 21f,
                closeButtonSize = 31.dp,
                onClose = { state.showAddExpenseForGroupId = null },
            )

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
                            CurrencyPicker(
                                selectedCurrency = txCurrency,
                                onSelectCurrency = { txCurrency = it },
                                style = CurrencyPickerStyle.PILL,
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
                            CurrencyPicker(
                                selectedCurrency = txCurrency,
                                onSelectCurrency = { txCurrency = it },
                                style = CurrencyPickerStyle.PILL,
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

