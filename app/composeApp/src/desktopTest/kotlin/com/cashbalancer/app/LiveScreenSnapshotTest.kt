package com.cashbalancer.app

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.cashbalancer.app.model.FullBillMode
import com.cashbalancer.app.model.OnboardingStep
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.model.SplitTab
import com.cashbalancer.app.scanner.ReceiptScannerConfig
import com.cashbalancer.app.state.AppStateHolder
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class LiveScreenSnapshotTest {

    private val outputDir = File(
        System.getProperty("cashbalancer.snapshots.dir") ?: "build/live_renders"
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
            // Step frames smoothly past the 1150ms thermal feed + 165ms settle pulse so animations rest cleanly
            val frameTimes = listOf(
                0L,
                50_000_000L,
                150_000_000L,
                350_000_000L,
                650_000_000L,
                1_000_000_000L,
                1_250_000_000L,
                1_450_000_000L,
            )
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
        ReceiptScannerConfig.enableHardwareCamera = false
        // 1. Welcome (resting + mid-print emerging from slot)
        val sWelcome = AppStateHolder()
        renderScreenToPng("01_welcome", sWelcome)

        outputDir.mkdirs()
        val liveScene = ImageComposeScene(width = 796, height = 1688, density = Density(2f))
        try {
            val sLivePrint = AppStateHolder()
            liveScene.setContent { App(state = sLivePrint) }
            liveScene.render(nanoTime = 0L)
            liveScene.render(nanoTime = 30_000_000L)
            val midWelcome = liveScene.render(nanoTime = 170_000_000L) // ~140ms into 580ms thermal feed
            File(outputDir, "01b_welcome_mid_print.png")
                .writeBytes(midWelcome.encodeToData(EncodedImageFormat.PNG)!!.bytes)

            // Finish printing Welcome, then trigger Send verification code and capture mid-feed!
            liveScene.render(nanoTime = 1_350_000_000L)
            sLivePrint.requestOnboardingCode("+1", "(555) 123-4567")
            liveScene.render(nanoTime = 1_370_000_000L) // Frame 0 of step change (effectiveFeedFraction == 1f)
            liveScene.render(nanoTime = 1_390_000_000L) // Animation latches start
            val midFeed = liveScene.render(nanoTime = 1_960_000_000L) // ~570ms into 1150ms stepped thermal print feed
            File(outputDir, "02b_verify_mid_feed.png")
                .writeBytes(midFeed.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        } finally {
            liveScene.close()
        }

        // Render Back rip-off frame reusing the shared ReceiptPrinterController with printer slot kept anchored
        val backRipScene = ImageComposeScene(width = 796, height = 1688, density = Density(2f))
        try {
            val sBackRipDemo = AppStateHolder()
            sBackRipDemo.skipPhoneSetupOnWelcome()
            val triggerBackRip = androidx.compose.runtime.mutableStateOf(false)
            backRipScene.setContent {
                val ctrl = com.cashbalancer.app.components.rememberReceiptPrinterController()
                androidx.compose.runtime.LaunchedEffect(triggerBackRip.value) {
                    if (triggerBackRip.value) ctrl.ripOffAndComplete(exitSlot = false) {}
                }
                com.cashbalancer.app.theme.CashBalancerTheme {
                    com.cashbalancer.app.screens.OnboardingPrinterScreen(
                        state = sBackRipDemo,
                        onboarding = sBackRipDemo.currentScreen as com.cashbalancer.app.model.Screen.Onboarding,
                        printerOverride = ctrl,
                    )
                }
            }
            backRipScene.render(nanoTime = 0L)
            backRipScene.render(nanoTime = 30_000_000L)
            backRipScene.render(nanoTime = 60_000_000L)
            backRipScene.render(nanoTime = 1_350_000_000L)
            backRipScene.render(nanoTime = 1_360_000_000L)
            triggerBackRip.value = true
            backRipScene.render(nanoTime = 1_370_000_000L)
            backRipScene.render(nanoTime = 1_390_000_000L)
            backRipScene.render(nanoTime = 1_410_000_000L)
            backRipScene.render(nanoTime = 1_520_000_000L)
            val backRip = backRipScene.render(nanoTime = 1_750_000_000L) // Detached above anchored slot
            File(outputDir, "02c_back_rip_slot_stays.png")
                .writeBytes(backRip.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        } finally {
            backRipScene.close()
        }

        // Render explicit receipt rip-off sequence frames from the shared ReceiptPrinterController
        val ripScene = ImageComposeScene(width = 796, height = 1688, density = Density(2f))
        try {
            val sRipDemo = AppStateHolder()
            sRipDemo.skipPhoneSetupOnWelcome()
            val triggerRip = androidx.compose.runtime.mutableStateOf(false)
            ripScene.setContent {
                val ctrl = com.cashbalancer.app.components.rememberReceiptPrinterController()
                androidx.compose.runtime.LaunchedEffect(triggerRip.value) {
                    if (triggerRip.value) ctrl.ripOffAndComplete {}
                }
                com.cashbalancer.app.theme.CashBalancerTheme {
                    com.cashbalancer.app.screens.OnboardingPrinterScreen(
                        state = sRipDemo,
                        onboarding = sRipDemo.currentScreen as com.cashbalancer.app.model.Screen.Onboarding,
                        printerOverride = ctrl,
                    )
                }
            }
            ripScene.render(nanoTime = 0L)
            ripScene.render(nanoTime = 30_000_000L)
            ripScene.render(nanoTime = 60_000_000L)
            ripScene.render(nanoTime = 1_350_000_000L)
            ripScene.render(nanoTime = 1_360_000_000L)
            triggerRip.value = true
            ripScene.render(nanoTime = 1_370_000_000L) // LaunchedEffect starts ripOffAndComplete
            ripScene.render(nanoTime = 1_390_000_000L)
            ripScene.render(nanoTime = 1_410_000_000L)
            ripScene.render(nanoTime = 1_520_000_000L)
            val ripDetach = ripScene.render(nanoTime = 1_750_000_000L) // Beat 2: serrated bottom detached above slot
            File(outputDir, "03b_rip_detach.png")
                .writeBytes(ripDetach.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            Thread.sleep(130) // Allow 110ms Beat-2 pause coroutine delay to resume
            ripScene.render(nanoTime = 1_780_000_000L)
            ripScene.render(nanoTime = 1_800_000_000L)
            val ripFlight = ripScene.render(nanoTime = 2_120_000_000L) // Beat 3: slow-to-faster diagonal tear-away
            File(outputDir, "03c_rip_flight.png")
                .writeBytes(ripFlight.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        } finally {
            ripScene.close()
        }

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

        // 18e. Receipt Detail opened from GroupSummary (must NOT duplicate group name breadcrumb)
        val sDetailFromGroup = signedInAliceState()
        sDetailFromGroup.navigateTo(Screen.GroupSummary(bistroGroup.groupId))
        sDetailFromGroup.navigateTo(Screen.TransactionDetail(bistroGroup.groupId, bistroTx.transactionId))
        renderScreenToPng("18e_receipt_detail_from_group", sDetailFromGroup)

        // 18b. Receipt Detail — Needs your review (Bob opening Bistro Dinner)
        val sDetailBob = AppStateHolder()
        sDetailBob.requestOnboardingCode("+1", "(555) 201-0008")
        sDetailBob.submitOnboardingCode("482190")
        val bistroAsBob = sDetailBob.activeGroups().first { it.name == "Bistro Dinner" }
        val bistroTxAsBob = sDetailBob.transactionsForGroup(bistroAsBob.groupId).first()
        sDetailBob.navigateTo(Screen.TransactionDetail(bistroAsBob.groupId, bistroTxAsBob.transactionId))
        renderScreenToPng("18b_receipt_detail_needs_review", sDetailBob)

        // 18c. Receipt Detail — Needs your review (Alice opening Taco Night, created by Sammy)
        val sDetailTaco = signedInAliceState()
        val sammyGroup = sDetailTaco.activeGroups().first { it.name == "Sammy & Terry" }
        val tacoTx = sDetailTaco.transactionsForGroup(sammyGroup.groupId)
            .filterIsInstance<com.cashbalancer.app.model.Transaction.Expense>()
            .first { it.title == "Taco Night" }
        sDetailTaco.navigateTo(Screen.TransactionDetail(sammyGroup.groupId, tacoTx.transactionId))
        renderScreenToPng("18c_alice_taco_night_needs_review", sDetailTaco)

        // 18d. Assign Item Sheet opened by non-creator (Alice assigning Shared Nachos on Sammy's Taco Night)
        val sAssignSheet = signedInAliceState()
        sAssignSheet.navigateTo(Screen.TransactionDetail(sammyGroup.groupId, tacoTx.transactionId))
        val nachosItem = tacoTx.items.first { it.title == "Shared Nachos" }
        sAssignSheet.assignItemContext = Triple(sammyGroup.groupId, tacoTx.transactionId, nachosItem.itemId)
        renderScreenToPng("18d_non_creator_assign_item_sheet", sAssignSheet)

        val sSettings = signedInAliceState()
        sSettings.navigateTo(Screen.AppSettings)
        renderScreenToPng("19_app_settings", sSettings)

        // 20. Create Group Modal (showcases FIELD-style shared CurrencyPicker + GroupArtworkPickerRow)
        val sCreateGroup = signedInAliceState()
        sCreateGroup.showCreateGroupModal = true
        renderScreenToPng("20_create_group_modal", sCreateGroup)

        // 21. Edit Group Details (showcases CenteredNavBar + GroupArtworkPickerRow)
        val sEditGroup = signedInAliceState()
        sEditGroup.navigateTo(Screen.GroupSettings(lakeGroup.groupId))
        sEditGroup.navigateTo(Screen.EditGroupDetails(lakeGroup.groupId))
        renderScreenToPng("21_edit_group_details", sEditGroup)

        // 22. Link Phone Sheet (plain-English phone field without E.164 jargon)
        val sLinkPhone = signedInAliceState()
        sLinkPhone.navigateTo(Screen.AppSettings)
        sLinkPhone.showLinkPhoneSheet = true
        renderScreenToPng("22_link_phone_sheet", sLinkPhone)

        // 23. Receipt Photo Preview Sheet (renders real thermal line items & totals)
        val sPhotoPreview = signedInAliceState()
        sPhotoPreview.navigateTo(Screen.TransactionDetail(bistroGroup.groupId, bistroTx.transactionId))
        sPhotoPreview.showReceiptImagePreviewForTitle = "Bistro Dinner"
        renderScreenToPng("23_receipt_photo_preview", sPhotoPreview)

        // 24. Receipt Processing Screen
        val sProc = signedInAliceState()
        sProc.navigateTo(Screen.ReceiptProcessing(null))
        renderScreenToPng("24_receipt_processing", sProc)

        // 25. Receipt Create Group Screen (Step 2a)
        val sCreateReceiptGroup = signedInAliceState()
        sCreateReceiptGroup.startScannedReceiptDraft(null)
        sCreateReceiptGroup.navigateTo(Screen.ReceiptCreateGroup)
        renderScreenToPng("25_receipt_create_group", sCreateReceiptGroup)

        // 26. Edit Participants Sheet (Step 2c)
        val sEditParticipants = signedInAliceState()
        sEditParticipants.startScannedReceiptDraft(jimmyGroup.groupId)
        sEditParticipants.navigateTo(Screen.ReceiptChooseGroup)
        sEditParticipants.showEditParticipantsSheet = true
        renderScreenToPng("26_edit_participants_sheet", sEditParticipants)

        // 27. Receipt Assign — Full Bill Even & Amount
        val sFullEven = signedInAliceState()
        sFullEven.startScannedReceiptDraft(bistroGroup.groupId)
        sFullEven.setDraftSplitTab(SplitTab.FULL_BILL)
        sFullEven.setDraftFullBillMode(FullBillMode.EVEN)
        sFullEven.navigateTo(Screen.ReceiptAssign)
        renderScreenToPng("27a_receipt_full_bill_even", sFullEven)

        val sFullAmt = signedInAliceState()
        sFullAmt.startScannedReceiptDraft(bistroGroup.groupId)
        sFullAmt.setDraftSplitTab(SplitTab.FULL_BILL)
        sFullAmt.setDraftFullBillMode(FullBillMode.AMOUNT)
        sFullAmt.navigateTo(Screen.ReceiptAssign)
        renderScreenToPng("27b_receipt_full_bill_amount", sFullAmt)

        // 28. Group Summary — You Owe (-$27.00 Sammy & Terry)
        val sGroupYouOwe = signedInAliceState()
        sGroupYouOwe.navigateTo(Screen.GroupSummary(sammyGroup.groupId))
        renderScreenToPng("28_group_summary_you_owe", sGroupYouOwe)

        // 29. Transaction Detail — Simple Expense ("Concert ticket") & Settlement ("Albert paid Alice")
        val sSimpleTx = signedInAliceState()
        val concertTx = sSimpleTx.transactionsForGroup(jimmyGroup.groupId).first {
            it is com.cashbalancer.app.model.Transaction.Expense && it.title == "Concert ticket"
        }
        sSimpleTx.navigateTo(Screen.TransactionDetail(jimmyGroup.groupId, concertTx.transactionId))
        renderScreenToPng("29a_simple_expense_detail", sSimpleTx)

        val sSettlementTx = signedInAliceState()
        val settleTx = sSettlementTx.transactionsForGroup(lakeGroup.groupId)
            .filterIsInstance<com.cashbalancer.app.model.Transaction.Settlement>()
            .first()
        sSettlementTx.navigateTo(Screen.TransactionDetail(lakeGroup.groupId, settleTx.transactionId))
        renderScreenToPng("29b_settlement_detail", sSettlementTx)

        // 30. Share Receipt Sheet
        val sShare = signedInAliceState()
        sShare.navigateTo(Screen.TransactionDetail(bistroGroup.groupId, bistroTx.transactionId))
        sShare.showShareSheetContext = bistroGroup.groupId to bistroTx.transactionId
        renderScreenToPng("30_share_receipt_sheet", sShare)

        // 31. Invitation Link Sheet
        val sInviteSheet = signedInAliceState()
        sInviteSheet.navigateTo(Screen.GroupMembers(bistroGroup.groupId))
        val jordan = bistroGroup.activeMembers.first { it.placeholder }
        sInviteSheet.openPlaceholderInviteLink(bistroGroup.groupId, jordan.participantId)
        renderScreenToPng("31_invitation_link_sheet", sInviteSheet)

        // 32. Edit Receipt Item Sheet (with 3x qty unroll)
        val sEditItem = signedInAliceState()
        sEditItem.startScannedReceiptDraft(null)
        sEditItem.editingDraftItem = sEditItem.receiptDraft!!.items.last()
        renderScreenToPng("32_edit_receipt_item_sheet", sEditItem)

        // 33. Edit Profile Sheet
        val sEditProf = signedInAliceState()
        sEditProf.navigateTo(Screen.AppSettings)
        sEditProf.showEditProfileSheet = true
        renderScreenToPng("33_edit_profile_sheet", sEditProf)

        // 34. Group Activity History Sheet
        val sHist = signedInAliceState()
        sHist.navigateTo(Screen.GroupSummary(jimmyGroup.groupId))
        sHist.showGroupActivitySheetForId = jimmyGroup.groupId
        renderScreenToPng("34_group_activity_history_sheet", sHist)

        // 35. Edit Simple Expense Sheet (AddExpenseSheet in edit mode preserving ItemizationMode.NONE)
        val sEditSimple = signedInAliceState()
        sEditSimple.navigateTo(Screen.TransactionDetail(jimmyGroup.groupId, concertTx.transactionId))
        sEditSimple.openEditSimpleExpenseSheet(jimmyGroup.groupId, concertTx as com.cashbalancer.app.model.Transaction.Expense)
        renderScreenToPng("35_edit_simple_expense_sheet", sEditSimple)

        // 36. Edit Settlement Sheet (SettleUpSheet in edit mode)
        val sEditSettle = signedInAliceState()
        sEditSettle.navigateTo(Screen.TransactionDetail(lakeGroup.groupId, settleTx.transactionId))
        sEditSettle.openEditSettlementSheet(lakeGroup.groupId, settleTx)
        renderScreenToPng("36_edit_settlement_sheet", sEditSettle)

        // 37. Edit Saved Itemized Receipt (editable title, participants bar, + Add item, Tax/Tip Edit)
        val sEditSavedReceipt = signedInAliceState()
        sEditSavedReceipt.openExpenseInReceiptEditor(
            bistroGroup.groupId,
            bistroTx as com.cashbalancer.app.model.Transaction.Expense,
        )
        renderScreenToPng("37_edit_saved_receipt_screen", sEditSavedReceipt)

        // 38. Real Camera / Gallery JPEG Normalization + Photo Preview Snapshots
        verifyDesktopImageNormalizerAndPhotoSnapshots()
    }

    private fun verifyDesktopImageNormalizerAndPhotoSnapshots() {
        // 1. Large noisy 2400x3200 image compresses cleanly under 500,000 bytes with valid SOI/EOI
        val noisyImg = java.awt.image.BufferedImage(2400, 3200, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        val g = noisyImg.createGraphics()
        try {
            g.color = java.awt.Color(0xFD, 0xFB, 0xF6)
            g.fillRect(0, 0, 2400, 3200)
            g.color = java.awt.Color(0x06, 0x1D, 0x13)
            g.font = java.awt.Font("Monospaced", java.awt.Font.BOLD, 64)
            g.drawString("TRADER JOE'S #142", 320, 360)
            g.font = java.awt.Font("Monospaced", java.awt.Font.PLAIN, 48)
            for (row in 0 until 24) {
                g.drawString("ORGANIC ITEM ${row + 1}           12.49", 240, 520 + row * 95)
            }
            g.font = java.awt.Font("Monospaced", java.awt.Font.BOLD, 58)
            g.drawString("TOTAL                  299.76", 240, 2940)
        } finally {
            g.dispose()
        }
        val rawPngOut = java.io.ByteArrayOutputStream()
        javax.imageio.ImageIO.write(noisyImg, "png", rawPngOut)
        val normalized = com.cashbalancer.app.scanner.DesktopReceiptImageNormalizer.normalize(
            rawBytes = rawPngOut.toByteArray(),
            source = com.cashbalancer.app.scanner.ReceiptImageSource.GALLERY,
        ).getOrThrow()
        assertTrue(normalized.jpegBytes.size <= com.cashbalancer.app.scanner.ReceiptImageSpec.MAX_RECEIPT_JPEG_BYTES)
        val normDims = com.cashbalancer.app.scanner.ReceiptImageSpec.validateBackendJpeg(normalized.jpegBytes).getOrThrow()
        assertTrue(normDims.widthPx in 1..1600 && normDims.heightPx in 1..1600)
        assertTrue(normDims.heightPx > normDims.widthPx) // Portrait aspect preserved

        // 2. Sideways 800x400 JPEG with EXIF Orientation = 6 (90 CW) rotates pixels upright to 400x800 and strips EXIF
        val sideways = java.awt.image.BufferedImage(800, 400, java.awt.image.BufferedImage.TYPE_INT_RGB)
        val rawSidewaysJpeg = java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(sideways, "jpg", it) }.toByteArray()
        val exifOrientation6App1 = byteArrayOf(
            0xFF.toByte(), 0xE1.toByte(), 0x00, 0x1E,
            'E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0x00, 0x00,
            'I'.code.toByte(), 'I'.code.toByte(), 0x2A, 0x00,
            0x08, 0x00, 0x00, 0x00,
            0x01, 0x00,
            0x12, 0x01, 0x03, 0x00, 0x01, 0x00, 0x00, 0x00, 0x06, 0x00, 0x00, 0x00,
        )
        val jpegWithExif6 = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) +
            exifOrientation6App1 +
            rawSidewaysJpeg.copyOfRange(2, rawSidewaysJpeg.size)
        val rotated = com.cashbalancer.app.scanner.DesktopReceiptImageNormalizer.normalize(
            rawBytes = jpegWithExif6,
            source = com.cashbalancer.app.scanner.ReceiptImageSource.CAMERA,
        ).getOrThrow()
        assertTrue(rotated.widthPx == 400 && rotated.heightPx == 800)
        assertTrue(com.cashbalancer.app.scanner.ReceiptImageSpec.readJpegExifOrientation(rotated.jpegBytes) == 1)

        // 3. Render Step 1 (ReceiptExtractionReview) and ReceiptPhotoPreviewSheet with actual captured JPEG
        val sRealScan = signedInAliceState()
        sRealScan.onReceiptPhotoCaptured(normalized, null)
        renderScreenToPng("24b_receipt_processing_with_photo", sRealScan)

        sRealScan.startScannedReceiptDraft(
            preselectedGroupId = null,
            manualBlank = false,
            capturedImage = normalized,
        )
        renderScreenToPng("13b_receipt_extraction_with_photo", sRealScan)

        sRealScan.showReceiptImagePreviewForTitle = "Receipt"
        renderScreenToPng("23b_receipt_real_photo_preview", sRealScan)

        // 4. Render Step 1 with simulated Tier 2 extraction + inline zoomed crop strip + missing-item banner
        val tier2PreviewRes = com.cashbalancer.app.scanner.ReceiptFallbackPipeline.runRawTextPipeline(
            """
            TRADER JOE'S
            ORGANIC ITEM 1   12.49
            ORGANIC ITEM 2   12.49
            SUBTOTAL   24.98
            TOTAL   29.98
            """.trimIndent(),
            lowConfidenceLines = setOf(2),
        )
        val sTier2 = signedInAliceState()
        sTier2.startScannedReceiptDraft(
            preselectedGroupId = null,
            manualBlank = false,
            capturedImage = normalized,
            pipelineResult = tier2PreviewRes,
        )
        renderScreenToPng("13c_receipt_tier2_crop_and_gap", sTier2)
    }
}
