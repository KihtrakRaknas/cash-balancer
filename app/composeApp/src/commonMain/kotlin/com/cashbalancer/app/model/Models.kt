package com.cashbalancer.app.model

import androidx.compose.ui.graphics.Color
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.scanner.BoundingRegion
import com.cashbalancer.app.scanner.ReceiptExtractionMeta
import com.cashbalancer.app.scanner.ReceiptImageSource
import com.cashbalancer.app.theme.CBColors

/**
 * Supported ISO 4217 currencies with minor-unit precision and display symbols.
 */
enum class SupportedCurrency(
    val code: String,
    val symbol: String,
    val minorDigits: Int,
    val label: String,
) {
    USD("USD", "$", 2, "US Dollar"),
    EUR("EUR", "\u20AC", 2, "Euro"),
    GBP("GBP", "\u00A3", 2, "British Pound"),
    CAD("CAD", "CA$", 2, "Canadian Dollar"),
    AUD("AUD", "A$", 2, "Australian Dollar"),
    JPY("JPY", "\u00A5", 0, "Japanese Yen");

    companion object {
        fun fromCode(code: String): SupportedCurrency =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: USD
    }
}

enum class GroupArtworkPreset(val label: String) {
    LAKE_CAMP("Lake & Camp"),
    CITY_DINING("Dining & Cafe"),
    HOME_ROOMMATES("Home"),
    MOUNTAIN_TRIP("Mountain Trip"),
}

data class ApiError(
    val status: Int,
    val code: String,
    override val message: String,
) : Exception(message)

enum class VerificationOutcome {
    SIGNED_IN,
    REGISTRATION_REQUIRED,
    LINKED,
}

data class PhoneVerificationChallenge(
    val verificationId: String,
    val phoneNumber: String,
    val expiresInSeconds: Int = 300,
    val resendAfterSeconds: Int = 60,
)

data class PhoneVerificationResult(
    val outcome: VerificationOutcome,
    val profile: Profile? = null,
)

/**
 * Matches OpenAPI `Profile`.
 */
data class Profile(
    val userId: String,
    val name: String,
    val username: String,
    val notificationsEnabled: Boolean = true,
    val phoneNumber: String? = null,
    val hasPhoto: Boolean = false,
    val avatarColorIndex: Int = 0,
) {
    val initials: String
        get() = computeInitials(name)

    val firstName: String
        get() = name.trim().substringBefore(" ").ifEmpty { name }

    val displayUsername: String
        get() = "@" + username.removePrefix("@")

    val formattedPhone: String?
        get() = phoneNumber?.let(::formatE164ForDisplay)
}

fun formatE164ForDisplay(e164: String): String {
    val digits = e164.removePrefix("+")
    return if (digits.length == 11 && digits.startsWith("1")) {
        val area = digits.substring(1, 4)
        val mid = digits.substring(4, 7)
        val tail = digits.substring(7, 11)
        "+1 ($area) $mid-$tail"
    } else {
        e164
    }
}

private val VALID_USERNAME_REGEX = Regex("^[a-z0-9_]{3,30}$")

/**
 * Validates username syntax (`3..30` lowercase ASCII letters, digits, or underscores).
 * Returns a plain-English validation message when invalid, or `null` when valid.
 */
fun validateUsernameFormat(raw: String): String? {
    val clean = raw.trim().removePrefix("@").lowercase()
    return when {
        clean.isEmpty() -> "Choose a username."
        clean.length < 3 -> "Username must be at least 3 characters."
        clean.length > 30 -> "Username must be 30 characters or fewer."
        !VALID_USERNAME_REGEX.matches(clean) -> "Use only lowercase letters, numbers, or underscores."
        else -> null
    }
}

/**
 * Matches OpenAPI `Participant`.
 */
data class Participant(
    val participantId: String,
    val name: String,
    val placeholder: Boolean,
    val active: Boolean = true,
    val hasPhoto: Boolean = false,
    val avatarColorIndex: Int = 0,
) {
    val initials: String
        get() = computeInitials(name)

    val firstName: String
        get() = name.trim().substringBefore(" ").ifEmpty { name }

    val avatarColor: Color
        get() = avatarPaletteColor(avatarColorIndex, active)
}

fun computeInitials(name: String): String =
    name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "?" }

fun avatarPaletteColor(index: Int, active: Boolean = true): Color {
    if (!active) return CBColors.TextDisabled
    val palette = listOf(
        CBColors.Action,
        CBColors.AvatarGreen,
        CBColors.AvatarBrown,
        CBColors.AvatarSage,
        CBColors.AvatarTan,
        CBColors.AvatarSlate,
        CBColors.AvatarDark,
    )
    return palette[index.mod(palette.size)]
}

/**
 * Matches OpenAPI `GroupSettings`.
 */
data class GroupSettings(
    val simplifyPayments: Boolean = true,
)

/**
 * Matches OpenAPI `Balance`.
 * Positive is owed to this participant; negative means they owe.
 */
data class Balance(
    val participantId: String,
    val amountMinor: Long,
)

/**
 * Matches OpenAPI `PaymentObligation`.
 */
data class PaymentObligation(
    val fromParticipantId: String,
    val toParticipantId: String,
    val amountMinor: Long,
)

/**
 * Matches OpenAPI `Group` & `GroupSummary`.
 */
data class Group(
    val groupId: String,
    val name: String,
    val archived: Boolean = false,
    val currency: String = "USD",
    val members: List<Participant>,
    val myBalanceMinor: Long = 0L,
    val pendingReviewCount: Long = 0L,
    val lastActivityAt: String = "Today",
    val description: String? = null,
    val settings: GroupSettings = GroupSettings(simplifyPayments = true),
    val balances: List<Balance> = emptyList(),
    val paymentObligations: List<PaymentObligation> = emptyList(),
    val artwork: GroupArtworkPreset? = null,
) {
    val activeMembers: List<Participant>
        get() = members.filter { it.active }

    val activeMemberIds: List<String>
        get() = activeMembers.map { it.participantId }

    fun participantById(id: String): Participant? =
        members.firstOrNull { it.participantId == id }
}

/**
 * Matches OpenAPI `Invitation` (issued for a placeholder in a group).
 */
data class Invitation(
    val invitationId: String,
    val groupId: String,
    val participantId: String,
    val shareUrl: String,
    val expiresAt: String,
    val transactionId: String? = null,
    val phoneNumber: String? = null,
    val username: String? = null,
)

/**
 * Matches OpenAPI `GroupInvitation` (addressed to the signed-in user).
 */
data class GroupInvitation(
    val invitationId: String,
    val groupId: String,
    val groupName: String,
    val participantId: String,
    val invitedBy: Participant,
    val memberCount: Int,
    val previewMembers: List<Participant>,
    val transactionId: String? = null,
    val expiresAt: String = "2026-12-31T23:59:59Z",
)

/**
 * Matches OpenAPI `Share`.
 */
data class Share(
    val participantId: String,
    val amountMinor: Long,
)

/**
 * Matches OpenAPI `Split` (`oneOf`: `ratios` or `amountsMinor`).
 */
sealed interface Split {
    data class Ratios(val ratios: Map<String, Long>) : Split
    data class Amounts(val amountsMinor: Map<String, Long>) : Split
}

/**
 * Matches OpenAPI `Adjustments`.
 */
data class Adjustments(
    val taxMinor: Long = 0L,
    val tipMinor: Long = 0L,
    val discountMinor: Long = 0L,
) {
    val netAdjustmentMinor: Long
        get() = taxMinor + tipMinor - discountMinor

    val isEmpty: Boolean
        get() = taxMinor == 0L && tipMinor == 0L && discountMinor == 0L
}

enum class ItemizationMode(val wireValue: String) {
    NONE("none"),
    INFORMATIONAL("informational"),
    ALLOCATED("allocated"),
}

/**
 * Unified expense line item supporting both `Item` (informational) and `AllocatedItem` (allocated).
 * In `ALLOCATED` mode, an empty `ratios` map means the item is unassigned.
 */
data class ExpenseItem(
    val itemId: String,
    val title: String,
    val amountMinor: Long,
    val ratios: Map<String, Long> = emptyMap(),
    val quantity: Int = 1,
    val rawOcrLine: String? = null,
    val rawOcrPrice: String? = null,
    val needsCheck: Boolean = false,
    val cropRegion: BoundingRegion? = null,
) {
    val isAssigned: Boolean
        get() = ratios.values.any { it > 0L }

    val assigneeIds: Set<String>
        get() = ratios.filterValues { it > 0L }.keys
}

/**
 * Matches OpenAPI `Transaction` (`SimpleExpense`, `InformationalExpense`, `AllocatedExpense`, `Settlement`).
 */
sealed class Transaction {
    abstract val type: String
    abstract val transactionId: String
    abstract val groupId: String
    abstract val totalMinor: Long
    abstract val occurredAt: String
    abstract val createdAt: String
    abstract val updatedAt: String
    abstract val originalCurrency: String?
    abstract val originalTotalMinor: Long?
    abstract val etag: String
    abstract val sortOrder: Long

    data class Expense(
        override val transactionId: String,
        override val groupId: String,
        override val totalMinor: Long,
        override val occurredAt: String,
        override val createdAt: String = occurredAt,
        override val updatedAt: String = occurredAt,
        override val originalCurrency: String? = null,
        override val originalTotalMinor: Long? = null,
        override val etag: String = "v1",
        override val sortOrder: Long = 0L,
        val title: String,
        val payers: Map<String, Long>,
        val participantIds: List<String>,
        val itemizationMode: ItemizationMode,
        val split: Split? = null,
        val items: List<ExpenseItem> = emptyList(),
        val adjustments: Adjustments = Adjustments(),
        val shares: List<Share> = emptyList(),
        val resolved: Boolean = true,
        val reviewedBy: Set<String> = emptySet(),
        val hasReceiptImage: Boolean = false,
        val imageUrl: String? = null,
        val imageUrlExpiresAt: String? = null,
        val rotationSlot: Int = 0,
    ) : Transaction() {
        override val type: String = "expense"
        val primaryPayerId: String
            get() = payers.maxByOrNull { it.value }?.key ?: participantIds.firstOrNull().orEmpty()

        val billCurrencyItemsTotalMinor: Long
            get() = items.sumOf { it.amountMinor }

        val unassignedCount: Int
            get() = if (itemizationMode == ItemizationMode.ALLOCATED) items.count { !it.isAssigned } else 0

        val reviewedCount: Int
            get() = reviewedBy.count { it in participantIds }

        val isReceipt: Boolean
            get() = itemizationMode != ItemizationMode.NONE || hasReceiptImage

        fun shareFor(participantId: String): Long =
            shares.firstOrNull { it.participantId == participantId }?.amountMinor ?: 0L

        fun paidBy(participantId: String): Long =
            payers[participantId] ?: 0L

        fun balanceChangeFor(participantId: String): Long =
            paidBy(participantId) - shareFor(participantId)
    }

    data class Settlement(
        override val transactionId: String,
        override val groupId: String,
        override val totalMinor: Long,
        override val occurredAt: String,
        override val createdAt: String = occurredAt,
        override val updatedAt: String = occurredAt,
        override val originalCurrency: String? = null,
        override val originalTotalMinor: Long? = null,
        override val etag: String = "v1",
        override val sortOrder: Long = 0L,
        val fromParticipantId: String,
        val toParticipantId: String,
        val paymentMethod: String,
    ) : Transaction() {
        override val type: String = "settlement"
        fun balanceChangeFor(participantId: String): Long = when (participantId) {
            fromParticipantId -> totalMinor
            toParticipantId -> -totalMinor
            else -> 0L
        }
    }
}

/**
 * Matches OpenAPI `ExchangeRate`.
 */
data class ExchangeRate(
    val from: String,
    val to: String,
    val rate: Double,
    val effectiveDate: String,
    val rateTimestamp: String,
)

/**
 * Append-only group activity record matching OpenAPI `Activity` discriminator variants.
 */
data class ActivityRecord(
    val activityId: String,
    val groupId: String,
    val actorId: String,
    val action: String,
    val summary: String,
    val detail: String? = null,
    val amountMinor: Long? = null,
    val currency: String = "USD",
    val transactionId: String? = null,
    val createdAt: String,
    val sortOrder: Long = 0L,
)

/**
 * Detailed breakdown of an Expense's per-participant allocation for UI explanation.
 */
data class ExpenseAllocationBreakdown(
    val claimedItemsMinor: Map<String, Long>,
    val unclaimedItemsMinor: Map<String, Long>,
    val adjustmentsMinor: Map<String, Long>,
    val totalShareMinor: Map<String, Long>,
)

/**
 * UI split mode tabs during the receipt / expense creation flow.
 */
enum class SplitTab { BY_ITEM, FULL_BILL }
enum class FullBillMode { EVEN, RATIO, AMOUNT }

/**
 * Mutable-friendly draft state for the 3-step post-scan receipt flow (or editing an itemized receipt).
 */
data class ReceiptDraft(
    val existingTransactionId: String? = null,
    val existingEtag: String? = null,
    val groupId: String = "",
    val newGroupName: String = "",
    val newGroupCurrency: String = "USD",
    val newGroupPeople: List<Participant> = emptyList(),
    val title: String,
    val occurredAt: String = "Today",
    val currency: String = "USD",
    val originalCurrency: String? = null,
    val exchangeRate: Double = 1.0,
    val payerId: String,
    val participantIds: List<String>,
    val items: List<ExpenseItem>,
    val taxMinor: Long = 0L,
    val tipMinor: Long = 0L,
    val discountMinor: Long = 0L,
    val splitTab: SplitTab = SplitTab.BY_ITEM,
    val fullBillMode: FullBillMode = FullBillMode.EVEN,
    val evenExcludedIds: Set<String> = emptySet(),
    val ratioWeights: Map<String, Long> = emptyMap(),
    val customAmountsMinor: Map<String, Long> = emptyMap(),
    val hasReceiptImage: Boolean = true,
    val receiptImageBytes: ByteArray? = null,
    val receiptImageSource: ReceiptImageSource? = null,
    val extractionMeta: ReceiptExtractionMeta? = null,
) {
    val itemsSubtotalMinor: Long
        get() = items.sumOf { it.amountMinor }

    val billTotalInReceiptCurrencyMinor: Long
        get() = (itemsSubtotalMinor + taxMinor + tipMinor - discountMinor).coerceAtLeast(0L)

    val totalInGroupCurrencyMinor: Long
        get() = if (originalCurrency == null || originalCurrency == currency) {
            billTotalInReceiptCurrencyMinor
        } else {
            val converted = AllocationEngine.convertMinor(
                amountMinor = billTotalInReceiptCurrencyMinor,
                fromCurrency = originalCurrency,
                toCurrency = currency,
                majorRate = exchangeRate,
            )
            if (billTotalInReceiptCurrencyMinor > 0L) converted.coerceAtLeast(1L) else 0L
        }
}

enum class OnboardingStep {
    WELCOME,
    VERIFY_PHONE,
    REGISTRATION,
}

sealed class Screen {
    // Continuous receipt-printer onboarding
    data class Onboarding(
        val step: OnboardingStep = OnboardingStep.WELCOME,
        val previousStep: OnboardingStep? = null,
        val phoneDisplay: String = "",
        val phoneE164: String = "",
    ) : Screen()

    // Core app screens
    data object Dashboard : Screen()
    data object ActivityFeed : Screen()
    data class GroupSummary(val groupId: String) : Screen()
    data class GroupSettings(val groupId: String) : Screen()
    data class EditGroupDetails(val groupId: String) : Screen()
    data class GroupMembers(val groupId: String) : Screen()
    data object AppSettings : Screen()

    // Receipt capture & 3-step post-scan flow
    data class ReceiptCapture(val preselectedGroupId: String? = null) : Screen()
    data class ReceiptProcessing(val preselectedGroupId: String? = null) : Screen()
    data object ReceiptExtractionReview : Screen()
    data object ReceiptCreateGroup : Screen()
    data object ReceiptChooseGroup : Screen()
    data object ReceiptAssign : Screen()
    data object ReceiptConfirmation : Screen()

    // Reopened transaction / receipt detail
    data class TransactionDetail(val groupId: String, val transactionId: String) : Screen()
}
