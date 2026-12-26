package com.cashbalancer.app

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.cashbalancer.app.model.FullBillMode
import com.cashbalancer.app.model.OnboardingStep
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.model.SplitTab
import com.cashbalancer.app.state.AppStateHolder
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class LiveScreenSnapshotTest {

    private val outputDir = File(
        "/Users/franklin/.gemini/antigravity/brain/109df615-be6e-416a-b5a1-8b8fd968f574/scratch/live_renders"
    )

    private fun renderScreenToPng(name: String, state: AppStateHolder) {
        outputDir.mkdirs()
        val scene = ImageComposeScene(
            width = 796,
            height = 1688,
            density = Density(2f),
        )
        try {
            scene.setContent {
                App(state = state)
            }
            // Step frames smoothly so coroutine animations (e.g. spring + checkmark stroke) complete cleanly
            val frameTimes = listOf(0L, 50_000_000L, 120_000_000L, 250_000_000L, 450_000_000L, 700_000_000L)
            var img = scene.render(nanoTime = frameTimes.first())
            for (t in frameTimes.drop(1)) {
                img = scene.render(nanoTime = t)
            }
            val encoded = img.encodeToData(EncodedImageFormat.PNG)
                ?: error("Failed to encode $name")
            val outFile = File(outputDir, "$name.png")
            outFile.writeBytes(encoded.bytes)
            assertTrue(outFile.exists() && outFile.length() > 1000L)
        } finally {
            scene.close()
        }
    }

    private fun signedInAliceState(): AppStateHolder {
        val state = AppStateHolder()
        state.requestOnboardingCode("+1", "(555) 123-4567")
        state.submitOnboardingCode("482190")
        return state
    }

    @Test
    fun renderAllKeyScreensForVisualInspection() {
        // 1. Welcome
        val sWelcome = AppStateHolder()
        renderScreenToPng("01_welcome", sWelcome)

        // 2. Verify Phone
        val sVerify = AppStateHolder()
        sVerify.requestOnboardingCode("+1", "(202) 555-0147")
        renderScreenToPng("02_verify_phone", sVerify)

        // 3. Registration (Set up your profile)
        val sReg = AppStateHolder()
        sReg.skipPhoneSetupOnWelcome()
        renderScreenToPng("03_registration", sReg)

        // 4. Dashboard (populated)
        val sDash = signedInAliceState()
        renderScreenToPng("04_dashboard_populated", sDash)

        // 5. Dashboard (empty 0-groups account)
        val sEmpty = AppStateHolder()
        sEmpty.skipPhoneSetupOnWelcome()
        sEmpty.completeRegistration("Taylor Swift", "taylorswift", hasPhoto = false, avatarColorIndex = 0)
        renderScreenToPng("05_dashboard_empty", sEmpty)

        // 6. Activity Feed (50/50 split)
        val sFeed = signedInAliceState()
        sFeed.navigateTo(Screen.ActivityFeed)
        renderScreenToPng("06_activity_feed", sFeed)

        // 7. Group Summary (Owed to you +$51.00)
        val sGroupOwed = signedInAliceState()
        val jimmyGroup = sGroupOwed.activeGroups().first { it.name.startsWith("Jimmy") }
        sGroupOwed.navigateTo(Screen.GroupSummary(jimmyGroup.groupId))
        renderScreenToPng("07_group_summary_owed", sGroupOwed)

        // 8. Group Summary (Liquid Glass + Add expanded into 3 pills)
        val sGroupMenu = signedInAliceState()
        sGroupMenu.navigateTo(Screen.GroupSummary(jimmyGroup.groupId))
        sGroupMenu.showAddMenuForGroupId = jimmyGroup.groupId
        renderScreenToPng("08_group_summary_liquid_glass", sGroupMenu)

        // 9a. Add Expense Sheet — Full Bill tab
        val sAddExpFull = signedInAliceState()
        sAddExpFull.navigateTo(Screen.GroupSummary(jimmyGroup.groupId))
        sAddExpFull.openAddExpenseSheet(jimmyGroup.groupId, SplitTab.FULL_BILL)
        renderScreenToPng("09a_add_expense_full_bill", sAddExpFull)

        // 9b. Add Expense Sheet — By Item tab
        val sAddExpItems = signedInAliceState()
        sAddExpItems.navigateTo(Screen.GroupSummary(jimmyGroup.groupId))
        sAddExpItems.openAddExpenseSheet(jimmyGroup.groupId, SplitTab.BY_ITEM)
        renderScreenToPng("09b_add_expense_by_item", sAddExpItems)

        // 9c. Settle Up Sheet
        val sSettleUp = signedInAliceState()
        val julieObligation = jimmyGroup.paymentObligations.first {
            jimmyGroup.participantById(it.fromParticipantId)?.firstName == "Julie"
        }
        sSettleUp.navigateTo(Screen.GroupSummary(jimmyGroup.groupId))
        sSettleUp.openSettleUpFromObligation(jimmyGroup.groupId, julieObligation)
        renderScreenToPng("09c_settle_up_sheet", sSettleUp)

        // 10. Group Settings (Lake weekend)
        val sGroupSettings = signedInAliceState()
        val lakeGroup = sGroupSettings.activeGroups().first { it.name == "Lake weekend" }
        sGroupSettings.navigateTo(Screen.GroupSettings(lakeGroup.groupId))
        renderScreenToPng("10_group_settings_lake", sGroupSettings)

        // 11. Group Members (with placeholder & invite link)
        val sMembers = signedInAliceState()
        val bistroGroup = sMembers.activeGroups().first { it.name == "Bistro Dinner" }
        sMembers.navigateTo(Screen.GroupMembers(bistroGroup.groupId))
        renderScreenToPng("11_group_members", sMembers)

        // 12. Receipt Capture Camera
        val sCam = signedInAliceState()
        sCam.navigateTo(Screen.ReceiptCapture(null))
        renderScreenToPng("12_receipt_capture", sCam)

        // 13. Receipt Extraction Review (Step 1 of 3 — NO Reconciled pill!)
        val sReview = signedInAliceState()
        sReview.startScannedReceiptDraft(null)
        renderScreenToPng("13_receipt_extraction_review", sReview)

        // 14. Receipt Choose Group (Step 2 of 3)
        val sChoose = signedInAliceState()
        sChoose.startScannedReceiptDraft(null)
        sChoose.navigateTo(Screen.ReceiptChooseGroup)
        renderScreenToPng("14_receipt_choose_group", sChoose)

        // 15. Receipt Assign Items (Step 3 of 3 — By Item)
        val sAssign = signedInAliceState()
        sAssign.startScannedReceiptDraft(bistroGroup.groupId)
        sAssign.toggleDraftItemAssignee(sAssign.receiptDraft!!.items.first().itemId, sAssign.currentUserId)
        sAssign.navigateTo(Screen.ReceiptAssign)
        renderScreenToPng("15_receipt_assign_by_item", sAssign)

        // 16. Receipt Full Bill Ratio (Step 3 of 3 — Ratio)
        val sRatio = signedInAliceState()
        sRatio.startScannedReceiptDraft(bistroGroup.groupId)
        sRatio.setDraftSplitTab(SplitTab.FULL_BILL)
        sRatio.setDraftFullBillMode(FullBillMode.RATIO)
        sRatio.navigateTo(Screen.ReceiptAssign)
        renderScreenToPng("16_receipt_full_bill_ratio", sRatio)

        // 17. Receipt Confirmation ("All set!")
        val sConfirm = signedInAliceState()
        sConfirm.startScannedReceiptDraft(bistroGroup.groupId)
        sConfirm.toggleDraftItemAssignee(sConfirm.receiptDraft!!.items.first().itemId, sConfirm.currentUserId)
        sConfirm.saveReceiptDraft()
        renderScreenToPng("17_receipt_confirmation", sConfirm)

        // 18a. Reopened Transaction Detail (Alice — already reviewed / waiting state)
        val sDetail = signedInAliceState()
        val bistroTx = sDetail.transactionsForGroup(bistroGroup.groupId).first()
        sDetail.navigateTo(Screen.TransactionDetail(bistroGroup.groupId, bistroTx.transactionId))
        renderScreenToPng("18_reopened_receipt_detail", sDetail)

        // 18b. Receipt Detail — Needs your review (Bob opening Bistro Dinner)
        val sDetailBob = AppStateHolder()
        sDetailBob.requestOnboardingCode("+1", "(555) 201-0008")
        sDetailBob.submitOnboardingCode("482190")
        val bistroAsBob = sDetailBob.activeGroups().first { it.name == "Bistro Dinner" }
        val bistroTxAsBob = sDetailBob.transactionsForGroup(bistroAsBob.groupId).first()
        sDetailBob.navigateTo(Screen.TransactionDetail(bistroAsBob.groupId, bistroTxAsBob.transactionId))
        renderScreenToPng("18b_receipt_detail_needs_review", sDetailBob)

        // 18c. Receipt Detail — Needs your review (Alice opening Taco Night)
        val sDetailTaco = signedInAliceState()
        val sammyGroup = sDetailTaco.activeGroups().first { it.name == "Sammy & Terry" }
        val tacoTx = sDetailTaco.transactionsForGroup(sammyGroup.groupId)
            .filterIsInstance<com.cashbalancer.app.model.Transaction.Expense>()
            .first { it.title == "Taco Night" }
        sDetailTaco.navigateTo(Screen.TransactionDetail(sammyGroup.groupId, tacoTx.transactionId))
        renderScreenToPng("18c_alice_taco_night_needs_review", sDetailTaco)

        val sSettings = signedInAliceState()
        sSettings.navigateTo(Screen.AppSettings)
        renderScreenToPng("19_app_settings", sSettings)
    }
}
