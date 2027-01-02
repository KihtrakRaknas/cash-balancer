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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.scanner.CameraFeedState
import com.cashbalancer.app.scanner.ReceiptCameraPreviewSurface
import com.cashbalancer.app.scanner.ReceiptImageSpec
import com.cashbalancer.app.scanner.ReceiptScannerConfig
import com.cashbalancer.app.scanner.decodeJpegToImageBitmap
import com.cashbalancer.app.scanner.rememberReceiptCameraSession
import com.cashbalancer.app.scanner.rememberReceiptGalleryLauncher
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.ReceiptMonoFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ReceiptCaptureScreen(state: AppStateHolder, preselectedGroupId: String?) {
    val scope = rememberCoroutineScope()
    val hardwareCameraEnabled = ReceiptScannerConfig.enableHardwareCamera
    var useSampleMode by remember { mutableStateOf(!hardwareCameraEnabled) }
    var sampleFlashOn by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }

    val cameraSession = rememberReceiptCameraSession(
        enabled = hardwareCameraEnabled && !useSampleMode,
    )

    val launchGalleryPicker = rememberReceiptGalleryLauncher { pickedResult ->
        if (pickedResult == null) return@rememberReceiptGalleryLauncher
        pickedResult
            .onSuccess { captured ->
                state.onReceiptPhotoCaptured(captured, preselectedGroupId)
            }
            .onFailure { err ->
                state.showAlert(
                    "Could not import photo",
                    err.message ?: "Choose a JPEG, PNG, HEIC, or WebP receipt image.",
                )
            }
    }

    val sample = state.currentScannerSample()
    val subtotal = sample.items.sumOf { it.amountMinor }
    val total = subtotal + sample.taxMinor + sample.tipMinor

    val flashActive = if (useSampleMode) sampleFlashOn else cameraSession.flashEnabled
    val flashSupported = useSampleMode || cameraSession.hasFlash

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
            // Top bar with dead-centered mode/sample pill regardless of left/right button width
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

                if (useSampleMode) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (hardwareCameraEnabled) {
                            Surface(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { useSampleMode = false },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.16f),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.CameraAlt,
                                        contentDescription = "Switch to live camera",
                                        tint = CBColors.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                        Surface(
                            modifier = Modifier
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
                    }
                } else {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(CircleShape)
                            .clickable { useSampleMode = true },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    ) {
                        Text(
                            text = "Use sample",
                            color = Color(0xFFDDFCE9),
                            fontSize = 12.sp,
                            lineHeight = 13.sp,
                            maxLines = 1,
                            softWrap = false,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!useSampleMode && cameraSession.canSwitchCamera) {
                        Surface(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable { cameraSession.switchCamera() },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.14f),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Cameraswitch,
                                    contentDescription = "Switch camera",
                                    tint = CBColors.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .size(36.dp)
                            .alpha(if (flashSupported) 1f else 0.38f)
                            .clip(CircleShape)
                            .then(
                                if (flashSupported) {
                                    Modifier.clickable {
                                        if (useSampleMode) {
                                            sampleFlashOn = !sampleFlashOn
                                        } else {
                                            cameraSession.setFlash(!cameraSession.flashEnabled)
                                        }
                                    }
                                } else Modifier
                            ),
                        shape = CircleShape,
                        color = if (flashActive) CBColors.Gold.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.14f),
                        border = if (flashActive) BorderStroke(1.dp, CBColors.Gold) else null,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = "Flash",
                                tint = if (flashActive) CBColors.Gold else CBColors.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Viewfinder with live camera feed (or sample receipt fallback) & green edge-lock frame
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (useSampleMode) {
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
                } else {
                    val borderColor = if (cameraSession.state == CameraFeedState.LIVE) {
                        Color(0xFF47E28F)
                    } else {
                        Color.White.copy(alpha = 0.28f)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(390.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0A140E))
                            .border(2.2.dp, borderColor, RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        // Keep platform camera view mounted while STARTING or LIVE
                        if (cameraSession.state == CameraFeedState.STARTING || cameraSession.state == CameraFeedState.LIVE) {
                            ReceiptCameraPreviewSurface(
                                session = cameraSession,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        when (cameraSession.state) {
                            CameraFeedState.STARTING -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    CircularProgressIndicator(
                                        color = Color(0xFF47E28F),
                                        strokeWidth = 2.4.dp,
                                        modifier = Modifier.size(28.dp),
                                    )
                                    Text(
                                        text = "Starting camera\u2026",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFFD5ECE0),
                                    )
                                }
                            }
                            CameraFeedState.PERMISSION_DENIED -> {
                                CameraFallbackPrompt(
                                    title = "Camera access needed",
                                    subtitle = "Allow camera access in Settings, or choose a receipt from Photos.",
                                    actionLabel = "Try Again",
                                    onAction = { cameraSession.retry() },
                                    secondaryLabel = "Choose from Photos",
                                    onSecondary = launchGalleryPicker,
                                )
                            }
                            CameraFeedState.UNAVAILABLE -> {
                                CameraFallbackPrompt(
                                    title = "No camera found",
                                    subtitle = "Import a receipt image from Photos or use a sample receipt.",
                                    actionLabel = "Choose from Photos",
                                    onAction = launchGalleryPicker,
                                    secondaryLabel = "Use sample receipt",
                                    onSecondary = { useSampleMode = true },
                                )
                            }
                            CameraFeedState.LIVE -> Unit
                        }
                    }

                    val caption = when (cameraSession.state) {
                        CameraFeedState.LIVE -> cameraSession.activeCameraName?.let {
                            "Position receipt in frame \u00b7 $it"
                        } ?: "Position receipt in frame"
                        CameraFeedState.STARTING -> "Preparing camera\u2026"
                        CameraFeedState.PERMISSION_DENIED -> "Camera permission blocked"
                        CameraFeedState.UNAVAILABLE -> "Import from Photos below"
                    }
                    Text(
                        text = caption,
                        fontSize = 13.sp,
                        color = Color(0xFFD5ECE0),
                        maxLines = 1,
                    )
                }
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
                        .clickable { launchGalleryPicker() },
                    shape = RoundedCornerShape(13.dp),
                    color = Color.White.copy(alpha = 0.14f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            tint = CBColors.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Photos",
                            color = CBColors.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                val shutterReady = useSampleMode || (!isCapturing && cameraSession.state == CameraFeedState.LIVE)
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .alpha(if (shutterReady || cameraSession.state != CameraFeedState.STARTING) 1f else 0.55f)
                        .clip(CircleShape)
                        .border(4.dp, CBColors.White, CircleShape)
                        .clickable(enabled = !isCapturing) {
                            when {
                                useSampleMode -> {
                                    state.pendingCapturedReceiptImage = null
                                    state.navigateTo(Screen.ReceiptProcessing(preselectedGroupId), pushBackStack = false)
                                }
                                cameraSession.state == CameraFeedState.LIVE -> {
                                    isCapturing = true
                                    scope.launch {
                                        val result = cameraSession.capturePhoto()
                                        isCapturing = false
                                        result
                                            .onSuccess { captured ->
                                                state.onReceiptPhotoCaptured(captured, preselectedGroupId)
                                            }
                                            .onFailure { err ->
                                                state.showAlert(
                                                    "Could not take photo",
                                                    err.message ?: "Try again or import from Photos.",
                                                )
                                            }
                                    }
                                }
                                cameraSession.state == CameraFeedState.PERMISSION_DENIED -> {
                                    cameraSession.retry()
                                }
                                cameraSession.state == CameraFeedState.UNAVAILABLE -> {
                                    launchGalleryPicker()
                                }
                            }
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
                            state.pendingCapturedReceiptImage = null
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
private fun CameraFallbackPrompt(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit,
    secondaryLabel: String,
    onSecondary: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.CameraAlt,
            contentDescription = null,
            tint = Color(0xFF8BE8B5),
            modifier = Modifier.size(30.dp),
        )
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = CBColors.White,
            textAlign = TextAlign.Center,
        )
        Text(
            text = subtitle,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = Color(0xFFBBD3C5),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Surface(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onAction),
            shape = CircleShape,
            color = CBColors.Action,
        ) {
            Text(
                text = actionLabel,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = CBColors.White,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        Text(
            text = secondaryLabel,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF8BE8B5),
            modifier = Modifier
                .clickable(onClick = onSecondary)
                .padding(vertical = 4.dp),
        )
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
        delay(380)
        step = 1
        delay(440)
        step = 2
        delay(380)
        state.startScannedReceiptDraft(
            preselectedGroupId = preselectedGroupId,
            manualBlank = false,
            capturedImage = captured,
        )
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
        )
    }
}
