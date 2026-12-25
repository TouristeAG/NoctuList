package com.eventmanager.app.ui.screens

import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.ui.components.KeepScreenAwakeToggle
import com.eventmanager.app.ui.components.KeepAwakeSpace
import androidx.compose.animation.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.eventmanager.app.data.models.*
import com.eventmanager.app.data.remote.BackendType
import com.eventmanager.app.data.remote.MultiOrgMerge
import com.eventmanager.app.data.remote.isStoredProfilePhotoRef
import com.eventmanager.app.data.remote.resolvedProfilePhotoPath
import com.eventmanager.app.data.nfc.NfcUid
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.utils.DepositReturnPolicy
import com.eventmanager.app.data.utils.PosCartLine
import com.eventmanager.app.data.utils.PosPaymentBreakdown
import com.eventmanager.app.data.utils.computePosPayment
import com.eventmanager.app.data.utils.depositRefusalMessage
import com.eventmanager.app.data.utils.formatMoney
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.NfcInputAvailability
import com.eventmanager.app.platform.createCardReaderService
import com.eventmanager.app.platform.isDesktop
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.*
import com.eventmanager.app.ui.components.admin.*
import com.eventmanager.app.ui.utils.*
import com.eventmanager.app.ui.platform.NfcUidListenerEffect
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

data class PosCartEntry(
    val line: PosCartLine,
    val key: String = "${line.itemId ?: "m"}:${line.name}:${System.nanoTime()}"
)

internal data class PosItemGridSpec(
    val columns: Int,
    val tileHeight: Dp,
    val largeTiles: Boolean,
    val scrollEnabled: Boolean,
)

private val PosGridGap = 8.dp
private val PosGridContentPadding = 4.dp
private val PosMinCellHeightFloor = 104.dp
private val PosMaxCellHeight = 210.dp
private val PosCellAspectRatio = 0.9f
private val PosLargeTileMinHeight = 150.dp
private val PosLargeTileMinWidth = 156.dp

/**
 * Comfortable tile width for the device class the grid is being laid out on. A phone pane can
 * only afford small tiles, a desktop or tablet pane fits many more products per row.
 */
private fun posTargetCellWidth(availableWidth: Dp): Dp = when {
    availableWidth < 380.dp -> 132.dp
    availableWidth < 620.dp -> 138.dp
    availableWidth < 900.dp -> 146.dp
    availableWidth < 1300.dp -> 158.dp
    else -> 172.dp
}

/** Hard ceiling per device class so a very wide pane does not end up with unreadable slivers. */
private fun posMaxColumns(availableWidth: Dp): Int = when {
    availableWidth < 380.dp -> 2
    availableWidth < 620.dp -> 4
    availableWidth < 900.dp -> 5
    availableWidth < 1300.dp -> 7
    else -> 9
}

/**
 * Picks column count + tile height for the product grid.
 *
 * Columns come from the available width alone, so a long catalogue always fills the pane
 * horizontally instead of collapsing into a single tall column. Height then either stretches
 * to fill the viewport (when every product fits) or falls back to a width-derived tile height
 * and scrolls. When the grid fits with room to spare, fewer columns are preferred if that
 * lets the tiles grow into the leftover vertical space rather than leaving it empty.
 */
internal fun resolvePosItemGridSpec(
    availableWidth: Dp,
    availableHeight: Dp,
    cellCount: Int,
    gap: Dp = PosGridGap,
    contentPadding: Dp = PosGridContentPadding,
): PosItemGridSpec {
    val count = cellCount.coerceAtLeast(1)
    val usableWidth = (availableWidth - contentPadding * 2).coerceAtLeast(1.dp)
    val usableHeight = (availableHeight - contentPadding * 2).coerceAtLeast(1.dp)

    val targetWidth = posTargetCellWidth(availableWidth)
    val densestColumns = ((usableWidth + gap) / (targetWidth + gap))
        .toInt()
        .coerceIn(1, posMaxColumns(availableWidth))
        .coerceAtMost(count)

    data class Candidate(
        val columns: Int,
        val cellWidth: Dp,
        val tileHeight: Dp,
        val scrollEnabled: Boolean,
        val unusedHeight: Dp,
    )

    fun candidateFor(columns: Int): Candidate {
        val rows = (count + columns - 1) / columns
        val hGaps = gap * (columns - 1)
        val vGaps = gap * (rows - 1)
        val cellWidth = (usableWidth - hGaps) / columns
        val naturalHeight = (cellWidth * PosCellAspectRatio)
            .coerceIn(PosMinCellHeightFloor, PosMaxCellHeight)
        val fits = naturalHeight * rows + vGaps <= usableHeight
        val tileHeight = if (fits) {
            ((usableHeight - vGaps) / rows).coerceIn(naturalHeight, PosMaxCellHeight)
        } else {
            naturalHeight
        }
        return Candidate(
            columns = columns,
            cellWidth = cellWidth,
            tileHeight = tileHeight,
            scrollEnabled = !fits,
            unusedHeight = (usableHeight - (tileHeight * rows + vGaps)).coerceAtLeast(0.dp),
        )
    }

    val densest = candidateFor(densestColumns)
    // Only reshuffle columns when everything already fits: narrowing a scrolling grid would
    // undo the density we just gained.
    val chosen = if (densest.scrollEnabled) {
        densest
    } else {
        (densestColumns downTo 1)
            .map(::candidateFor)
            .filter { !it.scrollEnabled }
            .minWithOrNull(compareBy({ it.unusedHeight.value }, { -it.columns }))
            ?: densest
    }

    return PosItemGridSpec(
        columns = chosen.columns,
        tileHeight = chosen.tileHeight,
        largeTiles = chosen.tileHeight >= PosLargeTileMinHeight && chosen.cellWidth >= PosLargeTileMinWidth,
        scrollEnabled = chosen.scrollEnabled,
    )
}

private fun SalesSheetItem.isBarDiscountEligible(): Boolean {
    // A deposit is money held, not drink sold: discounting the purchase but refunding the full
    // price on return would make the pair asymmetric.
    if (isDeposit || price < 0.0) return false
    val categories = SalesCategory.parseList(this.categories)
    return hasDiscount ||
        categories.contains(SalesCategory.BAR) ||
        categories.isEmpty()
}

private fun resolvePaymentCartLines(
    cart: List<PosCartEntry>,
    salesItems: List<SalesSheetItem>,
    barDiscountPercent: Int,
    selectedCategory: SalesCategory?,
): List<PosCartLine> {
    val discountContext = barDiscountPercent > 0
    return cart.map { entry ->
        val line = entry.line
        val catalogItem = line.itemId?.let { id -> salesItems.find { it.id == id } }
        if (line.unitPrice < 0.0 || catalogItem?.isDeposit == true) {
            return@map line.copy(barDiscountEligible = false)
        }
        val fromCatalog = catalogItem?.isBarDiscountEligible() ?: false
        val manualEligible = line.itemId == null && discountContext
        val barFilterEligible = discountContext && selectedCategory == SalesCategory.BAR
        line.copy(
            barDiscountEligible = line.barDiscountEligible ||
                fromCatalog ||
                manualEligible ||
                barFilterEligible
        )
    }
}

private fun addLineToCart(cart: List<PosCartEntry>, line: PosCartLine): List<PosCartEntry> {
    if (line.itemId != null) {
        val index = cart.indexOfFirst { it.line.itemId == line.itemId }
        if (index >= 0) {
            val existing = cart[index]
            return cart.toMutableList().apply {
                this[index] = existing.copy(
                    line = existing.line.copy(quantity = existing.line.quantity + 1)
                )
            }
        }
    }
    return cart + PosCartEntry(line)
}

/** Transient red banner under the customer card: unreadable badge, or a refused cart action. */
private sealed interface PosScanFeedback {
    data object Unknown : PosScanFeedback
    data class Refused(val message: String) : PosScanFeedback
}

private data class PosPendingProfileSwitch(
    val volunteer: Volunteer?,
    val guest: Guest?,
    val displayName: String,
)

private val PosCardShape = RoundedCornerShape(16.dp)
private val PosTileShape = RoundedCornerShape(14.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    viewModel: EventManagerViewModel,
    salesItems: List<SalesSheetItem>,
    volunteers: List<Volunteer>,
    guests: List<Guest>,
    venues: List<VenueEntity> = emptyList(),
    onBack: () -> Unit,
    onOpenSettings: (() -> Unit)? = null,
) {
    val platformContext = LocalPlatformContext.current
    val isDesktop = platformContext.isDesktop
    val settingsManager = remember(platformContext) { SettingsManager(platformContext) }
    val currencyCode = remember { settingsManager.getCurrencyCode() }
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    var selectedCategory by remember {
        mutableStateOf(
            settingsManager.getPosSelectedCategoryName()?.let { name ->
                runCatching { SalesCategory.valueOf(name) }.getOrNull()
            }
        )
    }
    val activeVenueNames = remember(venues) { venues.filter { it.isActive }.map { it.name } }
    var selectedVenue by remember(activeVenueNames) {
        mutableStateOf(
            PosVenueScope.normalizeSelectedVenue(settingsManager.getPosSelectedVenue(), activeVenueNames)
        )
    }
    var customerVolunteer by remember { mutableStateOf<Volunteer?>(null) }
    var customerGuest by remember { mutableStateOf<Guest?>(null) }
    var customerOrgId by remember { mutableStateOf("") }
    var cart by remember { mutableStateOf<List<PosCartEntry>>(emptyList()) }
    var showQr by remember { mutableStateOf(false) }
    var showManualAmount by remember { mutableStateOf(false) }
    val saleUiResult by viewModel.posSaleUiResult.collectAsState()
    val isProcessing by viewModel.posSaleInFlight.collectAsState()
    val announcementsSendEnabled by viewModel.announcementsBilleterieSendEnabled.collectAsState()
    val showResult = saleUiResult?.let { result ->
        if (result.success) PosResultState.Success(result) else PosResultState.Failure(result.message)
    }
    var readerStatus by remember { mutableStateOf<String?>(null) }
    var scanFeedback by remember { mutableStateOf<PosScanFeedback?>(null) }
    /** Bumped on every feedback banner so an identical message replays its entry animation. */
    var feedbackNonce by remember { mutableIntStateOf(0) }
    var scanFlashNonce by remember { mutableIntStateOf(0) }
    var pendingProfileSwitch by remember { mutableStateOf<PosPendingProfileSwitch?>(null) }
    var pendingCashConfirmation by remember { mutableStateOf(false) }
    /** Frozen amounts for the cash dialog — live [paymentPreview] mutates after the sale debits credit. */
    var cashConfirmSnapshot by remember { mutableStateOf<PosPaymentBreakdown?>(null) }
    var cashConfirmBarDiscount by remember { mutableIntStateOf(0) }

    val cardReader = remember(platformContext) { createCardReaderService(platformContext) }
    var nfcAvailability by remember { mutableStateOf(cardReader.getNfcInputAvailability()) }

    LaunchedEffect(platformContext) {
        while (true) {
            nfcAvailability = withContext(Dispatchers.IO) {
                cardReader.refreshConnectionState()
                cardReader.getNfcInputAvailability()
            }
            delay(800)
        }
    }

    val hasCustomer = customerVolunteer != null || customerGuest != null

    val manualDefaultLabel = stringResource(Res.string.pos_manual_default_label)

    val temporaryGuestFeatures = rememberTemporaryGuestFeatures(viewModel)
    /**
     * Temporary guests reach the till only when they actually have something to spend there — a
     * credit account or a bar discount. Otherwise they would just clutter the customer search.
     */
    val permanentGuests = remember(guests, temporaryGuestFeatures) {
        guests.filter {
            !it.isVolunteerBenefit && (
                !it.isTemporaryGuest || (
                    temporaryGuestFeatures.enabled &&
                        (temporaryGuestFeatures.creditsEnabled || it.barDiscountPercent > 0)
                    )
                )
        }
    }

    val isCompact = isCompactScreen()
    val padding = getResponsivePadding()
    val posAnimatedBackground = BackgroundAnimationStyle.isEnabled(
        rememberPosBackgroundAnimationStyle(settingsManager)
    )

    val isAllOrgsMode = viewModel.isFirebaseAllOrgsMode()
    val mergedPosProducts = remember(salesItems, isAllOrgsMode) {
        if (isAllOrgsMode) MultiOrgMerge.mergePosProducts(salesItems) else emptyList()
    }

    val filteredItems = remember(salesItems, mergedPosProducts, selectedCategory, selectedVenue, isAllOrgsMode) {
        val baseItems = if (isAllOrgsMode) {
            mergedPosProducts.map { it.displayItem }
        } else {
            salesItems.filter { it.isActive }
        }
        baseItems.filter { item ->
            PosVenueScope.isItemAvailableAt(
                PosVenueScope.parseVenueList(item.availableVenues),
                selectedVenue,
            )
        }.filter { item ->
            if (selectedCategory == null) true
            else SalesCategory.parseList(item.categories).contains(selectedCategory)
        }.sortedBy { it.name.lowercase() }
    }

    LaunchedEffect(selectedCategory) {
        settingsManager.setPosSelectedCategoryName(selectedCategory?.name)
    }

    val subcategoryCatalog by viewModel.posSubcategories.collectAsState()
    var selectedSubcategory by remember { mutableStateOf<String?>(null) }
    // Only sub-categories that actually hold a product in the current category + venue scope,
    // so the bar disappears entirely when the org has not set any up.
    val subcategoryOptions = remember(subcategoryCatalog, filteredItems, selectedCategory) {
        selectedCategory?.let { category ->
            PosSubcategoryCatalog.visibleFor(subcategoryCatalog, category, filteredItems)
        }.orEmpty()
    }
    LaunchedEffect(selectedCategory, subcategoryOptions) {
        if (subcategoryOptions.none { it.name.equals(selectedSubcategory, ignoreCase = true) }) {
            selectedSubcategory = null
        }
    }
    // Raw templates rather than stringResource(res, arg): the substitution happens once per
    // deposit product, and a composable call inside that loop would be unstable.
    val depositReturnNameFormat = stringResource(Res.string.pos_deposit_return_name)
    val depositReturnNameCapsFormat = stringResource(Res.string.pos_deposit_return_name_caps)
    val visibleItems = remember(
        filteredItems,
        selectedSubcategory,
        depositReturnNameFormat,
        depositReturnNameCapsFormat,
    ) {
        PosDeposit.expandForPos(
            filteredItems.filter { it.matchesSubcategory(selectedSubcategory) },
        ) { item ->
            PosDeposit.returnNameFor(item, depositReturnNameFormat, depositReturnNameCapsFormat)
        }
    }

    val accountBalances by viewModel.accountBalances.collectAsState()
    val allTransfers by viewModel.accountTransfers.collectAsState()
    val customerTransfers = remember(allTransfers, customerVolunteer, customerGuest) {
        val holderId = customerVolunteer?.id ?: customerGuest?.nanoId
        val holderType = if (customerVolunteer != null) {
            AccountHolderType.VOLUNTEER
        } else {
            AccountHolderType.GUEST
        }
        if (holderId == null) {
            emptyList()
        } else {
            allTransfers.filter { it.holderType == holderType && it.holderId == holderId }
        }
    }

    val customerBalance = when {
        customerVolunteer != null -> viewModel.balanceForHolder(
            AccountHolderType.VOLUNTEER,
            customerVolunteer!!.id,
            customerOrgId,
        )
        customerGuest != null -> viewModel.balanceForHolder(
            AccountHolderType.GUEST,
            customerGuest!!.nanoId,
            customerOrgId,
        )
        else -> 0.0
    }

    val volunteerActiveBarDiscount = remember(customerVolunteer, viewModel.jobs.value, viewModel.jobTypeConfigs.value) {
        if (customerVolunteer == null) 0
        else {
            val jobs = viewModel.jobs.value.filter { it.volunteerId == customerVolunteer!!.id }
            val configs = viewModel.jobTypeConfigs.value
            BenefitCalculator.calculateVolunteerBenefitStatus(
                customerVolunteer!!, jobs, configs,
                offsetHours = settingsManager.getDateChangeOffsetHours()
            ).benefits.barDiscount
        }
    }
    val isFirebaseBackend = viewModel.getActiveBackendType() == BackendType.FIREBASE
    val paymentBarDiscount = if (customerVolunteer != null) {
        volunteerActiveBarDiscount
    } else {
        // The selected guest is a snapshot; read the discount off the live row so an admin edit
        // mid-session is honoured, exactly like the recomputed volunteer benefit above.
        customerGuest
            ?.let { selected -> permanentGuests.find { it.nanoId == selected.nanoId } ?: selected }
            ?.activeBarDiscountPercent(isFirebaseBackend)
            ?: 0
    }
    val paymentCartLines = resolvePaymentCartLines(
        cart = cart,
        salesItems = salesItems,
        barDiscountPercent = paymentBarDiscount,
        selectedCategory = selectedCategory,
    )
    val cartShowsBarDiscount = paymentBarDiscount > 0 && paymentCartLines.any { it.barDiscountEligible }
    val purchaseCreditBuffer = settingsManager.getPurchaseCreditBuffer()
    val paymentPreview = remember(paymentCartLines, customerBalance, paymentBarDiscount, purchaseCreditBuffer) {
        computePosPayment(paymentCartLines, customerBalance, paymentBarDiscount, purchaseCreditBuffer)
    }
    val totalAfterDiscount = paymentPreview.effectiveTotal

    val cartQuantities = remember(cart) {
        cart.mapNotNull { entry -> entry.line.itemId?.let { it to entry.line.quantity } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, quantities) -> quantities.sum() }
    }
    val gridEntranceKey = selectedCategory to selectedSubcategory
    var lastSaleItemCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(isProcessing) { if (isProcessing) lastSaleItemCount = cart.sumOf { it.line.quantity } }

    val canValidate = (customerVolunteer != null || customerGuest != null) && cart.isNotEmpty() && !isProcessing
    val saleReady = (customerVolunteer != null || customerGuest != null) && cart.isNotEmpty()

    fun currentCustomerName(): String =
        customerVolunteer?.name ?: customerGuest?.name.orEmpty()

    fun isSameProfile(volunteer: Volunteer?, guest: Guest?): Boolean = when {
        volunteer != null -> customerVolunteer?.id == volunteer.id && customerGuest == null
        guest != null -> customerGuest?.nanoId == guest.nanoId && customerVolunteer == null
        else -> false
    }

    /**
     * Products can go in the cart before anyone is scanned. In all-orgs mode those lines carry the
     * merged display row, so point them at the customer's own org rows once the profile is known.
     */
    fun resolveCartForOrg(orgId: String) {
        if (!isAllOrgsMode || orgId.isBlank() || cart.isEmpty()) return
        cart = cart.map { entry ->
            val itemId = entry.line.itemId ?: return@map entry
            val isReturn = PosDeposit.isReturnId(itemId)
            val productId = if (isReturn) PosDeposit.productIdForReturn(itemId) else itemId
            val merged = mergedPosProducts.firstOrNull { product ->
                product.sources.any { it.value.id == productId }
            } ?: return@map entry
            val resolved = MultiOrgMerge.resolvePosProductForOrg(merged, orgId) ?: return@map entry
            val resolvedId = if (isReturn) -resolved.id else resolved.id
            if (resolvedId == itemId) entry else entry.copy(line = entry.line.copy(itemId = resolvedId))
        }
    }

    fun applyProfile(volunteer: Volunteer?, guest: Guest?) {
        customerVolunteer = volunteer
        customerGuest = guest
        customerOrgId = volunteer?.firebaseOrgId?.takeIf { it.isNotBlank() }
            ?: guest?.firebaseOrgId.orEmpty()
        resolveCartForOrg(customerOrgId)
        scanFeedback = null
        scanFlashNonce++
    }

    fun handleProfileFound(volunteer: Volunteer?, guest: Guest?, displayName: String) {
        if (pendingProfileSwitch != null) return
        if (isSameProfile(volunteer, guest)) return

        val hasCustomer = customerVolunteer != null || customerGuest != null
        when {
            !hasCustomer -> applyProfile(volunteer, guest)
            cart.isEmpty() -> applyProfile(volunteer, guest)
            else -> pendingProfileSwitch = PosPendingProfileSwitch(volunteer, guest, displayName)
        }
    }

    fun clearCustomer() {
        customerVolunteer = null
        customerGuest = null
        customerOrgId = ""
        cart = emptyList()
        scanFeedback = null
        pendingProfileSwitch = null
    }

    fun resolveUid(uid: String) {
        viewModel.consumePosSaleUiResult()
        val normalized = uid.trim().replace(" ", "").replace(":", "").uppercase()
        val volMatches = MultiOrgMerge.findVolunteersByNfcUid(volunteers, normalized)
        if (volMatches.size == 1) {
            handleProfileFound(volMatches.first().value, null, volMatches.first().value.name)
            return
        }
        if (volMatches.size > 1) {
            handleProfileFound(volMatches.first().value, null, volMatches.first().value.name)
            return
        }
        val guestMatches = MultiOrgMerge.findGuestsByNfcUid(permanentGuests, normalized)
        if (guestMatches.size == 1) {
            handleProfileFound(null, guestMatches.first().value, guestMatches.first().value.name)
            return
        }
        if (guestMatches.size > 1) {
            handleProfileFound(null, guestMatches.first().value, guestMatches.first().value.name)
            return
        }
        if (pendingProfileSwitch == null) {
            scanFeedback = PosScanFeedback.Unknown
            feedbackNonce++
            scanFlashNonce++
        }
    }

    fun refuse(message: String) {
        scanFeedback = PosScanFeedback.Refused(message)
        feedbackNonce++
    }

    LaunchedEffect(feedbackNonce) {
        if (scanFeedback == null) return@LaunchedEffect
        delay(4_000)
        scanFeedback = null
    }

    fun executeSale() {
        if (isProcessing) return
        if (customerVolunteer == null && customerGuest == null) return
        if (cart.isEmpty()) return
        val vol = customerVolunteer
        val gst = customerGuest
        val cartSnapshot = paymentCartLines
        val discountSnapshot = paymentBarDiscount
        val venueSnapshot = selectedVenue
        // Keep the cash dialog open with frozen snapshot + loading until the sale
        // finishes — closing it early left a blank gap before the success overlay.
        viewModel.submitPosSale(
            holderType = if (vol != null) AccountHolderType.VOLUNTEER else AccountHolderType.GUEST,
            holderId = vol?.id ?: gst!!.nanoId,
            holderName = vol?.fullName ?: gst!!.fullName,
            cart = cartSnapshot,
            barDiscountPercent = discountSnapshot,
            posVenueName = venueSnapshot,
            customerOrgId = customerOrgId,
        )
    }

    LaunchedEffect(saleUiResult) {
        val result = saleUiResult ?: return@LaunchedEffect
        pendingCashConfirmation = false
        cashConfirmSnapshot = null
        if (result.success) {
            cart = emptyList()
        }
    }

    fun validateSale() {
        if (!canValidate) return
        val refusal = DepositReturnPolicy.firstRefusal(
            paymentCartLines,
            customerTransfers,
            System.currentTimeMillis(),
        )
        if (refusal != null) {
            scope.launch { refuse(depositRefusalMessage(refusal)) }
            return
        }
        if (paymentPreview.cashOrCardDue > 0) {
            cashConfirmSnapshot = paymentPreview
            cashConfirmBarDiscount = paymentBarDiscount
            pendingCashConfirmation = true
            return
        }
        executeSale()
    }

    fun resolveForCustomerOrg(item: SalesSheetItem): SalesSheetItem =
        if (isAllOrgsMode && customerOrgId.isNotBlank()) {
            mergedPosProducts
                .firstOrNull { it.displayItem.name == item.name && it.displayItem.price == item.price }
                ?.let { MultiOrgMerge.resolvePosProductForOrg(it, customerOrgId) }
                ?: item
        } else {
            item
        }

    /**
     * Deposit returns are synthetic tiles, so re-derive them from the customer's own org row and
     * refuse anything the account has not backed with a purchase in the last 24 hours. With no
     * profile yet there is nothing to check against, so the return goes in and [validateSale]
     * checks it once the customer is known.
     */
    fun addDepositReturnToCart(returnTile: SalesSheetItem) {
        val product = salesItems.find { it.id == PosDeposit.productIdForReturn(returnTile.id) } ?: return
        val resolved = PosDeposit.returnItemFor(resolveForCustomerOrg(product), returnTile.name)
        val productId = PosDeposit.productIdForReturn(resolved.id)
        val alreadyInCart = cart.filter { it.line.itemId == resolved.id }.sumOf { it.line.quantity }
        val returnable = DepositReturnPolicy
            .returnableCounts(customerTransfers, System.currentTimeMillis())[productId] ?: 0
        val customerKnown = customerVolunteer != null || customerGuest != null
        if (customerKnown && alreadyInCart >= returnable) {
            val refusal = DepositReturnPolicy.Refusal(
                productItemId = productId,
                returnName = resolved.name,
                requested = alreadyInCart + 1,
                allowed = returnable,
            )
            scope.launch { refuse(depositRefusalMessage(refusal)) }
            return
        }
        cart = addLineToCart(
            cart,
            PosCartLine(resolved.id, resolved.name, resolved.price, 1, resolved.emoji),
        )
    }

    fun addItemToCart(item: SalesSheetItem) {
        if (PosDeposit.isReturnId(item.id)) {
            addDepositReturnToCart(item)
            return
        }
        val resolved = resolveForCustomerOrg(item)
        cart = addLineToCart(
            cart,
            PosCartLine(resolved.id, resolved.name, resolved.price, 1, resolved.emoji, barDiscountEligible = resolved.isBarDiscountEligible())
        )
    }

    fun addManualAmount(amount: Double, label: String) {
        val manualEligible = paymentBarDiscount > 0
        cart = cart + PosCartEntry(
            PosCartLine(null, label.ifBlank { manualDefaultLabel }, amount, 1, barDiscountEligible = manualEligible)
        )
        showManualAmount = false
    }

    /** "+" on a cart line: goes through the same checks as touching the tile again. */
    fun incrementLine(entry: PosCartEntry) {
        val id = entry.line.itemId
        cart = when {
            id == null -> cart.map {
                if (it.key == entry.key) it.copy(line = it.line.copy(quantity = it.line.quantity + 1)) else it
            }
            PosDeposit.isReturnId(id) -> {
                addDepositReturnToCart(SalesSheetItem(id = id, name = entry.line.name, price = entry.line.unitPrice))
                return
            }
            else -> addLineToCart(cart, entry.line.copy(quantity = 1))
        }
    }

    /** "−" on a cart line; the last unit takes the line out. */
    fun decrementLine(entry: PosCartEntry) {
        cart = if (entry.line.quantity <= 1) {
            cart.filterNot { it.key == entry.key }
        } else {
            cart.map { if (it.key == entry.key) it.copy(line = it.line.copy(quantity = it.line.quantity - 1)) else it }
        }
    }

    NfcUidListenerEffect(
        platformContext = platformContext,
        enabled = !isProcessing,
        onUidRead = { resolveUid(it) },
        onScanStatus = { readerStatus = it },
    )

    LaunchedEffect(isDesktop, showResult) {
        if (isDesktop) focusRequester.requestFocus()
    }

    if (pendingCashConfirmation) {
        val snapshot = cashConfirmSnapshot ?: paymentPreview
        PosCashPaymentDialog(
            total = snapshot.effectiveTotal,
            creditPaid = snapshot.creditPaid,
            cashDue = snapshot.cashOrCardDue,
            cashDueBeforeDiscount = snapshot.cashOrCardBeforeDiscount,
            barDiscountPercent = cashConfirmBarDiscount,
            currencyCode = currencyCode,
            isProcessing = isProcessing,
            onConfirm = { executeSale() },
            onCancel = {
                if (!isProcessing) {
                    pendingCashConfirmation = false
                    cashConfirmSnapshot = null
                }
            },
        )
    }

    if (showResult != null) {
        PosResultOverlay(
            state = showResult!!,
            customerName = currentCustomerName(),
            itemCount = lastSaleItemCount,
            currencyCode = currencyCode,
            isDesktop = isDesktop,
            fullScreen = isCompact,
            focusRequester = focusRequester,
            onDismiss = {
                val refused = saleUiResult?.success != true
                viewModel.consumePosSaleUiResult()
                // A refused sale wrote nothing, so hand the till back its cart and customer.
                if (!refused) {
                    cart = emptyList()
                    customerVolunteer = null
                    customerGuest = null
                    scanFeedback = null
                    pendingProfileSwitch = null
                }
            }
        )
        return
    }

    val enterModifier = if (isDesktop) {
        Modifier
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Enter && canValidate) {
                    validateSale()
                    true
                } else false
            }
    } else Modifier

    val nfcScanningActive = nfcAvailability == NfcInputAvailability.ExternalReader ||
        nfcAvailability == NfcInputAvailability.BuiltIn

    Box(Modifier.fillMaxSize().then(enterModifier)) {
        Column(Modifier.fillMaxSize().padding(padding)) {
            PosHeaderSection(
                viewModel = viewModel,
                onBack = onBack,
                onOpenSettings = onOpenSettings,
                customerVolunteer = customerVolunteer,
                customerGuest = customerGuest,
                customerOrgId = customerOrgId,
                balance = customerBalance,
                currencyCode = currencyCode,
                readerStatus = readerStatus,
                nfcAvailability = nfcAvailability,
                scanFeedback = scanFeedback,
                scanFlashNonce = scanFlashNonce,
                feedbackNonce = feedbackNonce,
                nfcScanningActive = nfcScanningActive,
                customerBarDiscount = paymentBarDiscount,
                onClearCustomer = { clearCustomer() },
                onOpenQr = { showQr = true },
            )

            Spacer(Modifier.height(8.dp))

            if (isCompact) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PosCategoryFilterRail(
                            selectedCategory = selectedCategory,
                            venues = venues,
                            selectedVenue = selectedVenue,
                            onVenueSelected = { venue ->
                                selectedVenue = venue
                                settingsManager.setPosSelectedVenue(venue)
                            },
                            isDesktop = isDesktop,
                            onSelect = { selectedCategory = it },
                            viewModel = viewModel,
                            announcementsSendEnabled = announcementsSendEnabled,
                            onOpenAnnouncement = { viewModel.openSendAnnouncementDialog() },
                        )
                        PosItemsPane(
                            items = visibleItems,
                            subcategories = subcategoryOptions,
                            selectedSubcategory = selectedSubcategory,
                            onSelectSubcategory = { selectedSubcategory = it },
                            currencyCode = currencyCode,
                            quantities = cartQuantities,
                            entranceKey = gridEntranceKey,
                            onItemClick = { if (!isProcessing) addItemToCart(it) },
                            onManualClick = { if (!isProcessing) showManualAmount = true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    PosCartBar(
                        cart, currencyCode, totalAfterDiscount, hasCustomer,
                        onIncrement = { if (!isProcessing) incrementLine(it) },
                        onDecrement = { if (!isProcessing) decrementLine(it) },
                        onRemove = { entry -> if (!isProcessing) cart = cart.filterNot { it.key == entry.key } },
                        onClear = { if (!isProcessing) cart = emptyList() },
                        onValidate = { validateSale() },
                        enabled = saleReady,
                        isProcessing = isProcessing,
                    )
                }
            } else {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PosCategoryFilterRail(
                        selectedCategory = selectedCategory,
                        venues = venues,
                        selectedVenue = selectedVenue,
                        onVenueSelected = { venue ->
                            selectedVenue = venue
                            settingsManager.setPosSelectedVenue(venue)
                        },
                        isDesktop = isDesktop,
                        onSelect = { selectedCategory = it },
                        viewModel = viewModel,
                        announcementsSendEnabled = announcementsSendEnabled,
                        onOpenAnnouncement = { viewModel.openSendAnnouncementDialog() },
                    )
                    PosItemsPane(
                        items = visibleItems,
                        subcategories = subcategoryOptions,
                        selectedSubcategory = selectedSubcategory,
                        onSelectSubcategory = { selectedSubcategory = it },
                        currencyCode = currencyCode,
                        quantities = cartQuantities,
                        entranceKey = gridEntranceKey,
                        onItemClick = { if (!isProcessing) addItemToCart(it) },
                        onManualClick = { if (!isProcessing) showManualAmount = true },
                        modifier = Modifier.weight(2f),
                    )
                    PosCartPanel(
                        cart = cart,
                        currencyCode = currencyCode,
                        total = totalAfterDiscount,
                        barDiscount = paymentBarDiscount,
                        cartShowsBarDiscount = cartShowsBarDiscount,
                        hasCustomer = hasCustomer,
                        onIncrement = { if (!isProcessing) incrementLine(it) },
                        onDecrement = { if (!isProcessing) decrementLine(it) },
                        onClear = { if (!isProcessing) cart = emptyList() },
                        onValidate = { validateSale() },
                        enabled = saleReady,
                        isProcessing = isProcessing,
                        showEnterHint = isDesktop,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (showManualAmount) {
            PosManualAmountPanel(
                isCompact = isCompact,
                currencyCode = currencyCode,
                defaultLabel = manualDefaultLabel,
                onDismiss = { showManualAmount = false },
                onAdd = { amount, label -> addManualAmount(amount, label) }
            )
        }
    }

    if (showQr) {
        QRScannerDialog(
            platformContext = platformContext,
            onDismiss = { showQr = false },
            onMatchFound = { match ->
                showQr = false
                when (match) {
                    is ScannerMatch.VolunteerMatch ->
                        handleProfileFound(match.volunteer, null, match.volunteer.fullName)
                    is ScannerMatch.GuestMatch -> {
                        if (permanentGuests.any { it.nanoId == match.guest.nanoId }) {
                            handleProfileFound(null, match.guest, match.guest.fullName)
                        }
                    }
                }
            },
            volunteers = volunteers,
            guests = permanentGuests
        )
    }

    pendingProfileSwitch?.let { pending ->
        PosProfileSwitchDialog(
            newProfileName = pending.displayName,
            currentProfileName = currentCustomerName(),
            onSwitchKeepCart = {
                applyProfile(pending.volunteer, pending.guest)
                pendingProfileSwitch = null
            },
            onSwitchClearCart = {
                applyProfile(pending.volunteer, pending.guest)
                cart = emptyList()
                pendingProfileSwitch = null
            },
            onKeepCurrent = { pendingProfileSwitch = null },
        )
    }
}

/** Amber of "money still to collect" and of a balance gone negative. */
@Composable
private fun posWarningColor(): Color = if (isDarkScheme()) Color(0xFFF2B455) else Color(0xFF9A5B00)

@Composable
private fun posWarningContainerColor(): Color = if (isDarkScheme()) Color(0xFF4A3410) else Color(0xFFFFEBCB)

@Composable
private fun posOnWarningContainerColor(): Color = if (isDarkScheme()) Color(0xFFFFDDA8) else Color(0xFF3A2500)

@Composable
internal fun PosCashPaymentDialog(
    total: Double,
    creditPaid: Double,
    cashDue: Double,
    cashDueBeforeDiscount: Double,
    barDiscountPercent: Int,
    currencyCode: String,
    isProcessing: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val barDiscountApplied = barDiscountPercent > 0 && cashDueBeforeDiscount > cashDue + 0.001
    AdminDialog(
        onDismissRequest = { if (!isProcessing) onCancel() },
        title = stringResource(Res.string.pos_cash_rest_title),
        dismissible = !isProcessing,
        maxWidth = 460.dp,
        actions = {
            Action(
                text = stringResource(Res.string.pos_sale_refused_back_to_cart),
                onClick = { close() },
                kind = AdminButtonKind.Secondary,
                enabled = !isProcessing,
            )
            Action(
                text = stringResource(Res.string.pos_cash_collected_confirm),
                onClick = { if (!isProcessing) onConfirm() },
                state = if (isProcessing) AdminButtonState.Loading else AdminButtonState.Idle,
            )
        },
    ) {
        Surface(shape = AdminShapes.row, color = adminFieldColor(), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                PosBreakdownRow(stringResource(Res.string.pos_cart_total_label), formatMoney(total, currencyCode))
                HorizontalDivider(color = adminBorderColor())
                PosBreakdownRow(stringResource(Res.string.pos_paid_with_credit), "−" + formatMoney(creditPaid, currencyCode))
                if (barDiscountApplied) {
                    HorizontalDivider(color = adminBorderColor())
                    PosBreakdownRow(
                        stringResource(Res.string.pos_discount_on_rest, barDiscountPercent),
                        "−" + formatMoney(cashDueBeforeDiscount - cashDue, currencyCode),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Surface(
            shape = AdminShapes.row,
            color = Color.Transparent,
            border = BorderStroke(2.dp, posWarningColor()),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.padding(vertical = 18.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    stringResource(Res.string.pos_cash_payment_due_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = posWarningColor(),
                )
                Text(
                    formatMoney(cashDue, currencyCode),
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun PosBreakdownRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun PosProfileSwitchDialog(
    newProfileName: String,
    currentProfileName: String,
    onSwitchKeepCart: () -> Unit,
    onSwitchClearCart: () -> Unit,
    onKeepCurrent: () -> Unit,
) {
    AdminDialog(
        onDismissRequest = onKeepCurrent,
        title = stringResource(Res.string.pos_profile_switch_title),
        icon = Icons.Default.SwapHoriz,
    ) {
        Text(
            stringResource(Res.string.pos_profile_switch_message, newProfileName, currentProfileName),
            style = MaterialTheme.typography.bodyMedium,
            color = adminMutedColor(),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        val dialog = this
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AdminDialogButton(
                text = stringResource(Res.string.pos_profile_switch_keep_cart),
                onClick = { dialog.close(onSwitchKeepCart) },
                modifier = Modifier.fillMaxWidth(),
            )
            AdminDialogButton(
                text = stringResource(Res.string.pos_profile_switch_clear_cart),
                onClick = { dialog.close(onSwitchClearCart) },
                modifier = Modifier.fillMaxWidth(),
                kind = AdminButtonKind.Secondary,
            )
            AdminDialogButton(
                text = stringResource(Res.string.pos_profile_switch_keep_current),
                onClick = { dialog.close(onKeepCurrent) },
                modifier = Modifier.fillMaxWidth(),
                kind = AdminButtonKind.Text,
            )
        }
    }
}

private enum class PosResultTone { Done, Negative, Refused }

/**
 * The end of a sale. Phones show it full screen in the result colour; tablets and computers show
 * a card over the till. A green check pops with confetti when the sale went through.
 */
@Composable
internal fun PosResultOverlay(
    state: PosResultState,
    customerName: String,
    itemCount: Int,
    currencyCode: String,
    isDesktop: Boolean,
    fullScreen: Boolean,
    focusRequester: FocusRequester,
    onDismiss: () -> Unit
) {
    val result = (state as? PosResultState.Success)?.result
    val tone = when {
        result == null -> PosResultTone.Refused
        result.wentNegativeViaBuffer || result.remainingBalance < 0 -> PosResultTone.Negative
        else -> PosResultTone.Done
    }
    val scheme = MaterialTheme.colorScheme
    val accent = when (tone) {
        PosResultTone.Done -> positiveColor()
        PosResultTone.Negative -> posWarningColor()
        PosResultTone.Refused -> scheme.error
    }
    val container = when (tone) {
        PosResultTone.Done -> positiveContainerColor()
        PosResultTone.Negative -> posWarningContainerColor()
        PosResultTone.Refused -> scheme.errorContainer
    }
    val onContainer = when (tone) {
        PosResultTone.Done -> onPositiveContainerColor()
        PosResultTone.Negative -> posOnWarningContainerColor()
        PosResultTone.Refused -> scheme.onErrorContainer
    }
    val motion = adminMotionOn()

    val keyModifier = if (isDesktop) {
        Modifier
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                    onDismiss()
                    true
                } else false
            }
    } else Modifier

    LaunchedEffect(Unit) {
        if (isDesktop) focusRequester.requestFocus()
    }

    val visible = remember { MutableTransitionState(!motion).apply { targetState = true } }
    var confetti by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { if (tone == PosResultTone.Done) confetti = 1 }

    val title = when (tone) {
        PosResultTone.Done -> stringResource(Res.string.pos_sale_success)
        PosResultTone.Negative -> stringResource(Res.string.pos_negative_balance_title)
        PosResultTone.Refused -> stringResource(Res.string.pos_sale_refused)
    }
    val subtitle = when {
        state is PosResultState.Failure -> state.message
        customerName.isNotBlank() -> customerName + " · " + stringResource(Res.string.pos_items_count, itemCount)
        else -> null
    }

    val body: @Composable ColumnScope.(onCard: Boolean) -> Unit = { onCard ->
        val textColor = if (onCard) scheme.onSurface else onContainer
        val mutedColor = if (onCard) adminMutedColor() else onContainer.copy(alpha = 0.8f)
        Box(contentAlignment = Alignment.Center) {
            if (tone == PosResultTone.Refused) {
                Surface(shape = CircleShape, color = accent, modifier = Modifier.size(if (onCard) 80.dp else 112.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = scheme.onError, modifier = Modifier.size(if (onCard) 44.dp else 60.dp))
                    }
                }
            } else {
                SuccessCheck(animate = true, diameter = if (onCard) 88.dp else 120.dp, tint = accent)
            }
            ConfettiBurst(confetti, Modifier.size(260.dp))
        }
        Text(
            title,
            style = if (onCard) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = textColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.adminEntrance(1),
        )
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = mutedColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.adminEntrance(2),
            )
        }
        if (result != null) {
            if (tone == PosResultTone.Negative) {
                Text(
                    stringResource(Res.string.pos_negative_balance_message, formatMoney(result.remainingBalance, currencyCode)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = mutedColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.adminEntrance(3),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp).adminEntrance(3),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Cash was already confirmed in the cash dialog: shown here only as a record.
                PosResultStat(
                    label = stringResource(Res.string.pos_remaining_credit_label),
                    value = formatMoney(result.remainingBalance, currencyCode),
                    onCard = onCard,
                    textColor = textColor,
                    mutedColor = mutedColor,
                    modifier = Modifier.weight(1f),
                )
                if (result.cashOrCardDue > 0) {
                    PosResultStat(
                        label = stringResource(Res.string.pos_cash_collected_label),
                        value = formatMoney(result.cashOrCardDue, currencyCode),
                        onCard = onCard,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Spacer(Modifier.height(if (onCard) 4.dp else 0.dp))
        if (!onCard) Spacer(Modifier.weight(1f))
        val buttonInteraction = remember { MutableInteractionSource() }
        Button(
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth().height(if (onCard) 56.dp else 64.dp).adminPress(buttonInteraction),
            shape = RoundedCornerShape(if (onCard) 18.dp else 22.dp),
            interactionSource = buttonInteraction,
            colors = if (onCard) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(containerColor = onContainer, contentColor = container),
        ) {
            Text(
                if (result != null) stringResource(Res.string.pos_sale_next) else stringResource(Res.string.pos_sale_refused_back_to_cart),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (isDesktop) {
                Spacer(Modifier.width(10.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, LocalContentColor.current.copy(alpha = 0.45f)),
                    contentColor = LocalContentColor.current.copy(alpha = 0.75f),
                ) {
                    Text(
                        stringResource(Res.string.pos_sale_next_shortcut),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
        }
        if (result != null && !isDesktop) {
            Text(
                stringResource(Res.string.pos_sale_next_hint),
                style = MaterialTheme.typography.labelMedium,
                color = mutedColor,
                textAlign = TextAlign.Center,
            )
        }
    }

    if (fullScreen) {
        AnimatedVisibility(visibleState = visible, enter = fadeIn(adminTween(220)), exit = fadeOut(adminTween(160))) {
            Surface(Modifier.fillMaxSize().then(keyModifier), color = container, contentColor = onContainer) {
                Column(
                    Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Spacer(Modifier.weight(0.6f))
                    body(false)
                }
            }
        }
    } else {
        Box(
            Modifier
                .fillMaxSize()
                .background(scheme.scrim.copy(alpha = 0.5f))
                .then(keyModifier),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(visibleState = visible, enter = dialogEnter(motion), exit = dialogExit(motion)) {
                PosWindowSurface(
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .widthIn(min = 340.dp, max = 440.dp),
                ) {
                    Column(
                        Modifier.padding(horizontal = 28.dp, vertical = 30.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        body(true)
                    }
                }
            }
        }
    }
}

/** Opaque window surface, the same as the admin windows. */
@Composable
private fun PosWindowSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 2.dp,
        shadowElevation = 16.dp,
        border = if (isDarkScheme()) BorderStroke(1.dp, adminBorderColor()) else null,
        content = content,
    )
}

@Composable
private fun PosResultStat(
    label: String,
    value: String,
    onCard: Boolean,
    textColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = AdminShapes.row,
        color = if (onCard) adminFieldColor() else textColor.copy(alpha = 0.08f),
    ) {
        Column(Modifier.padding(12.dp), horizontalAlignment = if (onCard) Alignment.Start else Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = mutedColor, maxLines = 1)
            Text(
                value,
                style = if (onCard) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = textColor,
                maxLines = 1,
            )
        }
    }
}

/**
 * "Montant libre": a panel that slides in from the right over the cart on tablets and computers,
 * a sheet from the bottom on phones. Optional label, the amount in big, a keypad.
 */
@Composable
internal fun PosManualAmountPanel(
    isCompact: Boolean,
    currencyCode: String,
    defaultLabel: String,
    onDismiss: () -> Unit,
    onAdd: (amount: Double, label: String) -> Unit,
) {
    var amountText by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    val amount = amountText.toDoubleOrNull() ?: 0.0

    val content: @Composable ColumnScope.(close: (() -> Unit) -> Unit) -> Unit = { close ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.pos_manual_amount), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (!isCompact) {
                PosStepButton(contentDescription = stringResource(Res.string.close), enabled = true, onClick = { close(onDismiss) }, size = 40.dp) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
        OutlinedTextField(
            value = label,
            onValueChange = { label = it.take(40) },
            label = { Text(stringResource(Res.string.pos_manual_label_field)) },
            placeholder = { Text(defaultLabel) },
            singleLine = true,
            shape = AdminFieldShape,
            colors = adminTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Surface(shape = AdminShapes.row, color = adminFieldColor(), modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().height(if (isCompact) 72.dp else 84.dp).padding(start = 8.dp, end = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { amountText = "" }, enabled = amountText.isNotEmpty()) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.numpad_clear), modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.weight(1f))
                Text(currencyCode, style = MaterialTheme.typography.titleMedium, color = adminMutedColor(), fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(10.dp))
                Text(
                    amountText.ifBlank { "0" },
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
        PosKeypad(
            onKey = { key ->
                amountText = when (key) {
                    "⌫" -> backspaceNumpad(amountText)
                    else -> appendNumpadDigit(amountText, key)
                }
            },
            keyHeight = if (isCompact) 54.dp else 60.dp,
        )
        if (!isCompact) Spacer(Modifier.weight(1f))
        val addInteraction = remember { MutableInteractionSource() }
        Button(
            onClick = { if (amount > 0) close { onAdd(amount, label.trim().ifBlank { defaultLabel }) } },
            enabled = amount > 0,
            modifier = Modifier.fillMaxWidth().height(58.dp).adminPress(addInteraction),
            shape = RoundedCornerShape(18.dp),
            interactionSource = addInteraction,
        ) {
            Text(stringResource(Res.string.numpad_add_to_cart), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }

    if (isCompact) {
        AdminBottomSheet(onDismissRequest = onDismiss) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                content { then -> then() }
            }
        }
    } else {
        val motion = adminMotionOn()
        val visible = remember { MutableTransitionState(!motion).apply { targetState = true } }
        var afterClose by remember { mutableStateOf<(() -> Unit)?>(null) }
        val close: (() -> Unit) -> Unit = { then ->
            if (motion) {
                afterClose = then
                visible.targetState = false
            } else then()
        }
        LaunchedEffect(visible.currentState, visible.isIdle) {
            if (visible.isIdle && !visible.currentState && !visible.targetState) (afterClose ?: onDismiss)()
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            AnimatedVisibility(visibleState = visible, enter = fadeIn(adminTween(220)), exit = fadeOut(adminTween(180))) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.4f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close(onDismiss) },
                )
            }
            AnimatedVisibility(visibleState = visible, enter = panelEnter(motion), exit = panelExit(motion)) {
                PosWindowSurface(
                    modifier = Modifier
                        .padding(12.dp)
                        .width(400.dp)
                        .fillMaxHeight()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                ) {
                    Column(
                        Modifier.padding(20.dp).fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        content(close)
                    }
                }
            }
        }
    }
}

/** Keypad of the manual amount, keys styled like the admin fields. */
@Composable
private fun PosKeypad(onKey: (String) -> Unit, keyHeight: Dp) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf(".", "0", "⌫"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    val interaction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = { onKey(key) },
                        modifier = Modifier.weight(1f).height(keyHeight).adminPress(interaction),
                        shape = AdminShapes.row,
                        color = adminFieldColor(),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, adminBorderColor()),
                        interactionSource = interaction,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (key == "⌫") {
                                Icon(
                                    Icons.AutoMirrored.Filled.Backspace,
                                    contentDescription = stringResource(Res.string.numpad_backspace),
                                    modifier = Modifier.size(22.dp),
                                )
                            } else {
                                Text(key, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun String.normalizeNfc() = NfcUid.normalize(this)

internal sealed class PosResultState {
    data class Success(val result: com.eventmanager.app.data.utils.PosSaleResult) : PosResultState()
    /** Sale rejected before anything was written — the cart is kept so it can be corrected. */
    data class Failure(val message: String) : PosResultState()
}

@Composable
private fun PosHeaderSection(
    viewModel: EventManagerViewModel,
    onBack: () -> Unit,
    onOpenSettings: (() -> Unit)?,
    customerVolunteer: Volunteer?,
    customerGuest: Guest?,
    customerOrgId: String,
    balance: Double,
    currencyCode: String,
    readerStatus: String?,
    nfcAvailability: NfcInputAvailability,
    scanFeedback: PosScanFeedback?,
    scanFlashNonce: Int,
    feedbackNonce: Int,
    nfcScanningActive: Boolean,
    customerBarDiscount: Int,
    onClearCustomer: () -> Unit,
    onOpenQr: () -> Unit,
) {
    val hasCustomer = customerVolunteer != null || customerGuest != null
    val headerMotion = adminMotionOn()
    val isErrorScan = scanFeedback != null
    val nfcReady = nfcAvailability == NfcInputAvailability.ExternalReader ||
        nfcAvailability == NfcInputAvailability.BuiltIn

    val infiniteTransition = rememberInfiniteTransition(label = "nfcPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "nfcScale"
    )

    val burstProgress = remember { Animatable(0f) }
    val avatarScale = remember { Animatable(1f) }
    val borderPulse = remember { Animatable(0f) }

    LaunchedEffect(scanFlashNonce) {
        if (scanFlashNonce == 0) return@LaunchedEffect
        burstProgress.snapTo(0f)
        borderPulse.snapTo(1f)
        avatarScale.snapTo(0.82f)
        coroutineScope {
            launch {
                burstProgress.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
            }
            launch {
                avatarScale.animateTo(1.1f, tween(140, easing = FastOutSlowInEasing))
                avatarScale.animateTo(
                    1f,
                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                )
            }
            launch {
                borderPulse.animateTo(0f, tween(1_000, easing = FastOutSlowInEasing))
            }
        }
    }

    val scanAccent = if (isErrorScan) Color(0xFFE53935) else Color(0xFF43A047)

    val scannerSectionColor = when {
        isErrorScan -> MaterialTheme.colorScheme.errorContainer
        hasCustomer -> MaterialTheme.colorScheme.primaryContainer
        else -> adminFieldColor()
    }

    Box(Modifier.fillMaxWidth()) {
        if (burstProgress.value in 0.01f..0.99f) {
            PosScanRippleOverlay(
                progress = burstProgress.value,
                color = scanAccent,
                modifier = Modifier.matchParentSize()
            )
        }

        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .adminEntrance(0)
                .drawBehind {
                    val pulse = borderPulse.value
                    if (pulse > 0.01f) {
                        drawRoundRect(
                            color = scanAccent.copy(alpha = pulse * 0.85f),
                            cornerRadius = CornerRadius(22.dp.toPx()),
                            style = Stroke(width = 3.dp.toPx() * pulse)
                        )
                    }
                },
        ) {
            Column(Modifier.fillMaxWidth()) {
                PosTopBar(
                    viewModel = viewModel,
                    onBack = onBack,
                    onOpenSettings = onOpenSettings,
                )

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = adminBorderColor(),
                )

                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(scannerSectionColor)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimatedContent(
                        targetState = hasCustomer,
                        transitionSpec = { fadeThrough(headerMotion) },
                        label = "posCustomerState"
                    ) { customerSelected ->
                        if (customerSelected) {
                            PosCustomerProfileContent(
                                viewModel = viewModel,
                                customerVolunteer = customerVolunteer,
                                customerGuest = customerGuest,
                                customerOrgId = customerOrgId,
                                balance = balance,
                                currencyCode = currencyCode,
                                customerBarDiscount = customerBarDiscount,
                                avatarScale = avatarScale.value,
                                nfcScanningActive = nfcScanningActive,
                                nfcPulseScale = pulseScale,
                                onClearCustomer = onClearCustomer,
                            )
                        } else {
                            PosCustomerWaitingContent(
                                readerStatus = readerStatus,
                                nfcAvailability = nfcAvailability,
                                pulseScale = if (nfcReady) pulseScale else 1f,
                                onOpenQr = onOpenQr,
                            )
                        }
                    }

                    if (scanFeedback != null) {
                        PosScanFeedbackRow(
                            message = when (scanFeedback) {
                                PosScanFeedback.Unknown -> stringResource(Res.string.pos_unknown_card)
                                is PosScanFeedback.Refused -> scanFeedback.message
                            },
                            nonce = feedbackNonce,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PosTopBar(
    viewModel: EventManagerViewModel,
    onBack: () -> Unit,
    onOpenSettings: (() -> Unit)?,
) {
    val isDesktop = LocalPlatformContext.current.isDesktop

    if (isDesktop) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
                Icon(Icons.Default.ArrowBack, contentDescription = null)
            }
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Default.PointOfSale,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    stringResource(Res.string.pos_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                KeepScreenAwakeToggle(KeepAwakeSpace.Pos)
                SyncStatusPill(viewModel = viewModel)
                if (onOpenSettings != null) {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(Res.string.settings_title))
                    }
                } else {
                    Spacer(Modifier.width(48.dp))
                }
            }
        }
        return
    }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Default.ArrowBack, contentDescription = null)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Default.PointOfSale,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                stringResource(Res.string.pos_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            KeepScreenAwakeToggle(KeepAwakeSpace.Pos)
            SyncStatusPill(viewModel = viewModel)
            if (onOpenSettings != null) {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = stringResource(Res.string.settings_title))
                }
            } else {
                Spacer(Modifier.width(48.dp))
            }
        }
    }
}

private fun categoryIcon(category: SalesCategory): ImageVector = when (category) {
    SalesCategory.MERCH -> Icons.Default.Storefront
    SalesCategory.ENTRY -> Icons.Default.ConfirmationNumber
    SalesCategory.BAR -> Icons.Default.LocalBar
    SalesCategory.VESTIAIRE -> Icons.Default.Checkroom
    SalesCategory.OTHER -> Icons.Default.Category
}

@Composable
private fun PosBarDiscountBenefitBadge(
    discountPercent: Int,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(Res.string.pos_bar_discount_badge, discountPercent)
    val hint = stringResource(Res.string.pos_bar_discount_cash_hint)
    Surface(
        shape = AdminShapes.tile,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f),
        ),
        modifier = modifier.semantics { contentDescription = "$label — $hint" },
    ) {
        Column(
            Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                "−$discountPercent%",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Text(
                stringResource(Res.string.pos_bar_discount_at_bar),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PosCustomerNameAndChip(
    viewModel: EventManagerViewModel,
    customerVolunteer: Volunteer?,
    customerGuest: Guest?,
    customerOrgId: String,
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (customerOrgId.isNotBlank() && viewModel.isFirebaseAllOrgsMode()) {
                OrgColorDot(orgId = customerOrgId, viewModel = viewModel, size = 12.dp)
            }
            Text(
                customerVolunteer?.name ?: customerGuest?.name.orEmpty(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        AssistChip(
            onClick = {},
            label = {
                Text(
                    if (customerVolunteer != null) {
                        stringResource(Res.string.volunteer_label)
                    } else {
                        stringResource(Res.string.pos_customer_guest_label)
                    },
                    style = MaterialTheme.typography.labelSmall,
                )
            },
            leadingIcon = {
                Icon(
                    if (customerVolunteer != null) Icons.Default.Star else Icons.Default.Person,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            },
        )
    }
}

@Composable
private fun PosCustomerBalanceDisplay(
    balance: Double,
    currencyCode: String,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
) {
    Column(horizontalAlignment = horizontalAlignment) {
        Text(
            stringResource(Res.string.account_amount_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
        )
        Text(
            formatMoney(balance, currencyCode),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = if (balance < 0) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.primary
            },
        )
    }
}

@Composable
private fun PosCustomerProfileActions(
    nfcScanningActive: Boolean,
    nfcPulseScale: Float,
    onClearCustomer: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (nfcScanningActive) {
            Icon(
                Icons.Default.CreditCard,
                contentDescription = stringResource(Res.string.pos_reader_scanning),
                modifier = Modifier
                    .size(22.dp)
                    .scale(nfcPulseScale),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        IconButton(onClick = onClearCustomer) {
            Icon(Icons.Default.SwapHoriz, contentDescription = stringResource(Res.string.pos_clear_customer))
        }
    }
}

/**
 * Shows the customer's profile photo when profile photos are enabled in settings and the
 * scanned person has one; otherwise the generic person circle.
 */
@Composable
private fun PosCustomerAvatar(
    viewModel: EventManagerViewModel,
    customerVolunteer: Volunteer?,
    customerGuest: Guest?,
    avatarScale: Float,
) {
    val photosEnabled = rememberProfilePhotosUploadEnabled(viewModel)
    val name = customerVolunteer?.name ?: customerGuest?.name.orEmpty()
    val photoUrl = (customerVolunteer?.profilePhotoUrl ?: customerGuest?.profilePhotoUrl).orEmpty()
        .takeIf { it.isStoredProfilePhotoRef() }.orEmpty()
    val photoPath = (customerVolunteer?.resolvedProfilePhotoPath() ?: customerGuest?.resolvedProfilePhotoPath()).orEmpty()
        .takeIf { it.isStoredProfilePhotoRef() }.orEmpty()
    if (photosEnabled && (photoUrl.isNotBlank() || photoPath.isNotBlank())) {
        ProfilePhotoAvatar(
            name = name,
            photoUrl = photoUrl,
            photoPath = photoPath,
            size = 52.dp,
            modifier = Modifier.scale(avatarScale),
        )
        return
    }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
        modifier = Modifier
            .size(52.dp)
            .scale(avatarScale),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.Person,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun PosCustomerProfileContent(
    viewModel: EventManagerViewModel,
    customerVolunteer: Volunteer?,
    customerGuest: Guest?,
    customerOrgId: String,
    balance: Double,
    currencyCode: String,
    customerBarDiscount: Int,
    avatarScale: Float,
    nfcScanningActive: Boolean,
    nfcPulseScale: Float,
    onClearCustomer: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wideProfile = maxWidth >= 520.dp

        if (wideProfile) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PosCustomerAvatar(
                    viewModel = viewModel,
                    customerVolunteer = customerVolunteer,
                    customerGuest = customerGuest,
                    avatarScale = avatarScale,
                )
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    PosCustomerNameAndChip(
                        viewModel = viewModel,
                        customerVolunteer = customerVolunteer,
                        customerGuest = customerGuest,
                        customerOrgId = customerOrgId,
                    )
                    PosCustomerBalanceDisplay(
                        balance = balance,
                        currencyCode = currencyCode,
                    )
                    if (customerBarDiscount > 0) {
                        PosBarDiscountBenefitBadge(discountPercent = customerBarDiscount)
                    }
                }
                PosCustomerProfileActions(
                    nfcScanningActive = nfcScanningActive,
                    nfcPulseScale = nfcPulseScale,
                    onClearCustomer = onClearCustomer,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        PosCustomerAvatar(
                    viewModel = viewModel,
                    customerVolunteer = customerVolunteer,
                    customerGuest = customerGuest,
                    avatarScale = avatarScale,
                )
                        PosCustomerNameAndChip(
                            viewModel = viewModel,
                            customerVolunteer = customerVolunteer,
                            customerGuest = customerGuest,
                            customerOrgId = customerOrgId,
                        )
                    }
                    PosCustomerProfileActions(
                        nfcScanningActive = nfcScanningActive,
                        nfcPulseScale = nfcPulseScale,
                        onClearCustomer = onClearCustomer,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PosCustomerBalanceDisplay(
                        balance = balance,
                        currencyCode = currencyCode,
                    )
                    if (customerBarDiscount > 0) {
                        PosBarDiscountBenefitBadge(discountPercent = customerBarDiscount)
                    }
                }
            }
        }
    }
}

@Composable
private fun PosCustomerWaitingContent(
    readerStatus: String?,
    nfcAvailability: NfcInputAvailability,
    pulseScale: Float,
    onOpenQr: () -> Unit,
) {
    val nfcReady = nfcAvailability == NfcInputAvailability.ExternalReader ||
        nfcAvailability == NfcInputAvailability.BuiltIn
    val iconTint = when (nfcAvailability) {
        NfcInputAvailability.BuiltInDisabled,
        NfcInputAvailability.Unavailable -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    val statusText = when (nfcAvailability) {
        NfcInputAvailability.ExternalReader -> stringResource(Res.string.pos_reader_waiting)
        NfcInputAvailability.BuiltIn -> stringResource(Res.string.place_nfc_card_on_phone)
        NfcInputAvailability.BuiltInDisabled -> stringResource(Res.string.nfc_disabled_enable)
        NfcInputAvailability.Unavailable -> readerStatus
            ?: stringResource(Res.string.usb_reader_not_connected)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            Icons.Default.CreditCard,
            contentDescription = null,
            modifier = Modifier
                .size(32.dp)
                .scale(pulseScale),
            tint = iconTint
        )
        Column(Modifier.weight(1f)) {
            Text(
                when (nfcAvailability) {
                    NfcInputAvailability.Unavailable -> stringResource(Res.string.pos_reader_not_connected)
                    else -> stringResource(Res.string.pos_waiting_card)
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (!readerStatus.isNullOrBlank() && nfcAvailability == NfcInputAvailability.Unavailable) {
                    readerStatus!!
                } else {
                    statusText
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (nfcReady) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
        }
        OutlinedButton(
            onClick = onOpenQr,
            shape = PosTileShape,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(Res.string.pos_use_qr))
        }
    }
}

@Composable
private fun PosScanFeedbackRow(message: String, nonce: Int) {
    val color = Color(0xFFE53935)
    val icon = Icons.Default.Warning

    val slideOffset = remember { Animatable(-12f) }
    val rowAlpha = remember { Animatable(0f) }

    LaunchedEffect(nonce) {
        slideOffset.snapTo(-12f)
        rowAlpha.snapTo(0f)
        coroutineScope {
            launch {
                slideOffset.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
            }
            launch {
                rowAlpha.animateTo(1f, tween(220))
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .offset(y = slideOffset.value.dp)
            .alpha(rowAlpha.value),
        shape = PosTileShape,
        color = color.copy(alpha = 0.12f)
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = color, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PosScanRippleOverlay(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxRadius = size.maxDimension * 0.72f
        listOf(0f, 0.18f).forEach { delay ->
            val normalized = ((progress - delay) / (1f - delay)).coerceIn(0f, 1f)
            if (normalized > 0f) {
                drawCircle(
                    color = color.copy(alpha = (1f - normalized) * 0.28f),
                    radius = maxRadius * normalized,
                    center = center,
                    style = Stroke(width = 2.5.dp.toPx() * (1f - normalized * 0.5f))
                )
            }
        }
    }
}

@Composable
private fun posCategoryLabel(category: SalesCategory?): String = when (category) {
    null -> stringResource(Res.string.pos_category_all)
    SalesCategory.MERCH -> stringResource(Res.string.sales_category_merch)
    SalesCategory.ENTRY -> stringResource(Res.string.sales_category_entry)
    SalesCategory.BAR -> stringResource(Res.string.sales_category_bar)
    SalesCategory.VESTIAIRE -> stringResource(Res.string.sales_category_vestiaire)
    SalesCategory.OTHER -> stringResource(Res.string.sales_category_other)
}

@Composable
internal fun PosCategoryFilterRail(
    selectedCategory: SalesCategory?,
    venues: List<VenueEntity>,
    selectedVenue: String,
    onVenueSelected: (String) -> Unit,
    isDesktop: Boolean,
    onSelect: (SalesCategory?) -> Unit,
    viewModel: EventManagerViewModel? = null,
    announcementsSendEnabled: Boolean = false,
    onOpenAnnouncement: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val options = listOf(
        null to Icons.Default.Apps,
    ) + SalesCategory.entries.map { it to categoryIcon(it) }

    GlassCard(
        modifier = modifier.width(52.dp).fillMaxHeight().adminEntrance(1),
        shape = AdminShapes.row,
    ) {
        Column(
            Modifier
                .fillMaxHeight()
                .padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                options.forEach { (category, icon) ->
                    PosCategoryFilterItem(
                        category = category,
                        icon = icon,
                        selected = selectedCategory == category,
                        isDesktop = isDesktop,
                        onSelect = { onSelect(category) },
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            HorizontalDivider(
                modifier = Modifier
                    .width(28.dp)
                    .padding(vertical = 4.dp),
                color = adminBorderColor(),
            )
            if (viewModel != null) {
                FirebaseOrgSwitcher(
                    viewModel = viewModel,
                    placement = FirebaseOrgSwitcherPlacement.PosVenueStyle,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                HorizontalDivider(
                    modifier = Modifier
                        .width(28.dp)
                        .padding(vertical = 4.dp),
                    color = adminBorderColor(),
                )
            }
            PosVenueFilterItem(
                venues = venues,
                selectedVenue = selectedVenue,
                onVenueSelected = onVenueSelected,
            )
            if (announcementsSendEnabled && onOpenAnnouncement != null) {
                HorizontalDivider(
                    modifier = Modifier
                        .width(28.dp)
                        .padding(vertical = 4.dp),
                    color = adminBorderColor(),
                )
                PosAnnouncementButton(onClick = onOpenAnnouncement)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PosVenueFilterItem(
    venues: List<VenueEntity>,
    selectedVenue: String,
    onVenueSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeVenues = remember(venues) { venues.filter { it.isActive } }
    var menuExpanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val venueLabel = if (selectedVenue == PosVenueScope.GLOBAL) {
        stringResource(Res.string.pos_venue_global)
    } else {
        selectedVenue
    }
    val isSpecificVenue = selectedVenue != PosVenueScope.GLOBAL
    val labelColor = if (isSpecificVenue) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val openMenu = {
        menuExpanded = true
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .hoverable(interactionSource),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val buttonColor = when {
            menuExpanded -> MaterialTheme.colorScheme.secondaryContainer
            isSpecificVenue -> MaterialTheme.colorScheme.tertiaryContainer
            isHovered -> MaterialTheme.colorScheme.secondaryContainer
            else -> adminFieldColor()
        }
        val iconTint = when {
            menuExpanded -> MaterialTheme.colorScheme.onSecondaryContainer
            isSpecificVenue -> MaterialTheme.colorScheme.onTertiaryContainer
            isHovered -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        val venueLabelStyle = MaterialTheme.typography.labelSmall.copy(
            fontSize = MaterialTheme.typography.labelSmall.fontSize * 1.15f,
            lineHeight = MaterialTheme.typography.labelSmall.fontSize * 1.15f,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = openMenu,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            posVerticalVenueLabel(venueLabel).forEach { char ->
                if (char == '\u00AD') {
                    Spacer(Modifier.height(3.dp))
                } else {
                    Text(
                        text = char.toString(),
                        style = venueLabelStyle,
                        fontWeight = if (isSpecificVenue) FontWeight.SemiBold else FontWeight.Medium,
                        color = labelColor,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Surface(
                onClick = openMenu,
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                color = buttonColor,
                interactionSource = interactionSource,
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Place,
                        contentDescription = stringResource(Res.string.pos_venue_selector_label),
                        tint = iconTint,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.pos_venue_global)) },
                    leadingIcon = if (selectedVenue == PosVenueScope.GLOBAL) {
                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else null,
                    onClick = {
                        onVenueSelected(PosVenueScope.GLOBAL)
                        menuExpanded = false
                    },
                )
                activeVenues.forEach { venue ->
                    val selected = venue.name.equals(selectedVenue, ignoreCase = true)
                    DropdownMenuItem(
                        text = { Text(venue.name, maxLines = 2) },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else null,
                        onClick = {
                            onVenueSelected(venue.name)
                            menuExpanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PosAnnouncementButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val buttonColor = if (isHovered) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        adminFieldColor()
    }
    val iconTint = if (isHovered) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier.size(40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier.size(40.dp),
            shape = CircleShape,
            color = buttonColor,
            interactionSource = interactionSource,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Campaign,
                    contentDescription = stringResource(Res.string.announcement_button_label),
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/** One character per line; word breaks become small gaps. Truncates long venue names. */
private fun posVerticalVenueLabel(raw: String, maxChars: Int = 16): List<Char> {
    val normalized = raw.trim().ifEmpty { PosVenueScope.GLOBAL }
    val truncated = if (normalized.length > maxChars) {
        normalized.take(maxChars - 1) + "…"
    } else {
        normalized
    }
    return buildList {
        truncated.forEach { char ->
            if (char == ' ') {
                add('\u00AD') // spacer marker between words
            } else {
                add(char)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PosCategoryFilterItem(
    category: SalesCategory?,
    icon: ImageVector,
    selected: Boolean,
    isDesktop: Boolean,
    onSelect: () -> Unit,
) {
    val label = posCategoryLabel(category)
    var showTouchLabel by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val showHoverLabel = isDesktop && isHovered
    val showLabelPopup = showHoverLabel || showTouchLabel
    val density = LocalDensity.current
    val popupOffsetX = with(density) { 44.dp.roundToPx() }

    LaunchedEffect(showTouchLabel) {
        if (!showTouchLabel) return@LaunchedEffect
        delay(1_400)
        showTouchLabel = false
    }

    fun revealLabel() {
        showTouchLabel = true
    }

    Box(
        modifier = Modifier.size(40.dp),
        contentAlignment = Alignment.Center,
    ) {
        val buttonColor by animateColorAsState(
            when {
                selected -> MaterialTheme.colorScheme.primary
                showHoverLabel -> adminFieldColor()
                else -> Color.Transparent
            },
            adminTween(200),
            label = "posCategoryBg",
        )
        val iconTint by animateColorAsState(
            when {
                selected -> MaterialTheme.colorScheme.onPrimary
                else -> MaterialTheme.colorScheme.onSurface
            },
            adminTween(200),
            label = "posCategoryFg",
        )
        val pressInteraction = remember { MutableInteractionSource() }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = buttonColor,
            modifier = Modifier
                .fillMaxSize()
                .adminPress(if (isDesktop) interactionSource else pressInteraction, hoverScale = AdminHoverScale)
                .then(
                    if (isDesktop) {
                        Modifier
                            .hoverable(interactionSource)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = {
                                    onSelect()
                                    revealLabel()
                                },
                            )
                    } else {
                        Modifier.combinedClickable(
                            interactionSource = pressInteraction,
                            indication = null,
                            onClick = {
                                onSelect()
                                revealLabel()
                            },
                            onLongClick = { revealLabel() },
                        )
                    }
                ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    contentDescription = label,
                    modifier = Modifier.size(22.dp),
                    tint = iconTint,
                )
            }
        }

        if (showLabelPopup) {
            Popup(
                alignment = Alignment.CenterStart,
                offset = IntOffset(popupOffsetX, 0),
                properties = PopupProperties(focusable = false),
            ) {
                AnimatedVisibility(
                    visible = showLabelPopup,
                    enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.9f, animationSpec = tween(180)),
                    exit = fadeOut(tween(200)) + scaleOut(targetScale = 0.92f, animationSpec = tween(180)),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.inverseSurface,
                        shadowElevation = 4.dp,
                    ) {
                        Text(
                            label,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Product grid, with the sub-category filter bar stacked above it when the active general
 * category has any. Sits to the right of the vertical category rail so both filter levels
 * read as one control surface.
 */
@Composable
internal fun PosItemsPane(
    items: List<SalesSheetItem>,
    subcategories: List<PosSubcategory>,
    selectedSubcategory: String?,
    onSelectSubcategory: (String?) -> Unit,
    currencyCode: String,
    quantities: Map<Long, Int>,
    entranceKey: Any?,
    onItemClick: (SalesSheetItem) -> Unit,
    onManualClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (subcategories.isNotEmpty()) {
            PosSubcategoryFilterBar(
                subcategories = subcategories,
                selected = selectedSubcategory,
                onSelect = onSelectSubcategory,
            )
        }
        PosItemsGrid(
            items = items,
            currencyCode = currencyCode,
            quantities = quantities,
            entranceKey = entranceKey,
            onItemClick = onItemClick,
            onManualClick = onManualClick,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PosSubcategoryFilterBar(
    subcategories: List<PosSubcategory>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = PosGridContentPadding),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AdminFilterPill(
            label = stringResource(Res.string.pos_subcategory_all),
            selected = selected == null,
            onClick = { onSelect(null) },
            height = 36.dp,
        )
        subcategories.forEach { subcategory ->
            AdminFilterPill(
                label = subcategory.name,
                selected = selected.equals(subcategory.name, ignoreCase = true),
                onClick = { onSelect(subcategory.name) },
                height = 36.dp,
            )
        }
    }
}

@Composable
private fun PosItemsGrid(
    items: List<SalesSheetItem>,
    currencyCode: String,
    quantities: Map<Long, Int>,
    entranceKey: Any?,
    onItemClick: (SalesSheetItem) -> Unit,
    onManualClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val width = if (maxWidth.value.isFinite()) maxWidth else 400.dp
        val height = if (maxHeight.value.isFinite()) maxHeight else 600.dp
        val cellCount = items.size + 1
        val spec = remember(width, height, cellCount) {
            resolvePosItemGridSpec(width, height, cellCount)
        }
        // Tiles cascade in when the page opens or the filter changes; tiles that only scroll
        // into view later appear at once.
        val entrance = rememberAdminEntrance(entranceKey)
        LazyVerticalGrid(
            columns = GridCells.Fixed(spec.columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(PosGridContentPadding),
            horizontalArrangement = Arrangement.spacedBy(PosGridGap),
            verticalArrangement = Arrangement.spacedBy(PosGridGap),
            userScrollEnabled = spec.scrollEnabled,
        ) {
            itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                PosItemTile(
                    item = item,
                    currencyCode = currencyCode,
                    tileHeight = spec.tileHeight,
                    large = spec.largeTiles,
                    quantity = quantities[item.id] ?: 0,
                    modifier = Modifier.adminEntrance(index, entranceKey, entrance),
                    onClick = { onItemClick(item) },
                )
            }
            item(key = "manual") {
                PosManualTile(
                    tileHeight = spec.tileHeight,
                    large = spec.largeTiles,
                    modifier = Modifier.adminEntrance(items.size, entranceKey, entrance),
                    onClick = onManualClick,
                )
            }
        }
    }
}

/** Shape of product tiles and cart rows: the admin row shape. */
private val PosItemShape = AdminShapes.row

/** Tiles lift a little under the pointer on desktop, like admin rows. */
private const val PosTileHoverScale = 1.02f

@Composable
private fun PosItemTile(
    item: SalesSheetItem,
    currencyCode: String,
    tileHeight: Dp,
    large: Boolean,
    quantity: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val inCart = quantity > 0
    val borderColor by animateColorAsState(
        if (inCart) scheme.primary else adminBorderColor(),
        adminTween(200),
        label = "posTileBorder",
    )
    val borderWidth by animateDpAsState(if (inCart) 2.dp else 1.dp, adminTween(200), label = "posTileBorderWidth")
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(tileHeight)
            .adminPress(interaction, hoverScale = PosTileHoverScale),
        shape = PosItemShape,
        color = adminCardColor(),
        contentColor = scheme.onSurface,
        border = BorderStroke(borderWidth, borderColor),
        shadowElevation = adminLift(),
        interactionSource = interaction,
    ) {
        Box(Modifier.fillMaxSize()) {
            if (large) {
                Column(
                    Modifier.fillMaxSize().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    PosEmojiCircle(item.emoji, 64.dp, MaterialTheme.typography.headlineLarge)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        item.name,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            } else {
                Column(
                    Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, top = 30.dp, bottom = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        PosEmojiCircle(item.emoji, 40.dp, MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        item.name,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
            PosItemPriceBadge(
                price = item.price,
                currencyCode = currencyCode,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
            )
            PosQuantityBadge(
                quantity = quantity,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
            )
        }
    }
}

@Composable
private fun PosEmojiCircle(emoji: String, size: Dp, style: androidx.compose.ui.text.TextStyle) {
    // NoctuList pack drawings carry their own shape and shadow: shown larger, without the circle.
    if (noctuDrinkOf(emoji) != null) {
        ItemEmoji(emoji, size * 1.3f, style)
        return
    }
    Surface(shape = CircleShape, color = adminFieldColor(), modifier = Modifier.size(size)) {
        Box(contentAlignment = Alignment.Center) {
            ItemEmoji(emoji, size, style)
        }
    }
}

/** How many of this product are in the cart: appears with a pop and bounces on each change. */
@Composable
private fun PosQuantityBadge(quantity: Int, modifier: Modifier = Modifier) {
    val motion = adminMotionOn()
    // Keeps the last count while the badge shrinks away, so it does not flash "0".
    var shown by remember { mutableIntStateOf(quantity) }
    if (quantity > 0) shown = quantity
    AnimatedVisibility(
        visible = quantity > 0,
        modifier = modifier,
        enter = if (motion) scaleIn(spring(dampingRatio = 0.5f, stiffness = 600f), initialScale = 0.4f) + fadeIn(tween(120)) else EnterTransition.None,
        exit = if (motion) scaleOut(tween(160, easing = AdminEasing), targetScale = 0.6f) + fadeOut(tween(140)) else ExitTransition.None,
    ) {
        Surface(
            shape = AdminShapes.pill,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.popOn(shown),
        ) {
            Box(Modifier.defaultMinSize(minWidth = 26.dp, minHeight = 26.dp).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
                Text("$shown", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PosItemPriceBadge(
    price: Double,
    currencyCode: String,
    modifier: Modifier = Modifier,
) {
    // Deposit returns pay out instead of charging, so they get their own colour.
    val isRefund = price < 0.0
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = if (isRefund) scheme.tertiaryContainer else scheme.primaryContainer,
        contentColor = if (isRefund) scheme.onTertiaryContainer else scheme.onPrimaryContainer,
    ) {
        Text(
            formatMoney(price, currencyCode),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun PosManualTile(
    tileHeight: Dp,
    large: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(tileHeight)
            .adminPress(interaction, hoverScale = PosTileHoverScale),
        shape = PosItemShape,
        color = scheme.tertiaryContainer.copy(alpha = 0.55f).compositeOver(adminCardColor()),
        contentColor = scheme.onTertiaryContainer,
        border = BorderStroke(1.dp, scheme.tertiary.copy(alpha = 0.4f)),
        shadowElevation = adminLift(),
        interactionSource = interaction,
    ) {
        Column(
            Modifier.padding(if (large) 16.dp else 12.dp).fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = scheme.tertiary.copy(alpha = 0.15f),
                modifier = Modifier.size(if (large) 56.dp else 40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Dialpad,
                        contentDescription = null,
                        modifier = Modifier.size(if (large) 28.dp else 22.dp),
                        tint = scheme.tertiary,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(Res.string.pos_manual_amount),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold,
                style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun PosValidateButtonContent(
    isProcessing: Boolean,
    cashConfirm: Boolean = false,
) {
    if (isProcessing) {
        CircularProgressIndicator(
            modifier = Modifier.size(if (cashConfirm) 20.dp else 22.dp),
            color = MaterialTheme.colorScheme.onPrimary,
            strokeWidth = 2.dp,
        )
        Spacer(Modifier.width(if (cashConfirm) 8.dp else 8.dp))
        Text(
            stringResource(Res.string.pos_sale_processing),
            style = if (cashConfirm) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
        )
    } else if (cashConfirm) {
        Text(stringResource(Res.string.pos_cash_payment_confirm))
    } else {
        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(Res.string.pos_validate_sale), style = MaterialTheme.typography.titleMedium)
    }
}

/** A money amount that rolls up or down when it changes, like the admin counters. */
@Composable
private fun PosRollingMoney(
    amount: Double,
    currencyCode: String,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleMedium,
    fontWeight: FontWeight = FontWeight.Bold,
    color: Color = Color.Unspecified,
) {
    val motion = adminMotionOn()
    AnimatedContent(
        targetState = amount,
        modifier = modifier,
        transitionSpec = {
            if (!motion) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val up = targetState > initialState
                (slideInVertically(tween(220, easing = AdminEasing)) { if (up) it else -it } + fadeIn(tween(220))) togetherWith
                    (slideOutVertically(tween(180)) { if (up) -it else it } + fadeOut(tween(160)))
            }
        },
        label = "posRollingMoney",
    ) { shown ->
        Text(formatMoney(shown, currencyCode), style = style, fontWeight = fontWeight, color = color, maxLines = 1)
    }
}

/** Round − / + button of a cart line. */
@Composable
private fun PosStepButton(
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    size: Dp = 34.dp,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(size)
            .adminPress(interaction, hoverScale = AdminHoverScale)
            .semantics { this.contentDescription = contentDescription },
        shape = CircleShape,
        color = adminCardColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, adminBorderColor()),
        interactionSource = interaction,
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

/**
 * One cart line: emoji, name and unit price, then − quantity +, then the line total. The −
 * turns into a bin on the last unit.
 */
@Composable
private fun PosCartLineRow(
    entry: PosCartEntry,
    currencyCode: String,
    enabled: Boolean,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val line = entry.line
    val motion = adminMotionOn()
    val lastUnit = line.quantity <= 1
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AdminShapes.tile,
        color = adminFieldColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            Modifier.padding(start = 8.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
                ItemEmoji(line.emoji, 34.dp, MaterialTheme.typography.titleMedium)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    line.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(Res.string.pos_unit_price, formatMoney(line.unitPrice, currencyCode)),
                    style = MaterialTheme.typography.labelSmall,
                    color = adminMutedColor(),
                    maxLines = 1,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                PosStepButton(
                    contentDescription = stringResource(if (lastUnit) Res.string.pos_cart_remove_line else Res.string.pos_cart_remove_one),
                    enabled = enabled,
                    onClick = onDecrement,
                ) {
                    AnimatedContent(
                        targetState = lastUnit,
                        transitionSpec = {
                            if (!motion) EnterTransition.None togetherWith ExitTransition.None
                            else (fadeIn(tween(160)) + scaleIn(tween(200, easing = AdminEasing), initialScale = 0.6f)) togetherWith fadeOut(tween(100))
                        },
                        label = "posStepMinus",
                    ) { bin ->
                        Icon(
                            if (bin) Icons.Default.Delete else Icons.Default.Remove,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                Box(Modifier.widthIn(min = 26.dp), contentAlignment = Alignment.Center) {
                    RollingNumber(line.quantity, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                PosStepButton(
                    contentDescription = stringResource(Res.string.pos_cart_add_one),
                    enabled = enabled,
                    onClick = onIncrement,
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                }
            }
            PosRollingMoney(
                amount = line.unitPrice * line.quantity,
                currencyCode = currencyCode,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.widthIn(min = 56.dp),
            )
        }
    }
}

/** "Valider la vente" of the cart panel and the phone cart bar. */
@Composable
private fun PosValidateButton(
    enabled: Boolean,
    isProcessing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 56.dp,
    showEnterHint: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = { if (!isProcessing) onClick() },
        enabled = enabled,
        modifier = modifier.height(height).adminPress(interaction),
        shape = RoundedCornerShape(18.dp),
        interactionSource = interaction,
        contentPadding = PaddingValues(horizontal = 14.dp),
    ) {
        PosValidateButtonContent(isProcessing = isProcessing)
        if (showEnterHint && !isProcessing) {
            Spacer(Modifier.width(10.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, LocalContentColor.current.copy(alpha = 0.45f)),
                contentColor = LocalContentColor.current.copy(alpha = 0.75f),
            ) {
                Text(
                    stringResource(Res.string.pos_sale_next_shortcut),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
        }
    }
}

@Composable
internal fun PosCartPanel(
    cart: List<PosCartEntry>,
    currencyCode: String,
    total: Double,
    barDiscount: Int,
    cartShowsBarDiscount: Boolean,
    hasCustomer: Boolean,
    onIncrement: (PosCartEntry) -> Unit,
    onDecrement: (PosCartEntry) -> Unit,
    onClear: () -> Unit,
    onValidate: () -> Unit,
    enabled: Boolean,
    isProcessing: Boolean,
    showEnterHint: Boolean,
    modifier: Modifier = Modifier
) {
    val itemCount = cart.sumOf { it.line.quantity }
    GlassCard(modifier.adminEntrance(2)) {
        Column(Modifier.padding(14.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.ShoppingCart, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text(stringResource(Res.string.pos_cart_title), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    PosCountPill(visible = cart.isNotEmpty(), count = itemCount)
                }
                TextButton(onClick = onClear, enabled = cart.isNotEmpty() && !isProcessing) {
                    Text(stringResource(Res.string.pos_clear_cart))
                }
            }
            if (cart.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            Icons.Default.ShoppingCartCheckout,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = adminMutedColor().copy(alpha = 0.5f)
                        )
                        Text(
                            if (hasCustomer) stringResource(Res.string.pos_cart_empty)
                            else stringResource(Res.string.pos_select_customer_first),
                            style = MaterialTheme.typography.bodyMedium,
                            color = adminMutedColor(),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(cart, key = { it.key }) { entry ->
                        PosCartLineRow(
                            entry = entry,
                            currencyCode = currencyCode,
                            enabled = !isProcessing,
                            onIncrement = { onIncrement(entry) },
                            onDecrement = { onDecrement(entry) },
                            modifier = posAnimateItemModifier(),
                        )
                    }
                }
            }
            HorizontalDivider(color = adminBorderColor())
            if (cartShowsBarDiscount && cart.isNotEmpty()) {
                Text(
                    stringResource(Res.string.bar_discount, barDiscount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.pos_total, ""), style = MaterialTheme.typography.titleMedium)
                PosRollingMoney(
                    amount = total,
                    currencyCode = currencyCode,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            PosValidateButton(
                enabled = enabled,
                isProcessing = isProcessing,
                onClick = onValidate,
                modifier = Modifier.fillMaxWidth(),
                showEnterHint = showEnterHint,
            )
        }
    }
}

/** Small "n articles" pill next to the cart title; the number rolls when it changes. */
@Composable
private fun PosCountPill(visible: Boolean, count: Int) {
    val motion = adminMotionOn()
    AnimatedVisibility(visible = visible, enter = pillEnter(motion), exit = pillExit(motion)) {
        Surface(shape = AdminShapes.pill, color = adminFieldColor(), contentColor = adminMutedColor()) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.pos_items_count, count),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Lines slide into place when one is added or removed, when animations are on. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun androidx.compose.foundation.lazy.LazyItemScope.posAnimateItemModifier(): Modifier =
    if (adminMotionOn()) Modifier.animateItem() else Modifier

/**
 * Phone cart: total and a one-line summary, Vider and Valider. Tapping the summary unfolds the
 * lines with − / +; a line can also be swiped away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PosCartBar(
    cart: List<PosCartEntry>,
    currencyCode: String,
    total: Double,
    hasCustomer: Boolean,
    onIncrement: (PosCartEntry) -> Unit,
    onDecrement: (PosCartEntry) -> Unit,
    onRemove: (PosCartEntry) -> Unit,
    onClear: () -> Unit,
    onValidate: () -> Unit,
    enabled: Boolean,
    isProcessing: Boolean,
    startExpanded: Boolean = false,
) {
    val motion = adminMotionOn()
    var expanded by remember { mutableStateOf(startExpanded) }
    LaunchedEffect(cart.isEmpty()) { if (cart.isEmpty()) expanded = false }
    val itemCount = cart.sumOf { it.line.quantity }
    val summary = cart.joinToString(", ") { "${it.line.quantity} ${it.line.name}" }
    GlassCard(Modifier.fillMaxWidth().adminEntrance(2)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val headerInteraction = remember { MutableInteractionSource() }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(AdminShapes.tile)
                    .clickable(
                        enabled = cart.isNotEmpty(),
                        interactionSource = headerInteraction,
                        indication = LocalIndication.current,
                    ) { expanded = !expanded }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.ShoppingCart, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(Res.string.pos_total, ""),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        PosRollingMoney(amount = total, currencyCode = currencyCode)
                    }
                    Text(
                        if (cart.isEmpty()) {
                            if (hasCustomer) stringResource(Res.string.pos_cart_empty)
                            else stringResource(Res.string.pos_select_customer_first)
                        } else summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = adminMutedColor(),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
                PosCountPill(visible = cart.isNotEmpty(), count = itemCount)
                if (cart.isNotEmpty()) {
                    val rotation = adminChevronRotation(expanded)
                    Icon(
                        Icons.Default.ExpandLess,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = rotation },
                    )
                }
            }
            AnimatedVisibility(visible = expanded && cart.isNotEmpty(), enter = barEnter(motion), exit = barExit(motion)) {
                Column(
                    Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    cart.forEach { entry ->
                        key(entry.key) {
                            PosSwipeToRemove(enabled = !isProcessing, onRemove = { onRemove(entry) }) {
                                PosCartLineRow(
                                    entry = entry,
                                    currencyCode = currencyCode,
                                    enabled = !isProcessing,
                                    onIncrement = { onIncrement(entry) },
                                    onDecrement = { onDecrement(entry) },
                                )
                            }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onClear,
                    modifier = Modifier.weight(1f).height(50.dp),
                    enabled = cart.isNotEmpty() && !isProcessing,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, adminBorderColor()),
                ) {
                    Text(stringResource(Res.string.pos_clear_cart), maxLines = 1)
                }
                PosValidateButton(
                    enabled = enabled,
                    isProcessing = isProcessing,
                    onClick = onValidate,
                    modifier = Modifier.weight(2f),
                    height = 50.dp,
                )
            }
        }
    }
}

/** A line that can be swiped to the left to take it out of the cart. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PosSwipeToRemove(
    enabled: Boolean,
    onRemove: () -> Unit,
    content: @Composable () -> Unit,
) {
    val latestRemove by rememberUpdatedState(onRemove)
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                latestRemove()
                true
            } else false
        },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = enabled,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(AdminShapes.tile)
                    .background(MaterialTheme.colorScheme.error)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onError, modifier = Modifier.size(18.dp))
                    Text(
                        stringResource(Res.string.pos_cart_remove_line),
                        color = MaterialTheme.colorScheme.onError,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
    ) {
        content()
    }
}

