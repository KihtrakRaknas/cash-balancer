package com.cashbalancer.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.AvatarColorSwatchRow
import com.cashbalancer.app.components.BottomSheetOverlay
import com.cashbalancer.app.components.CBTextField
import com.cashbalancer.app.components.CountryDialOptions
import com.cashbalancer.app.components.CountryDialPicker
import com.cashbalancer.app.components.CreamCard
import com.cashbalancer.app.components.CurrencyPicker
import com.cashbalancer.app.components.CurrencyPickerStyle
import com.cashbalancer.app.components.DangerOutlineButton
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.GroupArtworkPickerRow
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.PersonAvatar
import com.cashbalancer.app.components.PillBackButton
import com.cashbalancer.app.components.PrimaryButton
import com.cashbalancer.app.components.SecondaryOutlineButton
import com.cashbalancer.app.components.SheetHeader
import com.cashbalancer.app.model.GroupArtworkPreset
import com.cashbalancer.app.model.Participant
import com.cashbalancer.app.model.PhoneVerificationChallenge
import com.cashbalancer.app.model.avatarPaletteColor
import com.cashbalancer.app.model.computeInitials
import com.cashbalancer.app.model.validateUsernameFormat
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors

@Composable
fun CreateGroupModal(state: AppStateHolder) {
    val contacts = state.directoryContacts()
    var groupName by remember(state.showCreateGroupModal) { mutableStateOf("") }
    var currency by remember(state.showCreateGroupModal) { mutableStateOf("USD") }
    var artwork by remember(state.showCreateGroupModal) { mutableStateOf(GroupArtworkPreset.HOME_ROOMMATES) }
    var search by remember(state.showCreateGroupModal) { mutableStateOf("") }
    var customGuests by remember(state.showCreateGroupModal) { mutableStateOf(listOf<Participant>()) }
    var selectedIds by remember(state.showCreateGroupModal) { mutableStateOf(emptySet<String>()) }

    fun addCustomGuest(rawName: String) {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return
        val guest = Participant(
            participantId = state.newClientId(),
            name = trimmed,
            placeholder = true,
            active = true,
            avatarColorIndex = (customGuests.size + 3) % 7,
        )
        customGuests = listOf(guest) + customGuests
        selectedIds = selectedIds + guest.participantId
        search = ""
    }

    BottomSheetOverlay(
        visible = state.showCreateGroupModal,
        onDismiss = { state.showCreateGroupModal = false },
    ) {
        SheetHeader(
            title = "New group",
            onClose = { state.showCreateGroupModal = false },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            CBTextField(
                value = groupName,
                onValueChange = { groupName = it.take(50) },
                label = "Group name",
                placeholder = "Roommates, Trip, Dinner crew\u2026",
            )

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Theme", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = CBColors.Ink)
                GroupArtworkPickerRow(
                    selectedPreset = artwork,
                    onSelectPreset = { artwork = it },
                )
            }

            // Permanent ISO 4217 group currency selector (`GroupCreate.currency`)
            CurrencyPicker(
                selectedCurrency = currency,
                onSelectCurrency = { currency = it },
                label = "Currency",
                style = CurrencyPickerStyle.FIELD,
            )

            val trimmedSearch = search.trim()
            val allKnown = customGuests + contacts
            val chosenParticipants = allKnown.filter { it.participantId in selectedIds }

            CBTextField(
                value = search,
                onValueChange = { search = it },
                label = "Add people",
                placeholder = "Search contacts or type a guest name\u2026",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (trimmedSearch.isNotEmpty()) addCustomGuest(trimmedSearch)
                    }
                ),
                trailing = {
                    if (trimmedSearch.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add person",
                            tint = CBColors.Action,
                            modifier = Modifier
                                .size(21.dp)
                                .clickable { addCustomGuest(trimmedSearch) },
                        )
                    }
                },
            )

            if (chosenParticipants.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    chosenParticipants.forEach { person ->
                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { selectedIds = selectedIds - person.participantId },
                            shape = CircleShape,
                            color = CBColors.MintTint,
                            border = BorderStroke(1.dp, CBColors.MintBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = person.firstName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CBColors.Action,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove ${person.name}",
                                    tint = CBColors.Action,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                }
            }

            val allCandidates = allKnown.filter {
                trimmedSearch.isBlank() || it.name.contains(trimmedSearch, ignoreCase = true)
            }
            val hasExactMatch = trimmedSearch.isNotEmpty() && allKnown.any {
                it.name.equals(trimmedSearch, ignoreCase = true)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 195.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (trimmedSearch.isNotEmpty() && !hasExactMatch) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { addCustomGuest(trimmedSearch) },
                        shape = RoundedCornerShape(10.dp),
                        color = CBColors.MintTint,
                        border = BorderStroke(1.dp, CBColors.MintBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = CBColors.Action, modifier = Modifier.size(17.dp))
                            Text(
                                text = "Add \"$trimmedSearch\" via invite link",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = CBColors.Action,
                            )
                        }
                    }
                    if (allCandidates.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                    }
                }

                allCandidates.forEachIndexed { idx, p ->
                    if (idx > 0) DashedDivider(verticalPadding = 8.dp)
                    val checked = p.participantId in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedIds = if (checked) selectedIds - p.participantId else selectedIds + p.participantId
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PersonAvatar(p.initials, p.avatarColor, size = 33.dp)
                            Column {
                                Text(p.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                                Text(
                                    text = if (p.placeholder) "Invite via link" else "On Cash Balancer",
                                    fontSize = 11.5.sp,
                                    color = CBColors.TextSubtle,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (checked) CBColors.Action else CBColors.Field)
                                .border(1.7.dp, if (checked) CBColors.Action else CBColors.InputBorder, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (checked) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = CBColors.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }

        val chosenParticipants = (customGuests + contacts).filter { it.participantId in selectedIds }
        val pendingTypedGuest = search.trim().takeIf { raw ->
            raw.isNotEmpty() && (customGuests + contacts).none { it.name.equals(raw, ignoreCase = true) }
        }
        val effectivePeopleCount = chosenParticipants.size + if (pendingTypedGuest != null) 1 else 0
        val canCreate = groupName.isNotBlank() || effectivePeopleCount > 0
        val buttonLabel = when {
            !canCreate -> "Enter a name or pick people"
            effectivePeopleCount == 0 -> "Create Group"
            else -> "Create Group (${effectivePeopleCount + 1} people)"
        }
        PrimaryButton(
            text = buttonLabel,
            enabled = canCreate,
            onClick = {
                val finalPeople = if (pendingTypedGuest != null) {
                    chosenParticipants + Participant(
                        participantId = state.newClientId(),
                        name = pendingTypedGuest,
                        placeholder = true,
                        active = true,
                        avatarColorIndex = (customGuests.size + 3) % 7,
                    )
                } else {
                    chosenParticipants
                }
                state.createNewGroup(groupName, currency, finalPeople, artwork)
            },
        )
    }
}

/**
 * Clean consumer Settings screen matching OpenAPI `Profile` (name, username, photo, verified phone link,
 * account-wide `notificationsEnabled`, Sign Out, and `DELETE /users/me` preserving a Deleted User placeholder).
 * Zero spec jargon or internal engineering text.
 */
@Composable
fun AppSettingsScreen(state: AppStateHolder) {
    val profile = state.profile ?: return

    MintScreenContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                PillBackButton("Dashboard", onClick = { state.popBack() })
            }

            Text(
                text = "Settings",
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.6).sp,
                color = CBColors.Ink,
            )

            // Profile Card
            CreamCard(
                contentPadding = 15.dp,
                onClick = { state.showEditProfileSheet = true },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PersonAvatar(
                        initials = profile.initials,
                        color = avatarPaletteColor(profile.avatarColorIndex),
                        size = 48.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile.name, fontSize = 16.5.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                        Text("${profile.displayUsername} \u00b7 Profile & avatar", fontSize = 12.5.sp, color = CBColors.TextSubtle)
                    }
                    Text(
                        text = "Edit",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = CBColors.Action,
                    )
                }
            }

            Text(
                text = "ACCOUNT & NOTIFICATIONS",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.7.sp,
                color = CBColors.AvatarGreen,
                modifier = Modifier.padding(horizontal = 2.dp),
            )

            CreamCard(contentPadding = 15.dp) {
                // Phone recovery / linking row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { state.showLinkPhoneSheet = true },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Phone number", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = CBColors.Ink)
                        Text(
                            text = profile.formattedPhone ?: "Add a verified number for recovery & invites",
                            fontSize = 12.sp,
                            color = CBColors.TextSubtle,
                        )
                    }
                    Text(
                        text = if (profile.phoneNumber == null) "Verify" else "Change",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = CBColors.Action,
                    )
                }

                DashedDivider(verticalPadding = 12.dp)

                // Account-wide push notifications toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("Push notifications", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = CBColors.Ink)
                        Text(
                            text = "Group activity & receipt updates",
                            fontSize = 12.sp,
                            color = CBColors.TextSubtle,
                        )
                    }
                    Switch(
                        checked = profile.notificationsEnabled,
                        onCheckedChange = { state.setNotificationsEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CBColors.White,
                            checkedTrackColor = CBColors.Action,
                            uncheckedThumbColor = CBColors.White,
                            uncheckedTrackColor = Color(0xFFCFD7D2),
                        ),
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            SecondaryOutlineButton(
                text = "Sign Out",
                onClick = { state.signOut() },
            )
            DangerOutlineButton(
                text = "Delete Account",
                onClick = { state.showDeleteAccountConfirm = true },
            )
        }
    }

    if (state.showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = { state.showDeleteAccountConfirm = false },
            containerColor = CBColors.Canvas,
            title = {
                Text("Delete your account?", fontWeight = FontWeight.ExtraBold, color = CBColors.Ink)
            },
            text = {
                Text(
                    text = "Your personal details, phone number, and profile photo will be permanently deleted. Shared groups will keep a 'Deleted User' entry so group history and balances remain accurate.",
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    color = CBColors.TextMuted,
                )
            },
            dismissButton = {
                TextButton(onClick = { state.showDeleteAccountConfirm = false }) {
                    Text("Cancel", color = CBColors.Ink, fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = {
                TextButton(onClick = { state.confirmDeleteAccount() }) {
                    Text("Delete Account", color = CBColors.Red, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
fun EditProfileSheet(state: AppStateHolder) {
    val profile = state.profile
    var name by remember(state.showEditProfileSheet) { mutableStateOf(profile?.name.orEmpty()) }
    var username by remember(state.showEditProfileSheet) { mutableStateOf(profile?.username.orEmpty()) }
    var hasPhoto by remember(state.showEditProfileSheet) { mutableStateOf(profile?.hasPhoto ?: false) }
    var colorIdx by remember(state.showEditProfileSheet) { mutableStateOf(profile?.avatarColorIndex ?: 0) }
    var errorText by remember(state.showEditProfileSheet) { mutableStateOf<String?>(null) }

    BottomSheetOverlay(
        visible = state.showEditProfileSheet && profile != null,
        onDismiss = { state.showEditProfileSheet = false },
    ) {
        if (profile != null) {
            SheetHeader(
                title = "Edit profile",
                onClose = { state.showEditProfileSheet = false },
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PersonAvatar(
                    initials = computeInitials(name.ifBlank { profile.name }),
                    color = avatarPaletteColor(colorIdx),
                    size = 54.dp,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Avatar color",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CBColors.TextMuted,
                    )
                    AvatarColorSwatchRow(
                        selectedColorIndex = colorIdx,
                        hasCustomColor = true,
                        onSelectColor = { idx ->
                            hasPhoto = true
                            colorIdx = idx
                        },
                    )
                }
            }

            val trimmedUser = username.trim().removePrefix("@").lowercase()
            val isUnchangedUsername = trimmedUser.equals(profile.username, ignoreCase = true)
            val liveFormatErr = if (trimmedUser.isNotEmpty()) validateUsernameFormat(trimmedUser) else "Choose a username."
            val liveAvail = if (liveFormatErr == null && !isUnchangedUsername) {
                state.checkUsernameAvailability(trimmedUser).getOrNull()
            } else null
            val resolvedError = errorText
                ?: liveFormatErr
                ?: if (liveAvail == false) "Username @$trimmedUser is already taken." else null
            val resolvedHelper = when {
                resolvedError != null -> null
                isUnchangedUsername -> "Current username"
                liveAvail == true -> "\u2713 @$trimmedUser is available"
                else -> "3\u201330 lowercase letters, numbers, or _"
            }

            CBTextField(
                value = name,
                onValueChange = {
                    name = it.take(50)
                    errorText = null
                },
                label = "Full name",
            )

            CBTextField(
                value = username,
                onValueChange = {
                    username = it.removePrefix("@").lowercase().take(30)
                    errorText = null
                },
                label = "Username",
                helperText = resolvedHelper,
                errorText = resolvedError,
                leading = {
                    Text("@", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                },
            )

            PrimaryButton(
                text = "Save Profile",
                enabled = name.isNotBlank() && resolvedError == null,
                onClick = {
                    val err = state.saveProfileEdits(name, username, hasPhoto, colorIdx)
                    if (err != null) errorText = err
                },
            )
        }
    }
}

@Composable
fun LinkPhoneSheet(state: AppStateHolder) {
    var selectedDialIndex by remember(state.showLinkPhoneSheet) { mutableStateOf(0) }
    val selectedDial = CountryDialOptions[selectedDialIndex.coerceIn(0, CountryDialOptions.lastIndex)]
    var phoneInput by remember(state.showLinkPhoneSheet) {
        val current = state.profile?.formattedPhone?.removePrefix("+1 ")?.trim().orEmpty()
        mutableStateOf(current)
    }
    var challenge by remember(state.showLinkPhoneSheet) { mutableStateOf<PhoneVerificationChallenge?>(null) }
    var code by remember(state.showLinkPhoneSheet) { mutableStateOf("") }
    var errorText by remember(state.showLinkPhoneSheet) { mutableStateOf<String?>(null) }

    BottomSheetOverlay(
        visible = state.showLinkPhoneSheet,
        onDismiss = { state.showLinkPhoneSheet = false },
    ) {
        SheetHeader(
            title = if (challenge == null) "Verify phone number" else "Enter 6-digit code",
            onClose = { state.showLinkPhoneSheet = false },
        )

        if (challenge == null) {
            CBTextField(
                value = phoneInput,
                onValueChange = {
                    phoneInput = it
                    errorText = null
                },
                label = "Phone number",
                placeholder = "(555) 123-4567",
                helperText = "Used for sign-in recovery and phone invites.",
                errorText = errorText,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                leading = {
                    CountryDialPicker(
                        selectedIndex = selectedDialIndex,
                        onSelectIndex = { selectedDialIndex = it },
                    )
                },
            )
            PrimaryButton(
                text = "Send Verification Code",
                onClick = {
                    val fullPhone = if (phoneInput.trim().startsWith("+")) {
                        phoneInput.trim()
                    } else {
                        "${selectedDial.code} ${phoneInput.trim()}"
                    }
                    state.startLinkPhone(fullPhone)
                        .onSuccess { challenge = it }
                        .onFailure { errorText = it.message }
                },
            )
        } else {
            CBTextField(
                value = code,
                onValueChange = {
                    code = it.filter(Char::isDigit).take(6)
                    errorText = null
                },
                label = "6-digit code sent to ${challenge!!.phoneNumber}",
                placeholder = "482190",
                errorText = errorText,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier.clickable {
                        code = "482190"
                        errorText = null
                    },
                    shape = CircleShape,
                    color = CBColors.MintTint,
                    border = BorderStroke(1.dp, CBColors.MintBorder),
                ) {
                    Text(
                        text = "Demo: tap to fill 482190",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CBColors.Action,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Resend",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = CBColors.Action,
                        modifier = Modifier.clickable {
                            state.startLinkPhone(challenge!!.phoneNumber).onSuccess {
                                challenge = it
                                state.showToast("Sent a new verification code")
                            }
                        },
                    )
                    Text(
                        text = "Change number",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CBColors.TextMuted,
                        modifier = Modifier.clickable {
                            challenge = null
                            code = ""
                            errorText = null
                        },
                    )
                }
            }
            PrimaryButton(
                text = "Verify & Link Number",
                enabled = code.length == 6,
                onClick = {
                    state.confirmLinkPhone(challenge!!.verificationId, code)
                        .onSuccess {
                            state.showLinkPhoneSheet = false
                            state.showToast("Phone number verified")
                        }
                        .onFailure { errorText = it.message }
                },
            )
        }
    }
}
