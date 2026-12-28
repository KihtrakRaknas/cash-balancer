package com.cashbalancer.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cashbalancer.app.components.BottomDock
import com.cashbalancer.app.components.BottomSheetOverlay
import com.cashbalancer.app.components.CBTextField
import com.cashbalancer.app.components.CenteredNavBar
import com.cashbalancer.app.components.CircleIconButton
import com.cashbalancer.app.components.CreamCard
import com.cashbalancer.app.components.DangerOutlineButton
import com.cashbalancer.app.components.DashedDivider
import com.cashbalancer.app.components.GroupArtworkAvatar
import com.cashbalancer.app.components.GroupArtworkPickerRow
import com.cashbalancer.app.components.InfoBanner
import com.cashbalancer.app.components.MintScreenContainer
import com.cashbalancer.app.components.PersonAvatar
import com.cashbalancer.app.components.PillBackButton
import com.cashbalancer.app.components.PillTone
import com.cashbalancer.app.components.PrimaryButton
import com.cashbalancer.app.components.SecondaryOutlineButton
import com.cashbalancer.app.components.SheetHeader
import com.cashbalancer.app.components.StatusPill
import com.cashbalancer.app.math.AllocationEngine
import com.cashbalancer.app.model.GroupArtworkPreset
import com.cashbalancer.app.model.Screen
import com.cashbalancer.app.state.AppStateHolder
import com.cashbalancer.app.theme.CBColors
import com.cashbalancer.app.theme.MonoFamily
import com.cashbalancer.app.theme.ReceiptMonoFamily

/**
 * Matches `spec/screens/group-settings/01 Group settings.png` directly:
 * - Centered circular landscape illustration + bold group name
 * - Edit group & Members card
 * - SETTLING UP section with Simplify payments switch + inline Off/On example
 * - Archive / Unarchive group action
 */
@Composable
fun GroupSettingsScreen(state: AppStateHolder, groupId: String) {
    val group = state.groupById(groupId) ?: return
    val artwork = group.artwork ?: GroupArtworkPreset.LAKE_CAMP

    MintScreenContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top bar using shared CenteredNavBar + PillBackButton for consistent back navigation
            CenteredNavBar(
                backLabel = "Group",
                title = "Group settings",
                onBack = { state.popBack() },
            )

            // Artwork + Name
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GroupArtworkAvatar(preset = artwork, size = 116.dp)
                Text(
                    text = group.name,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    color = CBColors.Ink,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = if (!group.description.isNullOrBlank()) {
                        "${group.description} \u00b7 ${group.currency}"
                    } else {
                        "${group.currency} \u00b7 ${group.activeMembers.size} ${if (group.activeMembers.size == 1) "member" else "members"}"
                    },
                    fontSize = 12.5.sp,
                    color = CBColors.TextMuted,
                    textAlign = TextAlign.Center,
                )
            }

            // Edit group / Members rows
            CreamCard(contentPadding = 4.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { state.navigateTo(Screen.EditGroupDetails(group.groupId)) }
                        .padding(horizontal = 13.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = CBColors.Action, modifier = Modifier.size(20.dp))
                        Text("Edit group", fontSize = 15.5.sp, fontWeight = FontWeight.Medium, color = CBColors.Ink)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = CBColors.TextSubtle)
                }
                HorizontalDivider(color = CBColors.CardBorder.copy(alpha = 0.7f), modifier = Modifier.padding(horizontal = 13.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { state.navigateTo(Screen.GroupMembers(group.groupId)) }
                        .padding(horizontal = 13.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Group, contentDescription = null, tint = CBColors.Action, modifier = Modifier.size(20.dp))
                        Text("Members", fontSize = 15.5.sp, fontWeight = FontWeight.Medium, color = CBColors.Ink)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("${group.activeMembers.size}", fontSize = 15.sp, color = CBColors.TextSubtle)
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = CBColors.TextSubtle)
                    }
                }
            }

            Text(
                text = "SETTLING UP",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = CBColors.TextMuted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            // Simplify payments card
            CreamCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Simplify payments",
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = CBColors.Ink,
                    )
                    Switch(
                        checked = group.settings.simplifyPayments,
                        onCheckedChange = { state.toggleSimplifyPayments(group.groupId) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CBColors.White,
                            checkedTrackColor = CBColors.Action,
                            uncheckedThumbColor = CBColors.White,
                            uncheckedTrackColor = Color(0xFFCFD7D2),
                        ),
                    )
                }
                Text(
                    text = "Reduce the number of payments between group members. Everyone\u2019s net balance stays the same.",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = CBColors.TextMuted,
                )

                DashedDivider(verticalPadding = 13.dp)

                Text("Example", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                Spacer(Modifier.height(7.dp))
                Text("Off \u00b7 2 payments", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = CBColors.TextSubtle)
                Spacer(Modifier.height(5.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Alex pays Sam", fontSize = 14.sp, color = CBColors.Ink)
                    Text("$20", fontSize = 14.sp, color = CBColors.Ink)
                }
                HorizontalDivider(color = CBColors.CardBorder.copy(alpha = 0.55f), modifier = Modifier.padding(vertical = 6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Sam pays Jo", fontSize = 14.sp, color = CBColors.Ink)
                    Text("$20", fontSize = 14.sp, color = CBColors.Ink)
                }

                Spacer(Modifier.height(11.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = if (group.settings.simplifyPayments) CBColors.MintBanner else CBColors.CreamInset,
                    border = BorderStroke(
                        1.dp,
                        if (group.settings.simplifyPayments) CBColors.MintPillBorder else CBColors.CardBorder,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "On \u00b7 1 payment",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CBColors.Action,
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Alex pays Jo", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                            Text("$20", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                        }
                    }
                }
            }

            Text(
                text = "This setting applies to everyone in this group.",
                fontSize = 12.sp,
                color = CBColors.TextSubtle,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            // Archive / Unarchive action (`PUT/DELETE /groups/{groupId}/members/me/archive`)
            CreamCard(
                contentPadding = 13.dp,
                onClick = { state.toggleArchiveGroup(group.groupId) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        Icon(
                            imageVector = if (group.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                            contentDescription = null,
                            tint = CBColors.Action,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = if (group.archived) "Unarchive group" else "Archive group",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CBColors.Ink,
                            )
                            Text(
                                text = if (group.archived) "Move back to active groups" else "Available when your balance is settled",
                                fontSize = 11.5.sp,
                                color = CBColors.TextSubtle,
                            )
                        }
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = CBColors.TextSubtle)
                }
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
fun EditGroupDetailsScreen(state: AppStateHolder, groupId: String) {
    val group = state.groupById(groupId) ?: return
    var name by remember(groupId) { mutableStateOf(group.name) }
    var description by remember(groupId) { mutableStateOf(group.description.orEmpty()) }
    var selectedArtwork by remember(groupId) { mutableStateOf(group.artwork ?: GroupArtworkPreset.LAKE_CAMP) }

    MintScreenContainer {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp),
        ) {
            CenteredNavBar(
                backLabel = "Settings",
                title = "Edit group",
                onBack = { state.popBack() },
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GroupArtworkAvatar(
                    preset = selectedArtwork,
                    size = 92.dp,
                )
                GroupArtworkPickerRow(
                    selectedPreset = selectedArtwork,
                    onSelectPreset = { selectedArtwork = it },
                )
            }

            CreamCard(contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    CBTextField(
                        value = name,
                        onValueChange = { name = it.take(50) },
                        label = "Group name",
                        placeholder = "Lake weekend",
                    )
                    CBTextField(
                        value = description,
                        onValueChange = { description = it.take(500) },
                        label = "Description (optional)",
                        placeholder = "Cabin rental, groceries & boat gas",
                        helperText = "Group currency: ${group.currency} (set permanently when created)",
                    )
                }
            }

            InfoBanner("Changes apply to everyone in ${name.ifBlank { group.name }}.")
        }

        BottomDock {
            PrimaryButton(
                text = "Save Changes",
                enabled = name.isNotBlank(),
                onClick = { state.updateGroupDetails(group.groupId, name, description, selectedArtwork) },
            )
        }
    }
}

@Composable
fun GroupMembersScreen(state: AppStateHolder, groupId: String) {
    val group = state.groupById(groupId) ?: return
    val uid = state.currentUserId
    val balancesMap = group.balances.associate { it.participantId to it.amountMinor }

    var showInviteForm by remember { mutableStateOf(false) }
    var newMemberName by remember { mutableStateOf("") }
    var newMemberTarget by remember { mutableStateOf("") }
    var renamingParticipantId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var confirmLeaveGroup by remember { mutableStateOf(false) }
    var pendingRemoveMember by remember { mutableStateOf<com.cashbalancer.app.model.Participant?>(null) }

    MintScreenContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CenteredNavBar(
                backLabel = "Settings",
                title = "Members",
                onBack = { state.popBack() },
            )

            CreamCard(contentPadding = 15.dp) {
                group.activeMembers.forEachIndexed { idx, member ->
                    if (idx > 0) DashedDivider(verticalPadding = 11.dp)
                    val bal = balancesMap[member.participantId] ?: 0L
                    val activeInvite = state.activeInvitationForParticipant(group.groupId, member.participantId)

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                PersonAvatar(member.initials, member.avatarColor, size = 36.dp)
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Text(
                                            text = member.name + if (member.participantId == uid) " (you)" else "",
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CBColors.Ink,
                                        )
                                        if (member.placeholder) {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        renamingParticipantId = member.participantId
                                                        renameText = member.name
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Edit,
                                                    contentDescription = "Rename",
                                                    tint = CBColors.TextDisabled,
                                                    modifier = Modifier.size(13.5.dp),
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "Balance: ${AllocationEngine.formatMinor(bal, group.currency, showPlus = bal > 0L)}",
                                        fontSize = 12.sp,
                                        color = CBColors.TextSubtle,
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                when {
                                    member.participantId == uid -> StatusPill("You", PillTone.GREEN)
                                    member.placeholder -> {
                                        Surface(
                                            modifier = Modifier
                                                .height(24.dp)
                                                .clip(CircleShape)
                                                .clickable { state.openPlaceholderInviteLink(group.groupId, member.participantId) },
                                            shape = CircleShape,
                                            color = CBColors.AmberBg,
                                            border = BorderStroke(1.dp, CBColors.AmberBorder),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Icon(Icons.Rounded.Share, contentDescription = null, tint = CBColors.AmberText, modifier = Modifier.size(11.5.dp))
                                                Text(
                                                    text = if (activeInvite != null) "Invited" else "Invite link",
                                                    fontSize = 11.sp,
                                                    lineHeight = 12.sp,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = CBColors.AmberText,
                                                )
                                            }
                                        }
                                        if (bal == 0L) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(CBColors.CreamInset)
                                                    .border(1.dp, CBColors.CardBorder, CircleShape)
                                                    .clickable { pendingRemoveMember = member },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = CBColors.TextMuted, modifier = Modifier.size(12.dp))
                                            }
                                        }
                                    }
                                    else -> Text("Member", fontSize = 12.5.sp, color = CBColors.TextSubtle)
                                }
                            }
                        }

                        if (renamingParticipantId == member.participantId) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CBTextField(
                                    value = renameText,
                                    onValueChange = { renameText = it },
                                    modifier = Modifier.weight(1f),
                                    minHeight = 40.dp,
                                )
                                PrimaryButton(
                                    text = "Save",
                                    enabled = renameText.isNotBlank(),
                                    onClick = {
                                        state.renamePlaceholderMember(group.groupId, member.participantId, renameText)
                                        renamingParticipantId = null
                                    },
                                    modifier = Modifier.width(82.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Dashed "+ Invite member" card matching `03 Group members.png`
            if (!showInviteForm) {
                DashedOutlineActionCard(
                    text = "+ Invite member",
                    onClick = { showInviteForm = true },
                )
            } else {
                CreamCard(contentPadding = 15.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Add to group", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = CBColors.Ink)
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Cancel",
                                tint = CBColors.TextMuted,
                                modifier = Modifier.size(18.dp).clickable { showInviteForm = false },
                            )
                        }
                        CBTextField(
                            value = newMemberName,
                            onValueChange = { newMemberName = it },
                            label = "Name",
                            placeholder = "Jordan",
                            helperText = "Added right away so you can split bills immediately.",
                        )
                        CBTextField(
                            value = newMemberTarget,
                            onValueChange = { newMemberTarget = it },
                            label = "Username or phone (optional)",
                            placeholder = "@username or +15551234567",
                        )
                        PrimaryButton(
                            text = "Add & Get Invite Link",
                            enabled = newMemberName.isNotBlank(),
                            onClick = {
                                state.addMemberAndOptionalInvite(group.groupId, newMemberName, newMemberTarget)
                                newMemberName = ""
                                newMemberTarget = ""
                                showInviteForm = false
                            },
                        )
                    }
                }
            }

            DangerOutlineButton(
                text = "Leave group",
                onClick = { confirmLeaveGroup = true },
            )
            Text(
                text = "Your balance must be ${AllocationEngine.formatMinor(0L, group.currency)} before leaving this group.",
                fontSize = 12.sp,
                color = CBColors.TextSubtle,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (confirmLeaveGroup) {
        AlertDialog(
            onDismissRequest = { confirmLeaveGroup = false },
            containerColor = CBColors.Canvas,
            title = {
                Text("Leave ${group.name}?", fontWeight = FontWeight.ExtraBold, color = CBColors.Ink)
            },
            text = {
                Text(
                    text = "You\u2019ll lose access to this group unless someone invites you back. Past shared expenses will keep your history intact.",
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    color = CBColors.TextMuted,
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmLeaveGroup = false }) {
                    Text("Cancel", color = CBColors.Ink, fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLeaveGroup = false
                        state.leaveGroup(group.groupId)
                    },
                ) {
                    Text("Leave Group", color = CBColors.Red, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    pendingRemoveMember?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRemoveMember = null },
            containerColor = CBColors.Canvas,
            title = {
                Text("Remove ${target.name}?", fontWeight = FontWeight.ExtraBold, color = CBColors.Ink)
            },
            text = {
                Text(
                    text = "${target.name} has a ${AllocationEngine.formatMinor(0L, group.currency)} balance and will be removed from ${group.name}.",
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    color = CBColors.TextMuted,
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveMember = null }) {
                    Text("Cancel", color = CBColors.Ink, fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRemoveMember = null
                        state.removePlaceholderMember(group.groupId, target.participantId)
                    },
                ) {
                    Text("Remove", color = CBColors.Red, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
fun DashedOutlineActionCard(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(CBColors.Canvas)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 1.6.dp.toPx()
            drawRoundRect(
                color = CBColors.Action,
                topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
                size = Size(size.width - strokeWidth, size.height - strokeWidth),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                style = Stroke(
                    width = strokeWidth,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f),
                ),
            )
        }
        Text(
            text = text,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            color = CBColors.Action,
        )
    }
}

/**
 * Bottom sheet for sharing or revoking a placeholder member's group invitation link (`Invitation`).
 */
@Composable
fun InvitationLinkSheet(state: AppStateHolder) {
    val inv = state.showInvitationSheet
    val clipboard = LocalClipboardManager.current

    BottomSheetOverlay(
        visible = inv != null,
        onDismiss = { state.showInvitationSheet = null },
    ) {
        if (inv != null) {
            val group = state.groupById(inv.groupId)
            val personName = group?.participantById(inv.participantId)?.name ?: "Member"
            SheetHeader(
                title = "Invite $personName",
                subtitle = group?.name.orEmpty(),
                onClose = { state.showInvitationSheet = null },
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = CBColors.Field,
                border = BorderStroke(1.dp, CBColors.CardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "When $personName accepts, all their items and balances in ${group?.name ?: "this group"} transfer to their account automatically.",
                        fontSize = 12.5.sp,
                        lineHeight = 17.5.sp,
                        color = CBColors.TextMuted,
                        textAlign = TextAlign.Center,
                    )
                    Surface(shape = RoundedCornerShape(8.dp), color = CBColors.MintTint) {
                        Text(
                            text = inv.shareUrl.removePrefix("https://"),
                            fontFamily = ReceiptMonoFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CBColors.Action,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DangerOutlineButton(
                    text = "Revoke Link",
                    onClick = {
                        state.revokeInvitation(inv.groupId, inv.participantId)
                    },
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = "Copy Link",
                    onClick = {
                        clipboard.setText(AnnotatedString(inv.shareUrl))
                        state.showInvitationSheet = null
                        state.showToast("Invite link copied")
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
