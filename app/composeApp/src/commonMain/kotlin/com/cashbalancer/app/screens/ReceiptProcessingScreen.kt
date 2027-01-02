package com.cashbalancer.app.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.BottomDock
import com.cashbalancer.app.components.CreamCard
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.SecondaryOutlineButton
import com.cashbalancer.app.scanner.ReceiptFallbackPipeline
import com.cashbalancer.app.scanner.ReceiptImageSpec
import com.cashbalancer.app.scanner.decodeJpegToImageBitmap
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import kotlinx.coroutines.delay

@Composable
fun ReceiptProcessingScreen(state: AppStateHolder, preselectedGroupId: String?) {
    val captured = remember { state.pendingCapturedReceiptImage }
    val previewBitmap = remember(captured) {
        captured?.jpegBytes?.let(::decodeJpegToImageBitmap)
    }

    var step by remember { mutableStateOf(0) }
    val pulse by rememberInfiniteTransition(label = "scanPulse").animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
        label = "pulseAlpha",
    )

    LaunchedEffect(Unit) {
        if (captured != null) {
            val defaultCurr = preselectedGroupId?.let { state.groupById(it)?.currency }
                ?: state.activeGroups().firstOrNull()?.currency
                ?: "USD"
            val result = ReceiptFallbackPipeline.runImagePipeline(
                pages = listOf(captured),
                defaultCurrency = defaultCurr,
                onStage = { stageIdx -> step = stageIdx },
            )
            step = 3
            delay(180)
            state.startScannedReceiptDraft(
                preselectedGroupId = preselectedGroupId,
                manualBlank = false,
                capturedImage = captured,
                pipelineResult = result,
            )
        } else {
            delay(380)
            step = 1
            delay(440)
            step = 2
            delay(380)
            state.startScannedReceiptDraft(
                preselectedGroupId = preselectedGroupId,
                manualBlank = false,
                capturedImage = null,
            )
        }
    }

    MintScreenContainer {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (previewBitmap != null && captured != null) {
                Surface(
                    modifier = Modifier
                        .width(108.dp)
                        .height(140.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = CBColors.Canvas,
                    border = BorderStroke(2.dp, CBColors.Action),
                    shadowElevation = 4.dp,
                ) {
                    Image(
                        bitmap = previewBitmap,
                        contentDescription = "Captured receipt preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "JPEG \u00b7 ${ReceiptImageSpec.formatByteSize(captured.jpegBytes.size)}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CBColors.Action,
                    maxLines = 1,
                    softWrap = false,
                )
            } else {
                Surface(
                    modifier = Modifier.size(72.dp),
                    shape = CircleShape,
                    color = CBColors.Canvas,
                    border = BorderStroke(2.dp, CBColors.Action),
                    shadowElevation = 4.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CropFree,
                            contentDescription = null,
                            tint = CBColors.Action,
                            modifier = Modifier
                                .size(32.dp)
                                .alpha(pulse),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = "Reading receipt\u2026",
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                color = CBColors.Ink,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "Preparing receipt photo on your device",
                fontSize = 13.5.sp,
                color = CBColors.TextMuted,
            )
            Spacer(Modifier.height(22.dp))

            CreamCard(contentPadding = 16.dp) {
                ProcessingStageRow("Enhancing scan", done = step >= 1, active = step == 0)
                DashedDivider(verticalPadding = 11.dp)
                ProcessingStageRow("Reading lines & prices", done = step >= 2, active = step == 1)
                DashedDivider(verticalPadding = 11.dp)
                ProcessingStageRow("Verifying totals", done = step >= 3, active = step == 2)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Your receipt photo is processed on this device.",
                fontSize = 12.sp,
                color = CBColors.TextSubtle,
                textAlign = TextAlign.Center,
            )
        }

        BottomDock {
            SecondaryOutlineButton(
                text = "Enter Manually Instead",
                onClick = { state.startScannedReceiptDraft(preselectedGroupId, manualBlank = true) },
            )
        }
    }
}

@Composable
private fun ProcessingStageRow(label: String, done: Boolean, active: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (!done && !active) 0.55f else 1f),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            if (done) {
                Box(
                    modifier = Modifier
                        .size(23.dp)
                        .clip(CircleShape)
                        .background(CBColors.Action),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = CBColors.White, modifier = Modifier.size(14.dp))
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(23.dp)
                        .clip(CircleShape)
                        .background(if (active) CBColors.MintBanner else Color.Transparent)
                        .border(2.dp, if (active) CBColors.Action else CBColors.InputBorder, CircleShape),
                )
            }
            Text(label, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = CBColors.Ink)
        }
        Text(
            text = when {
                done -> "Done"
                active -> "In progress"
                else -> "Waiting"
            },
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (done) CBColors.Action else CBColors.TextSubtle,
            maxLines = 1,
            softWrap = false,
        )
    }
}
