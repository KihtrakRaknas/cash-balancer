package com.cashbalancer.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.screens.ActivityFeedScreen
import com.cashbalancer.app.screens.AddExpenseSheet
import com.cashbalancer.app.screens.AppSettingsScreen
import com.cashbalancer.app.screens.AssignItemSheet
import com.cashbalancer.app.screens.CreateGroupModal
import com.cashbalancer.app.screens.DashboardScreen
import com.cashbalancer.app.screens.EditGroupDetailsScreen
import com.cashbalancer.app.screens.EditParticipantsSheet
import com.cashbalancer.app.screens.EditProfileSheet
import com.cashbalancer.app.screens.EditReceiptItemSheet
import com.cashbalancer.app.screens.GroupActivityHistorySheet
import com.cashbalancer.app.screens.GroupMembersScreen
import com.cashbalancer.app.screens.GroupSettingsScreen
import com.cashbalancer.app.screens.GroupSummaryScreen
import com.cashbalancer.app.screens.InvitationLinkSheet
import com.cashbalancer.app.screens.LinkPhoneSheet
import com.cashbalancer.app.screens.OnboardingPrinterScreen
import com.cashbalancer.app.screens.ReceiptAssignScreen
import com.cashbalancer.app.screens.ReceiptCaptureScreen
import com.cashbalancer.app.screens.ReceiptChooseGroupScreen
import com.cashbalancer.app.screens.ReceiptConfirmationScreen
import com.cashbalancer.app.screens.ReceiptCreateGroupScreen
import com.cashbalancer.app.screens.ReceiptExtractionReviewScreen
import com.cashbalancer.app.screens.ReceiptPhotoPreviewSheet
import com.cashbalancer.app.screens.ReceiptProcessingScreen
import com.cashbalancer.app.screens.SettleUpSheet
import com.cashbalancer.app.screens.ShareReceiptSheet
import com.cashbalancer.app.screens.TransactionDetailScreen
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.CashBalancerTheme
import kotlinx.coroutines.delay

@Composable
fun App(
    state: AppStateHolder = remember { AppStateHolder() },
) {
    LaunchedEffect(state.toastMessage) {
        if (state.toastMessage != null) {
            delay(2300)
            state.clearToast()
        }
    }

    CashBalancerTheme {
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = state.currentScreen,
                contentKey = { screen ->
                    // Keep OnboardingPrinterScreen mounted as a single continuous receipt strip across steps
                    if (screen is Screen.Onboarding) "onboarding_printer" else screen
                },
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "screenTransition",
            ) { screen ->
                when (screen) {
                    is Screen.Onboarding -> OnboardingPrinterScreen(state, screen)
                    Screen.Dashboard -> DashboardScreen(state)
                    Screen.ActivityFeed -> ActivityFeedScreen(state)
                    is Screen.GroupSummary -> GroupSummaryScreen(state, screen.groupId)
                    is Screen.GroupSettings -> GroupSettingsScreen(state, screen.groupId)
                    is Screen.EditGroupDetails -> EditGroupDetailsScreen(state, screen.groupId)
                    is Screen.GroupMembers -> GroupMembersScreen(state, screen.groupId)
                    Screen.AppSettings -> AppSettingsScreen(state)
                    is Screen.ReceiptCapture -> ReceiptCaptureScreen(state, screen.preselectedGroupId)
                    is Screen.ReceiptProcessing -> ReceiptProcessingScreen(state, screen.preselectedGroupId)
                    Screen.ReceiptExtractionReview -> ReceiptExtractionReviewScreen(state)
                    Screen.ReceiptCreateGroup -> ReceiptCreateGroupScreen(state)
                    Screen.ReceiptChooseGroup -> ReceiptChooseGroupScreen(state)
                    Screen.ReceiptAssign -> ReceiptAssignScreen(state)
                    Screen.ReceiptConfirmation -> ReceiptConfirmationScreen(state)
                    is Screen.TransactionDetail -> TransactionDetailScreen(state, screen.groupId, screen.transactionId)
                }
            }

            // Global modal bottom sheets
            CreateGroupModal(state)
            AddExpenseSheet(state)
            SettleUpSheet(state)
            AssignItemSheet(state)
            ShareReceiptSheet(state)
            InvitationLinkSheet(state)
            EditReceiptItemSheet(state)
            EditParticipantsSheet(state)
            EditProfileSheet(state)
            LinkPhoneSheet(state)
            ReceiptPhotoPreviewSheet(state)
            GroupActivityHistorySheet(state)

            // Guardrail / conflict dialog
            state.alertMessage?.let { msg ->
                AlertDialog(
                    onDismissRequest = { state.alertMessage = null },
                    containerColor = CBColors.Canvas,
                    title = {
                        Text(state.alertTitle, fontWeight = FontWeight.ExtraBold, color = CBColors.Ink)
                    },
                    text = {
                        Text(msg, fontSize = 13.5.sp, lineHeight = 19.sp, color = CBColors.TextMuted)
                    },
                    confirmButton = {
                        TextButton(onClick = { state.alertMessage = null }) {
                            Text("OK", color = CBColors.Action, fontWeight = FontWeight.Bold)
                        }
                    },
                )
            }

            // Centered checkmark animation overlay shown after tapping Mark Reviewed
            ReviewSuccessOverlay(
                visible = state.reviewSuccessOverlayActive,
                onFinished = { state.finishReviewSuccessOverlay() },
            )

            // Auto-dismissing toast pill
            AnimatedVisibility(
                visible = state.toastMessage != null,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = CBColors.Ink,
                    shadowElevation = 6.dp,
                ) {
                    Text(
                        text = state.toastMessage.orEmpty(),
                        color = CBColors.OnAction,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewSuccessOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val circleScale = remember { Animatable(0.55f) }
    val checkProgress = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            circleScale.snapTo(0.55f)
            checkProgress.snapTo(0f)
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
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
            delay(850)
            onFinished()
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(180)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CBColors.Ink.copy(alpha = 0.22f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.animateEnterExit(
                    enter = scaleIn(initialScale = 0.88f, animationSpec = tween(180)),
                    exit = scaleOut(targetScale = 0.94f, animationSpec = tween(160)),
                ),
                shape = RoundedCornerShape(24.dp),
                color = CBColors.Canvas,
                border = BorderStroke(1.dp, CBColors.CardBorder),
                shadowElevation = 10.dp,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 36.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .scale(circleScale.value)
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(CBColors.Action),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.size(32.dp)) {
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
                                style = Stroke(
                                    width = 3.4.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }
                    }
                    Text(
                        text = "Reviewed!",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CBColors.Ink,
                    )
                }
            }
        }
    }
}
