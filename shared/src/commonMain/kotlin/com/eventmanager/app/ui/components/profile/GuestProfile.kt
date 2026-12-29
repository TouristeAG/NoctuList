package com.eventmanager.app.ui.components.profile

import com.eventmanager.app.data.models.listVenueValue
import com.eventmanager.app.data.models.entryVenueValue
import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.dialogEnter
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.eventmanager.app.ui.screens.billetterie.isTonightTemporary
import com.eventmanager.app.ui.screens.billetterie.recordPlusOne
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.AccountTransfer
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.VenueAccessCatalog
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.activeBarDiscountPercent
import com.eventmanager.app.data.models.temporaryAccessIdSet
import com.eventmanager.app.data.models.temporaryEntryValidated
import com.eventmanager.app.portal.isPermanentPortalGuest
import kotlinx.coroutines.launch
import com.eventmanager.app.data.remote.resolvedProfilePhotoPath
import com.eventmanager.app.data.utils.DateTimeUtils
import com.eventmanager.app.data.utils.formatMoney
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.profile_discount
import com.eventmanager.app.resources.billetterie_plus_ones_in
import com.eventmanager.app.data.security.LocalAdminTargetKind
import com.eventmanager.app.data.security.shouldShowLocalAdminRightsSection
import com.eventmanager.app.ui.components.rememberVolunteerPortalEnabled
import com.eventmanager.app.ui.components.portalAccessActions
import androidx.compose.material3.TextButton
import com.eventmanager.app.resources.bar_discount_percent_label
import com.eventmanager.app.resources.delete
import com.eventmanager.app.resources.delete_guest
import com.eventmanager.app.resources.edit
import com.eventmanager.app.resources.guest_email
import com.eventmanager.app.resources.guest_phone_number
import com.eventmanager.app.resources.invitations
import com.eventmanager.app.resources.notes
import com.eventmanager.app.resources.permanent_guest_label
import com.eventmanager.app.resources.profile_entry_done
import com.eventmanager.app.resources.profile_entry_pending
import com.eventmanager.app.resources.profile_manage
import com.eventmanager.app.resources.profile_not_yet
import com.eventmanager.app.resources.profile_request_photo
import com.eventmanager.app.resources.profile_same_list
import com.eventmanager.app.resources.profile_tab_access
import com.eventmanager.app.resources.profile_tab_account
import com.eventmanager.app.resources.profile_tab_overview
import com.eventmanager.app.resources.temp_guest_artist_label
import com.eventmanager.app.resources.temp_guest_chip_label
import com.eventmanager.app.resources.temp_guest_contact_email_label
import com.eventmanager.app.resources.temp_guest_contact_phone_label
import com.eventmanager.app.resources.temp_guest_entry_single_use_hint
import com.eventmanager.app.resources.temp_guest_entry_validated_short
import com.eventmanager.app.resources.temp_guest_event_date_label
import com.eventmanager.app.resources.temp_guest_venue_label
import com.eventmanager.app.resources.venue
import com.eventmanager.app.resources.volunteers_access_card
import com.eventmanager.app.resources.volunteers_access_portal
import com.eventmanager.app.resources.volunteers_col_credits
import com.eventmanager.app.resources.remove
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.profile_card_remove_confirm
import com.eventmanager.app.ui.components.AddNfcUidDialog
import com.eventmanager.app.ui.components.EntryConfirmControl
import com.eventmanager.app.ui.components.ProfilePhotoHeaderAvatar
import com.eventmanager.app.ui.components.TemporaryGroupPortalSection
import com.eventmanager.app.ui.components.TemporaryGuestAccessBlock
import com.eventmanager.app.ui.components.rememberGuestBarDiscountEnabled
import com.eventmanager.app.ui.components.rememberGuestPhotoRequestLauncher
import com.eventmanager.app.ui.components.rememberLiveGuest
import com.eventmanager.app.ui.components.rememberProfilePhotosUploadEnabled
import com.eventmanager.app.ui.components.rememberTemporaryGroupPortalEnabled
import com.eventmanager.app.ui.components.rememberTemporaryGuestFeatures
import com.eventmanager.app.ui.components.temporaryEntryValidatedLabel
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.AdminSurfaceAlpha
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminTween
import com.eventmanager.app.ui.components.admin.onPositiveContainerColor
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.components.admin.positiveContainerColor
import com.eventmanager.app.ui.utils.getVenueDisplayString
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import com.eventmanager.app.platform.LocalPlatformContext
import org.jetbrains.compose.resources.stringResource
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import androidx.compose.material.icons.outlined.Delete
import com.eventmanager.app.ui.components.admin.AdminConfirmDialog

/**
 * The profile of a permanent or temporary guest, the same on every device. Platform code keeps the
 * QR window, its e-mail sending and the group space window, which hands its address to that e-mail.
 * [readOnly] is the door staff view: identity, entry and accesses only.
 */
@Composable
fun GuestProfile(
    guest: Guest,
    venues: List<VenueEntity>,
    onEdit: (Guest) -> Unit,
    onAssignNfcUid: (Guest, String) -> Unit,
    onDelete: (Guest) -> Unit,
    onClose: () -> Unit,
    readOnly: Boolean,
    accountBalance: Double,
    currencyCode: String,
    recentTransfers: List<AccountTransfer>,
    onManualAccountAdjust: ((Double, String) -> Unit)?,
    viewModel: EventManagerViewModel?,
    onShowQr: (() -> Unit)?,
    onSendQr: (() -> Unit)?,
    onOpenGroupPortal: () -> Unit,
    modifier: Modifier = Modifier,
    initialTab: String = "overview",
) {
    val guest = rememberLiveGuest(guest, viewModel)
    val platformContext = LocalPlatformContext.current
    val photoEnabled = rememberProfilePhotosUploadEnabled(viewModel)
    val discount = guest.activeBarDiscountPercent(rememberGuestBarDiscountEnabled(viewModel))
    var nfcDialog by remember { mutableStateOf(false) }
    var removeCard by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val avatar: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { size ->
        ProfilePhotoHeaderAvatar(
            name = guest.name,
            photoUrl = guest.profilePhotoUrl,
            photoPath = guest.resolvedProfilePhotoPath(),
            size = size,
            canExport = !readOnly,
            canManage = !readOnly && photoEnabled && !guest.isTemporaryGuest,
            fullQuality = true,
            onUpload = { bytes -> viewModel?.uploadProfilePhotoForGuest(guest, bytes) },
            onRemove = { viewModel?.removeProfilePhotoForGuest(guest) },
        )
    }
    val editButton: @Composable androidx.compose.foundation.layout.RowScope.(Boolean) -> Unit = { compact ->
        if (!readOnly) {
            if (compact) {
                ProfileQuickAction(Icons.Default.Edit, stringResource(Res.string.edit), { onEdit(guest) }, Modifier.weight(1f))
            } else {
                OutlinedButton(onClick = { onEdit(guest) }, colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(containerColor = adminFieldColor())) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.edit))
                }
            }
        }
    }
    val requestPhoto = if (!readOnly && !guest.isTemporaryGuest) rememberGuestPhotoRequestLauncher(viewModel, guest) else null
    val menu = if (readOnly) emptyList() else buildList {
        if (requestPhoto != null) add(ProfileMenuItem(stringResource(Res.string.profile_request_photo), onClick = requestPhoto))
        add(ProfileMenuItem(stringResource(Res.string.delete), destructive = true) { confirmDelete = true })
    }

    if (guest.isTemporaryGuest) {
        TemporaryGuestProfile(guest, readOnly, discount, accountBalance, currencyCode, recentTransfers, onManualAccountAdjust, viewModel, onShowQr, onSendQr, onOpenGroupPortal, onClose, avatar, editButton, menu, modifier)
    } else {
        var tab by rememberSaveable(guest.nanoId) { mutableStateOf(initialTab) }
        val facts = buildList {
            add(ProfileFact(stringResource(Res.string.venue), getVenueDisplayString(guest.entryVenueValue(), venues)))
            if (guest.email.isNotBlank()) add(ProfileFact(stringResource(Res.string.guest_email), guest.email))
            if (guest.phoneNumber.isNotBlank()) add(ProfileFact(stringResource(Res.string.guest_phone_number), guest.phoneNumber))
        }
        val hasAccount = !readOnly && !guest.isVolunteerBenefit && onManualAccountAdjust != null && viewModel != null
        val portalOn = rememberVolunteerPortalEnabled(viewModel)
        val guestSpaceOn = viewModel?.guestPortalEnabled?.collectAsState()?.value == true
        val portal = remember(viewModel, guest, portalOn, guestSpaceOn) {
            if (!readOnly && portalOn && guestSpaceOn && guest.isPermanentPortalGuest) viewModel?.portalAccessActions(guest) else null
        }
        val admin = if (!readOnly && viewModel != null && !guest.isVolunteerBenefit &&
            shouldShowLocalAdminRightsSection(viewModel.getActiveBackendType(), readOnly = false, guest = guest, volunteer = null)
        ) {
            AdminTarget(guest.isAdmin, guest.fullName, LocalAdminTargetKind.GUEST, guest.nanoId)
        } else null
        val grants = rememberGuestListGrants(viewModel, portal?.holder)
        val invites = rememberInviteOffers(viewModel, portal?.holder)
        val tabs = buildList {
            add(ProfileTab("overview", stringResource(Res.string.profile_tab_overview)) {
                ProfileStatRow(buildList {
                    add(ProfileStat(stringResource(Res.string.invitations), "+${guest.invitations}"))
                    if (discount > 0) add(ProfileStat(stringResource(Res.string.profile_discount), "$discount%"))
                    if (!readOnly) add(ProfileStat(stringResource(Res.string.volunteers_col_credits), moneyNumber(accountBalance), currencySuffix(currencyCode)))
                })
                if (guest.notes.isNotBlank() || !readOnly) {
                    ProfileCard(
                        title = stringResource(Res.string.notes),
                        trailing = if (readOnly) null else ({ TextButton(onClick = { onEdit(guest) }) { Text(stringResource(Res.string.edit)) } }),
                    ) {
                        Text(
                            guest.notes.ifBlank { "-" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (guest.notes.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                if (!readOnly) {
                    AccessSummaryCard(
                        hasCard = guest.nfcCardUid.isNotBlank(),
                        portal = portal?.holder,
                        guestListAccess = guestListAccessText(grants, invites).takeIf { portal?.holder?.portalUiState == PortalUiState.ACTIVE },
                        admin = admin,
                        onManage = { tab = "access" },
                    )
                }
            })
            if (hasAccount) {
                add(ProfileTab("account", stringResource(Res.string.profile_tab_account)) {
                    ProfileAccountTab(accountBalance, currencyCode, recentTransfers, onManualAccountAdjust, viewModel)
                })
            }
            if (!readOnly) {
                add(ProfileTab("access", stringResource(Res.string.profile_tab_access)) {
                    ProfileAccessTab(
                        nfcUid = guest.nfcCardUid,
                        onChangeCard = { nfcDialog = true },
                        onRemoveCard = { removeCard = true },
                        viewModel = viewModel,
                        portal = portal,
                        admin = admin,
                    )
                })
            }
        }
        ProfileLayout(
            name = guest.fullName,
            avatar = avatar,
            badges = { ProfileStatusPill(stringResource(Res.string.permanent_guest_label), true) },
            facts = facts,
            tabs = tabs,
            selectedTab = tab,
            onSelectTab = { tab = it },
            onClose = onClose,
            modifier = modifier,
            idText = if (readOnly) null else guest.nanoId,
            onShowQr = onShowQr,
            onSendQr = if (readOnly) null else onSendQr,
            actions = editButton,
            menu = menu,
        )
    }

    if (nfcDialog) {
        AddNfcUidDialog(
            platformContext = platformContext,
            onDismiss = { nfcDialog = false },
            onConfirmUid = { uid -> onAssignNfcUid(guest, uid); nfcDialog = false },
        )
    }
    if (confirmDelete) {
        var deleteEntries by remember(guest.nanoId) { mutableStateOf(false) }
        val historyIds = remember(guest.nanoId) { com.eventmanager.app.ui.components.entries.guestEntryHistoryIds(guest) }
        AdminConfirmDialog(
            title = stringResource(Res.string.delete_guest),
            items = listOf(guest.fullName),
            confirmLabel = stringResource(Res.string.delete),
            onConfirm = {
                confirmDelete = false
                onDelete(guest)
                if (deleteEntries) com.eventmanager.app.ui.components.entries.deleteEntryHistoryOf(historyIds)
            },
            onDismiss = { confirmDelete = false },
            danger = true,
            extra = { com.eventmanager.app.ui.components.entries.EntryHistoryCheckbox(historyIds, deleteEntries, { deleteEntries = it }) },
        )
    }
    if (removeCard) {
        AdminConfirmDialog(
            title = stringResource(Res.string.profile_card_remove_confirm),
            confirmLabel = stringResource(Res.string.remove),
            onConfirm = { onAssignNfcUid(guest, ""); removeCard = false },
            onDismiss = { removeCard = false },
            danger = true,
        )
    }
}

// ---------- Temporary guest ----------

@Composable
private fun TemporaryGuestProfile(
    guest: Guest,
    readOnly: Boolean,
    discount: Int,
    accountBalance: Double,
    currencyCode: String,
    recentTransfers: List<AccountTransfer>,
    onManualAccountAdjust: ((Double, String) -> Unit)?,
    viewModel: EventManagerViewModel?,
    onShowQr: (() -> Unit)?,
    onSendQr: (() -> Unit)?,
    onOpenGroupPortal: () -> Unit,
    onClose: () -> Unit,
    avatar: @Composable (androidx.compose.ui.unit.Dp) -> Unit,
    actions: @Composable androidx.compose.foundation.layout.RowScope.(Boolean) -> Unit,
    menu: List<ProfileMenuItem>,
    modifier: Modifier,
) {
    val features = rememberTemporaryGuestFeatures(viewModel)
    val enabled = features.enabled
    val groupPortalOn = rememberTemporaryGroupPortalEnabled(viewModel)
    val accesses = remember(guest.temporaryAccessIds, features.venueAccesses) {
        VenueAccessCatalog.resolve(features.venueAccesses, guest.temporaryAccessIdSet())
    }
    val allGuests = viewModel?.guests?.collectAsState()?.value
    val batch = remember(guest.nanoId, enabled, allGuests) {
        if (enabled) viewModel?.temporaryGuestBatch(guest).orEmpty() else emptyList()
    }

    val facts = buildList {
        add(ProfileFact(stringResource(Res.string.temp_guest_artist_label), guest.temporaryArtistName.ifBlank { "-" }))
        add(ProfileFact(stringResource(Res.string.temp_guest_event_date_label), guest.temporaryEventDate?.let { DateTimeUtils.formatGenevaDateOnly(it) } ?: "-"))
        if (enabled && guest.listVenueValue().isNotBlank()) add(ProfileFact(stringResource(Res.string.temp_guest_venue_label), guest.listVenueValue()))
        if (enabled && guest.temporaryContactEmail.isNotBlank()) add(ProfileFact(stringResource(Res.string.temp_guest_contact_email_label), guest.temporaryContactEmail))
        if (guest.temporaryContactPhone.isNotBlank()) add(ProfileFact(stringResource(Res.string.temp_guest_contact_phone_label), guest.temporaryContactPhone))
        if (discount > 0) add(ProfileFact(stringResource(Res.string.bar_discount_percent_label), "$discount%"))
    }

    val tabs = listOf(
        ProfileTab("overview", stringResource(Res.string.profile_tab_overview)) {
            if (enabled && accesses.isNotEmpty()) {
                ProfileCard { TemporaryGuestAccessBlock(accesses = accesses) }
            }
            if (batch.size > 1) {
                ProfileCard(title = stringResource(Res.string.profile_same_list)) {
                    batch.forEachIndexed { i, member ->
                        if (i > 0) HorizontalDivider(color = adminBorderColor())
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                member.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (member.nanoId == guest.nanoId) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            ProfileStatusPill(
                                stringResource(if (member.temporaryEntryValidated) Res.string.temp_guest_entry_validated_short else Res.string.profile_not_yet),
                                member.temporaryEntryValidated,
                            )
                        }
                    }
                }
            }
            if (enabled && groupPortalOn && !readOnly && viewModel != null) {
                TemporaryGroupPortalSection(viewModel = viewModel, guest = guest, onOpen = onOpenGroupPortal)
            }
            if (enabled && features.creditsEnabled && !readOnly && viewModel != null && onManualAccountAdjust != null) {
                ProfileAccountTab(accountBalance, currencyCode, recentTransfers, onManualAccountAdjust, viewModel)
            }
            if (guest.notes.isNotBlank()) {
                ProfileCard(title = stringResource(Res.string.notes)) { Text(guest.notes, style = MaterialTheme.typography.bodyMedium) }
            }
        },
    )

    ProfileLayout(
        name = guest.fullName,
        avatar = avatar,
        badges = { ProfileStatusPill(stringResource(Res.string.temp_guest_chip_label), true) },
        facts = facts,
        tabs = tabs,
        selectedTab = "overview",
        onSelectTab = {},
        onClose = onClose,
        modifier = modifier,
        idText = if (readOnly) null else guest.nanoId,
        onShowQr = if (readOnly || enabled) onShowQr else null,
        onSendQr = if (readOnly) null else onSendQr,
        actions = actions,
        menu = menu,
        banner = if (enabled && viewModel != null) {
            {
                // Once in, the guest's +1 come in one by one (Firebase record only).
                val recordOn = viewModel.isEntriesRecordEnabled()
                val entries by viewModel.entriesTonight.collectAsState()
                val platformContext = com.eventmanager.app.platform.LocalPlatformContext.current
                val offsetHours = remember(platformContext) { com.eventmanager.app.data.sync.settingsManagerFor(platformContext).getDateChangeOffsetHours() }
                val date = com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday(offsetHours = offsetHours)
                val day = date.toString()
                // A temporary ticket's +n belongs to its own night.
                val tonight = guest.isTonightTemporary(com.eventmanager.app.ui.utils.GuestListDefaultZoneId, date)
                val hostId = com.eventmanager.app.data.entries.entryPersonId(guest, null)
                val plusOnes = remember(entries, day, hostId) { com.eventmanager.app.ui.screens.billetterie.plusOnesOf(entries, hostId, day) }
                val paused = com.eventmanager.app.ui.screens.billetterie.billeterieWritesPaused()
                EntryCard(
                    guest,
                    onValidate = { viewModel.validateTemporaryGuestEntry(guest) },
                    plusOnes = plusOnes,
                    onPlusOne = if (recordOn && !paused && tonight) {
                        {
                            viewModel.recordPlusOne(guest, null, com.eventmanager.app.data.models.EntryVia.GUEST_LIST)
                        }
                    } else {
                        null
                    },
                )
            }
        } else null,
    )
}

/**
 * The entry, front and center: a swipe on touch screens, a button on a computer. Once validated the card
 * turns green with a check that pops in and a ring that spreads out, so the door team feels it landed.
 */
@Composable
internal fun EntryCard(guest: Guest, plusOnes: Int = 0, onPlusOne: (() -> Unit)? = null, onValidate: () -> Unit) {
    val motion = adminMotionOn()
    val validated = guest.temporaryEntryValidated
    // Only a validation seen on this screen celebrates; opening an already validated profile stays calm.
    val celebrate = remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val container by androidx.compose.animation.animateColorAsState(
        if (validated) positiveContainerColor() else adminCardColor().copy(alpha = 1f),
        adminTween(380),
        label = "entryCard",
    )
    Surface(
        shape = AdminShapes.panel,
        color = container,
        contentColor = if (validated) onPositiveContainerColor() else scheme.onSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (validated) positiveColor().copy(alpha = 0.5f) else adminBorderColor()),
        modifier = Modifier.fillMaxWidth(),
    ) {
        AnimatedContent(
            targetState = validated,
            transitionSpec = {
                // Same pop as every success moment: the new state grows in like a window opening.
                if (!motion) com.eventmanager.app.ui.components.admin.noContentTransform()
                else dialogEnter(true) togetherWith fadeOut(tween(140, easing = com.eventmanager.app.ui.components.admin.AdminEasing))
            },
            label = "entryState",
        ) { done ->
            if (done) Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    PoppingCheck(animate = motion && celebrate.value)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(Res.string.profile_entry_done), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = onPositiveContainerColor())
                        temporaryEntryValidatedLabel(guest)?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = onPositiveContainerColor())
                        }
                    }
                }
                val allowed = guest.invitations.coerceAtLeast(0)
                if (allowed > 0 && onPlusOne != null) {
                    // One +1 at a time: a double tap never lets two in.
                    var locked by remember { mutableStateOf(false) }
                    androidx.compose.runtime.LaunchedEffect(locked) {
                        if (locked) {
                            kotlinx.coroutines.delay(1_000)
                            locked = false
                        }
                    }
                    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(Res.string.billetterie_plus_ones_in, plusOnes.coerceAtMost(allowed), allowed),
                            style = MaterialTheme.typography.titleSmall,
                            color = onPositiveContainerColor(),
                        )
                        if (plusOnes < allowed) {
                            com.eventmanager.app.ui.screens.billetterie.BilleteriePlusOneButton(enabled = !locked, uniqueLeft = null, onDark = false) {
                                if (!locked) {
                                    locked = true
                                    onPlusOne()
                                }
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(Res.string.profile_entry_pending), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(stringResource(Res.string.temp_guest_entry_single_use_hint), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    EntryConfirmControl(onConfirm = { celebrate.value = true; onValidate() }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** The admin success check (kit), kept under its old name for the profile. */
@Composable
internal fun PoppingCheck(animate: Boolean, diameter: androidx.compose.ui.unit.Dp = 52.dp) =
    com.eventmanager.app.ui.components.admin.SuccessCheck(animate, diameter)
