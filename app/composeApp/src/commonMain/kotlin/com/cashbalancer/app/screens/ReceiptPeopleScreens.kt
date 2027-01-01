package com.cashbalancer.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.ActionChevronLink
import com.cashbalancer.app.components.AvatarStack
import com.cashbalancer.app.components.BottomDock
import com.cashbalancer.app.components.BottomSheetOverlay
import com.cashbalancer.app.components.CBTextField
import com.cashbalancer.app.components.CreamCard
import com.cashbalancer.app.components.CurrencyPicker
import com.cashbalancer.app.components.CurrencyPickerStyle
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.GroupArtworkAvatar
import com.cashbalancer.app.components.InfoBanner
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.PersonAvatar
import com.cashbalancer.app.components.PillTone
import com.cashbalancer.app.components.PrimaryButton
import com.cashbalancer.app.components.ScreenTitleHeader
import com.cashbalancer.app.components.SheetHeader
import com.cashbalancer.app.components.StatusPill
import com.cashbalancer.app.components.StepHeaderBar
import com.cashbalancer.app.model.Participant
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
/** Step 2 of 3: pick an existing group, edit who is included, or add new people. */

/**
 * Step 2a — `02 Receipt create group prompt.png` (0 groups or "+ Add new people instead").
 */
@Composable
fun ReceiptCreateGroupScreen(state: AppStateHolder) {
    val draft = state.receiptDraft ?: return
    val uid = state.currentUserId
    var search by remember { mutableStateOf("") }
    val directoryContacts = state.directoryContacts()

    val availableContacts = directoryContacts.filter { c ->
        draft.newGroupPeople.none { it.participantId == c.participantId || it.name.equals(c.name, ignoreCase = true) } &&
            (search.isBlank() || c.name.contains(search, ignoreCase = true))
    }

    fun addPersonToDraft(person: Participant) {
        val nextPeople = draft.newGroupPeople + person
        val nextIds = nextPeople.map { it.participantId }
        state.receiptDraft = draft.copy(
            groupId = "",
            newGroupPeople = nextPeople,
            participantIds = nextIds,
        )
    }

    MintScreenContainer {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StepHeaderBar(
                backLabel = state.backLabelFor("Review"),
                stepLabel = "Step 2 of 3",
                onBack = { state.popBack() },
            )

            ScreenTitleHeader(
                title = "Who\u2019s splitting this?",
                subtitle = "Add everyone on this bill so you can split items and track who owes what.",
            )

            CBTextField(
                value = draft.newGroupName,
                onValueChange = { state.receiptDraft = draft.copy(groupId = "", newGroupName = it.take(50)) },
                label = "Group name (optional)",
                placeholder = draft.title,
                containerColor = CBColors.Canvas,
            )

            CurrencyPicker(
                selectedCurrency = draft.newGroupCurrency,
                onSelectCurrency = { newCode ->
                    val billCurr = draft.originalCurrency ?: draft.currency
                    val nextOrig = billCurr.takeIf { !it.equals(newCode, ignoreCase = true) }
                    val nextRate = if (nextOrig != null) state.exchangeRate(nextOrig, newCode) else 1.0
                    state.receiptDraft = draft.copy(
                        groupId = "",
                        newGroupCurrency = newCode,
                        currency = newCode,
                        originalCurrency = nextOrig,
                        exchangeRate = nextRate,
                    )
                },
                label = "Currency",
                style = CurrencyPickerStyle.FIELD,
                containerColor = CBColors.Canvas,
            )

            val trimmedSearch = search.trim()
            fun addTypedGuest() {
                if (trimmedSearch.isNotEmpty()) {
                    val matchedContact = availableContacts.firstOrNull {
                        it.name.equals(trimmedSearch, ignoreCase = true)
                    }
                    addPersonToDraft(
                        matchedContact ?: Participant(
                            participantId = state.newClientId(),
                            name = trimmedSearch,
                            placeholder = true,
                            active = true,
                            avatarColorIndex = draft.newGroupPeople.size % 7,
                        )
                    )
                    search = ""
                }
            }

            CBTextField(
                value = search,
                onValueChange = { search = it },
                label = "Add people",
                placeholder = "Search contacts or type a guest name\u2026",
                containerColor = CBColors.Canvas,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { addTypedGuest() }),
                trailing = {
                    if (trimmedSearch.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add person",
                            tint = CBColors.Action,
                            modifier = Modifier
                                .size(22.dp)
                                .clickable { addTypedGuest() },
                        )
                    }
                },
            )

            if (availableContacts.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.layout { measurable, constraints ->
                        val bleedPx = 16.dp.roundToPx()
                        val widened = constraints.copy(
                            maxWidth = (constraints.maxWidth + bleedPx * 2).coerceAtLeast(constraints.minWidth),
                        )
                        val placeable = measurable.measure(widened)
                        layout(constraints.maxWidth, placeable.height) {
                            placeable.place(-bleedPx, 0)
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    items(availableContacts, key = { it.participantId }) { contact ->
                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { addPersonToDraft(contact) },
                            shape = CircleShape,
                            color = CBColors.Canvas,
                            border = BorderStroke(1.dp, CBColors.CardBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = CBColors.Action, modifier = Modifier.size(14.dp))
                                Text(contact.firstName, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = CBColors.Ink)
                            }
                        }
                    }
                }
            }

            CreamCard(contentPadding = 15.dp) {
                draft.newGroupPeople.forEachIndexed { idx, person ->
                    if (idx > 0) DashedDivider(verticalPadding = 10.dp)
                    val isMe = person.participantId == uid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                        ) {
                            PersonAvatar(person.initials, person.avatarColor, size = 35.dp)
                            Column {
                                Text(
                                    text = person.name + if (isMe) " (you)" else "",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CBColors.Ink,
                                )
                                Text(
                                    text = when {
                                        isMe -> "Cash Balancer account"
                                        person.placeholder -> "Invite via link"
                                        else -> "From contacts"
                                    },
                                    fontSize = 12.sp,
                                    color = CBColors.TextSubtle,
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            StatusPill(if (isMe) "Included" else "Added", PillTone.GREEN)
                            if (!isMe) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(CBColors.CreamInset)
                                        .border(1.dp, CBColors.CardBorder, CircleShape)
                                        .clickable {
                                            val remaining = draft.newGroupPeople.filterNot { it.participantId == person.participantId }
                                            state.receiptDraft = draft.copy(
                                                newGroupPeople = remaining,
                                                participantIds = remaining.map { it.participantId },
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = CBColors.TextMuted, modifier = Modifier.size(12.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        val pendingTypedName = search.trim().takeIf { raw ->
            raw.isNotEmpty() && draft.newGroupPeople.none { it.name.equals(raw, ignoreCase = true) }
        }
        val totalPeopleCount = draft.newGroupPeople.size + if (pendingTypedName != null) 1 else 0
        val canProceedToAssign = totalPeopleCount >= 2

        BottomDock {
            PrimaryButton(
                text = if (canProceedToAssign) "Next: Assign Items ($totalPeopleCount people) \u2192" else "Add someone to split with",
                enabled = canProceedToAssign,
                onClick = {
                    val finalPeople = if (pendingTypedName != null) {
                        val matchedContact = availableContacts.firstOrNull {
                            it.name.equals(pendingTypedName, ignoreCase = true)
                        }
                        search = ""
                        draft.newGroupPeople + (matchedContact ?: Participant(
                            participantId = state.newClientId(),
                            name = pendingTypedName,
                            placeholder = true,
                            active = true,
                            avatarColorIndex = draft.newGroupPeople.size % 7,
                        ))
                    } else {
                        draft.newGroupPeople
                    }
                    state.receiptDraft = draft.copy(
                        groupId = "",
                        newGroupPeople = finalPeople,
                        participantIds = finalPeople.map { it.participantId },
                    )
                    state.navigateTo(Screen.ReceiptAssign)
                },
            )
        }
    }
}

/**
 * Step 2b — `02b Receipt choose existing group.png` ("Which group?" + inline Edit > opening `02c`).
 */
@Composable
fun ReceiptChooseGroupScreen(state: AppStateHolder) {
    val draft = state.receiptDraft ?: return
    val groups = state.activeGroups()
    val uid = state.currentUserId
    val selectedGroupId = draft.groupId.ifEmpty { groups.firstOrNull()?.groupId.orEmpty() }
    val selectedGroup = groups.firstOrNull { it.groupId == selectedGroupId }

    LaunchedEffect(selectedGroupId) {
        if (draft.groupId.isEmpty() && selectedGroup != null) {
            state.selectDraftGroup(selectedGroup.groupId)
        }
    }

    MintScreenContainer {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            StepHeaderBar(
                backLabel = "Review",
                stepLabel = "Step 2 of 3",
                onBack = { state.popBack() },
            )

            ScreenTitleHeader(
                title = "Which group?",
                subtitle = "Pick an existing group or start a new one for this bill.",
            )

            CreamCard(contentPadding = 15.dp) {
                groups.forEachIndexed { idx, group ->
                    if (idx > 0) DashedDivider(verticalPadding = 11.dp)
                    val isSelected = group.groupId == selectedGroupId
                    val others = group.activeMembers.filter { it.participantId != uid }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { state.selectDraftGroup(group.groupId) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(11.dp),
                            ) {
                                val artwork = group.artwork
                                if (artwork != null) {
                                    GroupArtworkAvatar(preset = artwork, size = 36.dp)
                                } else {
                                    AvatarStack(others.ifEmpty { group.activeMembers }, size = 33.dp)
                                }
                                Column {
                                    Text(group.name, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                                    val memberCount = group.activeMembers.size
                                    val meta = "$memberCount ${if (memberCount == 1) "person" else "people"}"
                                    Text(meta, fontSize = 12.sp, color = CBColors.TextSubtle)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(23.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) CBColors.Action else Color.Transparent)
                                    .border(1.8.dp, if (isSelected) CBColors.Action else CBColors.InputBorder, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = CBColors.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        }

                        if (isSelected) {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { state.showEditParticipantsSheet = true },
                                shape = RoundedCornerShape(10.dp),
                                color = CBColors.MintTint,
                                border = BorderStroke(1.dp, CBColors.MintBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val includedCount = draft.participantIds.count { pid ->
                                        group.activeMembers.any { it.participantId == pid }
                                    }.coerceAtLeast(1)
                                    Text(
                                        text = "$includedCount of ${group.activeMembers.size} people included",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFF1D4F35),
                                    )
                                    ActionChevronLink(
                                        text = "Edit",
                                        fontSizeSp = 12.5f,
                                        iconSize = 15.dp,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            DashedOutlineActionCard(
                text = "+ Add new people instead",
                onClick = {
                    val meProfile = state.profile
                    val meParticipant = Participant(
                        participantId = uid,
                        name = meProfile?.name ?: "You",
                        placeholder = false,
                        active = true,
                        hasPhoto = meProfile?.hasPhoto ?: false,
                        avatarColorIndex = meProfile?.avatarColorIndex ?: 0,
                    )
                    state.receiptDraft = draft.copy(
                        groupId = "",
                        newGroupName = draft.title,
                        newGroupPeople = listOf(meParticipant),
                        participantIds = listOf(uid),
                    )
                    state.navigateTo(Screen.ReceiptCreateGroup)
                },
            )
        }

        BottomDock {
            PrimaryButton(
                text = "Next: Assign Items \u2192",
                enabled = draft.participantIds.isNotEmpty(),
                onClick = { state.navigateTo(Screen.ReceiptAssign) },
            )
        }
    }
}

/**
 * Step 2c — `02c Receipt edit group participants sheet.png`.
 */
@Composable
fun EditParticipantsSheet(state: AppStateHolder) {
    val draft = state.receiptDraft
    val group = draft?.groupId?.takeIf { it.isNotBlank() }?.let { state.groupById(it) }
    val uid = state.currentUserId

    BottomSheetOverlay(
        visible = state.showEditParticipantsSheet && draft != null && group != null,
        onDismiss = { state.showEditParticipantsSheet = false },
    ) {
        if (draft != null && group != null) {
            SheetHeader(
                title = "Who\u2019s on this bill?",
                subtitle = "Uncheck anyone who wasn\u2019t part of this split.",
                onClose = { state.showEditParticipantsSheet = false },
            )

            Column {
                group.activeMembers.forEachIndexed { idx, member ->
                    if (idx > 0) DashedDivider(verticalPadding = 9.dp)
                    val checked = member.participantId in draft.participantIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = if (checked) {
                                    if (draft.participantIds.size > 1) draft.participantIds - member.participantId else draft.participantIds
                                } else {
                                    draft.participantIds + member.participantId
                                }
                                state.receiptDraft = draft.copy(participantIds = next)
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                        ) {
                            PersonAvatar(
                                initials = member.initials,
                                color = if (checked) member.avatarColor else CBColors.TextDisabled,
                                size = 34.dp,
                            )
                            Column {
                                Text(
                                    text = member.name + if (member.participantId == uid) " (you)" else "",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (checked) CBColors.Ink else CBColors.TextDisabled,
                                )
                                if (!checked) {
                                    Text("Excluded from this receipt", fontSize = 11.5.sp, color = CBColors.TextSubtle)
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(23.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (checked) CBColors.Action else CBColors.Field)
                                .border(1.8.dp, if (checked) CBColors.Action else CBColors.InputBorder, RoundedCornerShape(7.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (checked) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = CBColors.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            PrimaryButton(
                text = "Apply (${draft.participantIds.size} of ${group.activeMembers.size} people)",
                onClick = { state.showEditParticipantsSheet = false },
            )
        }
    }
}

