package com.cashbalancer.app.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.BottomDock
import com.cashbalancer.app.components.CreamCard
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.InfoBanner
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.SecondaryOutlineButton
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.ReceiptMonoFamily
import kotlinx.coroutines.delay

@Composable
fun ReceiptCaptureScreen(state: AppStateHolder, preselectedGroupId: String?) {
    var flashOn by remember { mutableStateOf(false) }
    val sample = state.currentScannerSample()
    val subtotal = sample.items.sumOf { it.amountMinor }
    val total = subtotal + sample.taxMinor + sample.tipMinor

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0C1B13), Color(0xFF12241A), Color(0xFF08120C))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar with dead-centered sample pill regardless of left/right button width
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .clip(CircleShape)
                        .clickable { state.popBack() },
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.15f),
                ) {
                    Text(
                        text = "Cancel",
                        color = CBColors.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }

                // Tapping cycles receipt sample in the viewfinder so different receipts can be tested cleanly
                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(CircleShape)
                        .clickable { state.cycleScannerSample() },
                    shape = CircleShape,
                    color = CBColors.Action.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, Color(0xFF8BE8B5).copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = "Sample: ${sample.merchantTitle}",
                            color = Color(0xFFDDFCE9),
                            fontSize = 12.sp,
                            lineHeight = 13.sp,
                            maxLines = 1,
                            softWrap = false,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Switch sample receipt",
                            tint = Color(0xFFDDFCE9),
                            modifier = Modifier.size(13.5.dp),
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { flashOn = !flashOn },
                    shape = CircleShape,
                    color = if (flashOn) CBColors.Gold.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.14f),
                    border = if (flashOn) BorderStroke(1.dp, CBColors.Gold) else null,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "Flash",
                            tint = if (flashOn) CBColors.Gold else CBColors.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Viewfinder with thermal receipt & green edge-lock frame
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(390.dp)
                        .border(2.2.dp, Color(0xFF47E28F), RoundedCornerShape(18.dp)),
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFFFAF7F0),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = sample.headerCode,
                            fontFamily = ReceiptMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF33302A),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                            sample.items.forEach { item ->
                                ThermalPreviewLine(
                                    label = item.rawOcrLine ?: item.title.uppercase(),
                                    price = item.rawOcrPrice ?: AllocationEngine.formatMinorPlainInput(item.amountMinor),
                                )
                            }
                            DashedDivider(color = Color(0xFFBEB7A9), verticalPadding = 5.dp)
                            ThermalPreviewLine(
                                label = "TAX",
                                price = AllocationEngine.formatMinorPlainInput(sample.taxMinor),
                            )
                            ThermalPreviewLine(
                                label = "TOTAL",
                                price = AllocationEngine.formatMinorPlainInput(total),
                                bold = true,
                            )
                        }
                        Text(
                            text = "THANK YOU!",
                            fontFamily = ReceiptMonoFamily,
                            fontSize = 11.5.sp,
                            color = Color(0xFF7B7569),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Text(
                    text = "Hold steady \u00b7 Edges locked",
                    fontSize = 13.sp,
                    color = Color(0xFFD5ECE0),
                )
            }

            // Bottom Shutter Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(13.dp))
                        .clickable {
                            state.navigateTo(Screen.ReceiptProcessing(preselectedGroupId), pushBackStack = false)
                        },
                    shape = RoundedCornerShape(13.dp),
                    color = Color.White.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = "Photos",
                        color = CBColors.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .border(4.dp, CBColors.White, CircleShape)
                        .clickable {
                            state.navigateTo(Screen.ReceiptProcessing(preselectedGroupId), pushBackStack = false)
                        }
                        .padding(6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(CBColors.White),
                    )
                }

                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(13.dp))
                        .clickable {
                            state.startScannedReceiptDraft(preselectedGroupId, manualBlank = true)
                        },
                    shape = RoundedCornerShape(13.dp),
                    color = Color.White.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = "Manual",
                        color = CBColors.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ThermalPreviewLine(label: String, price: String, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            fontFamily = ReceiptMonoFamily,
            fontSize = 13.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = Color(0xFF39362F),
        )
        Text(
            text = price,
            fontFamily = ReceiptMonoFamily,
            fontSize = 13.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = Color(0xFF39362F),
        )
    }
}

@Composable
fun ReceiptProcessingScreen(state: AppStateHolder, preselectedGroupId: String?) {
    var step by remember { mutableStateOf(0) }
    val pulse by rememberInfiniteTransition(label = "scanPulse").animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
        label = "pulseAlpha",
    )

    LaunchedEffect(Unit) {
        delay(380)
        step = 1
        delay(440)
        step = 2
        delay(380)
        state.startScannedReceiptDraft(preselectedGroupId, manualBlank = false)
    }

    MintScreenContainer {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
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
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Reading receipt\u2026",
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                color = CBColors.Ink,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "Scanning items & prices on your device",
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
                text = "Your receipt photo stays on this device.",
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
        )
    }
}
