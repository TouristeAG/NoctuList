package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.temporaryEntryValidated
import com.eventmanager.app.ui.components.ScannerMatch
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.adminTween
import androidx.compose.animation.animateColorAsState
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * A person picked on the home screen or in the Guest List, to open in the scanner as if scanned.
 * The scanner takes it once when it opens.
 */
object BilleteriePendingMatch {
    var match by mutableStateOf<ScannerMatch?>(null)

    fun take(): ScannerMatch? = match.also { match = null }
}

/** One name in the search results. */
data class BilleterieSearchHit(val key: String, val name: String, val match: ScannerMatch)

/** First name and last name, without repeating a last name already typed in the first-name field. */
fun billeterieFullName(name: String, lastName: String): String {
    val first = name.trim()
    val last = lastName.trim()
    if (last.isEmpty() || first.endsWith(last, ignoreCase = true)) return first
    return "$first $last"
}

val Volunteer.billeterieName: String get() = billeterieFullName(name, lastNameAbbreviation)
val Guest.billeterieName: String get() = billeterieFullName(name, lastNameAbbreviation)

private fun fold(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

/** True when [guest] is a temporary guest of tonight's list. */
fun Guest.isTonightTemporary(zone: ZoneId, today: LocalDate): Boolean {
    if (!isTemporaryGuest) return false
    val ts = temporaryEventDate ?: return false
    return Instant.ofEpochMilli(ts).atZone(zone).toLocalDate() == today
}

/**
 * Names matching [query], volunteers first-name order kept simple: names starting with the query
 * come first. Temporary guests count only for tonight; volunteer list entries are found through
 * the volunteer.
 */
fun billeterieSearchHits(
    query: String,
    volunteers: List<Volunteer>,
    guests: List<Guest>,
    includeTemporary: Boolean,
    zone: ZoneId,
    today: LocalDate,
    limit: Int = 6,
): List<BilleterieSearchHit> {
    val q = fold(query.trim())
    if (q.isEmpty()) return emptyList()
    val hits = ArrayList<Pair<Int, BilleterieSearchHit>>()
    volunteers.forEach { v ->
        val full = v.billeterieName
        val at = fold(full).indexOf(q)
        if (at >= 0) hits += (if (at == 0) 0 else 1) to BilleterieSearchHit("v:${v.id}", full, ScannerMatch.VolunteerMatch(v))
    }
    guests.forEach { g ->
        if (g.isVolunteerBenefit) return@forEach
        if (g.isTemporaryGuest && (!includeTemporary || !g.isTonightTemporary(zone, today))) return@forEach
        val full = g.billeterieName
        val at = fold(full).indexOf(q)
        if (at >= 0) hits += (if (at == 0) 0 else 1) to BilleterieSearchHit("g:${g.nanoId}:${g.id}", full, ScannerMatch.GuestMatch(g))
    }
    return hits.sortedWith(compareBy({ it.first }, { fold(it.second.name) })).take(limit).map { it.second }
}

/** Tonight's figures of the home screens and the scanner. */
data class BilleterieTonight(
    val permanent: Int,
    val temporaryTotal: Int,
    val temporaryEntered: Int,
    val volunteersOnList: Int,
    /** The +n of everyone on the list (temporary guests come without). */
    val companions: Int = 0,
) {
    val onList: Int get() = permanent + temporaryTotal + volunteersOnList
}

fun billeterieTonight(guests: List<Guest>, zone: ZoneId, today: LocalDate): BilleterieTonight {
    var permanent = 0
    var temporary = 0
    var entered = 0
    var volunteers = 0
    var companions = 0
    guests.forEach { g ->
        when {
            g.isTemporaryGuest -> if (g.isTonightTemporary(zone, today)) {
                temporary++
                if (g.temporaryEntryValidated) entered++
            }
            g.isVolunteerBenefit -> { volunteers++; companions += g.invitations.coerceAtLeast(0) }
            else -> { permanent++; companions += g.invitations.coerceAtLeast(0) }
        }
    }
    return BilleterieTonight(permanent, temporary, entered, volunteers, companions)
}

/** [name] with the typed letters in bold, accents ignored. */
fun highlightMatch(name: String, query: String, color: Color): AnnotatedString {
    val q = fold(query.trim())
    val folded = fold(name)
    val at = if (q.isEmpty() || folded.length != name.length) -1 else folded.indexOf(q)
    return buildAnnotatedString {
        if (at < 0) {
            append(name)
        } else {
            withStyle(SpanStyle(color = color.copy(alpha = 0.78f))) { append(name.substring(0, at)) }
            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = color)) { append(name.substring(at, at + q.length)) }
            withStyle(SpanStyle(color = color.copy(alpha = 0.78f))) { append(name.substring(at + q.length)) }
        }
    }
}

/**
 * The search field of the billetterie. [dark] is the look inside the scanner, which is always
 * dark; otherwise it follows the admin fields.
 */
@Composable
fun BilleterieSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    dark: Boolean = false,
    height: Dp = 56.dp,
    onDone: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val text = if (dark) Color.White else scheme.onSurface
    val muted = if (dark) Color.White.copy(alpha = 0.6f) else scheme.onSurfaceVariant
    val idle = if (dark) VerdictColors.ScannerLine else adminBorderColor()
    val accent = if (dark) Color(0xFFD0BCFF) else scheme.primary
    val border by animateColorAsState(if (focused) accent else idle, adminTween(160), label = "billSearchBorder")
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        interactionSource = interaction,
        textStyle = MaterialTheme.typography.titleMedium.copy(color = text, fontWeight = FontWeight.Medium),
        cursorBrush = SolidColor(accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onDone?.invoke() }, onDone = { onDone?.invoke() }),
        modifier = modifier.height(height),
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (dark) VerdictColors.ScannerCard else adminFieldColor())
                    .border(if (focused) 2.dp else 1.dp, border, RoundedCornerShape(18.dp))
                    .padding(start = 18.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = muted, modifier = Modifier.size(22.dp))
                Box(Modifier.weight(1f).padding(start = 12.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.titleMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    IconButton(onClick = { onValueChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = muted, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Box(Modifier.width(12.dp))
                }
            }
        },
    )
}

/**
 * Names only: choosing one opens the person like a scan. Rows arrive one after the other. When
 * nothing matches, says so instead of showing an empty card.
 */
@Composable
fun BilleterieSearchResults(
    hits: List<BilleterieSearchHit>,
    query: String,
    emptyText: String,
    onPick: (ScannerMatch) -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = false,
) {
    if (query.isBlank()) return
    val scheme = MaterialTheme.colorScheme
    val text = if (dark) Color.White else scheme.onSurface
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (dark) VerdictColors.ScannerCard else adminCardColor())
            .border(1.dp, if (dark) VerdictColors.ScannerLine else adminBorderColor(), RoundedCornerShape(20.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (hits.isEmpty()) {
            Text(
                emptyText,
                style = MaterialTheme.typography.bodyLarge,
                color = if (dark) Color.White.copy(alpha = 0.6f) else scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            )
        }
        hits.forEachIndexed { i, hit ->
            val interaction = remember(hit.key) { MutableInteractionSource() }
            Row(
                Modifier
                    .fillMaxWidth()
                    .adminEntrance(i, key = query)
                    .adminPress(interaction, pressedScale = 0.98f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (i == 0) (if (dark) Color(0xFF2B2834) else scheme.secondaryContainer.copy(alpha = 0.55f)) else Color.Transparent)
                    .clickable(interactionSource = interaction, indication = LocalIndication.current) { onPick(hit.match) }
                    .height(54.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    highlightMatch(hit.name, query, text),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = if (dark) Color.White.copy(alpha = 0.6f) else scheme.onSurfaceVariant,
                )
            }
        }
    }
}
