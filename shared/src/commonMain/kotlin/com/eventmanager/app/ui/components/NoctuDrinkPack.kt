package com.eventmanager.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** One drawing of the NoctuList drink pack. Items store it in their emoji field as "nl:<key>". */
internal class NoctuDrink(val key: String, val image: DrawableResource, search: String) {
    val token: String = NOCTU_PACK_PREFIX + key
    val searchText: String = foldForSearch(search)
}

internal const val NOCTU_PACK_PREFIX = "nl:"

/** The NoctuList drink pack, in picker order. Drawings come from the design pack of 2026-12-23. */
internal val noctuDrinkPack: List<NoctuDrink> = listOf(
    NoctuDrink("blonde25", Res.drawable.drink_blonde25, "Blonde 25 cl Bières beer biere blonde25"),
    NoctuDrink("blonde50", Res.drawable.drink_blonde50, "Blonde 50 cl Bières beer biere blonde50"),
    NoctuDrink("chope50", Res.drawable.drink_chope50, "Chope 50 cl Bières beer biere chope50"),
    NoctuDrink("blondeb", Res.drawable.drink_blondeb, "Blonde 33 cl Bières beer biere blondeb"),
    NoctuDrink("blondecan33", Res.drawable.drink_blondecan33, "Canette 33 cl Bières beer biere blondecan33"),
    NoctuDrink("blondecan50", Res.drawable.drink_blondecan50, "Canette 50 cl Bières beer biere blondecan50"),
    NoctuDrink("blanche25", Res.drawable.drink_blanche25, "Blanche 25 cl Bières beer biere blanche25"),
    NoctuDrink("blanche50", Res.drawable.drink_blanche50, "Blanche 50 cl Bières beer biere blanche50"),
    NoctuDrink("ipa25", Res.drawable.drink_ipa25, "IPA 25 cl Bières beer biere ipa25"),
    NoctuDrink("ipa50", Res.drawable.drink_ipa50, "IPA 50 cl Bières beer biere ipa50"),
    NoctuDrink("ipacan", Res.drawable.drink_ipacan, "IPA canette 50 cl Bières beer biere ipacan"),
    NoctuDrink("brune50", Res.drawable.drink_brune50, "Brune 50 cl Bières beer biere brune50"),
    NoctuDrink("picon25", Res.drawable.drink_picon25, "Picon bière 25 cl Bières beer biere picon25"),
    NoctuDrink("sansalcool", Res.drawable.drink_sansalcool, "Sans alcool 33 cl Bières beer biere sansalcool"),
    NoctuDrink("cidreb", Res.drawable.drink_cidreb, "Cidre 33 cl Bières beer biere cidreb"),
    NoctuDrink("cidreverre", Res.drawable.drink_cidreverre, "Cidre 25 cl Bières beer biere cidreverre"),
    NoctuDrink("rouge", Res.drawable.drink_rouge, "Vin rouge 1 dl Vins et bulles wine vin bubbles rouge"),
    NoctuDrink("blanc", Res.drawable.drink_blanc, "Vin blanc 1 dl Vins et bulles wine vin bubbles blanc"),
    NoctuDrink("rose", Res.drawable.drink_rose, "Rosé 1 dl Vins et bulles wine vin bubbles rose"),
    NoctuDrink("rougeb", Res.drawable.drink_rougeb, "Vin rouge 75 cl Vins et bulles wine vin bubbles rougeb"),
    NoctuDrink("blancb", Res.drawable.drink_blancb, "Vin blanc 75 cl Vins et bulles wine vin bubbles blancb"),
    NoctuDrink("flute", Res.drawable.drink_flute, "Bulles 1 dl Vins et bulles wine vin bubbles flute"),
    NoctuDrink("champ", Res.drawable.drink_champ, "Bulles 75 cl Vins et bulles wine vin bubbles champ"),
    NoctuDrink("vinchaud", Res.drawable.drink_vinchaud, "Vin chaud 2 dl Vins et bulles wine vin bubbles vinchaud"),
    NoctuDrink("shot", Res.drawable.drink_shot, "Shot 2 cl Apéritifs et alcools spirit alcool aperitif shot"),
    NoctuDrink("shotclair", Res.drawable.drink_shotclair, "Shot 2 cl Apéritifs et alcools spirit alcool aperitif shotclair"),
    NoctuDrink("whisky", Res.drawable.drink_whisky, "Whisky 4 cl Apéritifs et alcools spirit alcool aperitif whisky"),
    NoctuDrink("pastis_p", Res.drawable.drink_pastis_p, "Pastis Petit Apéritifs et alcools spirit alcool aperitif pastis_p"),
    NoctuDrink("pastis_g", Res.drawable.drink_pastis_g, "Pastis Grand Apéritifs et alcools spirit alcool aperitif pastis_g"),
    NoctuDrink("absinthe", Res.drawable.drink_absinthe, "Absinthe 3 cl Apéritifs et alcools spirit alcool aperitif absinthe"),
    NoctuDrink("spritz", Res.drawable.drink_spritz, "Spritz 2 dl Cocktails cocktail spritz"),
    NoctuDrink("longdrink", Res.drawable.drink_longdrink, "Long drink 3 dl Cocktails cocktail longdrink"),
    NoctuDrink("mule", Res.drawable.drink_mule, "Mule 3 dl Cocktails cocktail mule"),
    NoctuDrink("energymix", Res.drawable.drink_energymix, "Vodka énergie 3 dl Cocktails cocktail energymix"),
    NoctuDrink("energycan", Res.drawable.drink_energycan, "Boisson énergie 25 cl Cocktails cocktail energycan"),
    NoctuDrink("martini", Res.drawable.drink_martini, "Martini 1 dl Cocktails cocktail martini"),
    NoctuDrink("tropical", Res.drawable.drink_tropical, "Cocktail 3 dl Cocktails cocktail tropical"),
    NoctuDrink("mojito", Res.drawable.drink_mojito, "Mojito 3 dl Cocktails cocktail mojito"),
    NoctuDrink("eaugaz", Res.drawable.drink_eaugaz, "Eau gazeuse 50 cl Softs soft drink soda eaugaz"),
    NoctuDrink("eauplate", Res.drawable.drink_eauplate, "Eau plate 50 cl Softs soft drink soda eauplate"),
    NoctuDrink("mate", Res.drawable.drink_mate, "Maté 50 cl Softs soft drink soda mate"),
    NoctuDrink("sirop_r", Res.drawable.drink_sirop_r, "Sirop 3 dl Softs soft drink soda sirop_r"),
    NoctuDrink("sirop_v", Res.drawable.drink_sirop_v, "Sirop menthe 3 dl Softs soft drink soda sirop_v"),
    NoctuDrink("cola", Res.drawable.drink_cola, "Cola 3 dl Softs soft drink soda cola"),
    NoctuDrink("sodacan", Res.drawable.drink_sodacan, "Soda 33 cl Softs soft drink soda sodacan"),
    NoctuDrink("jus", Res.drawable.drink_jus, "Jus d'orange 2 dl Softs soft drink soda jus"),
    NoctuDrink("thefroid", Res.drawable.drink_thefroid, "Thé froid 3 dl Softs soft drink soda thefroid"),
    NoctuDrink("limonade", Res.drawable.drink_limonade, "Limonade 33 cl Softs soft drink soda limonade"),
    NoctuDrink("espresso", Res.drawable.drink_espresso, "Espresso  Boissons chaudes hot drink chaud espresso"),
    NoctuDrink("cafe", Res.drawable.drink_cafe, "Café  Boissons chaudes hot drink chaud cafe"),
    NoctuDrink("the", Res.drawable.drink_the, "Thé  Boissons chaudes hot drink chaud the"),
    NoctuDrink("choco", Res.drawable.drink_choco, "Chocolat chaud  Boissons chaudes hot drink chaud choco"),
    NoctuDrink("gobelet", Res.drawable.drink_gobelet, "Gobelet Consigne Consigne deposit cup gobelet consigne gobelet"),
    NoctuDrink("gobelet2", Res.drawable.drink_gobelet2, "Gobelet Consigne Consigne deposit cup gobelet consigne gobelet2"),
)

private val noctuDrinkByToken: Map<String, NoctuDrink> by lazy { noctuDrinkPack.associateBy { it.token } }

/** The pack drawing an emoji field points to, or null for a plain emoji. */
internal fun noctuDrinkOf(emoji: String): NoctuDrink? =
    if (emoji.startsWith(NOCTU_PACK_PREFIX)) noctuDrinkByToken[emoji.trim()] else null

/**
 * Shows an item's emoji in a square of [size]: a NoctuList pack drawing, or the emoji as text
 * drawn to fill the same square ([style] gives everything but the size). An unknown pack key
 * (from a newer app) falls back to [fallback].
 */
@Composable
fun ItemEmoji(
    emoji: String,
    size: Dp,
    style: TextStyle,
    modifier: Modifier = Modifier,
    fallback: String = "🛒",
) {
    val drink = noctuDrinkOf(emoji)
    if (drink != null) {
        Image(painterResource(drink.image), contentDescription = null, modifier = modifier.size(size))
        return
    }
    // A colour emoji glyph is a little wider than its font size: 0.8 makes it fill the square.
    val fontSize = with(LocalDensity.current) { (size * 0.8f).toSp() }
    val glyph = style.merge(TextStyle(fontSize = fontSize, lineHeight = fontSize * 1.15f))
    val text = if (emoji.startsWith(NOCTU_PACK_PREFIX)) fallback else emoji.ifBlank { fallback }
    Text(text, style = glyph, textAlign = TextAlign.Center, maxLines = 1, modifier = modifier)
}
