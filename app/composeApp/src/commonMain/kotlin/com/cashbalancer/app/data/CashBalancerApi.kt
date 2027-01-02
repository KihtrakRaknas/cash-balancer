package com.cashbalancer.app.data

import com.cashbalancer.app.model.ActivityRecord
import com.cashbalancer.app.model.Adjustments
import com.cashbalancer.app.model.ExchangeRate
import com.cashbalancer.app.model.ExpenseItem
import com.cashbalancer.app.model.Group
import com.cashbalancer.app.model.GroupArtworkPreset
import com.cashbalancer.app.model.GroupInvitation
import com.cashbalancer.app.model.Invitation
import com.cashbalancer.app.model.ItemizationMode
import com.cashbalancer.app.model.Participant
import com.cashbalancer.app.model.PhoneVerificationChallenge
import com.cashbalancer.app.model.PhoneVerificationResult
import com.cashbalancer.app.model.Profile
import com.cashbalancer.app.model.Split
import com.cashbalancer.app.model.Transaction
import kotlin.random.Random

/**
 * Backend contract aligned with Cash Balancer OpenAPI v0.2.0.
 *
 * Swap [MockCashBalancerApi] for a network-backed implementation (e.g. Ktor)
 * by implementing this interface and passing it into `AppStateHolder(api = ...)`.
 */
interface CashBalancerApi {

    val currentUserId: String?

    // --- Auth & Profile ---

    fun startPhoneVerification(phoneE164: String): Result<PhoneVerificationChallenge>

    fun confirmPhoneVerification(verificationId: String, code: String): Result<PhoneVerificationResult>

    fun registerUser(
        name: String,
        username: String,
        verifiedPhoneE164: String? = null,
        hasPhoto: Boolean = false,
        avatarColorIndex: Int = 0,
    ): Result<Profile>

    fun checkUsernameAvailability(username: String): Result<Boolean>

    fun getMyProfile(): Profile?

    fun updateMyProfile(
        name: String? = null,
        username: String? = null,
        notificationsEnabled: Boolean? = null,
        hasPhoto: Boolean? = null,
        avatarColorIndex: Int? = null,
    ): Result<Profile>

    fun deleteMyAccount(): Result<Unit>

    fun signOut()

    // --- Directory / Contacts lookup ---

    fun directoryContactsForPicker(): List<Participant>

    // --- Groups ---

    fun listGroups(archived: Boolean = false): List<Group>

    fun getGroup(groupId: String): Group?

    fun createGroup(
        name: String,
        currency: String = "USD",
        description: String? = null,
        simplifyPayments: Boolean = true,
        initialPlaceholdersOrContacts: List<Participant> = emptyList(),
        artwork: GroupArtworkPreset? = GroupArtworkPreset.HOME_ROOMMATES,
    ): Result<Group>

    fun updateGroup(
        groupId: String,
        name: String? = null,
        description: String? = null,
        clearDescription: Boolean = false,
        simplifyPayments: Boolean? = null,
        artwork: GroupArtworkPreset? = null,
    ): Result<Group>

    fun setGroupArchived(groupId: String, archived: Boolean): Result<Group>

    fun leaveGroup(groupId: String): Result<Unit>

    // --- Participants & Invitations ---

    fun addPlaceholder(groupId: String, name: String): Result<Participant>

    fun renamePlaceholder(groupId: String, participantId: String, newName: String): Result<Participant>

    fun removePlaceholder(groupId: String, participantId: String): Result<Unit>

    fun getActiveInvitationForParticipant(groupId: String, participantId: String): Invitation?

    fun issueInvitation(
        groupId: String,
        participantId: String,
        phoneNumber: String? = null,
        username: String? = null,
        transactionId: String? = null,
    ): Result<Invitation>

    fun revokeInvitation(groupId: String, participantId: String): Result<Unit>

    fun listMyInvitations(): List<GroupInvitation>

    fun acceptInvitation(invitationId: String): Result<Group>

    fun rejectInvitation(invitationId: String): Result<Unit>

    // --- Transactions & Activity ---

    fun listTransactions(
        groupId: String,
        resolved: Boolean? = null,
        reviewedByMe: Boolean? = null,
    ): List<Transaction>

    fun getTransaction(groupId: String, transactionId: String): Transaction?

    fun createExpense(
        groupId: String,
        title: String,
        totalMinor: Long,
        occurredAt: String = "Today",
        originalCurrency: String? = null,
        originalTotalMinor: Long? = null,
        payers: Map<String, Long>,
        participantIds: List<String>,
        itemizationMode: ItemizationMode,
        split: Split? = null,
        items: List<ExpenseItem> = emptyList(),
        adjustments: Adjustments = Adjustments(),
        hasReceiptImage: Boolean = false,
        transactionId: String = generateClientUuid(),
    ): Result<Transaction.Expense>

    fun createSettlement(
        groupId: String,
        fromParticipantId: String,
        toParticipantId: String,
        totalMinor: Long,
        paymentMethod: String,
        occurredAt: String = "Today",
        originalCurrency: String? = null,
        originalTotalMinor: Long? = null,
        transactionId: String = generateClientUuid(),
    ): Result<Transaction.Settlement>

    fun updateExpense(
        groupId: String,
        transactionId: String,
        ifMatchEtag: String,
        title: String,
        totalMinor: Long,
        originalCurrency: String?,
        originalTotalMinor: Long?,
        payers: Map<String, Long>,
        participantIds: List<String>,
        itemizationMode: ItemizationMode,
        split: Split?,
        items: List<ExpenseItem>,
        adjustments: Adjustments,
        hasReceiptImage: Boolean,
    ): Result<Transaction.Expense>

    fun updateSettlement(
        groupId: String,
        transactionId: String,
        ifMatchEtag: String,
        fromParticipantId: String,
        toParticipantId: String,
        totalMinor: Long,
        paymentMethod: String,
        occurredAt: String? = null,
        originalCurrency: String? = null,
        originalTotalMinor: Long? = null,
    ): Result<Transaction.Settlement>

    fun markReviewed(
        groupId: String,
        transactionId: String,
        ifMatchEtag: String,
        reviewerId: String? = currentUserId,
    ): Result<Transaction.Expense>

    fun deleteTransaction(
        groupId: String,
        transactionId: String,
        ifMatchEtag: String,
    ): Result<Unit>

    /**
     * `PUT /api/v1/groups/{groupId}/transactions/{transactionId}/image`
     * Uploads or replaces an expense's receipt image (`multipart/form-data`, field `image`,
     * JPEG <= 500,000 bytes) guarded by `If-Match`. Preserves `reviewedBy` and returns the
     * updated strong transaction `ETag`.
     */
    fun putReceiptImage(
        groupId: String,
        transactionId: String,
        ifMatchEtag: String,
        jpegBytes: ByteArray,
    ): Result<String>

    /**
     * `DELETE /api/v1/groups/{groupId}/transactions/{transactionId}/image`
     * Removes an expense's receipt image guarded by `If-Match`. Preserves `reviewedBy` and
     * returns the updated strong transaction `ETag`.
     */
    fun deleteReceiptImage(
        groupId: String,
        transactionId: String,
        ifMatchEtag: String,
    ): Result<String>

    /**
     * Downloads raw JPEG bytes from a temporary signed `https://` `imageUrl` issued on a resource.
     */
    fun downloadImage(imageUrl: String): Result<ByteArray>

    fun listGroupActivity(groupId: String): List<ActivityRecord>

    fun listAllVisibleTransactions(): List<Pair<Group, Transaction>>

    // --- Exchange Rates ---

    fun getExchangeRate(from: String, to: String, date: String? = null): Result<ExchangeRate>
}

/**
 * Generates an RFC 4122 v4 UUID client-side for draft items and temporary placeholder rows.
 */
fun generateClientUuid(): String {
    val bytes = Random.nextBytes(16)
    bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x40).toByte() // version 4
    bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte() // variant 10xx
    val hex = buildString(32) {
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            append(v.toString(16).padStart(2, '0'))
        }
    }
    return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20, 32)}"
}

/**
 * Formats a country code + local phone input into E.164 (`+<digits>`).
 */
fun normalizePhoneE164(countryCode: String, rawLocal: String): String {
    val ccDigits = countryCode.filter { it.isDigit() }.ifEmpty { "1" }
    val localDigits = rawLocal.filter { it.isDigit() }
    return "+$ccDigits$localDigits"
}
