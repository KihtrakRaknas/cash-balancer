package com.cashbalancer.app.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cashbalancer.app.data.CashBalancerApi
import com.cashbalancer.app.data.MockCashBalancerApi
import com.cashbalancer.app.data.OnDeviceReceiptSamples
import com.cashbalancer.app.data.ScannedReceiptSample
import com.cashbalancer.app.data.generateClientUuid
import com.cashbalancer.app.data.normalizePhoneE164
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.ActivityRecord
import com.cashbalancer.app.model.Adjustments
import com.cashbalancer.app.model.ExpenseItem
import com.cashbalancer.app.model.FullBillMode
import com.cashbalancer.app.model.Group
import com.cashbalancer.app.model.GroupArtworkPreset
import com.cashbalancer.app.model.GroupInvitation
import com.cashbalancer.app.model.Invitation
import com.cashbalancer.app.model.ItemizationMode
import com.cashbalancer.app.model.OnboardingStep
import com.cashbalancer.app.model.Participant
import com.cashbalancer.app.model.PaymentObligation
import com.cashbalancer.app.model.PhoneVerificationChallenge
import com.cashbalancer.app.model.PhoneVerificationResult
import com.cashbalancer.app.model.Profile
import com.cashbalancer.app.model.ReceiptDraft
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.model.Split
import com.cashbalancer.app.model.SplitTab
import com.cashbalancer.app.model.Transaction
import com.cashbalancer.app.model.VerificationOutcome
import com.cashbalancer.app.model.formatE164ForDisplay
import com.cashbalancer.app.scanner.CapturedReceiptImage
import com.cashbalancer.app.scanner.ReceiptFallbackPipeline
import com.cashbalancer.app.scanner.ReceiptImageSource
import com.cashbalancer.app.scanner.ReceiptPipelineResult

data class SettleUpPrefill(
    val groupId: String,
    val fromParticipantId: String,
    val toParticipantId: String,
    val amountMinor: Long,
)

data class EditingSimpleExpenseContext(
    val groupId: String,
    val expense: Transaction.Expense,
)

data class EditingSettlementContext(
    val groupId: String,
    val settlement: Transaction.Settlement,
)

/**
 * Named summary of the signed-in user's balances across all active groups,
 * converted into the primary currency when a group uses a different currency.
 */
data class BalanceSummary(
    val owedToYouMinor: Long,
    val youOweMinor: Long,
    val currency: String,
    val hasMultipleCurrencies: Boolean = false,
) {
    val netMinor: Long
        get() = owedToYouMinor - youOweMinor
}

class AppStateHolder(
    private val api: CashBalancerApi = MockCashBalancerApi(),
) {
    var currentScreen: Screen by mutableStateOf(Screen.Onboarding(OnboardingStep.WELCOME))
        private set

    private val backStack = mutableStateListOf<Screen>()

    // Trigger counter incremented on any repository mutation so Compose observes fresh projections
    var revision by mutableStateOf(0)
        private set

    private fun bump() {
        revision++
    }

    // Active verification challenge during Welcome -> Verify or Settings -> Link Phone
    var activeChallenge by mutableStateOf<PhoneVerificationChallenge?>(null)
    var pendingVerifiedPhoneForRegistration by mutableStateOf<String?>(null)
    var onboardingTearCounter by mutableStateOf(0)

    // Preserved onboarding form inputs across forward/back receipt transitions
    var onboardingDialIndex by mutableStateOf(0)
    var onboardingPhoneInput by mutableStateOf("")
    var onboardingFullName by mutableStateOf("")
    var onboardingUsername by mutableStateOf("")
    var onboardingHasPhoto by mutableStateOf(false)
    var onboardingAvatarColorIdx by mutableStateOf(0)

    // Dashboard archive filter
    var showArchivedOnDashboard by mutableStateOf(false)

    // Camera sample selector index
    var selectedSampleIndex by mutableStateOf(0)

    // 3-step receipt flow state
    var receiptDraft by mutableStateOf<ReceiptDraft?>(null)
    var preselectedReceiptGroupId by mutableStateOf<String?>(null)
    var pendingCapturedReceiptImage by mutableStateOf<CapturedReceiptImage?>(null)
    var lastSavedReceiptContext by mutableStateOf<Pair<String, String>?>(null) // groupId to txId
    var shouldAnimateCheckmark by mutableStateOf(false)

    // Modals & bottom sheets
    var showCreateGroupModal by mutableStateOf(false)
    var showAddMenuForGroupId by mutableStateOf<String?>(null)
    var showAddExpenseForGroupId by mutableStateOf<String?>(null)
    var addExpenseInitialTab by mutableStateOf(SplitTab.FULL_BILL)
    var editingSimpleExpense by mutableStateOf<EditingSimpleExpenseContext?>(null)
    var showSettleUpForGroupId by mutableStateOf<String?>(null)
    var settleUpPrefill by mutableStateOf<SettleUpPrefill?>(null)
    var editingSettlement by mutableStateOf<EditingSettlementContext?>(null)
    var showShareSheetContext by mutableStateOf<Pair<String, String>?>(null) // groupId to txId
    var showInvitationSheet by mutableStateOf<Invitation?>(null)
    var editingDraftItem by mutableStateOf<ExpenseItem?>(null)
    var isAddingNewDraftItem by mutableStateOf(false)
    var showEditParticipantsSheet by mutableStateOf(false)
    var showEditProfileSheet by mutableStateOf(false)
    var showLinkPhoneSheet by mutableStateOf(false)
    var showReceiptImagePreviewForTitle by mutableStateOf<String?>(null)
    var showDeleteAccountConfirm by mutableStateOf(false)
    var showGroupActivitySheetForId by mutableStateOf<String?>(null)
    var assignItemContext by mutableStateOf<Triple<String, String, String>?>(null) // groupId, txId, itemId

    // Feedback banners/dialogs
    var alertTitle by mutableStateOf("Unable to complete")
    var alertMessage by mutableStateOf<String?>(null)
    var toastMessage by mutableStateOf<String?>(null)
    var reviewSuccessOverlayActive by mutableStateOf(false)

    val profile: Profile?
        get() {
            revision
            return api.getMyProfile()
        }

    val currentUserId: String
        get() = api.currentUserId ?: ""

    fun activeGroups(): List<Group> {
        revision
        return api.listGroups(archived = false)
    }

    fun archivedGroups(): List<Group> {
        revision
        return api.listGroups(archived = true)
    }

    fun pendingInvitations(): List<GroupInvitation> {
        revision
        return api.listMyInvitations()
    }

    fun groupById(groupId: String): Group? {
        revision
        return api.getGroup(groupId)
    }

    fun transactionsForGroup(groupId: String): List<Transaction> {
        revision
        return api.listTransactions(groupId)
    }

    fun transactionById(groupId: String, transactionId: String): Transaction? {
        revision
        return api.getTransaction(groupId, transactionId)
    }

    fun activityForGroup(groupId: String): List<ActivityRecord> {
        revision
        return api.listGroupActivity(groupId)
    }

    fun newClientId(): String = generateClientUuid()

    fun exchangeRate(from: String, to: String): Double {
        if (from.equals(to, ignoreCase = true)) return 1.0
        return api.getExchangeRate(from, to).getOrNull()?.rate ?: 1.0
    }

    fun activeInvitationForParticipant(groupId: String, participantId: String): Invitation? {
        revision
        return api.getActiveInvitationForParticipant(groupId, participantId)
    }

    fun directoryContacts(): List<Participant> {
        revision
        return api.directoryContactsForPicker()
    }

    /**
     * Overall balance summary across active groups sharing the primary currency (or converted to USD).
     */
    fun overallBalanceSummary(): BalanceSummary {
        revision
        val groups = activeGroups()
        val primaryCurrency = groups.firstOrNull()?.currency ?: "USD"
        val hasMultiCurrency = groups.map { it.currency.uppercase() }.distinct().size > 1
        var owedToYouMinor = 0L
        var youOweMinor = 0L
        for (group in groups) {
            val balanceInPrimary = if (group.currency.equals(primaryCurrency, ignoreCase = true)) {
                group.myBalanceMinor
            } else {
                val rate = exchangeRate(group.currency, primaryCurrency)
                AllocationEngine.convertMinor(
                    amountMinor = group.myBalanceMinor,
                    fromCurrency = group.currency,
                    toCurrency = primaryCurrency,
                    majorRate = rate,
                )
            }
            if (balanceInPrimary > 0L) owedToYouMinor += balanceInPrimary
            else if (balanceInPrimary < 0L) youOweMinor += -balanceInPrimary
        }
        return BalanceSummary(
            owedToYouMinor = owedToYouMinor,
            youOweMinor = youOweMinor,
            currency = primaryCurrency,
            hasMultipleCurrencies = hasMultiCurrency,
        )
    }

    /**
     * Allocated receipts across all active groups that need attention: either unresolved
     * (unclaimed items) or still awaiting the signed-in user's review.
     */
    fun needsAttentionExpenses(): List<Pair<Group, Transaction.Expense>> {
        revision
        val uid = currentUserId
        return activeGroups().flatMap { g ->
            val unresolved = api.listTransactions(g.groupId, resolved = false)
            val unreviewedByMe = api.listTransactions(g.groupId, reviewedByMe = false)
            (unresolved + unreviewedByMe)
                .filterIsInstance<Transaction.Expense>()
                .distinctBy { it.transactionId }
                .map { g to it }
        }.sortedWith(
            compareByDescending<Pair<Group, Transaction.Expense>> { (_, exp) ->
                uid in exp.participantIds && uid !in exp.reviewedBy
            }.thenByDescending { (_, exp) ->
                exp.sortOrder
            }
        )
    }

    /**
     * Chronological feed of transactions across all active groups (`Recent Activity`),
     * ordering `Just now` / `Today` items ahead of calendar dates (`Dec 24`, `Dec 20`, etc.).
     */
    fun recentActivityTransactions(): List<Pair<Group, Transaction>> {
        revision
        return api.listAllVisibleTransactions().sortedWith(
            compareByDescending<Pair<Group, Transaction>> { (_, tx) ->
                occurredAtRank(tx.occurredAt)
            }.thenByDescending { (_, tx) ->
                tx.sortOrder
            }
        )
    }

    private fun occurredAtRank(raw: String): Long {
        val clean = raw.trim()
        if (clean.equals("Just now", ignoreCase = true)) return 9999_99_99_99_99L
        if (clean.equals("Today", ignoreCase = true)) return 9999_99_99_99_98L
        if (clean.equals("Yesterday", ignoreCase = true)) return 9999_99_99_99_97L

        // ISO-8601 RFC 3339 timestamp or date: YYYY-MM-DD[THH:MM...]
        val isoDateTime = Regex("^(\\d{4})-(\\d{2})-(\\d{2})(?:[T ](\\d{2}):(\\d{2}))?.*$").matchEntire(clean)
        if (isoDateTime != null) {
            val year = isoDateTime.groupValues[1].toLong()
            val month = isoDateTime.groupValues[2].toLong()
            val day = isoDateTime.groupValues[3].toLong()
            val hour = isoDateTime.groupValues[4].toLongOrNull() ?: 0L
            val minute = isoDateTime.groupValues[5].toLongOrNull() ?: 0L
            return year * 100_000_000L + month * 1_000_000L + day * 10_000L + hour * 100L + minute
        }

        val parts = clean.split(" ")
        if (parts.size == 2) {
            val month = when (parts[0].take(3).lowercase()) {
                "jan" -> 1L
                "feb" -> 2L
                "mar" -> 3L
                "apr" -> 4L
                "may" -> 5L
                "jun" -> 6L
                "jul" -> 7L
                "aug" -> 8L
                "sep" -> 9L
                "oct" -> 10L
                "nov" -> 11L
                "dec" -> 12L
                else -> 0L
            }
            val day = parts[1].filter { it.isDigit() }.toLongOrNull() ?: 0L
            if (month > 0L && day > 0L) {
                return 2026L * 100_000_000L + month * 1_000_000L + day * 10_000L
            }
        }
        return 0L
    }

    private fun handlePossibleStaleVersion(
        groupId: String,
        transactionId: String,
        err: Throwable,
        updateDraftEtag: Boolean = false,
    ) {
        if ((err as? com.cashbalancer.app.model.ApiError)?.status == 412) {
            val latest = api.getTransaction(groupId, transactionId)
            if (updateDraftEtag && latest != null) {
                val d = receiptDraft
                if (d != null && d.existingTransactionId == transactionId) {
                    receiptDraft = d.copy(existingEtag = latest.etag)
                }
            }
            bump()
        }
    }

    // --- Navigation ---

    fun backLabelFor(currentFallback: String = "Dashboard", avoidTitle: String? = null): String {
        val prev = backStack.lastOrNull() ?: return currentFallback
        return when (prev) {
            Screen.Dashboard -> "Dashboard"
            Screen.ActivityFeed -> "Activity"
            Screen.ReceiptExtractionReview -> "Review"
            Screen.ReceiptChooseGroup -> "Groups"
            Screen.ReceiptCreateGroup -> "People"
            is Screen.GroupSummary -> {
                val name = groupById(prev.groupId)?.name ?: "Group"
                if (avoidTitle != null && name.equals(avoidTitle, ignoreCase = true)) "Group" else name
            }
            is Screen.GroupSettings -> "Settings"
            else -> currentFallback
        }
    }

    fun cameFromGroup(groupId: String): Boolean =
        (backStack.lastOrNull() as? Screen.GroupSummary)?.groupId == groupId

    fun navigateTo(screen: Screen, pushBackStack: Boolean = true) {
        if (pushBackStack) {
            backStack.add(currentScreen)
        }
        currentScreen = screen
    }

    fun popBack() {
        if (backStack.isNotEmpty()) {
            currentScreen = backStack.removeAt(backStack.lastIndex)
        } else {
            currentScreen = if (api.currentUserId != null) Screen.Dashboard else Screen.Onboarding()
        }
    }

    fun resetTo(screen: Screen) {
        backStack.clear()
        currentScreen = screen
    }

    fun showToast(message: String) {
        toastMessage = message
    }

    fun clearToast() {
        toastMessage = null
    }

    fun showAlert(title: String, message: String) {
        alertTitle = title
        alertMessage = message
    }

    // --- Onboarding Actions ---

    fun requestOnboardingCode(countryCode: String, rawPhone: String): String? {
        val e164 = normalizePhoneE164(countryCode, rawPhone)
        val challenge = api.startPhoneVerification(e164).getOrElse { return it.message }
        activeChallenge = challenge
        val formattedDisplay = if (e164.startsWith("+1") && e164.length == 12) {
            formatE164ForDisplay(e164)
        } else {
            "$countryCode ${rawPhone.trim()}".trim()
        }
        currentScreen = Screen.Onboarding(
            step = OnboardingStep.VERIFY_PHONE,
            previousStep = OnboardingStep.WELCOME,
            phoneDisplay = formattedDisplay,
            phoneE164 = e164,
        )
        return null
    }

    fun checkUsernameAvailability(rawUsername: String): Result<Boolean> =
        api.checkUsernameAvailability(rawUsername)

    fun resendOnboardingCode(phoneE164: String): Result<PhoneVerificationChallenge> =
        api.startPhoneVerification(phoneE164).onSuccess {
            activeChallenge = it
        }

    fun startLinkPhone(rawPhone: String): Result<PhoneVerificationChallenge> {
        val trimmed = rawPhone.trim()
        val normalized = if (trimmed.startsWith("+")) {
            "+" + trimmed.filter { it.isDigit() }
        } else {
            normalizePhoneE164("+1", trimmed)
        }
        return api.startPhoneVerification(normalized)
    }

    fun confirmLinkPhone(verificationId: String, code: String): Result<PhoneVerificationResult> =
        api.confirmPhoneVerification(verificationId, code).onSuccess {
            bump()
        }

    fun skipPhoneSetupOnWelcome() {
        pendingVerifiedPhoneForRegistration = null
        currentScreen = Screen.Onboarding(
            step = OnboardingStep.REGISTRATION,
            previousStep = OnboardingStep.WELCOME,
        )
    }

    fun scrollBackOnboarding() {
        val cur = currentScreen as? Screen.Onboarding ?: return
        when (cur.step) {
            OnboardingStep.WELCOME -> Unit
            OnboardingStep.VERIFY_PHONE -> {
                activeChallenge = null
                currentScreen = Screen.Onboarding(
                    step = OnboardingStep.WELCOME,
                    previousStep = null,
                )
            }
            OnboardingStep.REGISTRATION -> {
                pendingVerifiedPhoneForRegistration = null
                if (cur.previousStep == OnboardingStep.VERIFY_PHONE) {
                    currentScreen = Screen.Onboarding(
                        step = OnboardingStep.VERIFY_PHONE,
                        previousStep = OnboardingStep.WELCOME,
                        phoneDisplay = cur.phoneDisplay,
                        phoneE164 = cur.phoneE164,
                    )
                } else {
                    currentScreen = Screen.Onboarding(
                        step = OnboardingStep.WELCOME,
                        previousStep = null,
                    )
                }
            }
        }
    }

    fun tearBackToWelcome() {
        activeChallenge = null
        pendingVerifiedPhoneForRegistration = null
        onboardingTearCounter++
        currentScreen = Screen.Onboarding(step = OnboardingStep.WELCOME, previousStep = null)
    }

    fun submitOnboardingCode(
        code: String,
        navigateImmediately: Boolean = true,
    ): String? {
        val challenge = activeChallenge ?: return "Request a verification code first."
        val res = api.confirmPhoneVerification(challenge.verificationId, code).getOrElse { return it.message }
        bump()
        when (res.outcome) {
            VerificationOutcome.SIGNED_IN,
            VerificationOutcome.LINKED -> {
                if (navigateImmediately) {
                    resetTo(Screen.Dashboard)
                }
            }
            VerificationOutcome.REGISTRATION_REQUIRED -> {
                pendingVerifiedPhoneForRegistration = challenge.phoneNumber
                val cur = currentScreen as? Screen.Onboarding
                currentScreen = Screen.Onboarding(
                    step = OnboardingStep.REGISTRATION,
                    previousStep = OnboardingStep.VERIFY_PHONE,
                    phoneDisplay = cur?.phoneDisplay.orEmpty(),
                    phoneE164 = challenge.phoneNumber,
                )
            }
        }
        return null
    }

    fun completeRegistration(
        name: String,
        username: String,
        hasPhoto: Boolean,
        avatarColorIndex: Int,
        navigateImmediately: Boolean = true,
    ): String? {
        api.registerUser(
            name = name,
            username = username,
            verifiedPhoneE164 = pendingVerifiedPhoneForRegistration,
            hasPhoto = hasPhoto,
            avatarColorIndex = avatarColorIndex,
        ).getOrElse { return it.message }
        pendingVerifiedPhoneForRegistration = null
        activeChallenge = null
        resetOnboardingDraftInputs()
        bump()
        if (navigateImmediately) {
            resetTo(Screen.Dashboard)
        }
        return null
    }

    private fun resetOnboardingDraftInputs() {
        onboardingDialIndex = 0
        onboardingPhoneInput = ""
        onboardingFullName = ""
        onboardingUsername = ""
        onboardingHasPhoto = false
        onboardingAvatarColorIdx = 0
    }

    fun finishOnboardingToDashboard() {
        resetTo(Screen.Dashboard)
    }

    // --- Invitations & Groups ---

    fun acceptGroupInvitation(invitation: GroupInvitation) {
        api.acceptInvitation(invitation.invitationId)
            .onSuccess { joined ->
                bump()
                showToast("Joined ${joined.name}")
                if (invitation.transactionId != null) {
                    navigateTo(Screen.TransactionDetail(joined.groupId, invitation.transactionId))
                }
            }
            .onFailure { showAlert("Could not join group", it.message ?: "Invitation error") }
    }

    fun rejectGroupInvitation(invitation: GroupInvitation) {
        api.rejectInvitation(invitation.invitationId)
            .onSuccess {
                bump()
                showToast("Invitation dismissed")
            }
    }

    fun createNewGroup(
        name: String,
        currency: String,
        selectedParticipants: List<Participant>,
        artwork: GroupArtworkPreset = GroupArtworkPreset.HOME_ROOMMATES,
    ) {
        api.createGroup(
            name = name,
            currency = currency,
            initialPlaceholdersOrContacts = selectedParticipants,
            artwork = artwork,
        ).onSuccess { group ->
            showCreateGroupModal = false
            bump()
            showToast("Created ${group.name}")
            navigateTo(Screen.GroupSummary(group.groupId))
        }.onFailure {
            showAlert("Could not create group", it.message ?: "Validation failed")
        }
    }

    fun updateGroupDetails(
        groupId: String,
        name: String,
        description: String,
        artwork: GroupArtworkPreset?,
    ) {
        api.updateGroup(
            groupId = groupId,
            name = name,
            description = description,
            clearDescription = description.isBlank(),
            artwork = artwork,
        ).onSuccess {
            bump()
            showToast("Saved changes")
            popBack()
        }.onFailure {
            showAlert("Could not update group", it.message ?: "Error")
        }
    }

    fun toggleSimplifyPayments(groupId: String) {
        val g = groupById(groupId) ?: return
        api.updateGroup(groupId = groupId, simplifyPayments = !g.settings.simplifyPayments)
            .onSuccess { bump() }
            .onFailure { showAlert("Cannot change setting", it.message ?: "Conflict") }
    }

    fun toggleArchiveGroup(groupId: String) {
        val g = groupById(groupId) ?: return
        val targetArchive = !g.archived
        api.setGroupArchived(groupId, targetArchive)
            .onSuccess {
                bump()
                showToast(if (targetArchive) "Archived ${g.name}" else "Unarchived ${g.name}")
                if (targetArchive) resetTo(Screen.Dashboard)
            }
            .onFailure { showAlert("Cannot archive group", it.message ?: "Settle balances first.") }
    }

    fun leaveGroup(groupId: String) {
        val g = groupById(groupId) ?: return
        api.leaveGroup(groupId)
            .onSuccess {
                bump()
                showToast("Left ${g.name}")
                resetTo(Screen.Dashboard)
            }
            .onFailure { showAlert("Cannot leave group", it.message ?: "Balances must be settled first.") }
    }

    fun addMemberAndOptionalInvite(
        groupId: String,
        name: String,
        phoneOrUsername: String = "",
    ) {
        api.addPlaceholder(groupId, name)
            .onSuccess { placeholder ->
                val target = phoneOrUsername.trim()
                val hasLetters = target.any { it.isLetter() }
                val digitsOnly = target.filter { it.isDigit() }
                val looksLikePhone = target.startsWith("+") || (!target.startsWith("@") && !hasLetters && digitsOnly.length >= 7)
                val phone = if (looksLikePhone) {
                    if (target.startsWith("+")) "+" + digitsOnly else normalizePhoneE164("+1", target)
                } else null
                val uname = if (!looksLikePhone && target.isNotEmpty()) target.removePrefix("@").lowercase() else null

                api.issueInvitation(
                    groupId = groupId,
                    participantId = placeholder.participantId,
                    phoneNumber = phone,
                    username = uname,
                ).onSuccess { inv ->
                    bump()
                    showInvitationSheet = inv
                }.onFailure { err ->
                    bump()
                    showAlert("Added ${placeholder.name}, but could not create invite", err.message ?: "Check the phone or username.")
                }
            }
            .onFailure { showAlert("Could not add member", it.message ?: "Error") }
    }

    fun renamePlaceholderMember(groupId: String, participantId: String, newName: String) {
        api.renamePlaceholder(groupId, participantId, newName)
            .onSuccess {
                bump()
                showToast("Renamed to ${it.name}")
            }
            .onFailure { showAlert("Cannot rename", it.message ?: "Error") }
    }

    fun removePlaceholderMember(groupId: String, participantId: String) {
        api.removePlaceholder(groupId, participantId)
            .onSuccess {
                bump()
                showToast("Removed member")
            }
            .onFailure { showAlert("Cannot remove member", it.message ?: "Balances must be zero.") }
    }

    fun openPlaceholderInviteLink(groupId: String, participantId: String, transactionId: String? = null) {
        api.issueInvitation(groupId, participantId, transactionId = transactionId)
            .onSuccess { inv ->
                bump()
                showInvitationSheet = inv
            }
            .onFailure { showAlert("Could not create link", it.message ?: "Error") }
    }

    fun revokeInvitation(groupId: String, participantId: String) {
        api.revokeInvitation(groupId, participantId)
            .onSuccess {
                bump()
                showInvitationSheet = null
                showToast("Invite link revoked")
            }
            .onFailure { showAlert("Could not revoke link", it.message ?: "Error") }
    }

    // --- Expense & Settlement Sheets ---

    fun openAddExpenseSheet(groupId: String, initialTab: SplitTab = SplitTab.FULL_BILL) {
        editingSimpleExpense = null
        addExpenseInitialTab = initialTab
        showAddExpenseForGroupId = groupId
    }

    fun openEditSimpleExpenseSheet(groupId: String, expense: Transaction.Expense) {
        editingSimpleExpense = EditingSimpleExpenseContext(groupId = groupId, expense = expense)
        addExpenseInitialTab = SplitTab.FULL_BILL
        showAddExpenseForGroupId = groupId
    }

    fun dismissAddExpenseSheet() {
        showAddExpenseForGroupId = null
        editingSimpleExpense = null
    }

    fun openSettleUpSheet(groupId: String, prefill: SettleUpPrefill? = null) {
        editingSettlement = null
        val resolvedPrefill = prefill ?: run {
            val g = groupById(groupId)
            val uid = currentUserId
            val myFirstObligation = g?.paymentObligations?.firstOrNull {
                it.fromParticipantId == uid || it.toParticipantId == uid
            } ?: g?.paymentObligations?.firstOrNull()
            myFirstObligation?.let {
                SettleUpPrefill(
                    groupId = groupId,
                    fromParticipantId = it.fromParticipantId,
                    toParticipantId = it.toParticipantId,
                    amountMinor = it.amountMinor,
                )
            }
        }
        settleUpPrefill = resolvedPrefill
        showSettleUpForGroupId = groupId
    }

    fun openEditSettlementSheet(groupId: String, settlement: Transaction.Settlement) {
        editingSettlement = EditingSettlementContext(groupId = groupId, settlement = settlement)
        settleUpPrefill = null
        showSettleUpForGroupId = groupId
    }

    fun dismissSettleUpSheet() {
        showSettleUpForGroupId = null
        settleUpPrefill = null
        editingSettlement = null
    }

    fun openSettleUpFromObligation(groupId: String, obligation: PaymentObligation) {
        openSettleUpSheet(
            groupId = groupId,
            prefill = SettleUpPrefill(
                groupId = groupId,
                fromParticipantId = obligation.fromParticipantId,
                toParticipantId = obligation.toParticipantId,
                amountMinor = obligation.amountMinor,
            ),
        )
    }

    fun submitSimpleExpense(
        groupId: String,
        title: String,
        totalMinor: Long,
        payerId: String,
        participantIds: List<String>,
        split: Split,
        originalCurrency: String? = null,
        originalTotalMinor: Long? = null,
    ) {
        api.createExpense(
            groupId = groupId,
            title = title,
            totalMinor = totalMinor,
            originalCurrency = originalCurrency,
            originalTotalMinor = originalTotalMinor,
            payers = mapOf(payerId to totalMinor),
            participantIds = participantIds,
            itemizationMode = ItemizationMode.NONE,
            split = split,
        ).onSuccess {
            dismissAddExpenseSheet()
            bump()
            showToast("Added ${it.title}")
        }.onFailure {
            showAlert("Could not save expense", it.message ?: "Validation error")
        }
    }

    fun submitUpdatedSimpleExpense(
        groupId: String,
        existing: Transaction.Expense,
        title: String,
        totalMinor: Long,
        payerId: String,
        participantIds: List<String>,
        split: Split,
        originalCurrency: String? = null,
        originalTotalMinor: Long? = null,
    ) {
        api.updateExpense(
            groupId = groupId,
            transactionId = existing.transactionId,
            ifMatchEtag = existing.etag,
            title = title,
            totalMinor = totalMinor,
            originalCurrency = originalCurrency,
            originalTotalMinor = originalTotalMinor,
            payers = mapOf(payerId to totalMinor),
            participantIds = participantIds,
            itemizationMode = ItemizationMode.NONE,
            split = split,
            items = emptyList(),
            adjustments = Adjustments(),
            hasReceiptImage = false,
        ).onSuccess {
            dismissAddExpenseSheet()
            bump()
            showToast("Updated ${it.title}")
        }.onFailure {
            handlePossibleStaleVersion(groupId, existing.transactionId, it)
            showAlert("Could not update expense", it.message ?: "Validation error")
        }
    }

    fun submitManualAllocatedExpense(
        groupId: String,
        title: String,
        totalMinor: Long,
        payerId: String,
        participantIds: List<String>,
        items: List<ExpenseItem>,
        adjustments: Adjustments,
        originalCurrency: String? = null,
        originalTotalMinor: Long? = null,
    ) {
        api.createExpense(
            groupId = groupId,
            title = title,
            totalMinor = totalMinor,
            originalCurrency = originalCurrency,
            originalTotalMinor = originalTotalMinor,
            payers = mapOf(payerId to totalMinor),
            participantIds = participantIds,
            itemizationMode = ItemizationMode.ALLOCATED,
            items = items,
            adjustments = adjustments,
            hasReceiptImage = false,
            transactionId = generateClientUuid(),
        ).onSuccess { created ->
            val uid = currentUserId
            if (uid.isNotBlank() && uid in participantIds) {
                api.markReviewed(groupId, created.transactionId, created.etag)
            }
            dismissAddExpenseSheet()
            bump()
            showToast("Added ${created.title}")
        }.onFailure {
            showAlert("Could not save itemized expense", it.message ?: "Validation error")
        }
    }

    fun submitSettlement(
        groupId: String,
        fromParticipantId: String,
        toParticipantId: String,
        totalMinor: Long,
        paymentMethod: String,
        originalCurrency: String? = null,
        originalTotalMinor: Long? = null,
    ) {
        api.createSettlement(
            groupId = groupId,
            fromParticipantId = fromParticipantId,
            toParticipantId = toParticipantId,
            totalMinor = totalMinor,
            paymentMethod = paymentMethod,
            originalCurrency = originalCurrency,
            originalTotalMinor = originalTotalMinor,
        ).onSuccess {
            dismissSettleUpSheet()
            bump()
            showToast("Payment recorded")
        }.onFailure {
            showAlert("Could not record payment", it.message ?: "Validation error")
        }
    }

    fun submitUpdatedSettlement(
        groupId: String,
        existing: Transaction.Settlement,
        fromParticipantId: String,
        toParticipantId: String,
        totalMinor: Long,
        paymentMethod: String,
        originalCurrency: String? = null,
        originalTotalMinor: Long? = null,
    ) {
        api.updateSettlement(
            groupId = groupId,
            transactionId = existing.transactionId,
            ifMatchEtag = existing.etag,
            fromParticipantId = fromParticipantId,
            toParticipantId = toParticipantId,
            totalMinor = totalMinor,
            paymentMethod = paymentMethod,
            occurredAt = existing.occurredAt,
            originalCurrency = originalCurrency,
            originalTotalMinor = originalTotalMinor,
        ).onSuccess {
            dismissSettleUpSheet()
            bump()
            showToast("Payment updated")
        }.onFailure {
            handlePossibleStaleVersion(groupId, existing.transactionId, it)
            showAlert("Could not update payment", it.message ?: "Validation error")
        }
    }

    // --- Receipt Capture & 3-Step Flow ---

    fun currentScannerSample(): ScannedReceiptSample =
        OnDeviceReceiptSamples.samples[selectedSampleIndex.mod(OnDeviceReceiptSamples.samples.size)]

    fun cycleScannerSample() {
        selectedSampleIndex = (selectedSampleIndex + 1) % OnDeviceReceiptSamples.samples.size
    }

    fun onReceiptPhotoCaptured(image: CapturedReceiptImage, preselectedGroupId: String?) {
        pendingCapturedReceiptImage = image
        navigateTo(Screen.ReceiptProcessing(preselectedGroupId), pushBackStack = false)
    }

    fun downloadReceiptImageBytes(imageUrl: String?): ByteArray? {
        if (imageUrl.isNullOrBlank()) return null
        return api.downloadImage(imageUrl).getOrNull()
    }

    fun uploadReceiptImageForExpense(
        groupId: String,
        transactionId: String,
        jpegBytes: ByteArray,
    ): Result<Transaction.Expense> {
        val current = api.getTransaction(groupId, transactionId) as? Transaction.Expense
            ?: return Result.failure(com.cashbalancer.app.model.ApiError(404, "NOT_FOUND", "Expense not found."))
        return api.putReceiptImage(groupId, transactionId, current.etag, jpegBytes).mapCatching {
            bump()
            api.getTransaction(groupId, transactionId) as? Transaction.Expense
                ?: throw com.cashbalancer.app.model.ApiError(404, "NOT_FOUND", "Expense not found after upload.")
        }
    }

    fun removeReceiptImageFromExpense(
        groupId: String,
        transactionId: String,
    ): Result<Transaction.Expense> {
        val current = api.getTransaction(groupId, transactionId) as? Transaction.Expense
            ?: return Result.failure(com.cashbalancer.app.model.ApiError(404, "NOT_FOUND", "Expense not found."))
        return api.deleteReceiptImage(groupId, transactionId, current.etag).mapCatching {
            bump()
            api.getTransaction(groupId, transactionId) as? Transaction.Expense
                ?: throw com.cashbalancer.app.model.ApiError(404, "NOT_FOUND", "Expense not found after delete.")
        }
    }

    fun startScannedReceiptDraft(
        preselectedGroupId: String?,
        manualBlank: Boolean = false,
        capturedImage: CapturedReceiptImage? = null,
        pipelineResult: ReceiptPipelineResult? = null,
    ) {
        val effectiveImage = if (manualBlank) null else capturedImage
        pendingCapturedReceiptImage = null

        val uid = currentUserId
        val meProfile = profile
        val meParticipant = Participant(
            participantId = uid,
            name = meProfile?.name ?: "You",
            placeholder = false,
            active = true,
            hasPhoto = meProfile?.hasPhoto ?: false,
            avatarColorIndex = meProfile?.avatarColorIndex ?: 0,
        )
        val existingGroups = activeGroups()
        val boundGroup = preselectedGroupId?.let { groupById(it) } ?: existingGroups.firstOrNull()
        val groupCurrency = boundGroup?.currency ?: "USD"
        val sample = currentScannerSample()
        val mapped = if (!manualBlank && pipelineResult != null) {
            ReceiptFallbackPipeline.mapToExpenseFields(pipelineResult)
        } else {
            null
        }
        val isRealPhotoWithoutOcr =
            mapped == null && effectiveImage != null && effectiveImage.source != ReceiptImageSource.SAMPLE

        val items = when {
            manualBlank -> listOf(
                ExpenseItem(
                    itemId = generateClientUuid(),
                    title = "Item 1",
                    amountMinor = 1500L,
                )
            )
            mapped != null -> mapped.items
            isRealPhotoWithoutOcr -> listOf(
                ExpenseItem(
                    itemId = generateClientUuid(),
                    title = "Item 1",
                    amountMinor = 1500L,
                    needsCheck = true,
                )
            )
            else -> sample.items.map { it.copy(itemId = generateClientUuid(), ratios = emptyMap()) }
        }

        val initialParticipants = boundGroup?.activeMemberIds ?: listOf(uid)
        val title = when {
            manualBlank || isRealPhotoWithoutOcr -> "Receipt"
            mapped != null -> mapped.title
            else -> sample.merchantTitle
        }
        val detectedCurr = mapped?.detectedCurrency?.takeIf { !it.equals(groupCurrency, ignoreCase = true) }
        val resolvedOrigCurr: String?
        val resolvedFxRate: Double
        if (detectedCurr != null) {
            val rateRes = api.getExchangeRate(detectedCurr, groupCurrency)
            if (rateRes.isSuccess) {
                resolvedOrigCurr = detectedCurr
                resolvedFxRate = rateRes.getOrThrow().rate
            } else {
                resolvedOrigCurr = null
                resolvedFxRate = 1.0
            }
        } else {
            resolvedOrigCurr = null
            resolvedFxRate = 1.0
        }

        preselectedReceiptGroupId = preselectedGroupId?.takeIf { groupById(it) != null }

        receiptDraft = ReceiptDraft(
            groupId = boundGroup?.groupId.orEmpty(),
            newGroupName = title,
            newGroupCurrency = groupCurrency,
            newGroupPeople = listOf(meParticipant),
            title = title,
            occurredAt = mapped?.occurredAt ?: "Today",
            currency = groupCurrency,
            originalCurrency = resolvedOrigCurr,
            exchangeRate = resolvedFxRate,
            payerId = uid,
            participantIds = initialParticipants,
            items = items,
            taxMinor = when {
                manualBlank || isRealPhotoWithoutOcr -> 0L
                mapped != null -> mapped.taxMinor
                else -> sample.taxMinor
            },
            tipMinor = when {
                manualBlank || isRealPhotoWithoutOcr -> 0L
                mapped != null -> mapped.tipMinor
                else -> sample.tipMinor
            },
            discountMinor = mapped?.discountMinor ?: 0L,
            hasReceiptImage = !manualBlank,
            receiptImageBytes = effectiveImage?.jpegBytes,
            receiptImageSource = effectiveImage?.source,
            extractionMeta = mapped?.meta,
        )
        navigateTo(Screen.ReceiptExtractionReview, pushBackStack = false)
    }

    fun openExpenseInReceiptEditor(groupId: String, expense: Transaction.Expense) {
        val group = groupById(groupId) ?: return
        if (expense.itemizationMode == ItemizationMode.NONE && !expense.hasReceiptImage) {
            openEditSimpleExpenseSheet(groupId, expense)
            return
        }
        val splitTab = if (expense.itemizationMode == ItemizationMode.ALLOCATED) SplitTab.BY_ITEM else SplitTab.FULL_BILL
        val fullMode = when (val s = expense.split) {
            is Split.Amounts -> FullBillMode.AMOUNT
            is Split.Ratios -> {
                val distinctPositive = s.ratios.values.filter { it > 0L }.distinct()
                if (distinctPositive.size <= 1 && s.ratios.keys.containsAll(expense.participantIds)) FullBillMode.EVEN
                else FullBillMode.RATIO
            }
            null -> FullBillMode.EVEN
        }
        val ratios = (expense.split as? Split.Ratios)?.ratios ?: expense.participantIds.associateWith { 1L }
        val amounts = (expense.split as? Split.Amounts)?.amountsMinor
            ?: expense.shares.associate { it.participantId to it.amountMinor }

        val rate = if (expense.originalCurrency != null && expense.originalTotalMinor != null && expense.originalTotalMinor > 0L) {
            AllocationEngine.impliedMajorRate(
                fromMinor = expense.originalTotalMinor,
                fromCurrency = expense.originalCurrency,
                toMinor = expense.totalMinor,
                toCurrency = group.currency,
            )
        } else 1.0

        receiptDraft = ReceiptDraft(
            existingTransactionId = expense.transactionId,
            existingEtag = expense.etag,
            groupId = group.groupId,
            newGroupName = group.name,
            newGroupCurrency = group.currency,
            title = expense.title,
            occurredAt = expense.occurredAt,
            currency = group.currency,
            originalCurrency = expense.originalCurrency,
            exchangeRate = rate,
            payerId = expense.primaryPayerId,
            participantIds = expense.participantIds,
            items = expense.items.ifEmpty {
                listOf(ExpenseItem(itemId = generateClientUuid(), title = expense.title, amountMinor = expense.totalMinor))
            },
            taxMinor = expense.adjustments.taxMinor,
            tipMinor = expense.adjustments.tipMinor,
            discountMinor = expense.adjustments.discountMinor,
            splitTab = splitTab,
            fullBillMode = fullMode,
            ratioWeights = ratios,
            customAmountsMinor = amounts,
            hasReceiptImage = expense.hasReceiptImage,
        )
        shouldAnimateCheckmark = false
        navigateTo(Screen.ReceiptAssign)
    }

    fun openNewDraftItemSheet() {
        isAddingNewDraftItem = true
        editingDraftItem = ExpenseItem(
            itemId = generateClientUuid(),
            title = "",
            amountMinor = 0L,
            quantity = 1,
        )
    }

    fun openEditDraftItemSheet(item: ExpenseItem) {
        isAddingNewDraftItem = false
        editingDraftItem = item
    }

    fun dismissDraftItemSheet() {
        editingDraftItem = null
        isAddingNewDraftItem = false
    }

    fun saveDraftItemFromSheet(title: String, amountMinor: Long, quantity: Int) {
        val d = receiptDraft ?: run {
            dismissDraftItemSheet()
            return
        }
        val item = editingDraftItem ?: return
        val cleanTitle = title.trim().ifEmpty { "Item ${d.items.size + 1}" }
        val updated = item.copy(
            title = cleanTitle,
            amountMinor = amountMinor.coerceAtLeast(0L),
            quantity = quantity.coerceIn(1, 99),
            needsCheck = false,
        )
        receiptDraft = if (isAddingNewDraftItem) {
            d.copy(items = d.items + updated)
        } else {
            d.copy(items = d.items.map { if (it.itemId == updated.itemId) updated else it })
        }
        dismissDraftItemSheet()
    }

    fun addDraftItem(title: String, amountMinor: Long) {
        val d = receiptDraft ?: return
        val newItem = ExpenseItem(
            itemId = generateClientUuid(),
            title = title.trim().ifEmpty { "Item ${d.items.size + 1}" },
            amountMinor = amountMinor.coerceAtLeast(0L),
        )
        receiptDraft = d.copy(items = d.items + newItem)
    }

    fun updateDraftItem(updated: ExpenseItem) {
        val d = receiptDraft ?: return
        receiptDraft = d.copy(items = d.items.map { if (it.itemId == updated.itemId) updated else it })
    }

    fun deleteDraftItem(itemId: String) {
        val d = receiptDraft ?: return
        if (d.items.size <= 1) {
            showToast("A receipt needs at least one item")
            return
        }
        receiptDraft = d.copy(items = d.items.filterNot { it.itemId == itemId })
    }

    fun unrollDraftItem(item: ExpenseItem) {
        val d = receiptDraft ?: return
        val qty = item.quantity.coerceAtLeast(2)
        val base = item.amountMinor / qty
        val rem = (item.amountMinor - base * qty).toInt()
        val splitItems = (0 until qty).map { idx ->
            ExpenseItem(
                itemId = generateClientUuid(),
                title = "${item.title.trim().ifEmpty { "Item" }} (${idx + 1}/$qty)",
                amountMinor = base + if (idx < rem) 1L else 0L,
            )
        }
        val nextItems = if (isAddingNewDraftItem) {
            d.items + splitItems
        } else {
            d.items.flatMap { if (it.itemId == item.itemId) splitItems else listOf(it) }
        }
        receiptDraft = d.copy(items = nextItems)
        dismissDraftItemSheet()
        showToast("Split into $qty separate items")
    }

    fun selectDraftGroup(groupId: String) {
        val d = receiptDraft ?: return
        val group = groupById(groupId) ?: return
        val billCurr = d.originalCurrency ?: d.currency
        val nextOrig = billCurr.takeIf { !it.equals(group.currency, ignoreCase = true) }
        val nextRate = if (nextOrig != null) exchangeRate(nextOrig, group.currency) else 1.0
        receiptDraft = d.copy(
            groupId = group.groupId,
            currency = group.currency,
            originalCurrency = nextOrig,
            exchangeRate = nextRate,
            participantIds = group.activeMemberIds,
            evenExcludedIds = emptySet(),
        )
    }

    fun toggleDraftEvenParticipant(participantId: String) {
        val d = receiptDraft ?: return
        val currentlyIncluded = d.participantIds.filter { it !in d.evenExcludedIds }
        val nextExcluded = if (participantId in d.evenExcludedIds) {
            d.evenExcludedIds - participantId
        } else {
            if (currentlyIncluded.size > 1) d.evenExcludedIds + participantId else d.evenExcludedIds
        }
        receiptDraft = d.copy(evenExcludedIds = nextExcluded)
    }

    fun toggleDraftItemAssignee(itemId: String, participantId: String) {
        val d = receiptDraft ?: return
        receiptDraft = d.copy(
            items = d.items.map { item ->
                if (item.itemId != itemId) item
                else {
                    val nextRatios = if (participantId in item.ratios) {
                        item.ratios - participantId
                    } else {
                        item.ratios + (participantId to 1L)
                    }
                    item.copy(ratios = nextRatios)
                }
            }
        )
    }

    fun setAllDraftItemAssignees(itemId: String, selectAll: Boolean) {
        val d = receiptDraft ?: return
        val nextRatios = if (selectAll) d.participantIds.associateWith { 1L } else emptyMap()
        receiptDraft = d.copy(
            items = d.items.map { item ->
                if (item.itemId == itemId) item.copy(ratios = nextRatios) else item
            }
        )
    }

    fun setDraftSplitTab(tab: SplitTab) {
        val d = receiptDraft ?: return
        val defaultWeights = d.participantIds.associateWith { d.ratioWeights[it] ?: 1L }
        val evenShares = AllocationEngine.splitEqually(d.totalInGroupCurrencyMinor, d.participantIds)
        val currentCustomSum = d.customAmountsMinor.values.sum()
        receiptDraft = d.copy(
            splitTab = tab,
            ratioWeights = defaultWeights,
            customAmountsMinor = if (d.customAmountsMinor.isEmpty() || currentCustomSum != d.totalInGroupCurrencyMinor) {
                evenShares
            } else d.customAmountsMinor,
        )
    }

    fun setDraftFullBillMode(mode: FullBillMode) {
        val d = receiptDraft ?: return
        val evenShares = AllocationEngine.splitEqually(d.totalInGroupCurrencyMinor, d.participantIds)
        receiptDraft = d.copy(
            fullBillMode = mode,
            customAmountsMinor = if (mode == FullBillMode.AMOUNT && d.customAmountsMinor.values.sum() != d.totalInGroupCurrencyMinor) {
                evenShares
            } else d.customAmountsMinor,
        )
    }

    fun adjustDraftRatio(participantId: String, delta: Long) {
        val d = receiptDraft ?: return
        val cur = d.ratioWeights[participantId] ?: 1L
        val next = (cur + delta).coerceIn(0L, 99L)
        receiptDraft = d.copy(ratioWeights = d.ratioWeights + (participantId to next))
    }

    fun updateDraftCustomAmount(participantId: String, amountMinor: Long) {
        val d = receiptDraft ?: return
        receiptDraft = d.copy(
            customAmountsMinor = d.customAmountsMinor + (participantId to amountMinor.coerceAtLeast(0L))
        )
    }

    fun setDraftOriginalCurrency(newOrigCurrency: String?) {
        val d = receiptDraft ?: return
        if (newOrigCurrency == null || newOrigCurrency == d.currency) {
            receiptDraft = d.copy(originalCurrency = null, exchangeRate = 1.0)
        } else {
            api.getExchangeRate(newOrigCurrency, d.currency)
                .onSuccess { ex ->
                    receiptDraft = d.copy(originalCurrency = newOrigCurrency, exchangeRate = ex.rate)
                }
                .onFailure {
                    showAlert("Exchange rate unavailable", it.message ?: "Could not fetch exchange rate.")
                }
        }
    }

    fun saveReceiptDraft() {
        val d = receiptDraft ?: return
        val isEditingExisting = d.existingTransactionId != null
        commitReceiptDraft(d)
            .onSuccess { (group, savedExpense) ->
                bump()
                lastSavedReceiptContext = group.groupId to savedExpense.transactionId
                if (isEditingExisting) {
                    receiptDraft = null
                    showToast("Updated ${savedExpense.title}")
                    popBack()
                } else {
                    shouldAnimateCheckmark = true
                    navigateTo(Screen.ReceiptConfirmation, pushBackStack = false)
                }
            }
            .onFailure {
                if (d.existingTransactionId != null) {
                    handlePossibleStaleVersion(d.groupId, d.existingTransactionId, it, updateDraftEtag = true)
                }
                showAlert("Could not save receipt", it.message ?: "Check fields and try again.")
            }
    }

    /**
     * Multi-step client orchestration for saving a 3-step receipt draft via standard API calls.
     */
    private fun commitReceiptDraft(draft: ReceiptDraft): Result<Pair<Group, Transaction.Expense>> {
        val uid = currentUserId.ifBlank {
            return Result.failure(com.cashbalancer.app.model.ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        }

        // 1. Resolve or create target group
        val targetGroup: Group = if (draft.groupId.isNotBlank()) {
            api.getGroup(draft.groupId)
                ?: return Result.failure(com.cashbalancer.app.model.ApiError(404, "NOT_FOUND", "Selected group not found."))
        } else {
            api.createGroup(
                name = draft.newGroupName.trim().ifEmpty { draft.title },
                currency = draft.newGroupCurrency,
                initialPlaceholdersOrContacts = draft.newGroupPeople,
                artwork = GroupArtworkPreset.CITY_DINING,
            ).getOrElse { return Result.failure(it) }
        }

        val resolvedParticipantIds = if (draft.groupId.isNotBlank()) {
            val base = draft.participantIds.filter { pid -> targetGroup.activeMembers.any { it.participantId == pid } }
                .ifEmpty { listOf(uid) }
            if (draft.splitTab == SplitTab.FULL_BILL && draft.fullBillMode == FullBillMode.EVEN) {
                base.filter { it !in draft.evenExcludedIds }.ifEmpty { base }
            } else {
                base
            }
        } else {
            val base = targetGroup.activeMemberIds
            if (draft.splitTab == SplitTab.FULL_BILL && draft.fullBillMode == FullBillMode.EVEN) {
                val excludedRemapped = draft.evenExcludedIds.mapNotNull { tempId ->
                    if (tempId == uid) uid
                    else {
                        val tempPerson = draft.newGroupPeople.firstOrNull { it.participantId == tempId }
                        targetGroup.activeMembers.firstOrNull {
                            it.participantId != uid && tempPerson != null && it.name.equals(tempPerson.name, ignoreCase = true)
                        }?.participantId
                    }
                }.toSet()
                base.filter { it !in excludedRemapped }.ifEmpty { base }
            } else {
                base
            }
        }

        val idRemap: Map<String, String> = if (draft.groupId.isNotBlank()) {
            emptyMap()
        } else {
            val draftPeopleById = draft.newGroupPeople.associateBy { it.participantId }
            buildMap {
                put(uid, uid)
                for ((tempId, tempPerson) in draftPeopleById) {
                    val created = targetGroup.activeMembers.firstOrNull {
                        it.participantId != uid && it.name.equals(tempPerson.name, ignoreCase = true)
                    }
                    if (created != null) put(tempId, created.participantId)
                }
            }
        }

        fun remapId(id: String): String = idRemap[id] ?: id

        val finalPayerId = remapId(draft.payerId).let { pid ->
            if (targetGroup.activeMemberIds.contains(pid)) pid else uid
        }
        val totalMinor = draft.totalInGroupCurrencyMinor
        val mode = if (draft.splitTab == SplitTab.BY_ITEM) ItemizationMode.ALLOCATED else ItemizationMode.INFORMATIONAL

        val remappedItems = draft.items.map { item ->
            item.copy(
                ratios = if (mode == ItemizationMode.ALLOCATED) {
                    item.ratios.entries
                        .map { remapId(it.key) to it.value }
                        .filter { it.first in resolvedParticipantIds && it.second > 0L }
                        .toMap()
                } else emptyMap()
            )
        }

        val topSplit: Split? = if (mode == ItemizationMode.INFORMATIONAL) {
            when (draft.fullBillMode) {
                FullBillMode.EVEN ->
                    Split.Ratios(resolvedParticipantIds.associateWith { 1L })
                FullBillMode.RATIO -> {
                    val weights = resolvedParticipantIds.associateWith { pid ->
                        val origKey = idRemap.entries.firstOrNull { it.value == pid }?.key ?: pid
                        (draft.ratioWeights[pid] ?: draft.ratioWeights[origKey] ?: 1L).coerceAtLeast(0L)
                    }.filterValues { it > 0L }
                    if (weights.isEmpty()) {
                        return Result.failure(com.cashbalancer.app.model.ApiError(422, "VALIDATION_ERROR", "Assign at least 1 share."))
                    }
                    Split.Ratios(weights)
                }
                FullBillMode.AMOUNT -> {
                    val amounts = resolvedParticipantIds.associateWith { pid ->
                        val origKey = idRemap.entries.firstOrNull { it.value == pid }?.key ?: pid
                        (draft.customAmountsMinor[pid] ?: draft.customAmountsMinor[origKey] ?: 0L).coerceAtLeast(0L)
                    }
                    Split.Amounts(amounts)
                }
            }
        } else null

        val adjustments = Adjustments(
            taxMinor = draft.taxMinor,
            tipMinor = draft.tipMinor,
            discountMinor = draft.discountMinor,
        )
        val origCurr = draft.originalCurrency?.takeIf { it != targetGroup.currency }
        val origTotal = if (origCurr != null) draft.billTotalInReceiptCurrencyMinor else null

        val savedExpenseResult = if (draft.existingTransactionId != null && draft.existingEtag != null && draft.groupId == targetGroup.groupId) {
            api.updateExpense(
                groupId = targetGroup.groupId,
                transactionId = draft.existingTransactionId,
                ifMatchEtag = draft.existingEtag,
                title = draft.title,
                totalMinor = totalMinor,
                originalCurrency = origCurr,
                originalTotalMinor = origTotal,
                payers = mapOf(finalPayerId to totalMinor),
                participantIds = resolvedParticipantIds,
                itemizationMode = mode,
                split = topSplit,
                items = remappedItems,
                adjustments = adjustments,
                hasReceiptImage = draft.hasReceiptImage,
            ).mapCatching { updated ->
                if (draft.receiptImageBytes != null) {
                    api.putReceiptImage(
                        groupId = targetGroup.groupId,
                        transactionId = updated.transactionId,
                        ifMatchEtag = updated.etag,
                        jpegBytes = draft.receiptImageBytes,
                    ).getOrThrow()
                    (api.getTransaction(targetGroup.groupId, updated.transactionId) as? Transaction.Expense) ?: updated
                } else {
                    updated
                }
            }
        } else {
            api.createExpense(
                groupId = targetGroup.groupId,
                title = draft.title,
                totalMinor = totalMinor,
                occurredAt = draft.occurredAt,
                originalCurrency = origCurr,
                originalTotalMinor = origTotal,
                payers = mapOf(finalPayerId to totalMinor),
                participantIds = resolvedParticipantIds,
                itemizationMode = mode,
                split = topSplit,
                items = remappedItems,
                adjustments = adjustments,
                hasReceiptImage = draft.hasReceiptImage && draft.receiptImageBytes == null,
                transactionId = generateClientUuid(),
            ).mapCatching { created ->
                val etagAfterImage = if (draft.receiptImageBytes != null) {
                    api.putReceiptImage(
                        groupId = targetGroup.groupId,
                        transactionId = created.transactionId,
                        ifMatchEtag = created.etag,
                        jpegBytes = draft.receiptImageBytes,
                    ).getOrThrow()
                } else {
                    created.etag
                }
                val latestCreated = (api.getTransaction(targetGroup.groupId, created.transactionId) as? Transaction.Expense)
                    ?: created.copy(etag = etagAfterImage)
                // Per OpenAPI, createExpense leaves reviewedBy empty; explicitly mark the creator reviewed.
                if (mode == ItemizationMode.ALLOCATED && uid in resolvedParticipantIds) {
                    api.markReviewed(targetGroup.groupId, latestCreated.transactionId, latestCreated.etag)
                        .getOrDefault(latestCreated)
                } else {
                    latestCreated
                }
            }
        }

        return savedExpenseResult.map { exp ->
            val refreshedGroup = api.getGroup(targetGroup.groupId) ?: targetGroup
            refreshedGroup to exp
        }
    }

    // --- Reopened Detail & Collaboration ---

    fun toggleClaimItemOnSavedExpense(groupId: String, expense: Transaction.Expense, itemId: String, participantId: String = currentUserId) {
        val updatedItems = expense.items.map { item ->
            if (item.itemId != itemId) item
            else {
                val next = if (participantId in item.ratios) item.ratios - participantId else item.ratios + (participantId to 1L)
                item.copy(ratios = next)
            }
        }
        val nextParticipants = (expense.participantIds + updatedItems.flatMap { it.assigneeIds }).distinct()
        api.updateExpense(
            groupId = groupId,
            transactionId = expense.transactionId,
            ifMatchEtag = expense.etag,
            title = expense.title,
            totalMinor = expense.totalMinor,
            originalCurrency = expense.originalCurrency,
            originalTotalMinor = expense.originalTotalMinor,
            payers = expense.payers,
            participantIds = nextParticipants,
            itemizationMode = expense.itemizationMode,
            split = expense.split,
            items = updatedItems,
            adjustments = expense.adjustments,
            hasReceiptImage = expense.hasReceiptImage,
        ).onSuccess {
            bump()
        }.onFailure {
            handlePossibleStaleVersion(groupId, expense.transactionId, it)
            showAlert("Could not update claim", it.message ?: "Error")
        }
    }

    fun updateItemAssigneesOnSavedExpense(
        groupId: String,
        expense: Transaction.Expense,
        itemId: String,
        assigneeIds: Set<String>,
    ) {
        val updatedItems = expense.items.map { item ->
            if (item.itemId != itemId) item
            else item.copy(ratios = assigneeIds.associateWith { 1L })
        }
        val nextParticipants = (expense.participantIds + assigneeIds).distinct()
        api.updateExpense(
            groupId = groupId,
            transactionId = expense.transactionId,
            ifMatchEtag = expense.etag,
            title = expense.title,
            totalMinor = expense.totalMinor,
            originalCurrency = expense.originalCurrency,
            originalTotalMinor = expense.originalTotalMinor,
            payers = expense.payers,
            participantIds = nextParticipants,
            itemizationMode = expense.itemizationMode,
            split = expense.split,
            items = updatedItems,
            adjustments = expense.adjustments,
            hasReceiptImage = expense.hasReceiptImage,
        ).onSuccess {
            assignItemContext = null
            bump()
            showToast(if (assigneeIds.isEmpty()) "Marked unassigned" else "Item assigned")
        }.onFailure {
            handlePossibleStaleVersion(groupId, expense.transactionId, it)
            showAlert("Could not assign item", it.message ?: "Error")
        }
    }

    fun markExpenseReviewedByMe(groupId: String, expense: Transaction.Expense) {
        if (reviewSuccessOverlayActive) return
        api.markReviewed(groupId, expense.transactionId, expense.etag)
            .onSuccess {
                bump()
                reviewSuccessOverlayActive = true
            }
            .onFailure {
                handlePossibleStaleVersion(groupId, expense.transactionId, it)
                showAlert("Could not mark reviewed", it.message ?: "Error")
            }
    }

    fun finishReviewSuccessOverlay() {
        reviewSuccessOverlayActive = false
        bump()
        resetTo(Screen.Dashboard)
    }

    fun deleteSavedTransaction(groupId: String, tx: Transaction) {
        api.deleteTransaction(groupId, tx.transactionId, tx.etag)
            .onSuccess {
                bump()
                showToast("Deleted")
                popBack()
            }
            .onFailure {
                handlePossibleStaleVersion(groupId, tx.transactionId, it)
                showAlert("Cannot delete", it.message ?: "Conflict with former member obligations.")
            }
    }

    fun finishConfirmedReceiptToGroup(groupId: String) {
        receiptDraft = null
        preselectedReceiptGroupId = null
        backStack.clear()
        backStack.add(Screen.Dashboard)
        currentScreen = Screen.GroupSummary(groupId)
    }

    // --- Settings & Account ---

    fun saveProfileEdits(name: String, username: String, hasPhoto: Boolean, avatarColorIndex: Int): String? {
        val current = profile ?: return "Not signed in."
        val cleanName = name.trim()
        val cleanUser = username.trim().removePrefix("@").lowercase()
        if (cleanName != current.name) {
            api.updateMyProfile(name = cleanName).getOrElse { return it.message }
        }
        if (!cleanUser.equals(current.username, ignoreCase = true)) {
            api.updateMyProfile(username = cleanUser).getOrElse { return it.message }
        }
        if (hasPhoto != current.hasPhoto || avatarColorIndex != current.avatarColorIndex) {
            api.updateMyProfile(hasPhoto = hasPhoto, avatarColorIndex = avatarColorIndex)
                .getOrElse { return it.message }
        }
        bump()
        showEditProfileSheet = false
        showToast("Profile updated")
        return null
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        api.updateMyProfile(notificationsEnabled = enabled)
            .onSuccess { bump() }
    }

    fun confirmDeleteAccount() {
        api.deleteMyAccount()
            .onSuccess {
                showDeleteAccountConfirm = false
                bump()
                showToast("Account deleted")
                resetTo(Screen.Onboarding(OnboardingStep.WELCOME))
            }
            .onFailure {
                showDeleteAccountConfirm = false
                showAlert("Could not delete account", it.message ?: "Error")
            }
    }

    fun signOut() {
        api.signOut()
        resetOnboardingDraftInputs()
        bump()
        resetTo(Screen.Onboarding(OnboardingStep.WELCOME))
    }
}
