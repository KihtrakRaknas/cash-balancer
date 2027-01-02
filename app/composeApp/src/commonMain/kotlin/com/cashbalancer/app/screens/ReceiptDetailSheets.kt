package com.cashbalancer.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.BottomSheetOverlay
import com.cashbalancer.app.components.CBCurrencyField
import com.cashbalancer.app.components.CBTextField
import com.cashbalancer.app.components.DangerOutlineButton
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.PersonAvatar
import com.cashbalancer.app.components.PrimaryButton
import com.cashbalancer.app.components.SecondaryOutlineButton
import com.cashbalancer.app.components.SheetHeader
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.model.SupportedCurrency
import com.cashbalancer.app.model.Transaction
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.MonoFamily
import com.cashbalancer.app.theme.ReceiptMonoFamily

/**
 * Quick bottom sheet launched by tapping `Assign` on an item inside `TransactionDetailScreen`.
 * Lets any group member assign an item directly to one or more people without leaving the page.
 */
@Composable
fun AssignItemSheet(state: AppStateHolder) {
    val ctx = state.assignItemContext
    val group = ctx?.let { state.groupById(it.first) }
    val expense = ctx?.let { state.transactionById(it.first, it.second) as? Transaction.Expense }
    val item = ctx?.let { expense?.items?.firstOrNull { i -> i.itemId == it.third } }
    val uid = state.currentUserId

    var selectedIds by remember(ctx) { mutableStateOf(item?.assigneeIds ?: emptySet()) }

    BottomSheetOverlay(
        visible = group != null && expense != null && item != null,
        onDismiss = { state.assignItemContext = null },
    ) {
        if (group != null && expense != null && item != null) {
            val billCurrency = expense.originalCurrency ?: group.currency
            val formattedPrice = AllocationEngine.formatMinor(item.amountMinor, billCurrency)
            val subtitleText = if (selectedIds.isEmpty()) {
                "$formattedPrice \u00b7 Leave empty to keep unassigned"
            } else {
                val perPersonAmount = item.amountMinor / selectedIds.size
                "$formattedPrice \u00b7 ${AllocationEngine.formatMinor(perPersonAmount, billCurrency)} each (${selectedIds.size} selected)"
            }
            val eligibleIds = (expense.participantIds + group.activeMemberIds).distinct().sortedByDescending { it == uid }
            val allSelected = eligibleIds.size >= 2 && eligibleIds.all { it in selectedIds }

            SheetHeader(
                title = "Assign ${item.title}",
                subtitle = subtitleText,
                onClose = { state.assignItemContext = null },
            )

            if (eligibleIds.size >= 2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                selectedIds = if (allSelected) emptySet() else eligibleIds.toSet()
                            },
                        shape = CircleShape,
                        color = if (allSelected) CBColors.Ink else CBColors.MintTint,
                        border = BorderStroke(1.dp, if (allSelected) CBColors.Ink else CBColors.MintBorder),
                    ) {
                        Text(
                            text = if (allSelected) "Clear all" else "Select everyone",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (allSelected) CBColors.OnAction else CBColors.Action,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                    if (selectedIds.isNotEmpty() && !allSelected) {
                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { selectedIds = emptySet() },
                            shape = CircleShape,
                            color = CBColors.CreamInset,
                            border = BorderStroke(1.dp, CBColors.CardBorder),
                        ) {
                            Text(
                                text = "Clear",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CBColors.TextMuted,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            Column {
                eligibleIds.forEachIndexed { idx, pid ->
                    if (idx > 0) DashedDivider(verticalPadding = 8.dp)
                    val person = group.participantById(pid)
                    val checked = pid in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedIds = if (checked) selectedIds - pid else selectedIds + pid
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PersonAvatar(
                                initials = person?.initials ?: "?",
                                color = if (checked) person?.avatarColor ?: CBColors.Action else CBColors.TextDisabled,
                                size = 33.dp,
                            )
                            Text(
                                text = if (pid == uid) "You (${person?.firstName ?: "You"})" else person?.name ?: "Member",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (checked) CBColors.Ink else CBColors.TextMuted,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(22.dp)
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
                text = if (selectedIds.isEmpty()) "Leave Unassigned" else "Save Assignment",
                onClick = {
                    state.updateItemAssigneesOnSavedExpense(group.groupId, expense, item.itemId, selectedIds)
                },
            )
        }
    }
}

@Composable
fun ShareReceiptSheet(state: AppStateHolder) {
    val ctx = state.showShareSheetContext
    val group = ctx?.let { state.groupById(it.first) }
    val expense = ctx?.let { state.transactionById(it.first, it.second) as? Transaction.Expense }
    val clipboard = LocalClipboardManager.current

    BottomSheetOverlay(
        visible = group != null && expense != null,
        onDismiss = { state.showShareSheetContext = null },
    ) {
        if (group != null && expense != null) {
            val placeholderInvite = group.activeMembers
                .firstOrNull { it.placeholder && it.participantId in expense.participantIds }
                ?.let { state.activeInvitationForParticipant(group.groupId, it.participantId) }
            val shortToken = remember(expense.transactionId) {
                val hash = expense.transactionId.hashCode().toUInt().toString(16).padStart(8, '0')
                "${hash.take(4)}-${hash.takeLast(4)}"
            }
            val shareUrl = placeholderInvite?.shareUrl ?: "https://cashbalancer.app/r/$shortToken"
            val formattedTotal = AllocationEngine.formatMinor(expense.totalMinor, group.currency)

            SheetHeader(
                title = "Share receipt",
                subtitle = "${expense.title} \u00b7 $formattedTotal",
                onClose = { state.showShareSheetContext = null },
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = CBColors.Field,
                border = BorderStroke(1.dp, CBColors.CardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(138.dp),
                        shape = RoundedCornerShape(13.dp),
                        color = CBColors.Canvas,
                        border = BorderStroke(1.8.dp, CBColors.Ink),
                    ) {
                        QrMatrixPreview(
                            seedText = shareUrl,
                            modifier = Modifier.padding(11.dp),
                        )
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = CBColors.MintTint) {
                        Text(
                            text = shareUrl.removePrefix("https://"),
                            fontFamily = ReceiptMonoFamily,
                            fontSize = 11.5.sp,
                            lineHeight = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CBColors.Action,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryOutlineButton(
                    text = "Copy Link",
                    onClick = {
                        clipboard.setText(AnnotatedString(shareUrl))
                        state.showShareSheetContext = null
                        state.showToast("Link copied to clipboard")
                    },
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = "Copy Message",
                    onClick = {
                        val inviteMsg = "Split ${expense.title} ($formattedTotal) with me on Cash Balancer: $shareUrl"
                        clipboard.setText(AnnotatedString(inviteMsg))
                        state.showShareSheetContext = null
                        state.showToast("Invite message copied")
                    },
                    modifier = Modifier.weight(1.1f),
                )
            }

            Text(
                text = "Participants can view this receipt, assign their items, and mark their share reviewed.",
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = CBColors.TextSubtle,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Deterministic 21x21 QR-style matrix with authentic 7x7 finder patterns in three corners
 * and timing lines so shared receipt QR previews look crisp and recognizable.
 */
@Composable
private fun QrMatrixPreview(
    seedText: String,
    modifier: Modifier = Modifier,
) {
    val gridSize = 21
    val modules = remember(seedText) {
        val grid = Array(gridSize) { BooleanArray(gridSize) }

        fun stampFinder(topR: Int, leftC: Int) {
            for (dr in 0..6) {
                for (dc in 0..6) {
                    val isOuter = dr == 0 || dr == 6 || dc == 0 || dc == 6
                    val isInner = dr in 2..4 && dc in 2..4
                    grid[topR + dr][leftC + dc] = isOuter || isInner
                }
            }
        }

        stampFinder(0, 0)
        stampFinder(0, gridSize - 7)
        stampFinder(gridSize - 7, 0)

        for (i in 8 until gridSize - 8) {
            grid[6][i] = i % 2 == 0
            grid[i][6] = i % 2 == 0
        }

        var h = seedText.hashCode()
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                val inTopLeft = r <= 7 && c <= 7
                val inTopRight = r <= 7 && c >= gridSize - 8
                val inBottomLeft = r >= gridSize - 8 && c <= 7
                val isTiming = r == 6 || c == 6
                if (!inTopLeft && !inTopRight && !inBottomLeft && !isTiming) {
                    h = h * 1103515245 + 12345 + (r * 31 + c)
                    grid[r][c] = ((h ushr 16) and 3) != 0 && ((h ushr 18) and 1) == 1
                }
            }
        }
        grid
    }

    Canvas(modifier = modifier) {
        val cell = size.width / gridSize.toFloat()
        val pad = cell * 0.08f
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                if (modules[r][c]) {
                    drawRoundRect(
                        color = CBColors.Ink,
                        topLeft = Offset(c * cell + pad, r * cell + pad),
                        size = Size(cell - pad * 2f, cell - pad * 2f),
                        cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx()),
                    )
                }
            }
        }
    }
}

@Composable
fun EditReceiptItemSheet(state: AppStateHolder) {
    val item = state.editingDraftItem
    val isAddingNew = state.isAddingNewDraftItem
    val draft = state.receiptDraft
    val billCurrency = draft?.originalCurrency ?: draft?.currency ?: "USD"
    val sym = SupportedCurrency.fromCode(billCurrency).symbol

    var title by remember(item?.itemId) { mutableStateOf(item?.title.orEmpty()) }
    var priceText by remember(item?.itemId, billCurrency) {
        val initMinor = item?.amountMinor ?: 0L
        mutableStateOf(
            if (initMinor > 0L) AllocationEngine.formatMinorPlainInput(initMinor, billCurrency) else ""
        )
    }
    var quantity by remember(item?.itemId) { mutableStateOf((item?.quantity ?: 1).coerceAtLeast(1)) }

    BottomSheetOverlay(
        visible = item != null,
        onDismiss = { state.dismissDraftItemSheet() },
    ) {
        if (item != null) {
            val parsedMinor = AllocationEngine.parseMajorToMinor(priceText, billCurrency) ?: 0L
            val canSave = title.trim().isNotEmpty() && parsedMinor > 0L

            SheetHeader(
                title = if (isAddingNew) "Add item" else "Edit item",
                onClose = { state.dismissDraftItemSheet() },
            )

            if (item.rawOcrLine != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = CBColors.ThermalBottom,
                    border = BorderStroke(1.dp, CBColors.ThermalBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(item.rawOcrLine, fontFamily = ReceiptMonoFamily, fontSize = 12.5.sp, color = CBColors.ThermalText)
                        Text(item.rawOcrPrice.orEmpty(), fontFamily = ReceiptMonoFamily, fontSize = 12.5.sp, color = CBColors.ThermalText)
                    }
                }
            }

            CBTextField(
                value = title,
                onValueChange = { title = it },
                label = "Item name",
                placeholder = "Garlic bread, appetizer\u2026",
            )

            CBCurrencyField(
                value = priceText,
                onValueChange = { priceText = it },
                currencySymbol = sym,
                label = "Total line price",
                large = true,
            )

            // Quantity stepper enabling multi-qty unrolling on any OCR or manual item
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Quantity on line", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = CBColors.Ink)
                    Text("Increase to split a multi-item line", fontSize = 11.5.sp, color = CBColors.TextSubtle)
                }
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(CBColors.Field)
                        .border(1.dp, CBColors.CardBorder, CircleShape)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .clickable { quantity = (quantity - 1).coerceAtLeast(1) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity", tint = CBColors.TextMuted, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = "${quantity}x",
                        fontFamily = MonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center,
                        color = CBColors.Ink,
                        modifier = Modifier.widthIn(min = 26.dp),
                    )
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .clickable { quantity = (quantity + 1).coerceAtMost(20) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase quantity", tint = CBColors.Action, modifier = Modifier.size(16.dp))
                    }
                }
            }

            if (quantity > 1 && parsedMinor > 0L) {
                val eachApprox = AllocationEngine.formatMinor(parsedMinor / quantity, billCurrency)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .clickable {
                            state.unrollDraftItem(
                                item.copy(
                                    title = title.trim().ifEmpty { item.title.ifEmpty { "Item" } },
                                    amountMinor = parsedMinor,
                                    quantity = quantity,
                                )
                            )
                        },
                    shape = RoundedCornerShape(11.dp),
                    color = CBColors.MintTint,
                    border = BorderStroke(1.dp, CBColors.MintBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Split into $quantity items (~$eachApprox ea.)",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CBColors.Action,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        Text(
                            text = "Split \u203a",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CBColors.Action,
                        )
                    }
                }
            }

            if (isAddingNew) {
                PrimaryButton(
                    text = "Add Item",
                    enabled = canSave,
                    onClick = { state.saveDraftItemFromSheet(title, parsedMinor, quantity) },
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DangerOutlineButton(
                        text = "Delete",
                        onClick = {
                            state.deleteDraftItem(item.itemId)
                            state.dismissDraftItemSheet()
                        },
                        modifier = Modifier.weight(0.42f),
                    )
                    PrimaryButton(
                        text = "Save Item",
                        enabled = canSave,
                        onClick = { state.saveDraftItemFromSheet(title, parsedMinor, quantity) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
fun ReceiptPhotoPreviewSheet(state: AppStateHolder) {
    val receiptTitle = state.showReceiptImagePreviewForTitle
    val isInDraftFlow = state.currentScreen is Screen.ReceiptExtractionReview ||
        state.currentScreen is Screen.ReceiptChooseGroup ||
        state.currentScreen is Screen.ReceiptCreateGroup ||
        state.currentScreen is Screen.ReceiptAssign
    val draftImageBytes = if (isInDraftFlow) state.receiptDraft?.receiptImageBytes else null

    val matchedPair = remember(receiptTitle, state.revision, isInDraftFlow) {
        if (receiptTitle == null || draftImageBytes != null) null
        else {
            val currentDetail = state.currentScreen as? Screen.TransactionDetail
            val fromDetail = currentDetail?.let { d ->
                val g = state.groupById(d.groupId)
                val exp = state.transactionById(d.groupId, d.transactionId) as? Transaction.Expense
                if (g != null && exp != null) g to exp else null
            }
            fromDetail ?: state.recentActivityTransactions()
                .mapNotNull { (g, tx) -> (tx as? Transaction.Expense)?.let { g to it } }
                .firstOrNull { (_, exp) -> exp.title == receiptTitle }
        }
    }

    val realJpegBytes = remember(draftImageBytes, matchedPair, state.revision) {
        draftImageBytes ?: matchedPair?.second?.imageUrl?.let { state.downloadReceiptImageBytes(it) }
    }
    val realPhotoBitmap = remember(realJpegBytes) {
        realJpegBytes?.let { com.cashbalancer.app.scanner.decodeJpegToImageBitmap(it) }
    }

    BottomSheetOverlay(
        visible = receiptTitle != null,
        onDismiss = { state.showReceiptImagePreviewForTitle = null },
    ) {
        if (receiptTitle != null) {
            val subtitle = when {
                draftImageBytes != null -> "JPEG \u00b7 ${com.cashbalancer.app.scanner.ReceiptImageSpec.formatByteSize(draftImageBytes.size)}"
                matchedPair != null -> "${matchedPair.first.name} \u00b7 ${matchedPair.second.occurredAt}"
                else -> null
            }
            SheetHeader(
                title = "Receipt Photo",
                subtitle = subtitle,
                onClose = { state.showReceiptImagePreviewForTitle = null },
            )
            if (realPhotoBitmap != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF101613),
                    border = BorderStroke(1.dp, CBColors.CardBorder),
                ) {
                    Image(
                        bitmap = realPhotoBitmap,
                        contentDescription = "Receipt photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFAF7F0),
                    border = BorderStroke(1.dp, CBColors.ThermalBorder),
                ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Text(
                        text = receiptTitle.uppercase(),
                        fontFamily = ReceiptMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = CBColors.ThermalText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DashedDivider(color = CBColors.ThermalBorder, verticalPadding = 4.dp)

                    val expense = matchedPair?.second
                    val currency = expense?.originalCurrency ?: matchedPair?.first?.currency ?: "USD"
                    if (expense != null && expense.items.isNotEmpty()) {
                        expense.items.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = (item.rawOcrLine ?: item.title).uppercase(),
                                    fontFamily = ReceiptMonoFamily,
                                    fontSize = 12.5.sp,
                                    color = CBColors.ThermalText,
                                )
                                Text(
                                    text = item.rawOcrPrice ?: AllocationEngine.formatMinorPlainInput(item.amountMinor, currency),
                                    fontFamily = ReceiptMonoFamily,
                                    fontSize = 12.5.sp,
                                    color = CBColors.ThermalText,
                                )
                            }
                        }
                        DashedDivider(color = CBColors.ThermalBorder, verticalPadding = 4.dp)
                        if (expense.adjustments.taxMinor > 0L) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("TAX", fontFamily = ReceiptMonoFamily, fontSize = 12.sp, color = CBColors.ThermalText)
                                Text(
                                    AllocationEngine.formatMinorPlainInput(expense.adjustments.taxMinor, currency),
                                    fontFamily = ReceiptMonoFamily,
                                    fontSize = 12.sp,
                                    color = CBColors.ThermalText,
                                )
                            }
                        }
                        if (expense.adjustments.tipMinor > 0L) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("TIP", fontFamily = ReceiptMonoFamily, fontSize = 12.sp, color = CBColors.ThermalText)
                                Text(
                                    AllocationEngine.formatMinorPlainInput(expense.adjustments.tipMinor, currency),
                                    fontFamily = ReceiptMonoFamily,
                                    fontSize = 12.sp,
                                    color = CBColors.ThermalText,
                                )
                            }
                        }
                        val displayTotal = expense.originalTotalMinor ?: expense.totalMinor
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("TOTAL", fontFamily = ReceiptMonoFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = CBColors.ThermalText)
                            Text(
                                AllocationEngine.formatMinorPlainInput(displayTotal, currency),
                                fontFamily = ReceiptMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = CBColors.ThermalText,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "SCANNED ON-DEVICE \u00b7 THANK YOU",
                            fontFamily = ReceiptMonoFamily,
                            fontSize = 10.5.sp,
                            color = CBColors.TextSubtle,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text(
                            text = "Original thermal scan attached to this expense.",
                            fontFamily = ReceiptMonoFamily,
                            fontSize = 12.sp,
                            color = CBColors.ThermalText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            }
        }
    }
}
