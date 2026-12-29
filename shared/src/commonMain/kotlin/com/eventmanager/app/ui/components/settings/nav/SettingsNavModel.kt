package com.eventmanager.app.ui.components.settings.nav

import com.eventmanager.app.ui.screens.SettingsScreenVariant

/** The three groups of the admin settings. Reduced variants have a single group without id. */
enum class SettingsGroupId { Association, Data, Device }

enum class SettingsPageId {
    Association, Spaces, Catalog, Email, PhotoBoothAdmin, Onboarding,
    Sync, Online, Maintenance,
    Appearance, Localization, ExternalReader, Announcements, About, Developer,
    Cloakroom, PhotoBooth,
}

/** What opening a child does: show its own page, scroll to a block of the page, or open a management screen. */
enum class SettingsChildKind { SubPage, Anchor, Link }

enum class SettingsChildId(val kind: SettingsChildKind) {
    AssociationLogo(SettingsChildKind.Anchor),
    AssociationRanks(SettingsChildKind.Anchor),
    AssociationCurrency(SettingsChildKind.Anchor),
    CatalogShiftTypes(SettingsChildKind.Link),
    CatalogSalesItems(SettingsChildKind.Link),
    CatalogVenues(SettingsChildKind.Link),
    CatalogCloakroom(SettingsChildKind.Link),
    CatalogGuestForms(SettingsChildKind.Link),
    SyncConnection(SettingsChildKind.SubPage),
    SyncTeam(SettingsChildKind.SubPage),
    SyncBackup(SettingsChildKind.SubPage),
    SyncSheets(SettingsChildKind.SubPage),
    OnlineSite(SettingsChildKind.Anchor),
    OnlineGuests(SettingsChildKind.Anchor),
    OnlinePortal(SettingsChildKind.Anchor),
    OnlineGoogle(SettingsChildKind.Anchor),
    OnlineDocuments(SettingsChildKind.Anchor),
    OnlineMedia(SettingsChildKind.Anchor),
    MaintenanceVolunteers(SettingsChildKind.Anchor),
    MaintenanceEntries(SettingsChildKind.Anchor),
    MaintenanceUpdates(SettingsChildKind.Anchor),
    MaintenanceReset(SettingsChildKind.Anchor),
    AppearanceTheme(SettingsChildKind.Anchor),
    AppearanceAnimations(SettingsChildKind.Anchor),
    AppearanceDisplay(SettingsChildKind.Anchor),
    NfcSetup(SettingsChildKind.Anchor),
    NfcAdvanced(SettingsChildKind.Anchor),
}

data class SettingsNavPage(val id: SettingsPageId, val children: List<SettingsChildId> = emptyList()) {
    /** A single child says nothing more than the page itself. */
    val expandable: Boolean get() = children.size >= 2
}

/** [id] is null for the single flat group of a reduced variant. */
data class SettingsNavGroup(val id: SettingsGroupId?, val pages: List<SettingsNavPage>)

data class SettingsNavInput(
    val variant: SettingsScreenVariant,
    val isFirebase: Boolean,
    val isDesktop: Boolean,
    val photoBoothEnabled: Boolean,
    val onboardingEnabled: Boolean,
    val posEnabled: Boolean,
    val cloakroomEnabled: Boolean,
    val guestFormsEnabled: Boolean,
)

data class SettingsNavTarget(val page: SettingsPageId, val child: SettingsChildId? = null) {
    /** "Page" or "Page/Child", for saved UI state. */
    fun encode(): String = if (child == null) page.name else "${page.name}/${child.name}"

    companion object {
        fun decode(value: String): SettingsNavTarget? {
            val parts = value.split('/')
            val page = SettingsPageId.entries.firstOrNull { it.name == parts[0] } ?: return null
            val child = parts.getOrNull(1)?.let { name -> SettingsChildId.entries.firstOrNull { it.name == name } }
            return SettingsNavTarget(page, child)
        }
    }
}

fun buildSettingsNav(input: SettingsNavInput): List<SettingsNavGroup> {
    fun flat(vararg pages: SettingsPageId) = listOf(SettingsNavGroup(null, pages.map { SettingsNavPage(it) }))
    return when (input.variant) {
        SettingsScreenVariant.CloakroomBasic -> flat(
            SettingsPageId.Cloakroom, SettingsPageId.Appearance, SettingsPageId.ExternalReader, SettingsPageId.Announcements,
            SettingsPageId.Localization, SettingsPageId.About,
        )
        SettingsScreenVariant.PhotoBoothBasic -> flat(
            SettingsPageId.PhotoBooth, SettingsPageId.Appearance, SettingsPageId.Localization, SettingsPageId.About,
        )
        SettingsScreenVariant.BilleterieBasic, SettingsScreenVariant.PosBasic -> flat(
            SettingsPageId.Appearance, SettingsPageId.ExternalReader,
            SettingsPageId.Announcements, SettingsPageId.Localization, SettingsPageId.About,
        )
        SettingsScreenVariant.Full -> fullNav(input)
    }
}

private fun fullNav(input: SettingsNavInput): List<SettingsNavGroup> {
    val association = buildList {
        add(
            SettingsNavPage(
                SettingsPageId.Association,
                listOf(
                    SettingsChildId.AssociationLogo,
                    SettingsChildId.AssociationRanks,
                    SettingsChildId.AssociationCurrency,
                ),
            )
        )
        add(SettingsNavPage(SettingsPageId.Spaces))
        add(
            SettingsNavPage(
                SettingsPageId.Catalog,
                buildList {
                    add(SettingsChildId.CatalogShiftTypes)
                    if (input.posEnabled) add(SettingsChildId.CatalogSalesItems)
                    add(SettingsChildId.CatalogVenues)
                    if (input.cloakroomEnabled) add(SettingsChildId.CatalogCloakroom)
                    if (input.guestFormsEnabled) add(SettingsChildId.CatalogGuestForms)
                },
            )
        )
        // The e-mail page has its own tabs (volunteers, guests), so it lists no sub-category.
        add(SettingsNavPage(SettingsPageId.Email))
        if (input.photoBoothEnabled) add(SettingsNavPage(SettingsPageId.PhotoBoothAdmin))
        if (input.onboardingEnabled) add(SettingsNavPage(SettingsPageId.Onboarding))
    }
    val data = buildList {
        add(
            SettingsNavPage(
                SettingsPageId.Sync,
                if (input.isFirebase) {
                    listOf(SettingsChildId.SyncConnection, SettingsChildId.SyncTeam, SettingsChildId.SyncBackup)
                } else {
                    listOf(SettingsChildId.SyncConnection, SettingsChildId.SyncSheets)
                },
            )
        )
        if (input.isFirebase) {
            add(
                SettingsNavPage(
                    SettingsPageId.Online,
                    listOf(
                        SettingsChildId.OnlineSite,
                        SettingsChildId.OnlineGuests,
                        SettingsChildId.OnlinePortal,
                        SettingsChildId.OnlineGoogle,
                        SettingsChildId.OnlineDocuments,
                        SettingsChildId.OnlineMedia,
                    ),
                )
            )
        }
        add(
            SettingsNavPage(
                SettingsPageId.Maintenance,
                listOfNotNull(
                    SettingsChildId.MaintenanceVolunteers,
                    SettingsChildId.MaintenanceEntries.takeIf { input.isFirebase },
                    SettingsChildId.MaintenanceUpdates,
                    SettingsChildId.MaintenanceReset,
                ),
            )
        )
    }
    val device = listOf(
        SettingsNavPage(
            SettingsPageId.Appearance,
            listOf(
                SettingsChildId.AppearanceTheme,
                SettingsChildId.AppearanceAnimations,
                SettingsChildId.AppearanceDisplay,
            ),
        ),
        SettingsNavPage(SettingsPageId.Localization),
        SettingsNavPage(
            SettingsPageId.ExternalReader,
            // The Android reader page is a single block.
            if (input.isDesktop) listOf(SettingsChildId.NfcSetup, SettingsChildId.NfcAdvanced) else emptyList(),
        ),
        SettingsNavPage(SettingsPageId.Announcements),
        SettingsNavPage(SettingsPageId.About),
        SettingsNavPage(SettingsPageId.Developer),
    )
    return listOf(
        SettingsNavGroup(SettingsGroupId.Association, association),
        SettingsNavGroup(SettingsGroupId.Data, data),
        SettingsNavGroup(SettingsGroupId.Device, device),
    )
}

/** [current] when it is still listed, else the first page. */
fun resolveSettingsPage(groups: List<SettingsNavGroup>, current: SettingsPageId): SettingsPageId {
    val pages = groups.flatMap { it.pages }
    return if (pages.any { it.id == current }) current else pages.first().id
}

/** The target a click on the page row opens: the first sub-page when the page is made of sub-pages. */
fun SettingsNavPage.defaultTarget(): SettingsNavTarget {
    val first = children.firstOrNull()
    return if (first != null && first.kind == SettingsChildKind.SubPage) {
        SettingsNavTarget(id, first)
    } else {
        SettingsNavTarget(id)
    }
}

/** Selecting a page opens its children and closes the other categories. */
fun expandedAfterSelect(groups: List<SettingsNavGroup>, target: SettingsNavTarget): Set<SettingsPageId> {
    val page = groups.flatMap { it.pages }.firstOrNull { it.id == target.page }
    return if (page != null && page.expandable) setOf(page.id) else emptySet()
}

/** The chevron opens or closes one category and leaves the others as they are. */
fun toggleExpanded(expanded: Set<SettingsPageId>, page: SettingsPageId): Set<SettingsPageId> =
    if (page in expanded) expanded - page else expanded + page

/**
 * Pages, then children, whose title contains [query], ignoring case and accents.
 * A blank query matches nothing.
 */
fun searchSettingsNav(
    groups: List<SettingsNavGroup>,
    query: String,
    titleOf: (SettingsNavTarget) -> String,
): List<SettingsNavTarget> {
    val needle = foldForSearch(query.trim())
    if (needle.isEmpty()) return emptyList()
    val pages = groups.flatMap { it.pages }
    val candidates = pages.map { SettingsNavTarget(it.id) } +
        pages.flatMap { page -> page.children.map { SettingsNavTarget(page.id, it) } }
    return candidates.filter { foldForSearch(titleOf(it)).contains(needle) }
}

private val accentFolds: Map<Char, Char> = buildMap {
    fun fold(chars: String, base: Char) = chars.forEach { put(it, base) }
    fold("àáâãäå", 'a')
    fold("ç", 'c')
    fold("èéêë", 'e')
    fold("ìíîï", 'i')
    fold("ñ", 'n')
    fold("òóôõö", 'o')
    fold("ùúûü", 'u')
    fold("ýÿ", 'y')
}

internal fun foldForSearch(text: String): String =
    buildString(text.length) {
        text.lowercase().forEach { append(accentFolds[it] ?: it) }
    }
