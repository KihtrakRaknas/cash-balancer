package com.cashbalancer.app.data

import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.ActivityRecord
import com.cashbalancer.app.model.Adjustments
import com.cashbalancer.app.model.ApiError
import com.cashbalancer.app.model.ExchangeRate
import com.cashbalancer.app.model.ExpenseItem
import com.cashbalancer.app.model.Group
import com.cashbalancer.app.model.GroupArtworkPreset
import com.cashbalancer.app.model.GroupInvitation
import com.cashbalancer.app.model.GroupSettings
import com.cashbalancer.app.model.Invitation
import com.cashbalancer.app.model.ItemizationMode
import com.cashbalancer.app.model.Participant
import com.cashbalancer.app.model.PhoneVerificationChallenge
import com.cashbalancer.app.model.PhoneVerificationResult
import com.cashbalancer.app.model.Profile
import com.cashbalancer.app.model.Split
import com.cashbalancer.app.model.Transaction
import com.cashbalancer.app.model.VerificationOutcome
import com.cashbalancer.app.model.validateUsernameFormat
import com.cashbalancer.app.scanner.ReceiptImageSpec

data class ScannedReceiptSample(
    val merchantTitle: String,
    val headerCode: String,
    val items: List<ExpenseItem>,
    val taxMinor: Long,
    val tipMinor: Long = 0L,
)

object OnDeviceReceiptSamples {
    val samples: List<ScannedReceiptSample> = listOf(
        ScannedReceiptSample(
            merchantTitle = "Bistro Dinner",
            headerCode = "BISTRO #12",
            items = listOf(
                ExpenseItem(
                    itemId = "00000000-0000-4000-8000-000000009001",
                    title = "Entree",
                    amountMinor = 3000L,
                    rawOcrLine = "ENTREE",
                    rawOcrPrice = "30.00",
                    needsCheck = false,
                ),
                ExpenseItem(
                    itemId = "00000000-0000-4000-8000-000000009002",
                    title = "Shared Platter",
                    amountMinor = 6000L,
                    quantity = 3,
                    rawOcrLine = "3X SHRD PLTR",
                    rawOcrPrice = "60.00",
                    needsCheck = true,
                ),
            ),
            taxMinor = 900L,
        ),
        ScannedReceiptSample(
            merchantTitle = "Sakura Ramen",
            headerCode = "SAKURA RAMEN #04",
            items = listOf(
                ExpenseItem(
                    itemId = "00000000-0000-4000-8000-000000009011",
                    title = "Tonkotsu Ramen",
                    amountMinor = 1850L,
                    rawOcrLine = "TONKOTSU RMN",
                    rawOcrPrice = "18.50",
                ),
                ExpenseItem(
                    itemId = "00000000-0000-4000-8000-000000009012",
                    title = "Spicy Miso Ramen",
                    amountMinor = 1950L,
                    rawOcrLine = "SPICY MISO",
                    rawOcrPrice = "19.50",
                ),
                ExpenseItem(
                    itemId = "00000000-0000-4000-8000-000000009013",
                    title = "Crispy Gyoza",
                    amountMinor = 1200L,
                    quantity = 2,
                    rawOcrLine = "2X GYOZA 6PC",
                    rawOcrPrice = "12.00",
                    needsCheck = true,
                ),
            ),
            taxMinor = 440L,
        ),
        ScannedReceiptSample(
            merchantTitle = "Corner Market",
            headerCode = "CORNER MKT #88",
            items = listOf(
                ExpenseItem(
                    itemId = "00000000-0000-4000-8000-000000009021",
                    title = "Sourdough Loaf",
                    amountMinor = 750L,
                    rawOcrLine = "SOURDOUGH LF",
                    rawOcrPrice = "7.50",
                ),
                ExpenseItem(
                    itemId = "00000000-0000-4000-8000-000000009022",
                    title = "Cold Brew Pack",
                    amountMinor = 1600L,
                    rawOcrLine = "COLD BREW 4PK",
                    rawOcrPrice = "16.00",
                ),
                ExpenseItem(
                    itemId = "00000000-0000-4000-8000-000000009023",
                    title = "Artisan Cheese Board",
                    amountMinor = 2400L,
                    rawOcrLine = "ARTISAN CHS",
                    rawOcrPrice = "24.00",
                ),
            ),
            taxMinor = 380L,
        ),
    )
}

/**
 * Complete in-memory implementation of the Cash Balancer OpenAPI v0.2.0 specification.
 */
class MockCashBalancerApi : CashBalancerApi {

    private var uuidCounter = 1000L
    private var sortClock = 100L

    fun nextUuid(): String {
        uuidCounter++
        val tail = uuidCounter.toString().padStart(12, '0')
        return "00000000-0000-4000-8000-$tail"
    }

    private fun nextOrder(): Long {
        sortClock++
        return sortClock
    }

    // Known directory accounts (simulates server user store)
    private val accountsById = LinkedHashMap<String, Profile>()
    private val rawGroupsById = LinkedHashMap<String, StoredGroup>()
    private val transactionsByGroup = LinkedHashMap<String, MutableList<Transaction>>()
    private val invitationsByGroup = LinkedHashMap<String, MutableList<Invitation>>()
    private val pendingInboxInvites = LinkedHashMap<String, MutableList<PendingGroupInviteRecord>>()
    private val activitiesByGroup = LinkedHashMap<String, MutableList<ActivityRecord>>()
    private val challenges = LinkedHashMap<String, PhoneVerificationChallenge>()
    private val storedImageBlobsByKey = LinkedHashMap<String, ByteArray>()
    private val transactionImageKeyByTxId = LinkedHashMap<String, String>()
    private val signedImageLinks = LinkedHashMap<String, String>()

    override var currentUserId: String? = null
        private set

    private data class StoredGroup(
        val groupId: String,
        val name: String,
        val currency: String,
        val description: String?,
        val settings: GroupSettings,
        val members: List<Participant>,
        val archivedByMemberIds: Set<String>,
        val lastActivityAt: String,
        val artwork: GroupArtworkPreset?,
        val tieRotationCounter: Int = 0,
    )

    private data class PendingGroupInviteRecord(
        val invitation: GroupInvitation,
        val hiddenGroup: StoredGroup,
        val hiddenTransactions: List<Transaction>,
    )

    init {
        seedInitialWorld()
    }

    private fun seedInitialWorld() {
        accountsById.clear()
        rawGroupsById.clear()
        transactionsByGroup.clear()
        invitationsByGroup.clear()
        pendingInboxInvites.clear()
        activitiesByGroup.clear()
        challenges.clear()
        storedImageBlobsByKey.clear()
        transactionImageKeyByTxId.clear()
        signedImageLinks.clear()

        val aliceId = "00000000-0000-4000-8000-000000000001"
        val jimmyId = "00000000-0000-4000-8000-000000000002"
        val maryId = "00000000-0000-4000-8000-000000000003"
        val julieId = "00000000-0000-4000-8000-000000000004"
        val danId = "00000000-0000-4000-8000-000000000005"
        val albertId = "00000000-0000-4000-8000-000000000006"
        val sammyId = "00000000-0000-4000-8000-000000000007"
        val terryId = "00000000-0000-4000-8000-000000000008"
        val bobId = "00000000-0000-4000-8000-000000000009"
        val jordanPlaceholderId = "00000000-0000-4000-8000-000000000010"
        val skiPlaceholderForAlice = "00000000-0000-4000-8000-000000000011"

        val profiles = listOf(
            Profile(aliceId, "Alice Chen", "alicechen", notificationsEnabled = true, phoneNumber = "+15551234567", avatarColorIndex = 0),
            Profile(jimmyId, "Jimmy Johnson", "jimmy", phoneNumber = "+15552010001", avatarColorIndex = 1),
            Profile(maryId, "Mary Jane", "maryjane", phoneNumber = "+15552010002", avatarColorIndex = 2),
            Profile(julieId, "Julie Et", "julie", phoneNumber = "+15552010003", avatarColorIndex = 3),
            Profile(danId, "Dan Taylor", "dantaylor", phoneNumber = "+15552010004", avatarColorIndex = 5),
            Profile(albertId, "Albert Einstein", "albert", phoneNumber = "+15552010005", avatarColorIndex = 6),
            Profile(sammyId, "Sammy Hammy", "sammy", phoneNumber = "+15552010006", avatarColorIndex = 4),
            Profile(terryId, "Terry Aki", "terry", phoneNumber = "+15552010007", avatarColorIndex = 5),
            Profile(bobId, "Bob Miller", "bobmiller", phoneNumber = "+15552010008", avatarColorIndex = 1),
        )
        for (p in profiles) accountsById[p.userId] = p

        fun acctParticipant(id: String): Participant {
            val p = accountsById.getValue(id)
            return Participant(
                participantId = p.userId,
                name = p.name,
                placeholder = false,
                active = true,
                hasPhoto = p.hasPhoto,
                avatarColorIndex = p.avatarColorIndex,
            )
        }

        val jordanPlaceholder = Participant(
            participantId = jordanPlaceholderId,
            name = "Jordan",
            placeholder = true,
            active = true,
            avatarColorIndex = 4,
        )

        // Group 1: Bistro Dinner (Alice, Bob, Jordan [placeholder]) -> Unresolved $99 receipt (+$66.00 owed to Alice)
        val gBistroId = "00000000-0000-4000-8000-000000000101"
        rawGroupsById[gBistroId] = StoredGroup(
            groupId = gBistroId,
            name = "Bistro Dinner",
            currency = "USD",
            description = "Friday dinner downtown",
            settings = GroupSettings(simplifyPayments = true),
            members = listOf(acctParticipant(aliceId), acctParticipant(bobId), jordanPlaceholder),
            archivedByMemberIds = emptySet(),
            lastActivityAt = "Today",
            artwork = GroupArtworkPreset.CITY_DINING,
            tieRotationCounter = 1,
        )
        val bistroItems = listOf(
            ExpenseItem(
                itemId = "00000000-0000-4000-8000-000000000201",
                title = "Entree",
                amountMinor = 3000L,
                ratios = mapOf(aliceId to 1L),
                rawOcrLine = "ENTREE",
                rawOcrPrice = "30.00",
            ),
            ExpenseItem(
                itemId = "00000000-0000-4000-8000-000000000202",
                title = "Shared Platter",
                amountMinor = 6000L,
                ratios = emptyMap(),
                quantity = 3,
                rawOcrLine = "3X SHRD PLTR",
                rawOcrPrice = "60.00",
                needsCheck = true,
            ),
        )
        val bistroParticipants = listOf(aliceId, bobId, jordanPlaceholderId)
        val bistroReviewed = setOf(aliceId)
        val bistroAdj = Adjustments(taxMinor = 900L)
        val bistroTxId = "00000000-0000-4000-8000-000000000301"
        val bistroShares = AllocationEngine.calculateExpenseShares(
            totalMinor = 9900L,
            participantIds = bistroParticipants,
            itemizationMode = ItemizationMode.ALLOCATED,
            split = null,
            items = bistroItems,
            adjustments = bistroAdj,
            reviewedBy = bistroReviewed,
            rotationSlot = 0,
        )
        transactionsByGroup[gBistroId] = mutableListOf(
            Transaction.Expense(
                transactionId = bistroTxId,
                groupId = gBistroId,
                totalMinor = 9900L,
                occurredAt = "Today",
                etag = "v1",
                sortOrder = nextOrder(),
                title = "Bistro Dinner",
                payers = mapOf(aliceId to 9900L),
                participantIds = bistroParticipants,
                itemizationMode = ItemizationMode.ALLOCATED,
                items = bistroItems,
                adjustments = bistroAdj,
                shares = bistroShares,
                resolved = false,
                reviewedBy = bistroReviewed,
                hasReceiptImage = true,
                rotationSlot = 0,
            )
        )
        invitationsByGroup[gBistroId] = mutableListOf(
            Invitation(
                invitationId = "00000000-0000-4000-8000-000000000401",
                groupId = gBistroId,
                participantId = jordanPlaceholderId,
                shareUrl = "https://cashbalancer.app/i/k92x-8f",
                expiresAt = "2026-12-31T23:59:59Z",
                transactionId = bistroTxId,
            )
        )
        activitiesByGroup[gBistroId] = mutableListOf(
            ActivityRecord(
                activityId = nextUuid(),
                groupId = gBistroId,
                actorId = aliceId,
                action = "transactionCreated",
                summary = "Alice added Bistro Dinner",
                detail = "1 item unclaimed \u00b7 1/3 reviewed",
                amountMinor = 9900L,
                transactionId = bistroTxId,
                createdAt = "Today",
                sortOrder = nextOrder(),
            )
        )

        // Group 2: Jimmy, Mary & Friends (+$51.00 owed to Alice: Party Snacks $75 + Concert ticket $24)
        val gJimmyId = "00000000-0000-4000-8000-000000000102"
        rawGroupsById[gJimmyId] = StoredGroup(
            groupId = gJimmyId,
            name = "Jimmy, Mary & friends",
            currency = "USD",
            description = "Concerts & hangouts",
            settings = GroupSettings(simplifyPayments = true),
            members = listOf(
                acctParticipant(aliceId),
                acctParticipant(jimmyId),
                acctParticipant(maryId),
                acctParticipant(julieId),
                acctParticipant(danId),
            ),
            archivedByMemberIds = emptySet(),
            lastActivityAt = "Dec 24",
            artwork = GroupArtworkPreset.HOME_ROOMMATES,
            tieRotationCounter = 2,
        )
        val snacksParticipants = listOf(aliceId, jimmyId, maryId, julieId)
        val snacksItems = listOf(
            ExpenseItem(
                itemId = "00000000-0000-4000-8000-000000000203",
                title = "Snacks & drinks",
                amountMinor = 7500L,
                ratios = mapOf(jimmyId to 1L, maryId to 1L, julieId to 1L),
            )
        )
        val snacksTxId = "00000000-0000-4000-8000-000000000302"
        val concertTxId = "00000000-0000-4000-8000-000000000303"
        val snacksOrder = nextOrder()
        val concertOrder = nextOrder()
        val snacksActivityOrder = nextOrder()
        val concertActivityOrder = nextOrder()
        transactionsByGroup[gJimmyId] = mutableListOf(
            Transaction.Expense(
                transactionId = concertTxId,
                groupId = gJimmyId,
                totalMinor = 2400L,
                occurredAt = "Dec 24",
                etag = "v1",
                sortOrder = concertOrder,
                title = "Concert ticket",
                payers = mapOf(jimmyId to 2400L),
                participantIds = listOf(aliceId),
                itemizationMode = ItemizationMode.NONE,
                split = Split.Ratios(mapOf(aliceId to 1L)),
                shares = AllocationEngine.calculateExpenseShares(
                    totalMinor = 2400L,
                    participantIds = listOf(aliceId),
                    itemizationMode = ItemizationMode.NONE,
                    split = Split.Ratios(mapOf(aliceId to 1L)),
                    items = emptyList(),
                    adjustments = Adjustments(),
                    reviewedBy = emptySet(),
                ),
                resolved = true,
                reviewedBy = emptySet(),
            ),
            Transaction.Expense(
                transactionId = snacksTxId,
                groupId = gJimmyId,
                totalMinor = 7500L,
                occurredAt = "Dec 20",
                etag = "v1",
                sortOrder = snacksOrder,
                title = "Party Snacks",
                payers = mapOf(aliceId to 7500L),
                participantIds = snacksParticipants,
                itemizationMode = ItemizationMode.ALLOCATED,
                items = snacksItems,
                adjustments = Adjustments(),
                shares = AllocationEngine.calculateExpenseShares(
                    totalMinor = 7500L,
                    participantIds = snacksParticipants,
                    itemizationMode = ItemizationMode.ALLOCATED,
                    split = null,
                    items = snacksItems,
                    adjustments = Adjustments(),
                    reviewedBy = snacksParticipants.toSet(),
                ),
                resolved = true,
                reviewedBy = snacksParticipants.toSet(),
                hasReceiptImage = true,
            ),
        )
        activitiesByGroup[gJimmyId] = mutableListOf(
            ActivityRecord(
                activityId = nextUuid(),
                groupId = gJimmyId,
                actorId = jimmyId,
                action = "transactionCreated",
                summary = "Jimmy paid for Concert ticket",
                detail = "Paid for Alice",
                amountMinor = 2400L,
                transactionId = concertTxId,
                createdAt = "Dec 24",
                sortOrder = concertActivityOrder,
            ),
            ActivityRecord(
                activityId = nextUuid(),
                groupId = gJimmyId,
                actorId = aliceId,
                action = "transactionCreated",
                summary = "Alice added Party Snacks",
                detail = "Resolved \u00b7 4/4 reviewed",
                amountMinor = 7500L,
                transactionId = snacksTxId,
                createdAt = "Dec 20",
                sortOrder = snacksActivityOrder,
            ),
        )

        // Group 3: Lake weekend (settled $0.00 — showcases real Settlement + Group Settings Lake illustration!)
        val gLakeId = "00000000-0000-4000-8000-000000000103"
        rawGroupsById[gLakeId] = StoredGroup(
            groupId = gLakeId,
            name = "Lake weekend",
            currency = "USD",
            description = "Cabin rental, groceries & boat gas",
            settings = GroupSettings(simplifyPayments = true),
            members = listOf(acctParticipant(aliceId), acctParticipant(albertId)),
            archivedByMemberIds = emptySet(),
            lastActivityAt = "Dec 18",
            artwork = GroupArtworkPreset.LAKE_CAMP,
            tieRotationCounter = 1,
        )
        val cabinTxId = "00000000-0000-4000-8000-000000000304"
        val lakeSettleTxId = "00000000-0000-4000-8000-000000000305"
        transactionsByGroup[gLakeId] = mutableListOf(
            Transaction.Settlement(
                transactionId = lakeSettleTxId,
                groupId = gLakeId,
                totalMinor = 2000L,
                occurredAt = "Dec 18",
                etag = "v1",
                sortOrder = nextOrder(),
                fromParticipantId = albertId,
                toParticipantId = aliceId,
                paymentMethod = "Venmo",
            ),
            Transaction.Expense(
                transactionId = cabinTxId,
                groupId = gLakeId,
                totalMinor = 4000L,
                occurredAt = "Dec 17",
                etag = "v1",
                sortOrder = nextOrder(),
                title = "Cabin groceries",
                payers = mapOf(aliceId to 4000L),
                participantIds = listOf(aliceId, albertId),
                itemizationMode = ItemizationMode.NONE,
                split = Split.Ratios(mapOf(aliceId to 1L, albertId to 1L)),
                shares = AllocationEngine.calculateExpenseShares(
                    totalMinor = 4000L,
                    participantIds = listOf(aliceId, albertId),
                    itemizationMode = ItemizationMode.NONE,
                    split = Split.Ratios(mapOf(aliceId to 1L, albertId to 1L)),
                    items = emptyList(),
                    adjustments = Adjustments(),
                    reviewedBy = emptySet(),
                ),
                resolved = true,
                reviewedBy = emptySet(),
            ),
        )
        activitiesByGroup[gLakeId] = mutableListOf(
            ActivityRecord(
                activityId = nextUuid(),
                groupId = gLakeId,
                actorId = albertId,
                action = "transactionCreated",
                summary = "Albert paid Alice via Venmo",
                detail = "Lake weekend",
                amountMinor = 2000L,
                transactionId = lakeSettleTxId,
                createdAt = "Dec 18",
                sortOrder = nextOrder(),
            )
        )

        // Group 4: Sammy & Terry (-$27.00 you owe: Ham sandwich $5 + Taco Night provisional $22 needing Alice's review)
        val gSammyId = "00000000-0000-4000-8000-000000000104"
        rawGroupsById[gSammyId] = StoredGroup(
            groupId = gSammyId,
            name = "Sammy & Terry",
            currency = "USD",
            description = "Lunch spots",
            settings = GroupSettings(simplifyPayments = true),
            members = listOf(acctParticipant(aliceId), acctParticipant(sammyId), acctParticipant(terryId)),
            archivedByMemberIds = emptySet(),
            lastActivityAt = "Today",
            artwork = GroupArtworkPreset.CITY_DINING,
            tieRotationCounter = 1,
        )
        val sandwichTxId = "00000000-0000-4000-8000-000000000306"
        val tacoTxId = "00000000-0000-4000-8000-000000000308"
        val tacoItems = listOf(
            ExpenseItem(
                itemId = "00000000-0000-4000-8000-000000000204",
                title = "Carnitas Tacos",
                amountMinor = 2000L,
                ratios = mapOf(sammyId to 1L),
                rawOcrLine = "CARNITAS TACOS",
                rawOcrPrice = "20.00",
            ),
            ExpenseItem(
                itemId = "00000000-0000-4000-8000-000000000205",
                title = "Shared Nachos",
                amountMinor = 4000L,
                ratios = emptyMap(),
                quantity = 2,
                rawOcrLine = "2X SHRD NACHOS",
                rawOcrPrice = "40.00",
                needsCheck = true,
            ),
        )
        val tacoParticipants = listOf(aliceId, sammyId, terryId)
        val tacoReviewed = setOf(sammyId)
        val tacoAdj = Adjustments(taxMinor = 600L)
        val sandwichOrder = nextOrder()
        val tacoOrder = nextOrder()
        val sandwichActivityOrder = nextOrder()
        val tacoActivityOrder = nextOrder()
        transactionsByGroup[gSammyId] = mutableListOf(
            Transaction.Expense(
                transactionId = tacoTxId,
                groupId = gSammyId,
                totalMinor = 6600L,
                occurredAt = "Today",
                etag = "v1",
                sortOrder = tacoOrder,
                title = "Taco Night",
                payers = mapOf(sammyId to 6600L),
                participantIds = tacoParticipants,
                itemizationMode = ItemizationMode.ALLOCATED,
                items = tacoItems,
                adjustments = tacoAdj,
                shares = AllocationEngine.calculateExpenseShares(
                    totalMinor = 6600L,
                    participantIds = tacoParticipants,
                    itemizationMode = ItemizationMode.ALLOCATED,
                    split = null,
                    items = tacoItems,
                    adjustments = tacoAdj,
                    reviewedBy = tacoReviewed,
                    rotationSlot = 0,
                ),
                resolved = false,
                reviewedBy = tacoReviewed,
                hasReceiptImage = true,
                rotationSlot = 0,
            ),
            Transaction.Expense(
                transactionId = sandwichTxId,
                groupId = gSammyId,
                totalMinor = 500L,
                occurredAt = "Dec 24",
                etag = "v1",
                sortOrder = sandwichOrder,
                title = "Ham sandwich",
                payers = mapOf(sammyId to 500L),
                participantIds = listOf(aliceId),
                itemizationMode = ItemizationMode.NONE,
                split = Split.Ratios(mapOf(aliceId to 1L)),
                shares = AllocationEngine.calculateExpenseShares(
                    totalMinor = 500L,
                    participantIds = listOf(aliceId),
                    itemizationMode = ItemizationMode.NONE,
                    split = Split.Ratios(mapOf(aliceId to 1L)),
                    items = emptyList(),
                    adjustments = Adjustments(),
                    reviewedBy = emptySet(),
                ),
                resolved = true,
                reviewedBy = emptySet(),
            ),
        )
        activitiesByGroup[gSammyId] = mutableListOf(
            ActivityRecord(
                activityId = nextUuid(),
                groupId = gSammyId,
                actorId = sammyId,
                action = "transactionCreated",
                summary = "Sammy added Taco Night",
                detail = "1 item unclaimed \u00b7 1/3 reviewed",
                amountMinor = 6600L,
                transactionId = tacoTxId,
                createdAt = "Today",
                sortOrder = tacoActivityOrder,
            ),
            ActivityRecord(
                activityId = nextUuid(),
                groupId = gSammyId,
                actorId = sammyId,
                action = "transactionCreated",
                summary = "Sammy paid for Ham sandwich",
                detail = "Sammy & Terry",
                amountMinor = 500L,
                transactionId = sandwichTxId,
                createdAt = "Dec 24",
                sortOrder = sandwichActivityOrder,
            ),
        )

        // Pending GroupInvitation addressed to Alice: "Weekend Ski Trip" (placeholder waiting for Alice!)
        val skiGroupId = "00000000-0000-4000-8000-000000000105"
        val alicePlaceholderInSki = Participant(
            participantId = skiPlaceholderForAlice,
            name = "Alice",
            placeholder = true,
            active = true,
            avatarColorIndex = 0,
        )
        val skiStoredGroup = StoredGroup(
            groupId = skiGroupId,
            name = "Weekend Ski Trip",
            currency = "USD",
            description = "Lift tickets & chalet",
            settings = GroupSettings(simplifyPayments = true),
            members = listOf(acctParticipant(danId), acctParticipant(sammyId), alicePlaceholderInSki),
            archivedByMemberIds = emptySet(),
            lastActivityAt = "Today",
            artwork = GroupArtworkPreset.MOUNTAIN_TRIP,
            tieRotationCounter = 1,
        )
        val liftTxId = "00000000-0000-4000-8000-000000000307"
        val skiParticipants = listOf(danId, sammyId, skiPlaceholderForAlice)
        val skiTransactions = listOf<Transaction>(
            Transaction.Expense(
                transactionId = liftTxId,
                groupId = skiGroupId,
                totalMinor = 18000L,
                occurredAt = "Today",
                etag = "v1",
                sortOrder = nextOrder(),
                title = "Chalet deposit",
                payers = mapOf(danId to 18000L),
                participantIds = skiParticipants,
                itemizationMode = ItemizationMode.NONE,
                split = Split.Ratios(skiParticipants.associateWith { 1L }),
                shares = AllocationEngine.calculateExpenseShares(
                    totalMinor = 18000L,
                    participantIds = skiParticipants,
                    itemizationMode = ItemizationMode.NONE,
                    split = Split.Ratios(skiParticipants.associateWith { 1L }),
                    items = emptyList(),
                    adjustments = Adjustments(),
                    reviewedBy = emptySet(),
                ),
                resolved = true,
                reviewedBy = emptySet(),
            )
        )
        pendingInboxInvites[aliceId] = mutableListOf(
            PendingGroupInviteRecord(
                invitation = GroupInvitation(
                    invitationId = "00000000-0000-4000-8000-000000000501",
                    groupId = skiGroupId,
                    groupName = "Weekend Ski Trip",
                    participantId = skiPlaceholderForAlice,
                    invitedBy = acctParticipant(danId),
                    memberCount = 3,
                    previewMembers = listOf(acctParticipant(danId), acctParticipant(sammyId)),
                ),
                hiddenGroup = skiStoredGroup,
                hiddenTransactions = skiTransactions,
            )
        )
    }

    // --- Auth & Profile APIs ---

    private val e164Regex = Regex("^\\+[1-9][0-9]{1,14}$")

    override fun startPhoneVerification(phoneE164: String): Result<PhoneVerificationChallenge> {
        if (!e164Regex.matches(phoneE164)) {
            return Result.failure(ApiError(400, "INVALID_REQUEST", "Enter a valid phone number."))
        }
        val challenge = PhoneVerificationChallenge(
            verificationId = nextUuid(),
            phoneNumber = phoneE164,
            expiresInSeconds = 300,
            resendAfterSeconds = 60,
        )
        challenges[challenge.verificationId] = challenge
        return Result.success(challenge)
    }

    override fun confirmPhoneVerification(verificationId: String, code: String): Result<PhoneVerificationResult> {
        val challenge = challenges[verificationId]
            ?: return Result.failure(ApiError(404, "NOT_FOUND", "Verification session expired. Request a new code."))
        if (code.length != 6 || !code.all { it.isDigit() }) {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "Enter the 6-digit verification code."))
        }
        if (code == "000000") {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "That verification code isn't valid."))
        }

        val activeUid = currentUserId
        if (activeUid != null) {
            // Link phone to currently signed-in account without changing userId
            val existingOwner = accountsById.values.firstOrNull { it.phoneNumber == challenge.phoneNumber && it.userId != activeUid }
            if (existingOwner != null) {
                return Result.failure(ApiError(409, "CONFLICT", "That phone number is already linked to another account."))
            }
            val current = accountsById.getValue(activeUid)
            val updated = current.copy(phoneNumber = challenge.phoneNumber)
            accountsById[activeUid] = updated
            return Result.success(PhoneVerificationResult(VerificationOutcome.LINKED, updated))
        }

        val matchedAccount = accountsById.values.firstOrNull { it.phoneNumber == challenge.phoneNumber }
        return if (matchedAccount != null) {
            currentUserId = matchedAccount.userId
            Result.success(PhoneVerificationResult(VerificationOutcome.SIGNED_IN, matchedAccount))
        } else {
            Result.success(PhoneVerificationResult(VerificationOutcome.REGISTRATION_REQUIRED, null))
        }
    }

    override fun registerUser(
        name: String,
        username: String,
        verifiedPhoneE164: String?,
        hasPhoto: Boolean,
        avatarColorIndex: Int,
    ): Result<Profile> {
        val cleanName = name.trim()
        val cleanUser = username.trim().removePrefix("@").lowercase()
        if (cleanName.isEmpty()) {
            return Result.failure(ApiError(400, "INVALID_REQUEST", "Enter your full name."))
        }
        if (cleanName.length > 50) {
            return Result.failure(ApiError(400, "INVALID_REQUEST", "Name must be 50 characters or fewer."))
        }
        validateUsernameFormat(cleanUser)?.let { msg ->
            return Result.failure(ApiError(400, "INVALID_REQUEST", msg))
        }
        val collision = accountsById.values.any { it.username.equals(cleanUser, ignoreCase = true) }
        if (collision) {
            return Result.failure(ApiError(409, "CONFLICT", "Username @$cleanUser is already taken."))
        }
        val newId = nextUuid()
        val profile = Profile(
            userId = newId,
            name = cleanName,
            username = cleanUser,
            notificationsEnabled = true,
            phoneNumber = verifiedPhoneE164?.takeIf { it.isNotBlank() },
            hasPhoto = hasPhoto,
            avatarColorIndex = avatarColorIndex,
        )
        accountsById[newId] = profile
        currentUserId = newId
        return Result.success(profile)
    }

    override fun checkUsernameAvailability(username: String): Result<Boolean> {
        val cleanUser = username.trim().removePrefix("@").lowercase()
        validateUsernameFormat(cleanUser)?.let { msg ->
            return Result.failure(ApiError(400, "INVALID_REQUEST", msg))
        }
        val available = accountsById.values.none {
            it.userId != currentUserId && it.username.equals(cleanUser, ignoreCase = true)
        }
        return Result.success(available)
    }

    override fun getMyProfile(): Profile? = currentUserId?.let { accountsById[it] }

    override fun updateMyProfile(
        name: String?,
        username: String?,
        notificationsEnabled: Boolean?,
        hasPhoto: Boolean?,
        avatarColorIndex: Int?,
    ): Result<Profile> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val current = accountsById.getValue(uid)
        val nextName = name?.trim()?.let { trimmed ->
            if (trimmed.isEmpty()) return Result.failure(ApiError(400, "INVALID_REQUEST", "Name cannot be empty."))
            if (trimmed.length > 50) return Result.failure(ApiError(400, "INVALID_REQUEST", "Name must be 50 characters or fewer."))
            trimmed
        } ?: current.name
        val nextUsername = username?.trim()?.removePrefix("@")?.lowercase()?.let { cleaned ->
            validateUsernameFormat(cleaned)?.let { msg ->
                return Result.failure(ApiError(400, "INVALID_REQUEST", msg))
            }
            cleaned
        } ?: current.username

        val collision = accountsById.values.any { it.userId != uid && it.username.equals(nextUsername, ignoreCase = true) }
        if (collision) {
            return Result.failure(ApiError(409, "CONFLICT", "Username @$nextUsername is already taken."))
        }

        val updated = current.copy(
            name = nextName,
            username = nextUsername,
            notificationsEnabled = notificationsEnabled ?: current.notificationsEnabled,
            hasPhoto = hasPhoto ?: current.hasPhoto,
            avatarColorIndex = avatarColorIndex ?: current.avatarColorIndex,
        )
        accountsById[uid] = updated

        // Reflect updated name/photo across active memberships
        for ((gid, sg) in rawGroupsById.entries) {
            rawGroupsById[gid] = sg.copy(
                members = sg.members.map { m ->
                    if (m.participantId == uid) {
                        m.copy(name = updated.name, hasPhoto = updated.hasPhoto, avatarColorIndex = updated.avatarColorIndex)
                    } else m
                }
            )
        }
        return Result.success(updated)
    }

    /**
     * `DELETE /users/me`: Removes personal data & photo, preserves a `Deleted User` placeholder
     * in each group with its obligations and history.
     */
    override fun deleteMyAccount(): Result<Unit> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        accountsById.remove(uid)
        pendingInboxInvites.remove(uid)

        val emptyGroupsToDelete = mutableListOf<String>()
        for ((gid, sg) in rawGroupsById.entries) {
            if (sg.members.any { it.participantId == uid }) {
                val updatedMembers = sg.members.map { m ->
                    if (m.participantId == uid) {
                        // Preserve `active` flag (matching backend FirestoreUserRepository.deleteUser)
                        // so remaining members can still settle balances with `Deleted User`.
                        m.copy(
                            name = "Deleted User",
                            placeholder = true,
                            hasPhoto = false,
                        )
                    } else m
                }
                val hasRemainingAccountMember = updatedMembers.any { !it.placeholder && it.active }
                if (!hasRemainingAccountMember) {
                    emptyGroupsToDelete.add(gid)
                } else {
                    rawGroupsById[gid] = sg.copy(
                        members = updatedMembers,
                        archivedByMemberIds = sg.archivedByMemberIds - uid,
                    )
                }
            }
        }
        for (gid in emptyGroupsToDelete) {
            rawGroupsById.remove(gid)
            transactionsByGroup.remove(gid)
            invitationsByGroup.remove(gid)
            activitiesByGroup.remove(gid)
        }
        currentUserId = null
        return Result.success(Unit)
    }

    override fun signOut() {
        currentUserId = null
    }

    override fun directoryContactsForPicker(): List<Participant> {
        val uid = currentUserId
        return accountsById.values
            .filter { it.userId != uid }
            .map {
                Participant(
                    participantId = it.userId,
                    name = it.name,
                    placeholder = false,
                    active = true,
                    hasPhoto = it.hasPhoto,
                    avatarColorIndex = it.avatarColorIndex,
                )
            }
    }

    // --- Group Projection & APIs ---

    private fun hydrateGroup(sg: StoredGroup, callerId: String): Group {
        val txs = transactionsByGroup[sg.groupId].orEmpty()
        val memberIds = sg.members.map { it.participantId }
        val balances = AllocationEngine.calculateNetBalances(memberIds, txs)
        val obligations = AllocationEngine.calculatePaymentObligations(
            memberIds = memberIds,
            transactions = txs,
            simplifyPayments = sg.settings.simplifyPayments,
        )
        val myBal = balances.firstOrNull { it.participantId == callerId }?.amountMinor ?: 0L
        val pendingReviews = txs.filterIsInstance<Transaction.Expense>().count { exp ->
            exp.itemizationMode == ItemizationMode.ALLOCATED &&
                callerId in exp.participantIds &&
                callerId !in exp.reviewedBy
        }.toLong()
        return Group(
            groupId = sg.groupId,
            name = sg.name,
            archived = callerId in sg.archivedByMemberIds,
            currency = sg.currency,
            members = sg.members,
            myBalanceMinor = myBal,
            pendingReviewCount = pendingReviews,
            lastActivityAt = sg.lastActivityAt,
            description = sg.description,
            settings = sg.settings,
            balances = balances,
            paymentObligations = obligations,
            artwork = sg.artwork,
        )
    }

    private fun autoUnarchiveNonzeroMembers(groupId: String) {
        val sg = rawGroupsById[groupId] ?: return
        if (sg.archivedByMemberIds.isEmpty()) return
        val txs = transactionsByGroup[groupId].orEmpty()
        val balances = AllocationEngine.calculateNetBalances(sg.members.map { it.participantId }, txs)
            .associate { it.participantId to it.amountMinor }
        val stillZero = sg.archivedByMemberIds.filterTo(mutableSetOf()) { (balances[it] ?: 0L) == 0L }
        if (stillZero != sg.archivedByMemberIds) {
            rawGroupsById[groupId] = sg.copy(archivedByMemberIds = stillZero)
        }
    }

    private fun ensureInactiveMembersUnburdened(
        sg: StoredGroup,
        candidateTransactions: List<Transaction>,
        candidateSimplify: Boolean = sg.settings.simplifyPayments,
    ): ApiError? {
        val inactiveIds = sg.members.filter { !it.active }.map { it.participantId }.toSet()
        if (inactiveIds.isEmpty()) return null

        val currentTxs = transactionsByGroup[sg.groupId].orEmpty()
        val beforeObs = AllocationEngine.calculatePaymentObligations(
            sg.members.map { it.participantId },
            currentTxs,
            sg.settings.simplifyPayments,
        ).filter { it.fromParticipantId in inactiveIds || it.toParticipantId in inactiveIds }.toSet()

        val afterObs = AllocationEngine.calculatePaymentObligations(
            sg.members.map { it.participantId },
            candidateTransactions,
            candidateSimplify,
        ).filter { it.fromParticipantId in inactiveIds || it.toParticipantId in inactiveIds }.toSet()

        return if (afterObs != beforeObs && afterObs.isNotEmpty()) {
            ApiError(409, "CONFLICT", "This change would create or alter balances for a former group member.")
        } else null
    }

    private fun requireActiveGroupMember(groupId: String, callerId: String): Result<StoredGroup> {
        val sg = rawGroupsById[groupId] ?: return Result.failure(ApiError(404, "NOT_FOUND", "Group not found."))
        if (sg.members.none { it.participantId == callerId && it.active }) {
            return Result.failure(ApiError(403, "FORBIDDEN", "You are not an active member of this group."))
        }
        return Result.success(sg)
    }

    override fun listGroups(archived: Boolean): List<Group> {
        val uid = currentUserId ?: return emptyList()
        return rawGroupsById.values
            .filter { sg -> sg.members.any { it.participantId == uid && it.active } }
            .map { hydrateGroup(it, uid) }
            .filter { it.archived == archived }
    }

    override fun getGroup(groupId: String): Group? {
        val uid = currentUserId ?: return null
        val sg = rawGroupsById[groupId] ?: return null
        if (sg.members.none { it.participantId == uid && it.active }) return null
        return hydrateGroup(sg, uid)
    }

    override fun createGroup(
        name: String,
        currency: String,
        description: String?,
        simplifyPayments: Boolean,
        initialPlaceholdersOrContacts: List<Participant>,
        artwork: GroupArtworkPreset?,
    ): Result<Group> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val me = accountsById.getValue(uid)
        val meParticipant = Participant(
            participantId = me.userId,
            name = me.name,
            placeholder = false,
            active = true,
            hasPhoto = me.hasPhoto,
            avatarColorIndex = me.avatarColorIndex,
        )

        // Per OpenAPI: creating a group adds the creator; additional invitees start as placeholders (or added participants)
        val extraMembers = initialPlaceholdersOrContacts
            .filter { it.participantId != uid }
            .mapIndexed { idx, p ->
                // Per SHARE-05 / OpenAPI: inviting someone creates a group placeholder for immediate use
                val placeholderId = if (p.placeholder) p.participantId else nextUuid()
                Participant(
                    participantId = placeholderId,
                    name = p.name,
                    placeholder = true,
                    active = true,
                    avatarColorIndex = (idx + 1) % 7,
                )
            }

        val cleanName = name.trim().ifEmpty {
            extraMembers.take(2).joinToString(", ") { it.name }.ifEmpty { "New Group" }
        }
        if (cleanName.length > 50) {
            return Result.failure(ApiError(400, "INVALID_REQUEST", "Group name must be 50 characters or fewer."))
        }
        val cleanDescription = description?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanDescription != null && cleanDescription.length > 500) {
            return Result.failure(ApiError(400, "INVALID_REQUEST", "Group description must be 500 characters or fewer."))
        }

        val gid = nextUuid()
        val sg = StoredGroup(
            groupId = gid,
            name = cleanName,
            currency = currency.uppercase(),
            description = cleanDescription,
            settings = GroupSettings(simplifyPayments = simplifyPayments),
            members = listOf(meParticipant) + extraMembers,
            archivedByMemberIds = emptySet(),
            lastActivityAt = "Just now",
            artwork = artwork,
        )
        rawGroupsById[gid] = sg
        transactionsByGroup[gid] = mutableListOf()
        invitationsByGroup[gid] = mutableListOf()
        activitiesByGroup[gid] = mutableListOf(
            ActivityRecord(
                activityId = nextUuid(),
                groupId = gid,
                actorId = uid,
                action = "groupCreated",
                summary = "${me.firstName} created $cleanName",
                currency = sg.currency,
                createdAt = "Just now",
                sortOrder = nextOrder(),
            )
        )
        return Result.success(hydrateGroup(sg, uid))
    }

    override fun updateGroup(
        groupId: String,
        name: String?,
        description: String?,
        clearDescription: Boolean,
        simplifyPayments: Boolean?,
        artwork: GroupArtworkPreset?,
    ): Result<Group> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }
        val nextSimplify = simplifyPayments ?: sg.settings.simplifyPayments
        ensureInactiveMembersUnburdened(sg, transactionsByGroup[groupId].orEmpty(), nextSimplify)?.let {
            return Result.failure(it)
        }

        val nextName = name?.trim()?.let { trimmed ->
            if (trimmed.isEmpty()) return Result.failure(ApiError(400, "INVALID_REQUEST", "Group name cannot be empty."))
            if (trimmed.length > 50) return Result.failure(ApiError(400, "INVALID_REQUEST", "Group name must be 50 characters or fewer."))
            trimmed
        } ?: sg.name
        val nextDesc = when {
            clearDescription -> null
            description != null -> description.trim().takeIf { it.isNotEmpty() }?.also {
                if (it.length > 500) return Result.failure(ApiError(400, "INVALID_REQUEST", "Group description must be 500 characters or fewer."))
            }
            else -> sg.description
        }

        val updated = sg.copy(
            name = nextName,
            description = nextDesc,
            settings = sg.settings.copy(simplifyPayments = nextSimplify),
            artwork = artwork ?: sg.artwork,
            lastActivityAt = "Just now",
        )
        rawGroupsById[groupId] = updated
        recordActivity(
            groupId = groupId,
            actorId = uid,
            action = "groupUpdated",
            summary = "${actorName(uid)} updated group settings",
            currency = updated.currency,
        )
        return Result.success(hydrateGroup(updated, uid))
    }

    override fun setGroupArchived(groupId: String, archived: Boolean): Result<Group> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }
        val hydrated = hydrateGroup(sg, uid)
        if (archived && hydrated.myBalanceMinor != 0L) {
            val formatted = AllocationEngine.formatMinor(hydrated.myBalanceMinor, sg.currency, showPlus = true)
            return Result.failure(
                ApiError(409, "CONFLICT", "Settle your $formatted balance in ${sg.name} before archiving.")
            )
        }
        val nextSet = if (archived) sg.archivedByMemberIds + uid else sg.archivedByMemberIds - uid
        val updated = sg.copy(archivedByMemberIds = nextSet)
        rawGroupsById[groupId] = updated
        return Result.success(hydrateGroup(updated, uid))
    }

    override fun leaveGroup(groupId: String): Result<Unit> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }
        val hydrated = hydrateGroup(sg, uid)
        val hasObligation = hydrated.paymentObligations.any {
            it.fromParticipantId == uid || it.toParticipantId == uid
        } || hydrated.myBalanceMinor != 0L
        if (hasObligation) {
            val formatted = AllocationEngine.formatMinor(hydrated.myBalanceMinor, sg.currency, showPlus = true)
            return Result.failure(
                ApiError(409, "CONFLICT", "Your balance must be ${AllocationEngine.formatMinor(0L, sg.currency)} before leaving ${sg.name} (currently $formatted).")
            )
        }

        val usedInHistory = transactionsByGroup[groupId].orEmpty().any { tx ->
            when (tx) {
                is Transaction.Expense -> uid in tx.payers.keys || uid in tx.participantIds
                is Transaction.Settlement -> tx.fromParticipantId == uid || tx.toParticipantId == uid
            }
        } || activitiesByGroup[groupId].orEmpty().any { it.actorId == uid }
        val nextMembers = if (usedInHistory) {
            sg.members.map { if (it.participantId == uid) it.copy(active = false) else it }
        } else {
            sg.members.filterNot { it.participantId == uid }
        }

        val anyRemainingAccount = nextMembers.any { !it.placeholder && it.active }
        if (!anyRemainingAccount) {
            rawGroupsById.remove(groupId)
            transactionsByGroup.remove(groupId)
            invitationsByGroup.remove(groupId)
            activitiesByGroup.remove(groupId)
        } else {
            rawGroupsById[groupId] = sg.copy(
                members = nextMembers,
                archivedByMemberIds = sg.archivedByMemberIds - uid,
            )
            recordActivity(groupId, uid, "participantLeft", "${actorName(uid)} left the group", currency = sg.currency)
        }
        return Result.success(Unit)
    }

    // --- Placeholders & Invitations ---

    override fun addPlaceholder(groupId: String, name: String): Result<Participant> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(ApiError(400, "INVALID_REQUEST", "Enter a name."))
        }
        if (trimmed.length > 50) {
            return Result.failure(ApiError(400, "INVALID_REQUEST", "Name must be 50 characters or fewer."))
        }
        val placeholder = Participant(
            participantId = nextUuid(),
            name = trimmed,
            placeholder = true,
            active = true,
            avatarColorIndex = sg.members.size % 7,
        )
        rawGroupsById[groupId] = sg.copy(
            members = sg.members + placeholder,
            lastActivityAt = "Just now",
        )
        recordActivity(groupId, uid, "participantAdded", "${actorName(uid)} added $trimmed", currency = sg.currency)
        return Result.success(placeholder)
    }

    override fun renamePlaceholder(groupId: String, participantId: String, newName: String): Result<Participant> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }
        val target = sg.members.firstOrNull { it.participantId == participantId && it.active }
            ?: return Result.failure(ApiError(404, "NOT_FOUND", "Member not found."))
        if (!target.placeholder) {
            return Result.failure(ApiError(409, "CONFLICT", "Only placeholder members can be renamed."))
        }
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(ApiError(400, "INVALID_REQUEST", "Name cannot be empty."))
        }
        if (trimmed.length > 50) {
            return Result.failure(ApiError(400, "INVALID_REQUEST", "Name must be 50 characters or fewer."))
        }
        val updated = target.copy(name = trimmed)
        rawGroupsById[groupId] = sg.copy(
            members = sg.members.map { if (it.participantId == participantId) updated else it }
        )
        recordActivity(groupId, uid, "participantRenamed", "${actorName(uid)} renamed ${target.name} to $trimmed", currency = sg.currency)
        return Result.success(updated)
    }

    override fun removePlaceholder(groupId: String, participantId: String): Result<Unit> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }
        val target = sg.members.firstOrNull { it.participantId == participantId && it.active }
            ?: return Result.failure(ApiError(404, "NOT_FOUND", "Member not found."))
        if (!target.placeholder) {
            return Result.failure(ApiError(409, "CONFLICT", "Registered members cannot be removed by others."))
        }
        val hydrated = hydrateGroup(sg, uid)
        val bal = hydrated.balances.firstOrNull { it.participantId == participantId }?.amountMinor ?: 0L
        val hasObligation = hydrated.paymentObligations.any {
            it.fromParticipantId == participantId || it.toParticipantId == participantId
        } || bal != 0L
        if (hasObligation) {
            return Result.failure(
                ApiError(409, "CONFLICT", "${target.name} still has a non-zero balance (${AllocationEngine.formatMinor(bal, sg.currency, showPlus = true)}).")
            )
        }

        val usedInHistory = transactionsByGroup[groupId].orEmpty().any { tx ->
            when (tx) {
                is Transaction.Expense -> participantId in tx.payers.keys || participantId in tx.participantIds
                is Transaction.Settlement -> tx.fromParticipantId == participantId || tx.toParticipantId == participantId
            }
        } || activitiesByGroup[groupId].orEmpty().any {
            it.actorId == participantId || it.summary.contains(target.name)
        }
        val nextMembers = if (usedInHistory) {
            sg.members.map { if (it.participantId == participantId) it.copy(active = false) else it }
        } else {
            sg.members.filterNot { it.participantId == participantId }
        }
        invitationsByGroup[groupId]?.removeAll { it.participantId == participantId }
        rawGroupsById[groupId] = sg.copy(members = nextMembers)
        recordActivity(groupId, uid, "participantRemoved", "${actorName(uid)} removed ${target.name}", currency = sg.currency)
        return Result.success(Unit)
    }

    override fun getActiveInvitationForParticipant(groupId: String, participantId: String): Invitation? =
        invitationsByGroup[groupId]?.firstOrNull { it.participantId == participantId }

    override fun issueInvitation(
        groupId: String,
        participantId: String,
        phoneNumber: String?,
        username: String?,
        transactionId: String?,
    ): Result<Invitation> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }
        val target = sg.members.firstOrNull { it.participantId == participantId && it.active }
            ?: return Result.failure(ApiError(404, "NOT_FOUND", "Participant not found."))
        if (!target.placeholder) {
            return Result.failure(ApiError(409, "CONFLICT", "${target.name} already has a connected account."))
        }
        if (phoneNumber != null && username != null) {
            return Result.failure(ApiError(400, "INVALID_REQUEST", "Specify either phone number or username, not both."))
        }
        if (phoneNumber != null && !e164Regex.matches(phoneNumber)) {
            return Result.failure(ApiError(400, "INVALID_REQUEST", "Enter a valid phone number."))
        }
        val normalizedUsername = username?.trim()?.removePrefix("@")?.lowercase()
        if (normalizedUsername != null) {
            validateUsernameFormat(normalizedUsername)?.let { msg ->
                return Result.failure(ApiError(400, "INVALID_REQUEST", msg))
            }
        }
        if (transactionId != null && transactionsByGroup[groupId].orEmpty().none { it.transactionId == transactionId }) {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "Selected transaction does not belong to this group."))
        }

        val list = invitationsByGroup.getOrPut(groupId) { mutableListOf() }
        val existing = list.firstOrNull { it.participantId == participantId }
        if (existing != null) {
            val sameTarget = existing.phoneNumber == phoneNumber && existing.username == normalizedUsername
            val compatibleTx = existing.transactionId == transactionId || (transactionId == null && existing.transactionId != null)
            if (sameTarget && compatibleTx) {
                return Result.success(existing)
            }
            return Result.failure(
                ApiError(409, "CONFLICT", "An active invitation already exists for ${target.name}. Revoke it first to create a new link.")
            )
        }
        val invId = generateClientUuid()
        val created = Invitation(
            invitationId = invId,
            groupId = groupId,
            participantId = participantId,
            shareUrl = "https://cashbalancer.app/i/$invId",
            expiresAt = "2026-12-31T23:59:59Z",
            transactionId = transactionId,
            phoneNumber = phoneNumber,
            username = normalizedUsername,
        )
        list.add(created)

        // Deliver targeted invitations to the matching account's pending inbox
        val matchedRecipient = when {
            phoneNumber != null -> accountsById.values.firstOrNull { it.phoneNumber == phoneNumber }
            normalizedUsername != null -> accountsById.values.firstOrNull { it.username.equals(normalizedUsername, ignoreCase = true) }
            else -> null
        }
        if (matchedRecipient != null && matchedRecipient.userId != uid) {
            val inviter = accountsById[uid]?.let {
                Participant(it.userId, it.name, placeholder = false, active = true, hasPhoto = it.hasPhoto, avatarColorIndex = it.avatarColorIndex)
            } ?: sg.members.first { it.participantId == uid }
            val preview = sg.members.filter { it.active && it.participantId != participantId }.take(3)
            pendingInboxInvites.getOrPut(matchedRecipient.userId) { mutableListOf() }.add(
                PendingGroupInviteRecord(
                    invitation = GroupInvitation(
                        invitationId = invId,
                        groupId = groupId,
                        groupName = sg.name,
                        participantId = participantId,
                        invitedBy = inviter,
                        memberCount = sg.members.count { it.active },
                        previewMembers = preview,
                        transactionId = transactionId,
                        expiresAt = created.expiresAt,
                    ),
                    hiddenGroup = sg,
                    hiddenTransactions = transactionsByGroup[groupId].orEmpty().toList(),
                )
            )
        }

        recordActivity(groupId, uid, "invitationIssued", "${actorName(uid)} created an invite link for ${target.name}", currency = sg.currency)
        return Result.success(created)
    }

    override fun revokeInvitation(groupId: String, participantId: String): Result<Unit> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }
        val revokedIds = invitationsByGroup[groupId]
            ?.filter { it.participantId == participantId }
            ?.map { it.invitationId }
            ?.toSet()
            .orEmpty()
        invitationsByGroup[groupId]?.removeAll { it.participantId == participantId }
        if (revokedIds.isNotEmpty()) {
            pendingInboxInvites.values.forEach { inbox ->
                inbox.removeAll { it.invitation.invitationId in revokedIds }
            }
        }
        recordActivity(groupId, uid, "invitationRevoked", "${actorName(uid)} revoked an invite link", currency = sg.currency)
        return Result.success(Unit)
    }

    override fun listMyInvitations(): List<GroupInvitation> {
        val uid = currentUserId ?: return emptyList()
        return pendingInboxInvites[uid].orEmpty().map { it.invitation }
    }

    /**
     * `POST /group-invitations/{invitationId}/accept`:
     * Replaces the placeholder ID with the caller's userId throughout membership and transactions.
     * Supports both targeted inbox invitations and untargeted link invitations, merges safely if the
     * caller is already a member (rejecting overlap on `409`), and records `participantReplaced`.
     */
    override fun acceptInvitation(invitationId: String): Result<Group> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val me = accountsById.getValue(uid)

        val inbox = pendingInboxInvites[uid]
        val inboxRecord = inbox?.firstOrNull { it.invitation.invitationId == invitationId }
        val linkEntry = if (inboxRecord == null) {
            invitationsByGroup.entries.firstNotNullOfOrNull { (gid, invs) ->
                invs.firstOrNull { it.invitationId == invitationId && it.phoneNumber == null && it.username == null }
                    ?.let { gid to it }
            }
        } else null

        val groupId = inboxRecord?.invitation?.groupId ?: linkEntry?.first
            ?: return Result.failure(ApiError(404, "NOT_FOUND", "Invitation not found."))
        val placeholderId = inboxRecord?.invitation?.participantId ?: linkEntry?.second?.participantId
            ?: return Result.failure(ApiError(404, "NOT_FOUND", "Invitation not found."))

        val baseGroup = rawGroupsById[groupId] ?: inboxRecord?.hiddenGroup
            ?: return Result.failure(ApiError(404, "NOT_FOUND", "Group not found."))
        val baseTxs = transactionsByGroup[groupId]?.toList() ?: inboxRecord?.hiddenTransactions.orEmpty()

        val alreadyMember = baseGroup.members.any { it.participantId == uid }
        if (alreadyMember) {
            val hasOverlap = baseTxs.any { tx ->
                val parties = when (tx) {
                    is Transaction.Expense -> tx.payers.keys + tx.participantIds.toSet()
                    is Transaction.Settlement -> setOf(tx.fromParticipantId, tx.toParticipantId)
                }
                placeholderId in parties && uid in parties
            }
            if (hasOverlap) {
                return Result.failure(
                    ApiError(409, "CONFLICT", "Cannot merge this invitation because both identities appear on the same transaction.")
                )
            }
        }

        val meParticipant = Participant(
            participantId = uid,
            name = me.name,
            placeholder = false,
            active = true,
            hasPhoto = me.hasPhoto,
            avatarColorIndex = me.avatarColorIndex,
        )

        val replacedMembers = if (alreadyMember) {
            baseGroup.members.filterNot { it.participantId == placeholderId }
                .map { if (it.participantId == uid) meParticipant else it }
        } else {
            baseGroup.members.map { m ->
                if (m.participantId == placeholderId) meParticipant else m
            }
        }
        val replacedTxs = baseTxs.map { tx ->
            replaceParticipantInTransaction(tx, placeholderId, uid)
        }

        inboxRecord?.let { inbox.remove(it) }
        invitationsByGroup[groupId]?.removeAll { it.invitationId == invitationId || it.participantId == placeholderId }

        val activatedGroup = baseGroup.copy(
            members = replacedMembers,
            lastActivityAt = "Just now",
        )
        rawGroupsById[activatedGroup.groupId] = activatedGroup
        transactionsByGroup[activatedGroup.groupId] = replacedTxs.toMutableList()
        autoUnarchiveNonzeroMembers(activatedGroup.groupId)
        val groupActivities = activitiesByGroup.getOrPut(activatedGroup.groupId) { mutableListOf() }
        groupActivities.add(
            0,
            ActivityRecord(
                activityId = nextUuid(),
                groupId = activatedGroup.groupId,
                actorId = uid,
                action = "invitationAccepted",
                summary = "${me.firstName} joined ${activatedGroup.name}",
                currency = activatedGroup.currency,
                createdAt = "Just now",
                sortOrder = nextOrder(),
            ),
        )
        groupActivities.add(
            0,
            ActivityRecord(
                activityId = nextUuid(),
                groupId = activatedGroup.groupId,
                actorId = uid,
                action = "participantReplaced",
                summary = "${me.firstName} replaced placeholder member",
                currency = activatedGroup.currency,
                createdAt = "Just now",
                sortOrder = nextOrder(),
            ),
        )
        return Result.success(hydrateGroup(rawGroupsById.getValue(activatedGroup.groupId), uid))
    }

    override fun rejectInvitation(invitationId: String): Result<Unit> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val removed = pendingInboxInvites[uid]?.firstOrNull { it.invitation.invitationId == invitationId }
        pendingInboxInvites[uid]?.removeAll { it.invitation.invitationId == invitationId }
        if (removed != null) {
            invitationsByGroup[removed.invitation.groupId]?.removeAll { it.invitationId == invitationId }
            recordActivity(
                groupId = removed.invitation.groupId,
                actorId = uid,
                action = "invitationRejected",
                summary = "${actorName(uid)} declined an invitation",
                currency = removed.hiddenGroup.currency,
            )
        }
        return Result.success(Unit)
    }

    private fun replaceParticipantInTransaction(tx: Transaction, oldId: String, newId: String): Transaction {
        fun swap(id: String): String = if (id == oldId) newId else id
        return when (tx) {
            is Transaction.Expense -> tx.copy(
                payers = tx.payers.entries.associate { swap(it.key) to it.value },
                participantIds = tx.participantIds.map(::swap).distinct(),
                split = when (val s = tx.split) {
                    is Split.Ratios -> Split.Ratios(s.ratios.entries.associate { swap(it.key) to it.value })
                    is Split.Amounts -> Split.Amounts(s.amountsMinor.entries.associate { swap(it.key) to it.value })
                    null -> null
                },
                items = tx.items.map { item ->
                    item.copy(ratios = item.ratios.entries.associate { swap(it.key) to it.value })
                },
                shares = tx.shares.map { sh -> sh.copy(participantId = swap(sh.participantId)) },
                reviewedBy = tx.reviewedBy.map(::swap).toSet(),
            )
            is Transaction.Settlement -> tx.copy(
                fromParticipantId = swap(tx.fromParticipantId),
                toParticipantId = swap(tx.toParticipantId),
            )
        }
    }

    // --- Transactions APIs ---

    private fun validateExpensePayload(
        groupCurrency: String,
        totalMinor: Long,
        originalCurrency: String?,
        originalTotalMinor: Long?,
        participantIds: List<String>,
        itemizationMode: ItemizationMode,
        split: Split?,
        items: List<ExpenseItem>,
        adjustments: Adjustments,
    ): ApiError? {
        if (itemizationMode == ItemizationMode.NONE && !adjustments.isEmpty) {
            return ApiError(400, "INVALID_REQUEST", "Tax, tip, and discounts require an itemized expense.")
        }
        if (itemizationMode != ItemizationMode.NONE && items.isEmpty()) {
            return ApiError(422, "VALIDATION_ERROR", "Add at least one line item.")
        }

        val participantSet = participantIds.toSet()
        if (itemizationMode != ItemizationMode.ALLOCATED) {
            when (split) {
                is Split.Ratios -> if (!split.ratios.keys.all { it in participantSet }) {
                    return ApiError(422, "VALIDATION_ERROR", "Split ratios must belong to expense participants.")
                }
                is Split.Amounts -> {
                    if (!split.amountsMinor.keys.all { it in participantSet }) {
                        return ApiError(422, "VALIDATION_ERROR", "Individual amounts must belong to expense participants.")
                    }
                    if (split.amountsMinor.values.sum() != totalMinor) {
                        return ApiError(422, "VALIDATION_ERROR", "Individual amounts must add up to the total.")
                    }
                }
                null -> Unit
            }
        }

        if (itemizationMode == ItemizationMode.ALLOCATED) {
            val itemsSum = items.sumOf { it.amountMinor }
            if (itemsSum <= 0L && !adjustments.isEmpty) {
                return ApiError(422, "VALIDATION_ERROR", "Item subtotal must be positive when applying tax, tip, or discounts.")
            }
            if (items.any { item -> !item.ratios.keys.all { it in participantSet } }) {
                return ApiError(422, "VALIDATION_ERROR", "Item assignees must belong to expense participants.")
            }
            val cleanOrigCurr = originalCurrency?.takeIf { !it.equals(groupCurrency, ignoreCase = true) }
            val expectedTotal = if (cleanOrigCurr != null && originalTotalMinor != null) originalTotalMinor else totalMinor
            if (itemsSum + adjustments.netAdjustmentMinor != expectedTotal) {
                return ApiError(422, "VALIDATION_ERROR", "Line items and adjustments must add up to the total.")
            }
        }
        return null
    }

    override fun listTransactions(
        groupId: String,
        resolved: Boolean?,
        reviewedByMe: Boolean?,
    ): List<Transaction> {
        val uid = currentUserId ?: return emptyList()
        if (requireActiveGroupMember(groupId, uid).isFailure) return emptyList()
        val all = transactionsByGroup[groupId].orEmpty()
            .sortedByDescending { it.sortOrder }

        if (resolved == null && reviewedByMe == null) return all

        // Per OpenAPI: either filter restricts results to allocated expenses; reviewedByMe requires caller participation
        return all.filterIsInstance<Transaction.Expense>().filter { exp ->
            if (exp.itemizationMode != ItemizationMode.ALLOCATED) return@filter false
            val matchesResolved = resolved == null || exp.resolved == resolved
            val matchesReviewed = reviewedByMe == null || (uid in exp.participantIds && (uid in exp.reviewedBy) == reviewedByMe)
            matchesResolved && matchesReviewed
        }
    }

    override fun getTransaction(groupId: String, transactionId: String): Transaction? {
        val uid = currentUserId ?: return null
        if (requireActiveGroupMember(groupId, uid).isFailure) return null
        return transactionsByGroup[groupId]?.firstOrNull { it.transactionId == transactionId }
    }

    override fun createExpense(
        groupId: String,
        title: String,
        totalMinor: Long,
        occurredAt: String,
        originalCurrency: String?,
        originalTotalMinor: Long?,
        payers: Map<String, Long>,
        participantIds: List<String>,
        itemizationMode: ItemizationMode,
        split: Split?,
        items: List<ExpenseItem>,
        adjustments: Adjustments,
        hasReceiptImage: Boolean,
        transactionId: String,
    ): Result<Transaction.Expense> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }

        if (transactionsByGroup[groupId].orEmpty().any { it.transactionId == transactionId }) {
            return Result.failure(ApiError(409, "CONFLICT", "A transaction with this ID already exists."))
        }
        if (title.trim().isEmpty()) {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "Enter a title for this expense."))
        }
        if (totalMinor <= 0L) {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "Amount must be greater than zero."))
        }
        if (participantIds.isEmpty()) {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "Select at least one participant."))
        }
        val activeIds = sg.members.filter { it.active }.map { it.participantId }.toSet()
        if (!payers.keys.all { it in activeIds } || payers.values.sum() != totalMinor) {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "Payer amounts must match the total."))
        }
        if (!participantIds.all { it in activeIds }) {
            return Result.failure(ApiError(409, "CONFLICT", "All participants must be active group members."))
        }
        validateExpensePayload(
            groupCurrency = sg.currency,
            totalMinor = totalMinor,
            originalCurrency = originalCurrency,
            originalTotalMinor = originalTotalMinor,
            participantIds = participantIds,
            itemizationMode = itemizationMode,
            split = split,
            items = items,
            adjustments = adjustments,
        )?.let { return Result.failure(it) }

        val slot = sg.tieRotationCounter
        val isResolved = itemizationMode != ItemizationMode.ALLOCATED || items.all { it.isAssigned }
        // Per OpenAPI: newly created allocated expenses start unreviewed; clients call PUT .../my-review explicitly.
        val initialReviewed = emptySet<String>()
        val shares = AllocationEngine.calculateExpenseShares(
            totalMinor = totalMinor,
            participantIds = participantIds,
            itemizationMode = itemizationMode,
            split = if (itemizationMode == ItemizationMode.ALLOCATED) null else split,
            items = items,
            adjustments = adjustments,
            reviewedBy = initialReviewed,
            rotationSlot = slot,
        )

        val cleanOrigCurr = originalCurrency?.takeIf { !it.equals(sg.currency, ignoreCase = true) }
        val expense = Transaction.Expense(
            transactionId = transactionId,
            groupId = groupId,
            totalMinor = totalMinor,
            occurredAt = occurredAt,
            etag = "v1",
            sortOrder = nextOrder(),
            originalCurrency = cleanOrigCurr,
            originalTotalMinor = if (cleanOrigCurr != null) originalTotalMinor else null,
            title = title.trim(),
            payers = payers,
            participantIds = participantIds.distinct(),
            itemizationMode = itemizationMode,
            split = if (itemizationMode == ItemizationMode.ALLOCATED) null else split,
            items = items,
            adjustments = adjustments,
            shares = shares,
            resolved = isResolved,
            reviewedBy = initialReviewed,
            hasReceiptImage = hasReceiptImage,
            rotationSlot = slot,
        )

        val list = transactionsByGroup.getOrPut(groupId) { mutableListOf() }
        list.add(0, expense)
        rawGroupsById[groupId] = sg.copy(
            lastActivityAt = occurredAt,
            tieRotationCounter = slot + 1,
        )
        autoUnarchiveNonzeroMembers(groupId)
        recordActivity(
            groupId = groupId,
            actorId = uid,
            action = "transactionCreated",
            summary = "${actorName(uid)} added ${expense.title}",
            detail = sg.name,
            amountMinor = expense.totalMinor,
            currency = sg.currency,
            transactionId = expense.transactionId,
        )
        return Result.success(expense)
    }

    override fun createSettlement(
        groupId: String,
        fromParticipantId: String,
        toParticipantId: String,
        totalMinor: Long,
        paymentMethod: String,
        occurredAt: String,
        originalCurrency: String?,
        originalTotalMinor: Long?,
        transactionId: String,
    ): Result<Transaction.Settlement> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }
        if (transactionsByGroup[groupId].orEmpty().any { it.transactionId == transactionId }) {
            return Result.failure(ApiError(409, "CONFLICT", "A transaction with this ID already exists."))
        }
        if (fromParticipantId == toParticipantId) {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "Payer and recipient must be different people."))
        }
        if (totalMinor <= 0L) {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "Amount must be greater than zero."))
        }
        val activeIds = sg.members.filter { it.active }.map { it.participantId }.toSet()
        if (fromParticipantId !in activeIds || toParticipantId !in activeIds) {
            return Result.failure(ApiError(409, "CONFLICT", "Both members must be active in this group."))
        }

        val cleanOrigCurr = originalCurrency?.takeIf { !it.equals(sg.currency, ignoreCase = true) }
        val settlement = Transaction.Settlement(
            transactionId = transactionId,
            groupId = groupId,
            totalMinor = totalMinor,
            occurredAt = occurredAt,
            etag = "v1",
            sortOrder = nextOrder(),
            originalCurrency = cleanOrigCurr,
            originalTotalMinor = if (cleanOrigCurr != null) originalTotalMinor else null,
            fromParticipantId = fromParticipantId,
            toParticipantId = toParticipantId,
            paymentMethod = paymentMethod.trim().ifEmpty { "Cash" },
        )

        transactionsByGroup.getOrPut(groupId) { mutableListOf() }.add(0, settlement)
        rawGroupsById[groupId] = sg.copy(lastActivityAt = occurredAt)
        autoUnarchiveNonzeroMembers(groupId)

        val fromName = sg.members.firstOrNull { it.participantId == fromParticipantId }?.firstName ?: "Member"
        val toName = sg.members.firstOrNull { it.participantId == toParticipantId }?.firstName ?: "Member"
        recordActivity(
            groupId = groupId,
            actorId = uid,
            action = "transactionCreated",
            summary = "$fromName paid $toName via ${settlement.paymentMethod}",
            detail = sg.name,
            amountMinor = settlement.totalMinor,
            currency = sg.currency,
            transactionId = settlement.transactionId,
        )
        return Result.success(settlement)
    }

    /**
     * `PATCH /groups/{groupId}/transactions/{transactionId}` for an Expense.
     * Enforces OpenAPI ETag preconditions AND exact review invalidation vs preservation rules!
     */
    override fun updateExpense(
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
    ): Result<Transaction.Expense> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }
        val list = transactionsByGroup[groupId] ?: return Result.failure(ApiError(404, "NOT_FOUND", "Transaction not found."))
        val idx = list.indexOfFirst { it.transactionId == transactionId }
        if (idx < 0) return Result.failure(ApiError(404, "NOT_FOUND", "Transaction not found."))
        val existing = list[idx] as? Transaction.Expense
            ?: return Result.failure(ApiError(400, "INVALID_REQUEST", "Transaction type is immutable."))

        if (ifMatchEtag.isBlank()) {
            return Result.failure(ApiError(428, "PRECONDITION_REQUIRED", "Missing version header."))
        }
        if (existing.etag != ifMatchEtag) {
            return Result.failure(ApiError(412, "STALE_VERSION", "This receipt was updated by someone else. Please review the latest version."))
        }
        if (totalMinor <= 0L) {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "Amount must be greater than zero."))
        }
        if (participantIds.isEmpty()) {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "Select at least one participant."))
        }
        if (payers.values.sum() != totalMinor) {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "Payer amounts must match the total."))
        }
        validateExpensePayload(
            groupCurrency = sg.currency,
            totalMinor = totalMinor,
            originalCurrency = originalCurrency,
            originalTotalMinor = originalTotalMinor,
            participantIds = participantIds,
            itemizationMode = itemizationMode,
            split = split,
            items = items,
            adjustments = adjustments,
        )?.let { return Result.failure(it) }

        // OpenAPI review reset rule:
        // Reset reviews after changes to amounts, currencies, payers, participants, adjustments,
        // or item content including item names, additions and removals (order-insensitive map match).
        // Preserve reviews for assignment/ratio changes, transaction title edits, and image changes.
        val existingItemsSignature = existing.items.associate { it.itemId to (it.title to it.amountMinor) }
        val nextItemsSignature = items.associate { it.itemId to (it.title to it.amountMinor) }
        val cleanOrigCurr = originalCurrency?.takeIf { !it.equals(sg.currency, ignoreCase = true) }
        val mustResetReviews =
            existing.totalMinor != totalMinor ||
                existing.originalCurrency != cleanOrigCurr ||
                existing.originalTotalMinor != (if (cleanOrigCurr != null) originalTotalMinor else null) ||
                existing.payers != payers ||
                existing.participantIds.toSet() != participantIds.toSet() ||
                existing.itemizationMode != itemizationMode ||
                existing.adjustments != adjustments ||
                existingItemsSignature != nextItemsSignature

        val nextReviewedBy = when {
            itemizationMode != ItemizationMode.ALLOCATED -> emptySet()
            mustResetReviews -> emptySet()
            else -> existing.reviewedBy.intersect(participantIds.toSet())
        }

        val isResolved = itemizationMode != ItemizationMode.ALLOCATED || items.all { it.isAssigned }
        val shares = AllocationEngine.calculateExpenseShares(
            totalMinor = totalMinor,
            participantIds = participantIds,
            itemizationMode = itemizationMode,
            split = if (itemizationMode == ItemizationMode.ALLOCATED) null else split,
            items = items,
            adjustments = adjustments,
            reviewedBy = nextReviewedBy,
            rotationSlot = existing.rotationSlot,
        )

        val nextVersionNum = (existing.etag.removePrefix("v").toIntOrNull() ?: 1) + 1
        if (!hasReceiptImage) {
            removeStoredReceiptImage(transactionId)
        }
        val updated = existing.copy(
            totalMinor = totalMinor,
            updatedAt = "Just now",
            originalCurrency = cleanOrigCurr,
            originalTotalMinor = if (cleanOrigCurr != null) originalTotalMinor else null,
            etag = "v$nextVersionNum",
            title = title.trim().ifEmpty { existing.title },
            payers = payers,
            participantIds = participantIds.distinct(),
            itemizationMode = itemizationMode,
            split = if (itemizationMode == ItemizationMode.ALLOCATED) null else split,
            items = items,
            adjustments = adjustments,
            shares = shares,
            resolved = isResolved,
            reviewedBy = nextReviewedBy,
            hasReceiptImage = hasReceiptImage,
            imageUrl = if (hasReceiptImage) existing.imageUrl else null,
            imageUrlExpiresAt = if (hasReceiptImage) existing.imageUrlExpiresAt else null,
        )

        val candidateList = list.toMutableList().also { it[idx] = updated }
        ensureInactiveMembersUnburdened(sg, candidateList)?.let { return Result.failure(it) }

        list[idx] = updated
        rawGroupsById[groupId] = sg.copy(lastActivityAt = "Just now")
        autoUnarchiveNonzeroMembers(groupId)
        recordActivity(
            groupId = groupId,
            actorId = uid,
            action = "transactionUpdated",
            summary = "${actorName(uid)} updated ${updated.title}",
            detail = sg.name,
            amountMinor = updated.totalMinor,
            currency = sg.currency,
            transactionId = updated.transactionId,
        )
        return Result.success(updated)
    }

    override fun updateSettlement(
        groupId: String,
        transactionId: String,
        ifMatchEtag: String,
        fromParticipantId: String,
        toParticipantId: String,
        totalMinor: Long,
        paymentMethod: String,
        occurredAt: String?,
        originalCurrency: String?,
        originalTotalMinor: Long?,
    ): Result<Transaction.Settlement> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }
        val list = transactionsByGroup[groupId] ?: return Result.failure(ApiError(404, "NOT_FOUND", "Transaction not found."))
        val idx = list.indexOfFirst { it.transactionId == transactionId }
        if (idx < 0) return Result.failure(ApiError(404, "NOT_FOUND", "Transaction not found."))
        val existing = list[idx] as? Transaction.Settlement
            ?: return Result.failure(ApiError(400, "INVALID_REQUEST", "Transaction type is immutable."))

        if (ifMatchEtag.isBlank()) {
            return Result.failure(ApiError(428, "PRECONDITION_REQUIRED", "Missing version header."))
        }
        if (existing.etag != ifMatchEtag) {
            return Result.failure(ApiError(412, "STALE_VERSION", "This payment was updated by someone else. Please review the latest version."))
        }
        if (fromParticipantId == toParticipantId) {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "Payer and recipient must be different people."))
        }
        if (totalMinor <= 0L) {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "Amount must be greater than zero."))
        }
        val activeIds = sg.members.filter { it.active }.map { it.participantId }.toSet()
        if (fromParticipantId !in activeIds || toParticipantId !in activeIds) {
            return Result.failure(ApiError(409, "CONFLICT", "Both members must be active in this group."))
        }

        val nextVersionNum = (existing.etag.removePrefix("v").toIntOrNull() ?: 1) + 1
        val cleanOrigCurr = originalCurrency?.takeIf { !it.equals(sg.currency, ignoreCase = true) }
        val updated = existing.copy(
            totalMinor = totalMinor,
            occurredAt = occurredAt?.takeIf { it.isNotBlank() } ?: existing.occurredAt,
            updatedAt = "Just now",
            originalCurrency = cleanOrigCurr,
            originalTotalMinor = if (cleanOrigCurr != null) originalTotalMinor else null,
            etag = "v$nextVersionNum",
            fromParticipantId = fromParticipantId,
            toParticipantId = toParticipantId,
            paymentMethod = paymentMethod.trim().ifEmpty { existing.paymentMethod },
        )

        val candidateList = list.toMutableList().also { it[idx] = updated }
        ensureInactiveMembersUnburdened(sg, candidateList)?.let { return Result.failure(it) }

        list[idx] = updated
        rawGroupsById[groupId] = sg.copy(lastActivityAt = "Just now")
        autoUnarchiveNonzeroMembers(groupId)
        val fromName = sg.members.firstOrNull { it.participantId == fromParticipantId }?.firstName ?: "Member"
        val toName = sg.members.firstOrNull { it.participantId == toParticipantId }?.firstName ?: "Member"
        recordActivity(
            groupId = groupId,
            actorId = uid,
            action = "transactionUpdated",
            summary = "${actorName(uid)} updated payment ($fromName \u2192 $toName)",
            detail = "Via ${updated.paymentMethod}",
            amountMinor = updated.totalMinor,
            currency = sg.currency,
            transactionId = updated.transactionId,
        )
        return Result.success(updated)
    }

    /**
     * `PUT /groups/{groupId}/transactions/{transactionId}/my-review`:
     * One-way review completion (repeatable, no manual undo). Recalculates provisional shares immediately.
     */
    override fun markReviewed(
        groupId: String,
        transactionId: String,
        ifMatchEtag: String,
        reviewerId: String?,
    ): Result<Transaction.Expense> {
        val uid = reviewerId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }
        if (ifMatchEtag.isBlank()) {
            return Result.failure(ApiError(428, "PRECONDITION_REQUIRED", "Missing version header."))
        }
        val list = transactionsByGroup[groupId] ?: return Result.failure(ApiError(404, "NOT_FOUND", "Transaction not found."))
        val idx = list.indexOfFirst { it.transactionId == transactionId }
        if (idx < 0) return Result.failure(ApiError(404, "NOT_FOUND", "Transaction not found."))
        val existing = list[idx] as? Transaction.Expense
            ?: return Result.failure(ApiError(409, "CONFLICT", "Only itemized receipts support review."))

        if (existing.itemizationMode != ItemizationMode.ALLOCATED) {
            return Result.failure(ApiError(409, "CONFLICT", "Only itemized receipts require participant review."))
        }
        if (uid !in existing.participantIds) {
            return Result.failure(ApiError(403, "FORBIDDEN", "Only participants on this receipt can mark it reviewed."))
        }
        if (existing.etag != ifMatchEtag) {
            return Result.failure(ApiError(412, "STALE_VERSION", "This receipt changed recently. Refreshed to latest."))
        }
        if (uid in existing.reviewedBy) {
            return Result.success(existing)
        }

        val nextReviewed = existing.reviewedBy + uid
        val nextShares = AllocationEngine.calculateExpenseShares(
            totalMinor = existing.totalMinor,
            participantIds = existing.participantIds,
            itemizationMode = existing.itemizationMode,
            split = null,
            items = existing.items,
            adjustments = existing.adjustments,
            reviewedBy = nextReviewed,
            rotationSlot = existing.rotationSlot,
        )
        val nextVersion = (existing.etag.removePrefix("v").toIntOrNull() ?: 1) + 1
        val updated = existing.copy(
            reviewedBy = nextReviewed,
            shares = nextShares,
            etag = "v$nextVersion",
            updatedAt = "Just now",
        )

        val candidateList = list.toMutableList().also { it[idx] = updated }
        ensureInactiveMembersUnburdened(sg, candidateList)?.let { return Result.failure(it) }

        list[idx] = updated
        autoUnarchiveNonzeroMembers(groupId)
        recordActivity(
            groupId = groupId,
            actorId = uid,
            action = "transactionReviewed",
            summary = "${actorName(uid)} reviewed ${updated.title}",
            detail = sg.name,
            transactionId = updated.transactionId,
            currency = sg.currency,
        )
        return Result.success(updated)
    }

    override fun deleteTransaction(
        groupId: String,
        transactionId: String,
        ifMatchEtag: String,
    ): Result<Unit> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }
        if (ifMatchEtag.isBlank()) {
            return Result.failure(ApiError(428, "PRECONDITION_REQUIRED", "Missing version header."))
        }
        val list = transactionsByGroup[groupId] ?: return Result.failure(ApiError(404, "NOT_FOUND", "Transaction not found."))
        val target = list.firstOrNull { it.transactionId == transactionId }
            ?: return Result.failure(ApiError(404, "NOT_FOUND", "Transaction not found."))
        if (target.etag != ifMatchEtag) {
            return Result.failure(ApiError(412, "STALE_VERSION", "Transaction was updated; please try again."))
        }

        val candidateList = list.filterNot { it.transactionId == transactionId }
        ensureInactiveMembersUnburdened(sg, candidateList)?.let { return Result.failure(it) }

        list.removeAll { it.transactionId == transactionId }
        removeStoredReceiptImage(transactionId)
        autoUnarchiveNonzeroMembers(groupId)
        val label = when (target) {
            is Transaction.Expense -> target.title
            is Transaction.Settlement -> "${target.paymentMethod} payment"
        }
        recordActivity(
            groupId = groupId,
            actorId = uid,
            action = "transactionDeleted",
            summary = "${actorName(uid)} deleted $label",
            amountMinor = target.totalMinor,
            currency = sg.currency,
            transactionId = transactionId,
        )
        return Result.success(Unit)
    }

    override fun putReceiptImage(
        groupId: String,
        transactionId: String,
        ifMatchEtag: String,
        jpegBytes: ByteArray,
    ): Result<String> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }
        if (ifMatchEtag.isBlank()) {
            return Result.failure(ApiError(428, "PRECONDITION_REQUIRED", "Missing version header."))
        }
        val list = transactionsByGroup[groupId] ?: return Result.failure(ApiError(404, "NOT_FOUND", "Transaction not found."))
        val idx = list.indexOfFirst { it.transactionId == transactionId }
        if (idx < 0) return Result.failure(ApiError(404, "NOT_FOUND", "Transaction not found."))
        val existing = list[idx] as? Transaction.Expense
            ?: return Result.failure(ApiError(409, "CONFLICT", "Only expenses can have receipt images."))
        if (existing.etag != ifMatchEtag) {
            return Result.failure(ApiError(412, "STALE_VERSION", "This receipt changed recently. Refreshed to latest."))
        }

        if (jpegBytes.size > ReceiptImageSpec.MAX_RECEIPT_JPEG_BYTES) {
            return Result.failure(ApiError(413, "IMAGE_TOO_LARGE", "Image exceeds 500000 bytes"))
        }
        val sanitized = ReceiptImageSpec.stripJpegMetadataSegments(jpegBytes, keepJfifApp0 = false)
        ReceiptImageSpec.validateBackendJpeg(sanitized).getOrElse { return Result.failure(it) }

        removeStoredReceiptImage(transactionId)
        val objectKey = "transactions/${nextUuid()}.jpg"
        val signedUrl = "https://images.invalid/${nextUuid()}"
        val expiresAt = "2027-01-01T21:00:00Z"
        storedImageBlobsByKey[objectKey] = sanitized.copyOf()
        transactionImageKeyByTxId[transactionId] = objectKey
        signedImageLinks[signedUrl] = objectKey

        val nextVersion = (existing.etag.removePrefix("v").toIntOrNull() ?: 1) + 1
        val newEtag = "v$nextVersion"
        // Per OpenAPI: image changes preserve reviewedBy
        list[idx] = existing.copy(
            etag = newEtag,
            updatedAt = "Just now",
            hasReceiptImage = true,
            imageUrl = signedUrl,
            imageUrlExpiresAt = expiresAt,
        )
        rawGroupsById[groupId] = sg.copy(lastActivityAt = "Just now")
        recordActivity(
            groupId = groupId,
            actorId = uid,
            action = "transactionImageUpdated",
            summary = "${actorName(uid)} attached a receipt photo to ${existing.title}",
            detail = sg.name,
            currency = sg.currency,
            transactionId = existing.transactionId,
        )
        return Result.success(newEtag)
    }

    override fun deleteReceiptImage(
        groupId: String,
        transactionId: String,
        ifMatchEtag: String,
    ): Result<String> {
        val uid = currentUserId ?: return Result.failure(ApiError(401, "UNAUTHENTICATED", "Not signed in."))
        val sg = requireActiveGroupMember(groupId, uid).getOrElse { return Result.failure(it) }
        if (ifMatchEtag.isBlank()) {
            return Result.failure(ApiError(428, "PRECONDITION_REQUIRED", "Missing version header."))
        }
        val list = transactionsByGroup[groupId] ?: return Result.failure(ApiError(404, "NOT_FOUND", "Transaction not found."))
        val idx = list.indexOfFirst { it.transactionId == transactionId }
        if (idx < 0) return Result.failure(ApiError(404, "NOT_FOUND", "Transaction not found."))
        val existing = list[idx] as? Transaction.Expense
            ?: return Result.failure(ApiError(409, "CONFLICT", "Only expenses can have receipt images."))
        if (existing.etag != ifMatchEtag) {
            return Result.failure(ApiError(412, "STALE_VERSION", "This receipt changed recently. Refreshed to latest."))
        }

        removeStoredReceiptImage(transactionId)
        val nextVersion = (existing.etag.removePrefix("v").toIntOrNull() ?: 1) + 1
        val newEtag = "v$nextVersion"
        list[idx] = existing.copy(
            etag = newEtag,
            updatedAt = "Just now",
            hasReceiptImage = false,
            imageUrl = null,
            imageUrlExpiresAt = null,
        )
        rawGroupsById[groupId] = sg.copy(lastActivityAt = "Just now")
        recordActivity(
            groupId = groupId,
            actorId = uid,
            action = "transactionImageRemoved",
            summary = "${actorName(uid)} removed the receipt photo from ${existing.title}",
            detail = sg.name,
            currency = sg.currency,
            transactionId = existing.transactionId,
        )
        return Result.success(newEtag)
    }

    override fun downloadImage(imageUrl: String): Result<ByteArray> {
        val key = signedImageLinks[imageUrl]
            ?: return Result.failure(ApiError(404, "NOT_FOUND", "Image URL expired or not found."))
        val blob = storedImageBlobsByKey[key]
            ?: return Result.failure(ApiError(404, "NOT_FOUND", "Stored image not found."))
        return Result.success(blob.copyOf())
    }

    private fun removeStoredReceiptImage(transactionId: String) {
        val prevKey = transactionImageKeyByTxId.remove(transactionId) ?: return
        storedImageBlobsByKey.remove(prevKey)
        val linksToRemove = signedImageLinks.entries.filter { it.value == prevKey }.map { it.key }
        for (link in linksToRemove) {
            signedImageLinks.remove(link)
        }
    }

    // --- Activity & Exchange Rates ---

    override fun listGroupActivity(groupId: String): List<ActivityRecord> {
        val uid = currentUserId ?: return emptyList()
        if (requireActiveGroupMember(groupId, uid).isFailure) return emptyList()
        return activitiesByGroup[groupId].orEmpty().sortedByDescending { it.sortOrder }
    }

    override fun listAllVisibleTransactions(): List<Pair<Group, Transaction>> {
        val activeGroups = listGroups(archived = false)
        return activeGroups
            .flatMap { g -> listTransactions(g.groupId).map { g to it } }
            .sortedByDescending { it.second.sortOrder }
    }

    override fun getExchangeRate(from: String, to: String, date: String?): Result<ExchangeRate> {
        val f = from.uppercase()
        val t = to.uppercase()
        val toUsd = mapOf(
            "USD" to 1.0,
            "EUR" to 1.09,
            "GBP" to 1.27,
            "CAD" to 0.72,
            "AUD" to 0.65,
            "JPY" to 0.0067,
        )
        val fromRate = toUsd[f] ?: return Result.failure(ApiError(404, "NOT_FOUND", "Rate unavailable for $f."))
        val toRate = toUsd[t] ?: return Result.failure(ApiError(404, "NOT_FOUND", "Rate unavailable for $t."))
        val rate = ((fromRate / toRate) * 10000.0).toLong() / 10000.0
        return Result.success(
            ExchangeRate(
                from = f,
                to = t,
                rate = if (f == t) 1.0 else rate,
                effectiveDate = date ?: "2026-12-25",
                rateTimestamp = "2026-12-25T16:00:00Z",
            )
        )
    }

    private fun actorName(actorId: String): String =
        accountsById[actorId]?.firstName ?: "Someone"

    private fun recordActivity(
        groupId: String,
        actorId: String,
        action: String,
        summary: String,
        detail: String? = null,
        amountMinor: Long? = null,
        currency: String = "USD",
        transactionId: String? = null,
    ) {
        activitiesByGroup.getOrPut(groupId) { mutableListOf() }.add(
            0,
            ActivityRecord(
                activityId = nextUuid(),
                groupId = groupId,
                actorId = actorId,
                action = action,
                summary = summary,
                detail = detail,
                amountMinor = amountMinor,
                currency = currency,
                transactionId = transactionId,
                createdAt = "Just now",
                sortOrder = nextOrder(),
            )
        )
    }
}
