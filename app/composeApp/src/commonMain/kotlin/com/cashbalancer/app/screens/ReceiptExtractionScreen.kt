package com.cashbalancer.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Edit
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.AmountSummaryRow
import com.cashbalancer.app.components.BottomDock
import com.cashbalancer.app.components.BottomSheetOverlay
import com.cashbalancer.app.components.CBCurrencyField
import com.cashbalancer.app.components.CBTextField
import com.cashbalancer.app.components.CurrencyPicker
import com.cashbalancer.app.components.CurrencyPickerStyle
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.PillTone
import com.cashbalancer.app.components.PrimaryButton
import com.cashbalancer.app.components.ReceiptRowCropStrip
import com.cashbalancer.app.components.SerratedReceiptCard
import com.cashbalancer.app.components.SheetHeader
import com.cashbalancer.app.components.StatusPill
import com.cashbalancer.app.components.StepHeaderBar
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.ReceiptDraft
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.model.SupportedCurrency
import com.cashbalancer.app.scanner.ReceiptImageSource
import com.cashbalancer.app.scanner.decodeJpegToImageBitmap
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.MonoFamily
/** Step 1 of 3: review extracted receipt items, sales tax, tip, and optional discount. */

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
    val draftThumbBitmap = remember(draft.receiptImageBytes) {
        draft.receiptImageBytes?.let(::decodeJpegToImageBitmap)
    }
    val meta = draft.extractionMeta
    val needsManualFallback = meta?.extractionTierUsed == 3 ||
        (meta == null && draft.receiptImageBytes != null && draft.receiptImageSource != ReceiptImageSource.SAMPLE)
    val scannedTotal = meta?.scannedTotalMinor
    val liveDeltaMinor = if (scannedTotal != null) {
        draft.billTotalInReceiptCurrencyMinor - scannedTotal
    } else {
        0L
    }

    MintScreenContainer {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StepHeaderBar(
                backLabel = "Retake",
                stepLabel = "Step 1 of 3",
                onBack = {
                    state.navigateTo(Screen.ReceiptCapture(draft.groupId.ifEmpty { null }), pushBackStack = false)
                },
            )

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
                                    maxLines = 1,
                                    softWrap = false,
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
                                fontSize = if (draft.receiptImageBytes != null) 23.sp else 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.5).sp,
                                color = CBColors.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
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
                        text = if (needsManualFallback) {
                            "No items found \u2014 tap items to add from your photo."
                        } else {
                            "Double-check items and totals."
                        },
                        fontSize = 13.sp,
                        color = CBColors.TextMuted,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    if (draft.receiptImageBytes != null) {
                        Surface(
                            modifier = Modifier
                                .height(30.dp)
                                .clip(CircleShape)
                                .clickable {
                                    state.showReceiptImagePreviewForTitle = draft.title.ifBlank { "Receipt" }
                                },
                            shape = CircleShape,
                            color = CBColors.Canvas,
                            border = BorderStroke(1.dp, CBColors.CardBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                if (draftThumbBitmap != null) {
                                    Image(
                                        bitmap = draftThumbBitmap,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                        contentDescription = null,
                                        tint = CBColors.Action,
                                        modifier = Modifier.size(13.5.dp),
                                    )
                                }
                                Text(
                                    text = "Photo",
                                    fontSize = 12.sp,
                                    lineHeight = 13.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontWeight = FontWeight.Bold,
                                    color = CBColors.Ink,
                                )
                            }
                        }
                    }

                    CurrencyPicker(
                        selectedCurrency = billCurrency,
                        onSelectCurrency = { state.setDraftOriginalCurrency(it) },
                        style = CurrencyPickerStyle.PILL,
                        tinted = false,
                    )
                }
            }

            SerratedReceiptCard(contentPadding = 16.dp) {
                draft.items.forEachIndexed { idx, item ->
                    if (idx > 0) DashedDivider(verticalPadding = 11.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { state.openEditDraftItemSheet(item) },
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
                                    StatusPill("Verify", PillTone.AMBER)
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
                                color = if (item.needsCheck) CBColors.AmberFieldBg else CBColors.Field,
                                border = BorderStroke(
                                    1.2.dp,
                                    if (item.needsCheck) CBColors.AmberFieldBorder else CBColors.InputBorder,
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

                        if (item.needsCheck && ((draft.receiptImageBytes != null && item.cropRegion != null) || item.rawOcrLine != null)) {
                            Spacer(Modifier.height(8.dp))
                            ReceiptRowCropStrip(
                                imageBytes = draft.receiptImageBytes,
                                cropRegion = item.cropRegion,
                                rawOcrLine = item.rawOcrLine,
                                rawOcrPrice = item.rawOcrPrice,
                                contentDescription = "Scanned line crop for ${item.title}",
                                maxHeight = 72.dp,
                                cornerRadius = 8.dp,
                                horizontalPadding = 11.dp,
                                verticalPadding = 7.dp,
                            )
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
                        .clickable { state.openNewDraftItemSheet() }
                        .padding(vertical = 3.dp),
                )
                DashedDivider(verticalPadding = 10.dp)

                AmountSummaryRow(
                    label = "Subtotal (${draft.items.size} ${if (draft.items.size == 1) "item" else "items"})",
                    amountText = AllocationEngine.formatMinor(draft.itemsSubtotalMinor, billCurrency),
                )
                Spacer(Modifier.height(10.dp))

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
                        modifier = Modifier.height(30.dp),
                        shape = RoundedCornerShape(9.dp),
                        color = CBColors.Field,
                        border = BorderStroke(1.1.dp, CBColors.InputBorder),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = AllocationEngine.formatMinor(draft.taxMinor, billCurrency),
                                fontFamily = MonoFamily,
                                fontSize = 13.5.sp,
                                lineHeight = 14.sp,
                                color = CBColors.Ink,
                            )
                        }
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
                if (scannedTotal != null && liveDeltaMinor != 0L) {
                    Spacer(Modifier.height(10.dp))
                    val diffMinor = kotlin.math.abs(liveDeltaMinor)
                    val diffText = AllocationEngine.formatMinor(diffMinor, billCurrency)
                    val totalText = AllocationEngine.formatMinor(scannedTotal, billCurrency)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .then(
                                if (liveDeltaMinor < 0L) {
                                    Modifier.clickable {
                                        state.addDraftItem("Missing item", diffMinor)
                                    }
                                } else Modifier
                            ),
                        shape = RoundedCornerShape(10.dp),
                        color = CBColors.AmberBg,
                        border = BorderStroke(1.dp, CBColors.AmberBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (liveDeltaMinor < 0L) {
                                    "$diffText short of $totalText"
                                } else {
                                    "$diffText over $totalText"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CBColors.AmberText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            if (liveDeltaMinor < 0L) {
                                Text(
                                    text = "+ Add $diffText",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CBColors.Action,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            // Compact quick-tip bar shown only when a blank/handwritten tip line was detected
            if (meta?.handwrittenTipDetected == true && draft.tipMinor == 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Tip:",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = CBColors.TextMuted,
                    )
                    listOf(0 to "None", 18 to "18%", 20 to "20%").forEach { (pct, label) ->
                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    if (pct == 0) {
                                        state.receiptDraft = draft.copy(
                                            extractionMeta = meta.copy(handwrittenTipDetected = false),
                                        )
                                    } else {
                                        state.receiptDraft = draft.copy(
                                            tipMinor = computeTipMinor(draft.itemsSubtotalMinor, pct),
                                        )
                                    }
                                },
                            shape = CircleShape,
                            color = CBColors.Canvas,
                            border = BorderStroke(1.dp, CBColors.CardBorder),
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CBColors.Ink,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { showChargesSheet = true },
                        shape = CircleShape,
                        color = CBColors.MintTint,
                        border = BorderStroke(1.dp, CBColors.MintBorder),
                    ) {
                        Text(
                            text = "Custom",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = CBColors.Action,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        val hasExistingGroups = state.activeGroups().isNotEmpty()
        val preselectedGroup = state.preselectedReceiptGroupId?.let { state.groupById(it) }
        val nextLabel = when {
            preselectedGroup != null -> "Next: Split with ${preselectedGroup.name} \u2192"
            hasExistingGroups -> "Next: Choose Group \u2192"
            else -> "Next: Add People \u2192"
        }
        BottomDock {
            PrimaryButton(
                text = nextLabel,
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
internal fun EditReceiptChargesSheet(
    visible: Boolean,
    draft: ReceiptDraft,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (Long, Long, Long) -> Unit,
) {
    var taxStr by remember(visible, currency) {
        mutableStateOf(if (draft.taxMinor > 0L) AllocationEngine.formatMinorPlainInput(draft.taxMinor, currency) else "")
    }
    var tipStr by remember(visible, currency) {
        mutableStateOf(if (draft.tipMinor > 0L) AllocationEngine.formatMinorPlainInput(draft.tipMinor, currency) else "")
    }
    var discStr by remember(visible, currency) {
        mutableStateOf(if (draft.discountMinor > 0L) AllocationEngine.formatMinorPlainInput(draft.discountMinor, currency) else "")
    }
    val sym = SupportedCurrency.fromCode(currency).symbol

    BottomSheetOverlay(visible = visible, onDismiss = onDismiss) {
        SheetHeader(title = "Edit tax & tip", onClose = onDismiss)
        CBCurrencyField(value = taxStr, onValueChange = { taxStr = it }, currencySymbol = sym, label = "Sales Tax")
        CBCurrencyField(value = tipStr, onValueChange = { tipStr = it }, currencySymbol = sym, label = "Tip")
        CBCurrencyField(value = discStr, onValueChange = { discStr = it }, currencySymbol = sym, label = "General Discount (optional)")

        PrimaryButton(
            text = "Update Charges",
            onClick = {
                val tax = AllocationEngine.parseMajorToMinor(taxStr, currency) ?: 0L
                val tip = AllocationEngine.parseMajorToMinor(tipStr, currency) ?: 0L
                val disc = AllocationEngine.parseMajorToMinor(discStr, currency) ?: 0L
                onSave(tax, tip, disc)
            },
        )
    }
}

private fun computeTipMinor(subtotalMinor: Long, percent: Int): Long =
    (subtotalMinor * percent + 50L) / 100L

