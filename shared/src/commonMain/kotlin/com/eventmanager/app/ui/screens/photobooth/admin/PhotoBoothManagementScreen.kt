package com.eventmanager.app.ui.screens.photobooth.admin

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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import com.eventmanager.app.data.remote.BackendType
import com.eventmanager.app.data.remote.FirebaseOrgAdminAccess
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.photobooth.admin.AdminLinkOutcome
import com.eventmanager.app.photobooth.admin.AdminRunState
import com.eventmanager.app.photobooth.admin.PhotoBoothAdmin
import com.eventmanager.app.photobooth.admin.PhotoBoothAdminRunner
import com.eventmanager.app.photobooth.admin.PhotoBoothAdminStorage
import com.eventmanager.app.photobooth.admin.PhotoBoothLinkRecord
import com.eventmanager.app.photobooth.admin.PhotoBoothPhotoRecord
import com.eventmanager.app.photobooth.share.ShareFailure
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
 * What the page does to the stored photos and links. Deletions and closings go through [runner], whose scope
 * outlives the page; the real calls go to [PhotoBoothAdmin].
 */
internal class PhotoBoothAdminActions(
    val runner: PhotoBoothAdminRunner,
    val createLink: suspend (List<PhotoBoothPhotoRecord>, Int) -> AdminLinkOutcome,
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
    onSendLink: (suspend (address: String, url: String, expiresAtMillis: Long) -> Boolean)?,
    onBack: () -> Unit,
) {
    var access by remember { mutableStateOf(PhotoBoothAdminAccess.CHECKING) }
    var admin by remember { mutableStateOf<PhotoBoothAdmin?>(null) }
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
        }
        access = if (admin != null && storage != null) PhotoBoothAdminAccess.GRANTED else PhotoBoothAdminAccess.DENIED
    }

    var photos by remember { mutableStateOf<List<PhotoBoothPhotoRecord>?>(null) }
    var links by remember { mutableStateOf<List<PhotoBoothLinkRecord>?>(null) }
    val currentLinks by rememberUpdatedState(links.orEmpty())
    val current = admin
    if (access == PhotoBoothAdminAccess.GRANTED && current != null) {
        DisposableEffect(current) {
            val handle = current.watch(onPhotos = { photos = it }, onLinks = { links = it })
            onDispose { handle.close() }
        }
    }
    val actions = remember(current, siteKnown) {
        current?.let { a ->
            PhotoBoothAdminActions(
                // The view model's scope: Back or a tab switch never stops a deletion or a closing half-way.
                runner = PhotoBoothAdminRunner(
                    scope = viewModel.viewModelScope,
                    deletePhotos = { ids -> a.deletePhotos(ids) },
                    closeLink = { link -> a.closeLink(link, currentLinks) },
                ),
                createLink = { chosen, hours ->
                    // Without the site's address the link could not be opened: nothing is written.
                    if (!siteKnown) AdminLinkOutcome.Failed(ShareFailure.DENIED) else a.createLink(chosen, hours)
                },
            )
        }
    }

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
    onSendLink: (suspend (address: String, url: String, expiresAtMillis: Long) -> Boolean)?,
    onBack: () -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
    now: () -> Long = System::currentTimeMillis,
    initialTab: Int = 0,
    galleryState: PhotoBoothGalleryState = remember { PhotoBoothGalleryState() },
    linksState: PhotoBoothLinksState = remember { PhotoBoothLinksState() },
) {
    val thumbnails = remember(storage) { ThumbnailCache(storage) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(getResponsivePadding()),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(Res.string.back),
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = stringResource(Res.string.photobooth_admin_title),
                style = getResponsiveTypography(),
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(getResponsiveSpacing()))

        when (access) {
            PhotoBoothAdminAccess.CHECKING -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            PhotoBoothAdminAccess.DENIED -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                UnavailableNotice()
            }
            PhotoBoothAdminAccess.GRANTED -> {
                var tab by rememberSaveable { mutableIntStateOf(initialTab) }
                TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                    TabLabel(stringResource(Res.string.photobooth_admin_tab_photos), photos?.size, tab == 0) { tab = 0 }
                    TabLabel(stringResource(Res.string.photobooth_admin_tab_links), links?.size, tab == 1) { tab = 1 }
                }
                Spacer(Modifier.height(16.dp))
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

@Composable
private fun TabLabel(text: String, count: Int?, selected: Boolean, onClick: () -> Unit) {
    Tab(
        selected = selected,
        onClick = onClick,
        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (count != null && count > 0) {
                    Text(
                        count.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        },
    )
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

@Composable
internal fun linkHoursText(hours: Int): String = when {
    hours == 24 -> stringResource(Res.string.photobooth_admin_day_one)
    hours > 24 && hours % 24 == 0 -> stringResource(Res.string.photobooth_admin_days, hours / 24)
    else -> stringResource(Res.string.photobooth_admin_hours, hours)
}

/** "Saturday 5 December 2026", with a capital, for the heading of a day. */
internal fun dayTitle(date: LocalDate, locale: Locale): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(date)
        .replaceFirstChar { it.titlecase(locale) }

/** "5 December 2026" and "23:41": a link can last a week, so the date carries no weekday but is never ambiguous. */
internal fun dateAndTime(millis: Long, locale: Locale, zone: ZoneId): Pair<String, String> {
    val at = Instant.ofEpochMilli(millis).atZone(zone)
    return DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(at) to
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(at)
}

internal fun shortDate(date: LocalDate, locale: Locale): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(date)

internal fun timeOf(millis: Long, locale: Locale, zone: ZoneId): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(Instant.ofEpochMilli(millis).atZone(zone))
