package com.cashbalancer.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.BottomSheetOverlay
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.SheetHeader
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.model.Transaction
import com.cashbalancer.app.scanner.ReceiptImageSpec
import com.cashbalancer.app.scanner.decodeJpegToImageBitmap
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.ReceiptMonoFamily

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
        realJpegBytes?.let(::decodeJpegToImageBitmap)
    }

    BottomSheetOverlay(
        visible = receiptTitle != null,
        onDismiss = { state.showReceiptImagePreviewForTitle = null },
    ) {
        if (receiptTitle != null) {
            val subtitle = when {
                draftImageBytes != null -> "JPEG \u00b7 ${ReceiptImageSpec.formatByteSize(draftImageBytes.size)}"
                matchedPair != null -> "${matchedPair.first.name} \u00b7 ${matchedPair.second.occurredAt}"
                else -> null
            }
            SheetHeader(
                title = "Receipt Photo",
                subtitle = subtitle,
                onClose = { state.showReceiptImagePreviewForTitle = null },
            )
            if (realPhotoBitmap != null) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = realPhotoBitmap,
                        contentDescription = "Receipt photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .heightIn(max = 460.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, CBColors.CardBorder, RoundedCornerShape(14.dp)),
                    )
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = CBColors.ThermalPaper,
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
