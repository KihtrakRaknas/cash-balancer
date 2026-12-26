package com.cashbalancer.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
