package com.cashbalancer.app

import com.cashbalancer.app.data.MockCashBalancerApi
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.Adjustments
import com.cashbalancer.app.model.ExpenseItem
import com.cashbalancer.app.model.ItemizationMode
import com.cashbalancer.app.model.Participant
import com.cashbalancer.app.model.Split
import com.cashbalancer.app.model.Transaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AllocationEngineTest {

    @Test
    fun workedExampleMatchesAllocationSpecExactly() {
        val participants = listOf("alice", "bob", "carol")
        val unassignedItems = listOf(
            ExpenseItem("i1", "Entree", 3000L, ratios = mapOf("alice" to 1L)),
            ExpenseItem("i2", "Shared Platter", 6000L, ratios = emptyMap()),
        )

        // Row 1: Nobody has reviewed -> 50 / 20 / 20
        val s1 = AllocationEngine.calculateExpenseAllocation(
            totalMinor = 9000L,
            participantIds = participants,
            itemizationMode = ItemizationMode.ALLOCATED,
            split = null,
            items = unassignedItems,
            adjustments = Adjustments(),
            reviewedBy = emptySet(),
        )
        assertEquals(5000L, s1.totalShareMinor["alice"])
        assertEquals(2000L, s1.totalShareMinor["bob"])
        assertEquals(2000L, s1.totalShareMinor["carol"])

        // Row 2: Alice reviewed -> 30 / 30 / 30
        val s2 = AllocationEngine.calculateExpenseAllocation(
            totalMinor = 9000L,
            participantIds = participants,
            itemizationMode = ItemizationMode.ALLOCATED,
            split = null,
            items = unassignedItems,
            adjustments = Adjustments(),
            reviewedBy = setOf("alice"),
        )
        assertEquals(3000L, s2.totalShareMinor["alice"])
        assertEquals(3000L, s2.totalShareMinor["bob"])
        assertEquals(3000L, s2.totalShareMinor["carol"])

        // Row 3: Alice & Bob reviewed -> 30 / 0 / 60
        val s3 = AllocationEngine.calculateExpenseAllocation(
            totalMinor = 9000L,
            participantIds = participants,
            itemizationMode = ItemizationMode.ALLOCATED,
            split = null,
            items = unassignedItems,
            adjustments = Adjustments(),
            reviewedBy = setOf("alice", "bob"),
        )
        assertEquals(3000L, s3.totalShareMinor["alice"])
        assertEquals(0L, s3.totalShareMinor["bob"])
        assertEquals(6000L, s3.totalShareMinor["carol"])

        // Row 4: All reviewed, item still unassigned -> falls back to all participants: 50 / 20 / 20
        val s4 = AllocationEngine.calculateExpenseAllocation(
            totalMinor = 9000L,
            participantIds = participants,
            itemizationMode = ItemizationMode.ALLOCATED,
            split = null,
            items = unassignedItems,
            adjustments = Adjustments(),
            reviewedBy = setOf("alice", "bob", "carol"),
        )
        assertEquals(5000L, s4.totalShareMinor["alice"])
        assertEquals(2000L, s4.totalShareMinor["bob"])
        assertEquals(2000L, s4.totalShareMinor["carol"])

        // Row 5: Bob & Carol claim $60 item + $9 shared tax -> $33 / $33 / $33 = $99.00
        val claimedItems = listOf(
            ExpenseItem("i1", "Entree", 3000L, ratios = mapOf("alice" to 1L)),
            ExpenseItem("i2", "Shared Platter", 6000L, ratios = mapOf("bob" to 1L, "carol" to 1L)),
        )
        val s5 = AllocationEngine.calculateExpenseAllocation(
            totalMinor = 9900L,
            participantIds = participants,
            itemizationMode = ItemizationMode.ALLOCATED,
            split = null,
            items = claimedItems,
            adjustments = Adjustments(taxMinor = 900L),
            reviewedBy = setOf("alice", "bob", "carol"),
        )
        assertEquals(3300L, s5.totalShareMinor["alice"])
        assertEquals(3300L, s5.totalShareMinor["bob"])
        assertEquals(3300L, s5.totalShareMinor["carol"])
        assertEquals(9900L, s5.totalShareMinor.values.sum())
    }

    @Test
    fun oddCentRotationDistributesFairlyAcrossGroupTransactionsAndPreservesExisting() {
        val api = MockCashBalancerApi()
        val ch = api.startPhoneVerification("+15551234567").getOrThrow()
        api.confirmPhoneVerification(ch.verificationId, "123456").getOrThrow()

        val contacts = api.directoryContactsForPicker().take(2)
        val group = api.createGroup(
            name = "Rotation Trio",
            currency = "USD",
            initialPlaceholdersOrContacts = contacts,
        ).getOrThrow()

        val ids = group.activeMemberIds
        assertEquals(3, ids.size)

        // 3 identical $10.00 equal splits in the same group
        val tx1 = api.createExpense(
            groupId = group.groupId,
            title = "Coffee 1",
            totalMinor = 1000L,
            payers = mapOf(ids[0] to 1000L),
            participantIds = ids,
            itemizationMode = ItemizationMode.NONE,
            split = Split.Ratios(ids.associateWith { 1L }),
        ).getOrThrow()

        val tx2 = api.createExpense(
            groupId = group.groupId,
            title = "Coffee 2",
            totalMinor = 1000L,
            payers = mapOf(ids[0] to 1000L),
            participantIds = ids,
            itemizationMode = ItemizationMode.NONE,
            split = Split.Ratios(ids.associateWith { 1L }),
        ).getOrThrow()

        val tx3 = api.createExpense(
            groupId = group.groupId,
            title = "Coffee 3",
            totalMinor = 1000L,
            payers = mapOf(ids[0] to 1000L),
            participantIds = ids,
            itemizationMode = ItemizationMode.NONE,
            split = Split.Ratios(ids.associateWith { 1L }),
        ).getOrThrow()

        val winner1 = tx1.shares.first { it.amountMinor == 334L }.participantId
        val winner2 = tx2.shares.first { it.amountMinor == 334L }.participantId
        val winner3 = tx3.shares.first { it.amountMinor == 334L }.participantId

        // Each participant received the extra cent once across the 3 bills (H34, H46)
        assertEquals(3, setOf(winner1, winner2, winner3).size)

        // Editing title on tx1 preserves the exact same 334-cent recipient (H47)
        val updatedTx1 = api.updateExpense(
            groupId = group.groupId,
            transactionId = tx1.transactionId,
            ifMatchEtag = tx1.etag,
            title = "Coffee 1 Renamed",
            totalMinor = tx1.totalMinor,
            originalCurrency = null,
            originalTotalMinor = null,
            payers = tx1.payers,
            participantIds = tx1.participantIds,
            itemizationMode = tx1.itemizationMode,
            split = tx1.split,
            items = tx1.items,
            adjustments = tx1.adjustments,
            hasReceiptImage = false,
        ).getOrThrow()
        assertEquals(winner1, updatedTx1.shares.first { it.amountMinor == 334L }.participantId)
    }

    @Test
    fun simplifyPaymentsOffKeepsPairwiseChainsWhileOnReducesToSingleTransfer() {
        val members = listOf("alex", "sam", "jo")
        val txs = listOf<Transaction>(
            // Sam paid $20 for Alex -> Alex owes Sam $20
            Transaction.Expense(
                transactionId = "t1",
                groupId = "g1",
                totalMinor = 2000L,
                occurredAt = "Today",
                title = "Lunch",
                payers = mapOf("sam" to 2000L),
                participantIds = listOf("alex"),
                itemizationMode = ItemizationMode.NONE,
                split = Split.Ratios(mapOf("alex" to 1L)),
                shares = AllocationEngine.calculateExpenseShares(
                    2000L, listOf("alex"), ItemizationMode.NONE, Split.Ratios(mapOf("alex" to 1L)), emptyList(), Adjustments(), emptySet()
                ),
            ),
            // Jo paid $20 for Sam -> Sam owes Jo $20
            Transaction.Expense(
                transactionId = "t2",
                groupId = "g1",
                totalMinor = 2000L,
                occurredAt = "Today",
                title = "Tickets",
                payers = mapOf("jo" to 2000L),
                participantIds = listOf("sam"),
                itemizationMode = ItemizationMode.NONE,
                split = Split.Ratios(mapOf("sam" to 1L)),
                shares = AllocationEngine.calculateExpenseShares(
                    2000L, listOf("sam"), ItemizationMode.NONE, Split.Ratios(mapOf("sam" to 1L)), emptyList(), Adjustments(), emptySet()
                ),
            ),
        )

        val pairwise = AllocationEngine.calculatePaymentObligations(members, txs, simplifyPayments = false)
        assertEquals(2, pairwise.size)

        val simplified = AllocationEngine.calculatePaymentObligations(members, txs, simplifyPayments = true)
        assertEquals(1, simplified.size)
        assertEquals("alex", simplified.first().fromParticipantId)
        assertEquals("jo", simplified.first().toParticipantId)
        assertEquals(2000L, simplified.first().amountMinor)
    }

    @Test
    fun archiveAutoUnarchivesOnNonzeroBalanceAndReviewRulesFollowOpenApi() {
        val api = MockCashBalancerApi()
        val ch = api.startPhoneVerification("+15551234567").getOrThrow()
        api.confirmPhoneVerification(ch.verificationId, "123456").getOrThrow()
        val uid = api.currentUserId!!

        // Lake weekend starts at $0.00 balance -> can archive
        val lake = api.listGroups(archived = false).first { it.name == "Lake weekend" }
        assertEquals(0L, lake.myBalanceMinor)
        api.setGroupArchived(lake.groupId, archived = true).getOrThrow()
        assertTrue(api.listGroups(archived = true).any { it.groupId == lake.groupId })

        // Adding a nonzero expense automatically unarchives the group (H19, H50)
        val otherMember = lake.activeMembers.first { it.participantId != uid }
        val exp = api.createExpense(
            groupId = lake.groupId,
            title = "Firewood",
            totalMinor = 3000L,
            payers = mapOf(uid to 3000L),
            participantIds = listOf(uid, otherMember.participantId),
            itemizationMode = ItemizationMode.ALLOCATED,
            items = listOf(
                ExpenseItem("fw-1", "Firewood bundle", 3000L, ratios = emptyMap())
            ),
        ).getOrThrow()
        assertFalse(api.getGroup(lake.groupId)!!.archived)

        // Newly created allocated expenses start unreviewed; creator and otherMember both mark reviewed explicitly.
        assertTrue(exp.reviewedBy.isEmpty())
        val creatorReviewed = api.markReviewed(lake.groupId, exp.transactionId, exp.etag, reviewerId = uid).getOrThrow()
        val reviewed = api.markReviewed(lake.groupId, exp.transactionId, creatorReviewed.etag, reviewerId = otherMember.participantId).getOrThrow()
        assertEquals(2, reviewed.reviewedBy.size)

        // Assignment-only edit preserves reviews
        val claimed = api.updateExpense(
            groupId = lake.groupId,
            transactionId = reviewed.transactionId,
            ifMatchEtag = reviewed.etag,
            title = reviewed.title,
            totalMinor = reviewed.totalMinor,
            originalCurrency = null,
            originalTotalMinor = null,
            payers = reviewed.payers,
            participantIds = reviewed.participantIds,
            itemizationMode = reviewed.itemizationMode,
            split = null,
            items = reviewed.items.map { it.copy(ratios = mapOf(otherMember.participantId to 1L)) },
            adjustments = reviewed.adjustments,
            hasReceiptImage = false,
        ).getOrThrow()
        assertEquals(2, claimed.reviewedBy.size)
        assertTrue(claimed.resolved)

        // Amount/tax edit resets reviews
        val priceEdited = api.updateExpense(
            groupId = lake.groupId,
            transactionId = claimed.transactionId,
            ifMatchEtag = claimed.etag,
            title = claimed.title,
            totalMinor = 3300L,
            originalCurrency = null,
            originalTotalMinor = null,
            payers = mapOf(uid to 3300L),
            participantIds = claimed.participantIds,
            itemizationMode = claimed.itemizationMode,
            split = null,
            items = claimed.items,
            adjustments = Adjustments(taxMinor = 300L),
            hasReceiptImage = false,
        ).getOrThrow()
        assertTrue(priceEdited.reviewedBy.isEmpty())
    }

    @Test
    fun invitationAcceptanceReplacesPlaceholderAndAccountDeletionPreservesDeletedUser() {
        val api = MockCashBalancerApi()
        val ch = api.startPhoneVerification("+15551234567").getOrThrow()
        api.confirmPhoneVerification(ch.verificationId, "123456").getOrThrow()
        val aliceId = api.currentUserId!!

        // Accept Weekend Ski Trip invitation -> placeholder replaced with Alice's userId
        val invite = api.listMyInvitations().first()
        val joined = api.acceptInvitation(invite.invitationId).getOrThrow()
        assertTrue(joined.activeMembers.any { it.participantId == aliceId && !it.placeholder })
        assertFalse(joined.activeMembers.any { it.participantId == invite.participantId })
        assertEquals(-6000L, joined.myBalanceMinor) // 1/3 of $180 chalet deposit paid by Dan

        // Account deletion allowed even with nonzero balances, leaving 'Deleted User' placeholder
        api.deleteMyAccount().getOrThrow()
        val danCh = api.startPhoneVerification("+15552010004").getOrThrow()
        api.confirmPhoneVerification(danCh.verificationId, "123456").getOrThrow()
        val skiAsDan = api.getGroup(joined.groupId)
        assertNotNull(skiAsDan)
        assertTrue(skiAsDan.members.any { it.name == "Deleted User" && it.placeholder && it.active })
    }

    @Test
    fun mockAliceAccountHasOpenReceiptWaitingOnOthersAndOneNeedingHerReview() {
        val api = MockCashBalancerApi()
        val ch = api.startPhoneVerification("+15551234567").getOrThrow()
        api.confirmPhoneVerification(ch.verificationId, "123456").getOrThrow()
        val aliceId = api.currentUserId!!

        val openReceipts = api.listGroups(archived = false)
            .flatMap { api.listTransactions(it.groupId, resolved = false) }
            .filterIsInstance<Transaction.Expense>()
            .sortedByDescending { it.sortOrder }

        assertEquals(2, openReceipts.size)
        // Most recent surfaces first on Dashboard: Taco Night needing Alice's review
        val taco = openReceipts.first()
        assertEquals("Taco Night", taco.title)
        assertFalse(aliceId in taco.reviewedBy)
        assertEquals(2200L, taco.shares.first { it.participantId == aliceId }.amountMinor)
        assertEquals(6600L, taco.shares.sumOf { it.amountMinor })

        // Existing Bistro Dinner remains waiting on Bob & Jordan
        val bistro = openReceipts.last()
        assertEquals("Bistro Dinner", bistro.title)
        assertTrue(aliceId in bistro.reviewedBy)

        // Sammy & Terry balance reflects Ham sandwich (-$5) + Taco Night (-$22) = -$27
        val sammyGroup = api.listGroups(archived = false).first { it.name == "Sammy & Terry" }
        assertEquals(-2700L, sammyGroup.myBalanceMinor)
    }

    @Test
    fun onboardingScrollBackPreservesTearCounterAcrossOtpAndSkipPaths() {
        val state = com.cashbalancer.app.state.AppStateHolder()

        // Path 1: Welcome -> OTP -> Back -> Welcome (no tear/reload)
        assertEquals(null, state.requestOnboardingCode("+1", "(555) 123-4567"))
        assertEquals(com.cashbalancer.app.model.OnboardingStep.VERIFY_PHONE, (state.currentScreen as com.cashbalancer.app.model.Screen.Onboarding).step)
        state.scrollBackOnboarding()
        val afterOtpBack = state.currentScreen as com.cashbalancer.app.model.Screen.Onboarding
        assertEquals(com.cashbalancer.app.model.OnboardingStep.WELCOME, afterOtpBack.step)
        assertEquals(0, state.onboardingTearCounter)

        // Path 2: Welcome -> Set up later (Registration) -> Back -> Welcome (no tear/reload)
        state.skipPhoneSetupOnWelcome()
        val skipReg = state.currentScreen as com.cashbalancer.app.model.Screen.Onboarding
        assertEquals(com.cashbalancer.app.model.OnboardingStep.REGISTRATION, skipReg.step)
        assertEquals(com.cashbalancer.app.model.OnboardingStep.WELCOME, skipReg.previousStep)
        state.scrollBackOnboarding()
        assertEquals(com.cashbalancer.app.model.OnboardingStep.WELCOME, (state.currentScreen as com.cashbalancer.app.model.Screen.Onboarding).step)
        assertEquals(0, state.onboardingTearCounter)

        // Path 3: Welcome -> OTP (new number) -> Registration -> Back -> OTP -> Back -> Welcome
        assertEquals(null, state.requestOnboardingCode("+1", "(202) 555-0199"))
        assertEquals(null, state.submitOnboardingCode("482190"))
        val otpReg = state.currentScreen as com.cashbalancer.app.model.Screen.Onboarding
        assertEquals(com.cashbalancer.app.model.OnboardingStep.REGISTRATION, otpReg.step)
        assertEquals(com.cashbalancer.app.model.OnboardingStep.VERIFY_PHONE, otpReg.previousStep)
        state.scrollBackOnboarding()
        val backToOtp = state.currentScreen as com.cashbalancer.app.model.Screen.Onboarding
        assertEquals(com.cashbalancer.app.model.OnboardingStep.VERIFY_PHONE, backToOtp.step)
        assertEquals("+1 (202) 555-0199", backToOtp.phoneDisplay)
        // Challenge remains active so user can verify again or go back to Welcome
        assertNotNull(state.activeChallenge)
        assertEquals(null, state.pendingVerifiedPhoneForRegistration)
        state.scrollBackOnboarding()
        assertEquals(com.cashbalancer.app.model.OnboardingStep.WELCOME, (state.currentScreen as com.cashbalancer.app.model.Screen.Onboarding).step)
        assertEquals(0, state.onboardingTearCounter)
    }

    @Test
    fun nonCreatorCanClaimAndAssignItemsToOthersBeforeAndAfterReview() {
        // Alice signs in and opens Sammy's "Taco Night" receipt (Alice is NOT the creator/payer)
        val aliceState = com.cashbalancer.app.state.AppStateHolder()
        aliceState.requestOnboardingCode("+1", "(555) 123-4567")
        aliceState.submitOnboardingCode("482190")

        val sammyGroup = aliceState.activeGroups().first { it.name == "Sammy & Terry" }
        val terryId = sammyGroup.activeMembers.first { it.firstName == "Terry" }.participantId
        val sammyId = sammyGroup.activeMembers.first { it.firstName == "Sammy" }.participantId
        val tacoBefore = aliceState.transactionsForGroup(sammyGroup.groupId)
            .filterIsInstance<Transaction.Expense>()
            .first { it.title == "Taco Night" }
        assertEquals(sammyId, tacoBefore.primaryPayerId)
        assertFalse(aliceState.currentUserId in tacoBefore.reviewedBy)

        // 1. Before reviewing, non-creator Alice assigns "Shared Nachos" ($40.00) to Terry & Sammy
        val nachosId = tacoBefore.items.first { it.title == "Shared Nachos" }.itemId
        aliceState.updateItemAssigneesOnSavedExpense(
            groupId = sammyGroup.groupId,
            expense = tacoBefore,
            itemId = nachosId,
            assigneeIds = setOf(terryId, sammyId),
        )

        val tacoAfterAssign = aliceState.transactionById(sammyGroup.groupId, tacoBefore.transactionId) as Transaction.Expense
        assertEquals(setOf(terryId, sammyId), tacoAfterAssign.items.first { it.itemId == nachosId }.assigneeIds)
        assertTrue(tacoAfterAssign.resolved) // All items now assigned!

        // 2. Non-creator Alice also claims/splits "Carnitas Tacos" ($20.00) with Sammy
        val tacosId = tacoAfterAssign.items.first { it.title == "Carnitas Tacos" }.itemId
        aliceState.toggleClaimItemOnSavedExpense(
            groupId = sammyGroup.groupId,
            expense = tacoAfterAssign,
            itemId = tacosId,
            participantId = aliceState.currentUserId,
        )

        val tacoAfterSplit = aliceState.transactionById(sammyGroup.groupId, tacoBefore.transactionId) as Transaction.Expense
        assertEquals(setOf(sammyId, aliceState.currentUserId), tacoAfterSplit.items.first { it.itemId == tacosId }.assigneeIds)
        // Sammy's existing review is preserved across assignment changes
        assertTrue(sammyId in tacoAfterSplit.reviewedBy)
    }

    @Test
    fun foreignCurrencyConversionRespectsZeroDecimalJpyMinorUnits() {
        // ¥1,000 JPY (1000 minor units, 0 decimals) at 0.0067 USD/JPY = $6.70 USD (670 cents, 2 decimals)
        val usdCents = AllocationEngine.convertMinor(
            amountMinor = 1000L,
            fromCurrency = "JPY",
            toCurrency = "USD",
            majorRate = 0.0067,
        )
        assertEquals(670L, usdCents)

        val implied = AllocationEngine.impliedMajorRate(
            fromMinor = 1000L,
            fromCurrency = "JPY",
            toMinor = 670L,
            toCurrency = "USD",
        )
        assertEquals(0.0067, implied, 0.00001)
    }

    @Test
    fun usernameValidationSimpleExpenseEditSettlementEditAndResolvedUnreviewedAttentionWork() {
        val state = com.cashbalancer.app.state.AppStateHolder()
        // Username format & availability
        assertTrue(state.checkUsernameAvailability("ab").isFailure)
        assertTrue(state.checkUsernameAvailability("bad!name").isFailure)
        assertEquals(false, state.checkUsernameAvailability("alicechen").getOrThrow())
        assertEquals(true, state.checkUsernameAvailability("fresh_user_99").getOrThrow())

        // Sign in as Alice
        state.requestOnboardingCode("+1", "5551234567")
        val verifyScreen = state.currentScreen as com.cashbalancer.app.model.Screen.Onboarding
        assertEquals("+1 (555) 123-4567", verifyScreen.phoneDisplay)
        state.submitOnboardingCode("482190")

        // SimpleExpense edit preserves ItemizationMode.NONE instead of converting into a receipt
        val jimmyGroup = state.activeGroups().first { it.name.startsWith("Jimmy") }
        // Chronological order: Dec 24 (Concert ticket) appears before Dec 20 (Party Snacks)
        val jimmyTxs = state.transactionsForGroup(jimmyGroup.groupId)
        assertEquals("Concert ticket", (jimmyTxs.first() as Transaction.Expense).title)

        val concert = jimmyTxs.first() as Transaction.Expense
        state.openExpenseInReceiptEditor(jimmyGroup.groupId, concert)
        assertNotNull(state.editingSimpleExpense)
        state.submitUpdatedSimpleExpense(
            groupId = jimmyGroup.groupId,
            existing = concert,
            title = "VIP Concert ticket",
            totalMinor = 3000L,
            payerId = concert.primaryPayerId,
            participantIds = concert.participantIds,
            split = Split.Ratios(concert.participantIds.associateWith { 1L }),
        )
        val updatedConcert = state.transactionById(jimmyGroup.groupId, concert.transactionId) as Transaction.Expense
        assertEquals(3000L, updatedConcert.totalMinor)
        assertEquals(ItemizationMode.NONE, updatedConcert.itemizationMode)
        assertFalse(updatedConcert.isReceipt)

        // Settlement editing updates amount and payment method
        val lakeGroup = state.activeGroups().first { it.name == "Lake weekend" }
        val settlement = state.transactionsForGroup(lakeGroup.groupId)
            .filterIsInstance<Transaction.Settlement>()
            .first()
        state.openEditSettlementSheet(lakeGroup.groupId, settlement)
        assertNotNull(state.editingSettlement)
        state.submitUpdatedSettlement(
            groupId = lakeGroup.groupId,
            existing = settlement,
            fromParticipantId = settlement.fromParticipantId,
            toParticipantId = settlement.toParticipantId,
            totalMinor = 2500L,
            paymentMethod = "Zelle",
        )
        val updatedSettlement = state.transactionById(lakeGroup.groupId, settlement.transactionId) as Transaction.Settlement
        assertEquals(2500L, updatedSettlement.totalMinor)
        assertEquals("Zelle", updatedSettlement.paymentMethod)

        // Canceling "+ Add missing item" leaves zero phantom items on receiptDraft
        state.startScannedReceiptDraft(null)
        val countBefore = state.receiptDraft!!.items.size
        state.openNewDraftItemSheet()
        state.dismissDraftItemSheet()
        assertEquals(countBefore, state.receiptDraft!!.items.size)

        // Pre-assigned (resolved = true) allocated receipt still needing Alice's review stays in Needs Attention
        val sammyGroup = state.activeGroups().first { it.name == "Sammy & Terry" }
        val taco = state.transactionsForGroup(sammyGroup.groupId)
            .filterIsInstance<Transaction.Expense>()
            .first { it.title == "Taco Night" }
        val nachosId = taco.items.first { it.title == "Shared Nachos" }.itemId
        val terryId = sammyGroup.activeMembers.first { it.firstName == "Terry" }.participantId
        state.updateItemAssigneesOnSavedExpense(sammyGroup.groupId, taco, nachosId, setOf(terryId))
        val resolvedTaco = state.transactionById(sammyGroup.groupId, taco.transactionId) as Transaction.Expense
        assertTrue(resolvedTaco.resolved)
        assertFalse(state.currentUserId in resolvedTaco.reviewedBy)
        assertTrue(state.needsAttentionExpenses().any { it.second.transactionId == resolvedTaco.transactionId })
    }

    @Test
    fun exactRationalAllocationAvoidsOverflowAndRoundingSkew() {
        // Large bill (> $30,400) with large weights must not overflow Long arithmetic
        val participants = listOf("a", "b", "c")
        val bigBill = 5_000_000L // $50,000.00
        val bigSplit = AllocationEngine.calculateExpenseShares(
            totalMinor = bigBill,
            participantIds = participants,
            itemizationMode = ItemizationMode.NONE,
            split = Split.Ratios(mapOf("a" to 100_000L, "b" to 100_000L, "c" to 100_000L)),
            items = emptyList(),
            adjustments = Adjustments(),
            reviewedBy = emptySet(),
        )
        assertEquals(bigBill, bigSplit.sumOf { it.amountMinor })
        assertEquals(1_666_667L, bigSplit.maxOf { it.amountMinor })
        assertEquals(1_666_666L, bigSplit.minOf { it.amountMinor })

        // Exact LCM rational math: 7 equal items of 100¢ split 3 ways (no 1_000_000 scaling loss)
        // Subtotal = 700¢, exact pre-rounding share per person = 700/3, tax = 0 -> total 700¢
        val items = (1..7).map { i ->
            ExpenseItem("it-$i", "Item $i", 100L, ratios = mapOf("a" to 1L, "b" to 1L, "c" to 1L))
        }
        val exact = AllocationEngine.calculateExpenseAllocation(
            totalMinor = 700L,
            participantIds = participants,
            itemizationMode = ItemizationMode.ALLOCATED,
            split = null,
            items = items,
            adjustments = Adjustments(),
            reviewedBy = participants.toSet(),
        )
        assertEquals(700L, exact.totalShareMinor.values.sum())
        assertEquals(234L, exact.totalShareMinor.values.max())
        assertEquals(233L, exact.totalShareMinor.values.min())

        // Exact tie with 1/7 weights across 7 claimants vs non-exact decimal rounding
        val seven = (1..7).map { "p$it" }
        val sevenItems = listOf(
            ExpenseItem("s1", "Platter", 100L, ratios = seven.associateWith { 1L }),
        )
        val alloc7 = AllocationEngine.calculateExpenseAllocation(
            totalMinor = 100L,
            participantIds = seven,
            itemizationMode = ItemizationMode.ALLOCATED,
            split = null,
            items = sevenItems,
            adjustments = Adjustments(),
            reviewedBy = seven.toSet(),
        )
        assertEquals(100L, alloc7.totalShareMinor.values.sum())
        assertEquals(2, alloc7.totalShareMinor.values.count { it == 15L })
        assertEquals(5, alloc7.totalShareMinor.values.count { it == 14L })
    }

    @Test
    fun multiPayerPairwiseObligationsReconcileWithNetBalances() {
        val members = listOf("alice", "bob", "carol")
        val expense = Transaction.Expense(
            transactionId = "mp-1",
            groupId = "g1",
            totalMinor = 1000L,
            occurredAt = "Today",
            title = "Shared Dinner",
            payers = mapOf("alice" to 500L, "bob" to 500L),
            participantIds = members,
            itemizationMode = ItemizationMode.NONE,
            split = Split.Ratios(mapOf("alice" to 1L, "bob" to 1L, "carol" to 1L)),
            shares = listOf(
                com.cashbalancer.app.model.Share("alice", 334L),
                com.cashbalancer.app.model.Share("bob", 333L),
                com.cashbalancer.app.model.Share("carol", 333L),
            ),
        )

        val balances = AllocationEngine.calculateNetBalances(members, listOf(expense))
            .associate { it.participantId to it.amountMinor }
        assertEquals(166L, balances["alice"])
        assertEquals(167L, balances["bob"])
        assertEquals(-333L, balances["carol"])

        val pairwise = AllocationEngine.calculatePaymentObligations(members, listOf(expense), simplifyPayments = false)
        assertEquals(333L, pairwise.sumOf { it.amountMinor })
        val reconstructed = mutableMapOf<String, Long>().apply { members.forEach { put(it, 0L) } }
        for (ob in pairwise) {
            reconstructed[ob.fromParticipantId] = (reconstructed[ob.fromParticipantId] ?: 0L) - ob.amountMinor
            reconstructed[ob.toParticipantId] = (reconstructed[ob.toParticipantId] ?: 0L) + ob.amountMinor
        }
        assertEquals(balances, reconstructed)
    }

    @Test
    fun backendContractValidationRulesAreEnforcedInMockApi() {
        val api = MockCashBalancerApi()

        // Strict E.164 check returns 400 INVALID_REQUEST
        val badPhone = api.startPhoneVerification("5551234567").exceptionOrNull() as com.cashbalancer.app.model.ApiError
        assertEquals(400, badPhone.status)
        assertEquals("INVALID_REQUEST", badPhone.code)

        // Sign in as Alice
        val ch = api.startPhoneVerification("+15551234567").getOrThrow()
        api.confirmPhoneVerification(ch.verificationId, "123456").getOrThrow()
        val aliceId = api.currentUserId!!

        // Group name > 50 chars returns 400 INVALID_REQUEST
        val badGroup = api.createGroup(name = "A".repeat(51), currency = "USD").exceptionOrNull() as com.cashbalancer.app.model.ApiError
        assertEquals(400, badGroup.status)
        assertEquals("INVALID_REQUEST", badGroup.code)

        val group = api.createGroup(
            name = "Contract Test",
            currency = "USD",
            initialPlaceholdersOrContacts = listOf(Participant("ph-1", "Sam", placeholder = true)),
        ).getOrThrow()
        val samId = group.activeMembers.first { it.participantId != aliceId }.participantId

        // Duplicate client-generated transactionId returns 409 CONFLICT
        val clientTxId = com.cashbalancer.app.data.generateClientUuid()
        val created = api.createExpense(
            groupId = group.groupId,
            title = "Coffee",
            totalMinor = 1000L,
            payers = mapOf(aliceId to 1000L),
            participantIds = listOf(aliceId, samId),
            itemizationMode = ItemizationMode.NONE,
            split = Split.Ratios(mapOf(aliceId to 1L, samId to 1L)),
            transactionId = clientTxId,
        ).getOrThrow()
        val dup = api.createExpense(
            groupId = group.groupId,
            title = "Coffee Dup",
            totalMinor = 1000L,
            payers = mapOf(aliceId to 1000L),
            participantIds = listOf(aliceId, samId),
            itemizationMode = ItemizationMode.NONE,
            split = Split.Ratios(mapOf(aliceId to 1L, samId to 1L)),
            transactionId = clientTxId,
        ).exceptionOrNull() as com.cashbalancer.app.model.ApiError
        assertEquals(409, dup.status)

        // Adjustments on NONE mode returns 400 INVALID_REQUEST
        val badAdj = api.createExpense(
            groupId = group.groupId,
            title = "Bad Adj",
            totalMinor = 1100L,
            payers = mapOf(aliceId to 1100L),
            participantIds = listOf(aliceId, samId),
            itemizationMode = ItemizationMode.NONE,
            adjustments = Adjustments(taxMinor = 100L),
        ).exceptionOrNull() as com.cashbalancer.app.model.ApiError
        assertEquals(400, badAdj.status)

        // Allocated expense reconciliation mismatch returns 422 VALIDATION_ERROR
        val badSum = api.createExpense(
            groupId = group.groupId,
            title = "Mismatch",
            totalMinor = 1000L,
            payers = mapOf(aliceId to 1000L),
            participantIds = listOf(aliceId, samId),
            itemizationMode = ItemizationMode.ALLOCATED,
            items = listOf(ExpenseItem("m1", "Sandwich", 800L)),
        ).exceptionOrNull() as com.cashbalancer.app.model.ApiError
        assertEquals(422, badSum.status)

        // Blank ETag on markReviewed and deleteTransaction returns 428 PRECONDITION_REQUIRED
        val item1 = ExpenseItem("i1", "A", 400L)
        val item2 = ExpenseItem("i2", "B", 600L)
        val alloc = api.createExpense(
            groupId = group.groupId,
            title = "Order Test",
            totalMinor = 1000L,
            payers = mapOf(aliceId to 1000L),
            participantIds = listOf(aliceId, samId),
            itemizationMode = ItemizationMode.ALLOCATED,
            items = listOf(item1, item2),
        ).getOrThrow()
        assertEquals(428, (api.markReviewed(group.groupId, alloc.transactionId, "").exceptionOrNull() as com.cashbalancer.app.model.ApiError).status)
        assertEquals(428, (api.deleteTransaction(group.groupId, alloc.transactionId, "").exceptionOrNull() as com.cashbalancer.app.model.ApiError).status)

        // Reordering items preserves review (items are an unordered UUID-keyed map in OpenAPI)
        val reviewed = api.markReviewed(group.groupId, alloc.transactionId, alloc.etag).getOrThrow()
        val reordered = api.updateExpense(
            groupId = group.groupId,
            transactionId = reviewed.transactionId,
            ifMatchEtag = reviewed.etag,
            title = reviewed.title,
            totalMinor = reviewed.totalMinor,
            originalCurrency = null,
            originalTotalMinor = null,
            payers = reviewed.payers,
            participantIds = reviewed.participantIds,
            itemizationMode = reviewed.itemizationMode,
            split = null,
            items = listOf(item2, item1),
            adjustments = Adjustments(),
            hasReceiptImage = false,
        ).getOrThrow()
        assertEquals(setOf(aliceId), reordered.reviewedBy)

        // Conflicting active invitation returns 409 CONFLICT
        val inv1 = api.issueInvitation(group.groupId, samId).getOrThrow()
        assertTrue(inv1.shareUrl.endsWith(inv1.invitationId))
        val invConflict = api.issueInvitation(group.groupId, samId, username = "bobsmith").exceptionOrNull() as com.cashbalancer.app.model.ApiError
        assertEquals(409, invConflict.status)

        // Non-member (Dan) cannot access group transactions/activity or mutate group
        api.signOut()
        val danCh = api.startPhoneVerification("+15552010004").getOrThrow()
        api.confirmPhoneVerification(danCh.verificationId, "123456").getOrThrow()
        assertTrue(api.listTransactions(group.groupId).isEmpty())
        assertTrue(api.listGroupActivity(group.groupId).isEmpty())
        assertEquals(null, api.getTransaction(group.groupId, created.transactionId))
        assertEquals(403, (api.updateGroup(group.groupId, name = "Hijack").exceptionOrNull() as com.cashbalancer.app.model.ApiError).status)

        // Dan cannot merge link invitation when both Dan and placeholder already appear on the same transaction
        // (First add a clean invite where no overlap exists -> succeeds)
        val acceptErr = api.acceptInvitation(inv1.invitationId)
        assertTrue(acceptErr.isSuccess)
    }

    @Test
    fun markReviewedShowsSuccessOverlayThenReturnsToRefreshedDashboard() {
        val state = com.cashbalancer.app.state.AppStateHolder()
        state.requestOnboardingCode("+1", "(555) 123-4567")
        state.submitOnboardingCode("482190")

        val sammyGroup = state.activeGroups().first { it.name == "Sammy & Terry" }
        val taco = state.transactionsForGroup(sammyGroup.groupId)
            .filterIsInstance<Transaction.Expense>()
            .first { it.title == "Taco Night" }
        state.navigateTo(com.cashbalancer.app.model.Screen.TransactionDetail(sammyGroup.groupId, taco.transactionId))

        val revisionBefore = state.revision
        state.markExpenseReviewedByMe(sammyGroup.groupId, taco)
        assertTrue(state.reviewSuccessOverlayActive)
        assertTrue(state.revision > revisionBefore)

        val updatedTaco = state.transactionById(sammyGroup.groupId, taco.transactionId) as Transaction.Expense
        assertTrue(state.currentUserId in updatedTaco.reviewedBy)

        state.finishReviewSuccessOverlay()
        assertFalse(state.reviewSuccessOverlayActive)
        assertEquals(com.cashbalancer.app.model.Screen.Dashboard, state.currentScreen)
    }

    @Test
    fun receiptImageSpecAndApiEnforceBackendJpegAndEtagRules() {
        // Minimal valid JPEG structure with SOI, APP1 EXIF Orientation=6, COM comment, SOF0 (640x960), SOS, and EOI
        val exifApp1 = byteArrayOf(
            0xFF.toByte(), 0xE1.toByte(), 0x00, 0x1E, // APP1 length = 30
            'E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0x00, 0x00,
            'M'.code.toByte(), 'M'.code.toByte(), 0x00, 0x2A, // Big-endian TIFF
            0x00, 0x00, 0x00, 0x08, // IFD0 offset = 8
            0x00, 0x01, // 1 entry
            0x01, 0x12, 0x00, 0x03, 0x00, 0x00, 0x00, 0x01, 0x00, 0x06, 0x00, 0x00, // Tag 0x0112 = 6 (90 CW)
        )
        val commentSeg = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x00, 0x05, 'g'.code.toByte(), 'p'.code.toByte(), 's'.code.toByte())
        val sof0 = byteArrayOf(
            0xFF.toByte(), 0xC0.toByte(), 0x00, 0x0B, 0x08,
            0x03, 0xC0.toByte(), // height = 960
            0x02, 0x80.toByte(), // width = 640
            0x01, 0x01, 0x11, 0x00,
        )
        val sosAndEoi = byteArrayOf(
            0xFF.toByte(), 0xDA.toByte(), 0x00, 0x08, 0x01, 0x01, 0x00, 0x00, 0x3F, 0x00,
            0x12, 0x34,
            0xFF.toByte(), 0xD9.toByte(),
        )
        val validJpegWithExif = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + exifApp1 + commentSeg + sof0 + sosAndEoi

        assertEquals(6, com.cashbalancer.app.scanner.ReceiptImageSpec.readJpegExifOrientation(validJpegWithExif))
        assertEquals(com.cashbalancer.app.scanner.ImageDimensions(640, 960), com.cashbalancer.app.scanner.ReceiptImageSpec.validateBackendJpeg(validJpegWithExif).getOrThrow())

        // Stripping metadata removes EXIF/COM while preserving SOI, SOF dimensions, and EOI
        val stripped = com.cashbalancer.app.scanner.ReceiptImageSpec.stripJpegMetadataSegments(validJpegWithExif)
        assertTrue(stripped.size < validJpegWithExif.size)
        assertEquals(1, com.cashbalancer.app.scanner.ReceiptImageSpec.readJpegExifOrientation(stripped))
        assertEquals(com.cashbalancer.app.scanner.ImageDimensions(640, 960), com.cashbalancer.app.scanner.ReceiptImageSpec.validateBackendJpeg(stripped).getOrThrow())

        // Rejects oversized (> 500,000 bytes) with 413 IMAGE_TOO_LARGE and non-JPEG / missing EOI with 422 VALIDATION_ERROR
        val oversized = ByteArray(500_001) { 0xFF.toByte() }
        val oversizeErr = com.cashbalancer.app.scanner.ReceiptImageSpec.validateBackendJpeg(oversized).exceptionOrNull() as com.cashbalancer.app.model.ApiError
        assertEquals(413, oversizeErr.status)
        assertEquals("IMAGE_TOO_LARGE", oversizeErr.code)

        val pngBytes = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte())
        val invalidErr = com.cashbalancer.app.scanner.ReceiptImageSpec.validateBackendJpeg(pngBytes).exceptionOrNull() as com.cashbalancer.app.model.ApiError
        assertEquals(422, invalidErr.status)
        assertEquals("VALIDATION_ERROR", invalidErr.code)

        val truncatedJpeg = stripped.copyOf(stripped.size - 1)
        assertEquals(422, (com.cashbalancer.app.scanner.ReceiptImageSpec.validateBackendJpeg(truncatedJpeg).exceptionOrNull() as com.cashbalancer.app.model.ApiError).status)

        // End-to-end receipt capture -> draft -> save -> putReceiptImage -> signed URL download -> deleteReceiptImage
        val mockApi = MockCashBalancerApi()
        val state = com.cashbalancer.app.state.AppStateHolder(api = mockApi)
        state.requestOnboardingCode("+1", "(555) 123-4567")
        state.submitOnboardingCode("482190")
        val bistroGroup = state.activeGroups().first { it.name == "Bistro Dinner" }

        val captured = com.cashbalancer.app.scanner.CapturedReceiptImage(
            jpegBytes = validJpegWithExif,
            widthPx = 640,
            heightPx = 960,
            source = com.cashbalancer.app.scanner.ReceiptImageSource.CAMERA,
        )
        state.onReceiptPhotoCaptured(captured, bistroGroup.groupId)
        state.startScannedReceiptDraft(
            preselectedGroupId = bistroGroup.groupId,
            manualBlank = false,
            capturedImage = state.pendingCapturedReceiptImage,
        )
        assertEquals(com.cashbalancer.app.scanner.ReceiptImageSource.CAMERA, state.receiptDraft!!.receiptImageSource)
        state.saveReceiptDraft()

        val (savedGroupId, savedTxId) = state.lastSavedReceiptContext!!
        val savedExp = state.transactionById(savedGroupId, savedTxId) as Transaction.Expense
        assertTrue(savedExp.hasReceiptImage)
        assertTrue(savedExp.imageUrl!!.startsWith("https://"))
        assertTrue(!savedExp.imageUrlExpiresAt.isNullOrBlank())
        assertTrue(state.currentUserId in savedExp.reviewedBy)

        val downloaded = state.downloadReceiptImageBytes(savedExp.imageUrl)!!
        assertTrue(downloaded.contentEquals(stripped))
        assertTrue(state.activityForGroup(savedGroupId).any { it.action == "transactionImageUpdated" && it.transactionId == savedTxId })

        // Settlements reject receipt images with 409 CONFLICT; stale ETag rejects with 412 STALE_VERSION
        val lakeGroup = state.activeGroups().first { it.name == "Lake weekend" }
        val settlement = state.transactionsForGroup(lakeGroup.groupId).filterIsInstance<Transaction.Settlement>().first()
        val settleImgErr = mockApi.putReceiptImage(lakeGroup.groupId, settlement.transactionId, settlement.etag, stripped).exceptionOrNull() as com.cashbalancer.app.model.ApiError
        assertEquals(409, settleImgErr.status)

        val staleImgErr = mockApi.putReceiptImage(savedGroupId, savedTxId, "v0-stale", stripped).exceptionOrNull() as com.cashbalancer.app.model.ApiError
        assertEquals(412, staleImgErr.status)

        // Deleting the receipt image clears both imageUrl & imageUrlExpiresAt, preserves reviewedBy, and revokes download URL
        val oldUrl = savedExp.imageUrl
        val afterDelete = state.removeReceiptImageFromExpense(savedGroupId, savedTxId).getOrThrow()
        assertFalse(afterDelete.hasReceiptImage)
        assertEquals(null, afterDelete.imageUrl)
        assertEquals(null, afterDelete.imageUrlExpiresAt)
        assertTrue(state.currentUserId in afterDelete.reviewedBy)
        assertEquals(null, state.downloadReceiptImageBytes(oldUrl))
        assertTrue(state.activityForGroup(savedGroupId).any { it.action == "transactionImageRemoved" && it.transactionId == savedTxId })
    }

    @Test
    fun tier2ReceiptFallbackPipelineHandlesCouponsTrapsPassesAndOpenApiMapping() {
        // 1. Grocery + multi-line qty + inline coupon + tax flags + 'YOU SAVED' trap
        val groceryRes = com.cashbalancer.app.scanner.ReceiptFallbackPipeline.runRawTextPipeline(
            """
            TRADER JOE'S #114
            401 BAY STREET, SAN FRANCISCO CA
            TEL (415) 555-0192   12/23/2026 17:42
            2 @ 3.49
            ORG HASS AVOCADOS   6.98 F
              MFR COUPON AVOCADO   -1.00
            MANDARIN ORANGE CHICKEN   5.49 F
            FROZEN NAAN   3.99 F
            SHAMPOO BOTTLE   8.50 T
            SUBTOTAL   23.96
            CA TAX 8.5%   1.08
            TOTAL   25.04
            YOU SAVED   3.50
            """.trimIndent()
        )
        assertEquals("TRADER JOE'S", groceryRes.draft.merchantName)
        assertEquals("2026-12-23", groceryRes.draft.transactionDateIso)
        assertEquals(2396L, groceryRes.draft.computedSubtotalCents)
        assertEquals(2504L, groceryRes.draft.computedTotalCents)
        assertEquals(0L, groceryRes.draft.reconciliationDeltaCents)
        assertEquals(com.cashbalancer.app.scanner.ReconciliationState.VERIFIED, groceryRes.draft.reconciliationState)
        assertEquals(4, groceryRes.draft.items.size)
        assertEquals(598L, groceryRes.draft.items[0].amountCents)
        assertEquals(2, groceryRes.draft.items[0].quantity)
        assertEquals("F", groceryRes.draft.items[0].taxFlag)

        // 2. Pass 1: Unlabeled subtotal double-count guard
        val resP1 = com.cashbalancer.app.scanner.ReceiptFallbackPipeline.runRawTextPipeline(
            "CORNER DELI\nTURKEY CLUB 12.00\nCHIPS 3.00\nITEMS SUM 15.00\nTAX 1.20\nTOTAL 16.20"
        )
        assertEquals(0L, resP1.draft.reconciliationDeltaCents)
        assertEquals(1500L, resP1.draft.computedSubtotalCents)
        assertTrue(resP1.repairs.any { "Pass 1" in it.passName })

        // 3. Pass 1b: 100% comp line + duplicate summary Discount Total guard
        val resP1b = com.cashbalancer.app.scanner.ReceiptFallbackPipeline.runRawTextPipeline(
            """
            DINER
            PASTA   18.00
              Comp % Item (100.00%)   -18.00
            STEAK   30.00
            SUBTOTAL   30.00
            Discount Total   -18.00
            TAX   2.40
            TOTAL   32.40
            """.trimIndent()
        )
        assertEquals(0L, resP1b.draft.reconciliationDeltaCents)
        assertEquals(3240L, resP1b.draft.computedTotalCents)
        assertTrue(resP1b.repairs.any { "Pass 1b" in it.passName })

        // 4. Pass 2: Leaked tip-suggestion line when trap pre-filter is disabled
        val resP2 = com.cashbalancer.app.scanner.ReceiptFallbackPipeline.runRawTextPipeline(
            "CAFE\nPASTRY 10.00\n20% TIP 2.00\nSUBTOTAL 10.00\nTAX 0.80\nTOTAL 10.80",
            config = com.cashbalancer.app.scanner.ReceiptPipelineConfig(enableTrapFilter = false),
        )
        assertEquals(0L, resP2.draft.reconciliationDeltaCents)
        assertTrue(resP2.repairs.any { "Pass 2" in it.passName })

        // 5. Pass 3: Inclusive modifier disambiguation
        val resP3 = com.cashbalancer.app.scanner.ReceiptFallbackPipeline.runRawTextPipeline(
            """
            BISTRO
            BURGER   16.00
              + ADD BACON   2.00
            FRIES   12.00
            SUBTOTAL   28.00
            TAX   3.54
            TOTAL   31.54
            """.trimIndent()
        )
        assertEquals(0L, resP3.draft.reconciliationDeltaCents)
        assertEquals(2800L, resP3.draft.computedSubtotalCents)
        assertTrue(resP3.repairs.any { "Pass 3" in it.passName })

        // 6. Pass 4: Single-digit OCR confusion ($18.50 -> $13.50 on low-confidence line 2)
        val resP4 = com.cashbalancer.app.scanner.ReceiptFallbackPipeline.runRawTextPipeline(
            "BISTRO\nPASTA 18.50\nSALAD 9.00\nTAX 2.25\nTOTAL 24.75",
            lowConfidenceLines = setOf(2),
        )
        assertEquals(0L, resP4.draft.reconciliationDeltaCents)
        assertEquals(1350L, resP4.draft.items[0].amountCents)
        assertTrue(resP4.repairs.any { "Pass 4" in it.passName })

        // 7. Split tender gift-card protection + handwritten blank tip detection
        val resHandwritten = com.cashbalancer.app.scanner.ReceiptFallbackPipeline.runRawTextPipeline(
            """
            STEAKHOUSE
            RIBEYE   45.00
            WINE   15.00
            SUBTOTAL   60.00
            TIP: ______
            TOTAL: ______
            """.trimIndent()
        )
        assertTrue(resHandwritten.draft.handwrittenTipDetected)
        assertEquals(6000L, resHandwritten.draft.computedSubtotalCents)
        assertEquals(com.cashbalancer.app.scanner.ReconciliationState.NEEDS_REVIEW, resHandwritten.draft.reconciliationState)

        // 8. Multi-page K=12 shingle overlap stitcher drops duplicated items across pages
        val page1 = listOf(
            "COSTCO", "MILK 4.99", "EGGS 6.49", "BREAD 5.00", "CHEESE 8.99",
        ).mapIndexed { idx, txt ->
            com.cashbalancer.app.scanner.ScanlineRow(
                lineId = "L${idx + 1}", lineNumber = idx + 1, pageIndex = 0, rawText = txt,
                ySkewCorrected = idx * 0.1, xMin = 0.06, xMax = 0.92, confidence = 0.97,
                bbox = com.cashbalancer.app.scanner.BoundingRegion(0, 0.06, idx * 0.1, 0.86, 0.05),
            )
        }
        val page2 = listOf(
            "BREAD 5.00", "CHEESE 8.99", "COFFEE 14.99", "TOTAL 40.46",
        ).mapIndexed { idx, txt ->
            com.cashbalancer.app.scanner.ScanlineRow(
                lineId = "L${idx + 1}", lineNumber = idx + 1, pageIndex = 1, rawText = txt,
                ySkewCorrected = idx * 0.1, xMin = 0.06, xMax = 0.92, confidence = 0.97,
                bbox = com.cashbalancer.app.scanner.BoundingRegion(1, 0.06, idx * 0.1, 0.86, 0.05),
            )
        }
        val cfg = com.cashbalancer.app.scanner.ReceiptPipelineConfig()
        com.cashbalancer.app.scanner.ReceiptPreParser.preparseScanlines(page1, cfg)
        com.cashbalancer.app.scanner.ReceiptPreParser.preparseScanlines(page2, cfg)
        val stitchedResult = com.cashbalancer.app.scanner.ReceiptScanlineLayout.stitchMultipageScanlines(listOf(page1, page2))
        assertEquals(2, stitchedResult.report.pagesProcessed)
        assertEquals(2, stitchedResult.report.duplicatesRemoved)
        assertEquals(7, stitchedResult.rows.size)

        // 9. Fees map to explicit ExpenseItems so OpenAPI Adjustments {tax, tip, discount} stays cent-exact
        val feeRes = com.cashbalancer.app.scanner.ReceiptFallbackPipeline.runRawTextPipeline(
            """
            DELIVERY ORDER
            BURRITO   14.00
            SUBTOTAL   14.00
            DELIVERY FEE   3.50
            TAX   1.25
            TIP   2.00
            ORDER DISCOUNT   -1.00
            TOTAL   19.75
            """.trimIndent()
        )
        assertEquals(0L, feeRes.draft.reconciliationDeltaCents)
        val mapped = com.cashbalancer.app.scanner.ReceiptFallbackPipeline.mapToExpenseFields(feeRes)
        assertEquals(2, mapped.items.size) // Burrito + Delivery Fee
        assertEquals(125L, mapped.taxMinor)
        assertEquals(200L, mapped.tipMinor)
        assertEquals(100L, mapped.discountMinor)
        val reconstructedTotal = mapped.items.sumOf { it.amountMinor } + mapped.taxMinor + mapped.tipMinor - mapped.discountMinor
        assertEquals(1975L, reconstructedTotal)

        // Verify saving mapped draft into MockCashBalancerApi succeeds cleanly
        val state = com.cashbalancer.app.state.AppStateHolder()
        state.requestOnboardingCode("+1", "(555) 123-4567")
        state.submitOnboardingCode("482190")
        val group = state.activeGroups().first { it.name == "Bistro Dinner" }
        state.startScannedReceiptDraft(
            preselectedGroupId = group.groupId,
            manualBlank = false,
            pipelineResult = feeRes,
        )
        state.saveReceiptDraft()
        val (gid, txId) = state.lastSavedReceiptContext!!
        val saved = state.transactionById(gid, txId) as Transaction.Expense
        assertEquals(1975L, saved.totalMinor)
        assertEquals(125L, saved.adjustments.taxMinor)
        assertEquals(200L, saved.adjustments.tipMinor)
        assertEquals(100L, saved.adjustments.discountMinor)
    }
}
