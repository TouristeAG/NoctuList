package com.eventmanager.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.eventmanager.app.data.models.PosSubcategory
import com.eventmanager.app.data.models.SalesCategory
import com.eventmanager.app.data.models.SalesSheetItem
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.utils.PosCartLine
import com.eventmanager.app.data.utils.PosSaleResult
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.components.AppBackgroundAnimation
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.LocalAdminSheetOverride
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue

/** Paints the till's grid, cart and windows. Set POS_RENDER_DIR to keep the pictures. */
@OptIn(ExperimentalComposeUiApi::class)
class PosRenderTest {
    private val items = listOf(
        SalesSheetItem(id = 1, name = "Blonde 25cl", price = 5.0, emoji = "nl:blonde25"),
        SalesSheetItem(id = 2, name = "Pression 50cl", price = 8.0, emoji = "nl:blonde50"),
        SalesSheetItem(id = 3, name = "Mate", price = 4.5, emoji = "nl:mate"),
        SalesSheetItem(id = 11, name = "Spritz", price = 10.0, emoji = "nl:spritz"),
        SalesSheetItem(id = 4, name = "Coca", price = 3.5, emoji = "🥤"),
        SalesSheetItem(id = 5, name = "Eau", price = 2.0, emoji = "💧"),
        SalesSheetItem(id = 6, name = "Gin tonic", price = 10.0, emoji = "🍸"),
        SalesSheetItem(id = 7, name = "Shot", price = 4.0, emoji = "🥃"),
        SalesSheetItem(id = 8, name = "Gobelet", price = 2.0, emoji = "🥤", isDeposit = true),
        SalesSheetItem(id = -8, name = "RETOUR Gobelet", price = -2.0, emoji = "🥤"),
        SalesSheetItem(id = 9, name = "Chips", price = 3.0, emoji = "🥔"),
        SalesSheetItem(id = 10, name = "Café", price = 2.5, emoji = "☕"),
    )
    private val subcategories = listOf("Bières", "Softs", "Alcools", "Consignes").map { PosSubcategory(SalesCategory.BAR, it) }
    private val cart = listOf(
        PosCartEntry(PosCartLine(1, "Blonde 25cl", 4.0, 2, "nl:blonde25"), "a"),
        PosCartEntry(PosCartLine(3, "Mate", 4.5, 1, "nl:mate"), "b"),
        PosCartEntry(PosCartLine(8, "Gobelet", 2.0, 2, "🥤"), "c"),
    )
    private val quantities = mapOf(1L to 2, 3L to 1, 8L to 2)

    private fun paint(
        name: String,
        width: Int,
        height: Int,
        dark: Boolean = true,
        sheet: Boolean? = null,
        tenths: Int = 30,
        content: @Composable () -> Unit,
    ) {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        val context = PlatformContext(Files.createTempDirectory("pos-render").toFile())
        val settings = SettingsManager(context)
        try {
            val image = ImageComposeScene(width, height, Density(1f)) {
                CompositionLocalProvider(LocalPlatformContext provides context, LocalAdminMotion provides true, LocalAdminSheetOverride provides sheet) {
                    EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                            AppBackgroundAnimation(style = settings.getPosBackgroundAnimationStyle(), opacity = settings.getPosBackgroundAnimationOpacity(), settingsManager = settings, isDesktop = true)
                            content()
                        }
                    }
                }
            }.use { scene ->
                (0..tenths).forEach { scene.render(it * 100_000_000L) }
                scene.render(tenths * 100_000_000L + 50_000_000L)
            }
            val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
            System.getenv("POS_RENDER_DIR")?.let { File(it, "$name.png").writeBytes(bytes) }
            assertTrue(bytes.size > 10_000, "$name looks empty")
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Composable
    private fun Till(compact: Boolean, cartOpen: Boolean = false, items: List<SalesSheetItem> = this.items) {
        val padding = if (compact) 10.dp else 16.dp
        Column(Modifier.fillMaxSize().padding(padding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PosCategoryFilterRail(
                    selectedCategory = SalesCategory.BAR,
                    venues = emptyList(),
                    selectedVenue = "",
                    onVenueSelected = {},
                    isDesktop = !compact,
                    onSelect = {},
                )
                PosItemsPane(
                    items = items,
                    subcategories = subcategories,
                    selectedSubcategory = null,
                    onSelectSubcategory = {},
                    currencyCode = "CHF",
                    quantities = quantities,
                    entranceKey = Unit,
                    onItemClick = {},
                    onManualClick = {},
                    modifier = Modifier.weight(2f),
                )
                if (!compact) {
                    PosCartPanel(
                        cart = cart, currencyCode = "CHF", total = 16.5, barDiscount = 0, cartShowsBarDiscount = false,
                        hasCustomer = true, onIncrement = {}, onDecrement = {}, onClear = {}, onValidate = {},
                        enabled = true, isProcessing = false, showEnterHint = true, modifier = Modifier.weight(1f),
                    )
                }
            }
            if (compact) {
                PosCartBar(
                    cart, "CHF", 16.5, true, onIncrement = {}, onDecrement = {}, onRemove = {}, onClear = {}, onValidate = {},
                    enabled = true, isProcessing = false, startExpanded = cartOpen,
                )
            }
        }
    }

    @Test
    fun till() {
        paint("tablet", 1194, 700) { Till(compact = false) }
        paint("tablet-light", 1194, 700, dark = false) { Till(compact = false) }
        paint("tablet-entering", 1194, 700, tenths = 2) { Till(compact = false) }
        paint("phone", 390, 700) { Till(compact = true) }
        paint("phone-cart-open", 390, 700) { Till(compact = true, cartOpen = true) }
    }

    /** Every drawing of the NoctuList pack on the till, with real names, plus a few plain emojis. */
    private val packItems = com.eventmanager.app.ui.components.noctuDrinkPack.mapIndexed { i, drink ->
        val name = drink.searchText.split(' ').filter { it.isNotEmpty() }.take(2).joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
        SalesSheetItem(id = 100L + i, name = name, price = 3.0 + (i % 8), emoji = drink.token)
    }
    private val mixed = packItems.take(9) + listOf(
        SalesSheetItem(id = 90, name = "Maté", price = 5.0, emoji = "🧉"),
        SalesSheetItem(id = 91, name = "Gin tonic", price = 12.0, emoji = "🍸"),
        SalesSheetItem(id = 92, name = "Chips paprika", price = 3.0, emoji = "🥔"),
    )

    @Test
    fun noctuListPackFitsOnTheTill() {
        paint("pack-tablet-12", 1194, 700) { Till(compact = false, items = mixed) }
        paint("pack-desktop-12", 1600, 950) { Till(compact = false, items = mixed) }
        paint("pack-tablet-all", 1194, 834) { Till(compact = false, items = packItems) }
        paint("pack-desktop-all", 1600, 950, dark = false) { Till(compact = false, items = packItems) }
        paint("pack-phone", 390, 760) { Till(compact = true, items = mixed) }
    }

    @Test
    fun emojiPickerShowsTheNoctuListPackFirst() {
        paint("emoji-picker", 560, 660) {
            Box(Modifier.padding(16.dp)) { com.eventmanager.app.ui.components.EmojiPickerContent(onEmojiPicked = {}) }
        }
    }

    @Test
    fun windows() {
        paint("cash", 1194, 834, sheet = false) {
            Till(compact = false)
            PosCashPaymentDialog(
                total = 32.5, creditPaid = 24.0, cashDue = 7.65, cashDueBeforeDiscount = 8.5, barDiscountPercent = 10,
                currencyCode = "CHF", isProcessing = false, onConfirm = {}, onCancel = {},
            )
        }
        paint("cash-phone", 390, 844, sheet = true) {
            Till(compact = true)
            PosCashPaymentDialog(
                total = 32.5, creditPaid = 24.0, cashDue = 7.65, cashDueBeforeDiscount = 8.5, barDiscountPercent = 10,
                currencyCode = "CHF", isProcessing = false, onConfirm = {}, onCancel = {},
            )
        }
        val done = PosSaleResult(success = true, totalAmount = 16.5, creditPaid = 16.5, cashOrCardDue = 0.0, remainingBalance = 7.5, message = "")
        val negative = done.copy(remainingBalance = -3.5, wentNegativeViaBuffer = true)
        val withCash = done.copy(totalAmount = 32.5, creditPaid = 24.0, cashOrCardDue = 7.65, remainingBalance = 0.0)
        paint("result-tablet", 1194, 834, tenths = 12) {
            Till(compact = false)
            PosResultOverlay(PosResultState.Success(withCash), "Lou Bernasconi", 7, "CHF", isDesktop = true, fullScreen = false, focusRequester = remember { FocusRequester() }, onDismiss = {})
        }
        paint("result-phone", 390, 844, tenths = 12) {
            PosResultOverlay(PosResultState.Success(done), "Martin Pecheur", 5, "CHF", isDesktop = false, fullScreen = true, focusRequester = remember { FocusRequester() }, onDismiss = {})
        }
        paint("result-negative", 390, 844, tenths = 12) {
            PosResultOverlay(PosResultState.Success(negative), "Martin Pecheur", 5, "CHF", isDesktop = false, fullScreen = true, focusRequester = remember { FocusRequester() }, onDismiss = {})
        }
        paint("result-refused", 390, 844, tenths = 12) {
            PosResultOverlay(PosResultState.Failure("Retour refusé : aucun gobelet acheté dans les dernières 24 h."), "Martin Pecheur", 1, "CHF", isDesktop = false, fullScreen = true, focusRequester = remember { FocusRequester() }, onDismiss = {})
        }
        paint("manual-tablet", 1194, 834, tenths = 12) {
            Till(compact = false)
            PosManualAmountPanel(isCompact = false, currencyCode = "CHF", defaultLabel = "Manuel", onDismiss = {}, onAdd = { _, _ -> })
        }
        paint("profile-switch", 1194, 834, sheet = false) {
            Till(compact = false)
            PosProfileSwitchDialog("Léa Rossi", "Martin Pecheur", {}, {}, {})
        }
    }
}
