package com.eventmanager.app.ui.screens.photobooth.admin

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.BoxWithConstraints
import com.eventmanager.app.photobooth.share.LinkMailResult
import com.eventmanager.app.resources.photobooth_admin_hour_one
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.border
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.remote.BackendType
import com.eventmanager.app.data.remote.FirebaseOrgAdminAccess
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.photobooth.admin.AdminRunState
import com.eventmanager.app.photobooth.admin.PhotoBoothAdmin
import com.eventmanager.app.photobooth.admin.PhotoBoothAdminRunner
import com.eventmanager.app.photobooth.admin.PhotoBoothAdminStorage
import com.eventmanager.app.photobooth.admin.PhotoBoothLinkRecord
import com.eventmanager.app.photobooth.admin.PhotoBoothPhotoRecord
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.back
import com.eventmanager.app.resources.photobooth_admin_days
import com.eventmanager.app.resources.photobooth_admin_day_one
import com.eventmanager.app.resources.photobooth_admin_hours
import com.eventmanager.app.resources.photobooth_admin_photo_count_one
import com.eventmanager.app.resources.photobooth_admin_photo_count_other
import com.eventmanager.app.resources.photobooth_admin_tab_links
import com.eventmanager.app.resources.photobooth_admin_tab_photos
import com.eventmanager.app.resources.photobooth_admin_delete_before
import com.eventmanager.app.resources.photobooth_admin_select
import com.eventmanager.app.resources.photobooth_admin_title
import com.eventmanager.app.resources.photobooth_admin_unavailable_body
import com.eventmanager.app.resources.photobooth_admin_unavailable_title
import com.eventmanager.app.ui.platform.LocalAppLocale
import com.eventmanager.app.ui.utils.getResponsivePadding
import com.eventmanager.app.ui.utils.getResponsiveSpacing
import com.eventmanager.app.ui.utils.getResponsiveTypography
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

internal enum class PhotoBoothAdminAccess { CHECKING, GRANTED, DENIED }

/**
 * What the page does to the stored photos and links: deletions, closings and creations go through [runner], which
 * belongs to the view model and outlives the page. [siteKnown] is false when the site's address is unknown here.
 */
internal class PhotoBoothAdminActions(
    val runner: PhotoBoothAdminRunner,
    val siteKnown: Boolean,
)

/** The state shown when there is no runner (no role, or a preview). */
internal val IdleAdminRunState: StateFlow<AdminRunState> = MutableStateFlow(AdminRunState()).asStateFlow()

/**
 * The organisation's PhotoBooth photos and their links, for its administrators. The role is checked first; a device
 * without it gets a plain message and starts no listener. [onSendLink] sends a new link by e-mail; the address
 * typed for it is passed on and kept nowhere.
 */
@Composable
fun PhotoBoothManagementScreen(
    viewModel: EventManagerViewModel,
    platformContext: PlatformContext,
    defaultLinkHours: Int,
    mailAvailable: Boolean,
    onSendLink: (suspend (address: String, url: String, expiresAtMillis: Long) -> LinkMailResult)?,
    onBack: () -> Unit,
) {
    var access by remember { mutableStateOf(PhotoBoothAdminAccess.CHECKING) }
    var admin by remember { mutableStateOf<PhotoBoothAdmin?>(null) }
    var runner by remember { mutableStateOf<PhotoBoothAdminRunner?>(null) }
    var storage by remember { mutableStateOf<PhotoBoothAdminStorage?>(null) }
    var siteKnown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val granted = withContext(Dispatchers.Default) {
            val settings = settingsManagerFor(platformContext)
            siteKnown = settings.resolveGuestFormBaseUrl().isNotBlank()
            settings.getBackendType() == BackendType.FIREBASE &&
                FirebaseOrgAdminAccess.currentUserIsOrgAdmin(platformContext, settings)
        }
        if (granted) {
            admin = viewModel.photoBoothAdmin()
            storage = viewModel.photoBoothAdminStorage()
            runner = viewModel.photoBoothAdminRunner()
        }
        access = if (admin != null && storage != null && runner != null) PhotoBoothAdminAccess.GRANTED else PhotoBoothAdminAccess.DENIED
    }

    var photos by remember { mutableStateOf<List<PhotoBoothPhotoRecord>?>(null) }
    var links by remember { mutableStateOf<List<PhotoBoothLinkRecord>?>(null) }
    val current = admin
    if (access == PhotoBoothAdminAccess.GRANTED && current != null) {
        DisposableEffect(current) {
            val handle = current.watch(onPhotos = { photos = it }, onLinks = { links = it })
            onDispose { handle.close() }
        }
    }
    // The runner is the view model's, one per organisation: a new `actions` never replaces it.
    val actions = remember(runner, siteKnown) { runner?.let { PhotoBoothAdminActions(it, siteKnown) } }

    PhotoBoothManagementContent(
        access = access,
        photos = photos,
        links = links,
        storage = storage,
        actions = actions,
        defaultLinkHours = defaultLinkHours,
        mailAvailable = mailAvailable,
        onSendLink = onSendLink,
        onBack = onBack,
    )
}

/** The page without its data sources, so every state can be drawn. */
@Composable
internal fun PhotoBoothManagementContent(
    access: PhotoBoothAdminAccess,
    photos: List<PhotoBoothPhotoRecord>?,
    links: List<PhotoBoothLinkRecord>?,
    storage: PhotoBoothAdminStorage?,
    actions: PhotoBoothAdminActions?,
    defaultLinkHours: Int,
    mailAvailable: Boolean,
    onSendLink: (suspend (address: String, url: String, expiresAtMillis: Long) -> LinkMailResult)?,
    onBack: () -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
    now: () -> Long = System::currentTimeMillis,
    initialTab: Int = 0,
    galleryState: PhotoBoothGalleryState = remember { PhotoBoothGalleryState() },
    linksState: PhotoBoothLinksState = remember { PhotoBoothLinksState() },
) {
    val thumbnails = remember(storage) { ThumbnailCache(storage) }
    val run by (actions?.runner?.state ?: IdleAdminRunState).collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val phone = maxWidth < com.eventmanager.app.ui.screens.cloakroom.CloakroomPhoneMaxWidth
    val granted = access == PhotoBoothAdminAccess.GRANTED
    val tabs: @Composable (Modifier) -> Unit = { m ->
        Row(
            modifier = m
                .selectableGroup()
                .clip(com.eventmanager.app.ui.components.admin.AdminShapes.pill)
                .background(com.eventmanager.app.ui.components.admin.adminCardColor())
                .border(1.dp, com.eventmanager.app.ui.components.admin.adminBorderColor(), com.eventmanager.app.ui.components.admin.AdminShapes.pill)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val tabModifier = if (phone) Modifier.weight(1f) else Modifier
            TabLabel(stringResource(Res.string.photobooth_admin_tab_photos), photos?.size, tab == 0, tabModifier) { tab = 0 }
            TabLabel(stringResource(Res.string.photobooth_admin_tab_links), links?.size, tab == 1, tabModifier) { tab = 1 }
        }
    }
    // The photo actions sit at the end of the header: pills on a wide screen, round buttons on a phone.
    val headerActions = granted && tab == 0 && !photos.isNullOrEmpty() && !galleryState.selecting
    Column(modifier = Modifier.fillMaxSize()) {
        com.eventmanager.app.ui.screens.cloakroom.CloakroomPageHeader(
            title = stringResource(Res.string.photobooth_admin_title),
            onBack = onBack,
            phone = phone,
            afterTitle = if (granted && !phone) ({ tabs(Modifier) }) else null,
            trailing = {
                if (headerActions && phone) {
                    val purgeLabel = stringResource(Res.string.photobooth_admin_delete_before)
                    val selectLabel = stringResource(Res.string.photobooth_admin_select)
                    com.eventmanager.app.ui.screens.cloakroom.CloakroomRoundButton(
                        Icons.Outlined.DeleteSweep,
                        purgeLabel,
                        { if (!run.deleting) galleryState.pickingPurgeDate = true },
                        size = 40.dp,
                    )
                    com.eventmanager.app.ui.screens.cloakroom.CloakroomRoundButton(
                        Icons.Outlined.CheckCircle,
                        selectLabel,
                        { if (!run.deleting) galleryState.selecting = true },
                        size = 40.dp,
                    )
                } else if (headerActions) {
                    com.eventmanager.app.ui.screens.cloakroom.CloakroomPillButton(
                        text = stringResource(Res.string.photobooth_admin_delete_before),
                        onClick = { galleryState.pickingPurgeDate = true },
                        icon = Icons.Outlined.DeleteSweep,
                        height = 44.dp,
                        enabled = !run.deleting,
                    )
                    com.eventmanager.app.ui.screens.cloakroom.CloakroomPillButton(
                        text = stringResource(Res.string.photobooth_admin_select),
                        onClick = { galleryState.selecting = true },
                        icon = Icons.Outlined.CheckCircle,
                        height = 44.dp,
                        enabled = !run.deleting,
                    )
                }
            },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(start = if (phone) 16.dp else 24.dp, end = if (phone) 16.dp else 24.dp),
        ) {
        when (access) {
            PhotoBoothAdminAccess.CHECKING -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            PhotoBoothAdminAccess.DENIED -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                UnavailableNotice()
            }
            PhotoBoothAdminAccess.GRANTED -> {
                if (phone) {
                    tabs(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    when {
                        tab == 0 && photos == null || tab == 1 && links == null ->
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        tab == 0 -> PhotoBoothGalleryTab(
                            photos = photos.orEmpty(),
                            state = galleryState,
                            thumbnails = thumbnails,
                            storage = storage,
                            actions = actions,
                            defaultLinkHours = defaultLinkHours,
                            mailAvailable = mailAvailable,
                            onSendLink = onSendLink,
                            zone = zone,
                            showActions = false,
                        )
                        else -> PhotoBoothLinksTab(
                            links = links.orEmpty(),
                            state = linksState,
                            thumbnails = thumbnails,
                            actions = actions,
                            zone = zone,
                            now = now,
                        )
                    }
                }
            }
        }
        }
    }
    }
}

@Composable
private fun TabLabel(text: String, count: Int?, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .clip(com.eventmanager.app.ui.components.admin.AdminShapes.pill)
            .background(if (selected) colors.primary else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 38.dp)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = if (selected) colors.onPrimary else colors.onSurface,
        )
        if (count != null && count > 0) {
            Text(
                count.toString(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = (if (selected) colors.onPrimary else colors.onSurface).copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun UnavailableNotice() {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(colors.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(Res.string.photobooth_admin_unavailable_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(Res.string.photobooth_admin_unavailable_body),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

// ---- Shared formatting ----

@Composable
internal fun appLocale(): Locale = Locale.forLanguageTag(LocalAppLocale.current)

@Composable
internal fun photoCountText(count: Int): String =
    if (count == 1) stringResource(Res.string.photobooth_admin_photo_count_one)
    else stringResource(Res.string.photobooth_admin_photo_count_other, count)

/** A link's lifetime as every PhotoBooth screen writes it: "1 jour", "3 jours", else in hours. */
@Composable
internal fun linkHoursText(hours: Int): String = when {
    hours == 1 -> stringResource(Res.string.photobooth_admin_hour_one)
    hours == 24 -> stringResource(Res.string.photobooth_admin_day_one)
    hours > 24 && hours % 24 == 0 -> stringResource(Res.string.photobooth_admin_days, hours / 24)
    else -> stringResource(Res.string.photobooth_admin_hours, hours)
}

/** "Saturday 5 December 2026", with a capital, for the heading of a day. */
internal fun dayTitle(date: LocalDate, locale: Locale): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(date)
        .replaceFirstChar { it.titlecase(locale) }

internal fun shortDate(date: LocalDate, locale: Locale): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(date)

internal fun timeOf(millis: Long, locale: Locale, zone: ZoneId): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(Instant.ofEpochMilli(millis).atZone(zone))
