package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.models.Benefit
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.RankNames
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.utils.FutureEntryGroup
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.EntryConfirmControl
import com.eventmanager.app.ui.components.admin.RollingNumber
import com.eventmanager.app.ui.components.admin.adminPress
import org.jetbrains.compose.resources.stringResource

/*
 * Pieces shared by the verdicts and the profile fiche of the door, drawn as on the mockup:
 * advantages in plain words, the single-entry picker, and the state banner of a fiche.
 */

/** "Toutes les salles" for a guest allowed everywhere, else the venue name. */
@Composable
fun billeterieVenueLabel(raw: String): String =
    if (raw.isBlank() || raw.equals("BOTH", ignoreCase = true) || raw.equals("ALL", ignoreCase = true)) {
        stringResource(Res.string.billetterie_all_rooms)
    } else {
        raw
    }

/** Display name of a rank, honouring the association's own names. */
@Composable
fun billeterieRankName(rank: VolunteerRank?): String? = when (rank) {
    VolunteerRank.NOVA -> RankNames.display(rank, "Nova")
    VolunteerRank.ETOILE -> "Étoile"
    VolunteerRank.GALAXIE -> RankNames.display(rank, "Galaxie")
    VolunteerRank.ORION -> RankNames.display(rank, "Orion")
    VolunteerRank.VETERAN -> RankNames.display(rank, "Vétéran")
    VolunteerRank.SPECIAL -> RankNames.display(rank, "Special")
    null -> null
}?.takeIf { it.isNotBlank() }

/** What a volunteer gets tonight besides the entry, in plain words: "2 boissons offertes", "20 % au bar". */
@Composable
fun billeteriePerkLines(benefit: Benefit, includeFreeEntry: Boolean = false): List<String> = buildList {
    if (includeFreeEntry && benefit.freeEntry) add(stringResource(Res.string.billetterie_perk_free_entry))
    when {
        benefit.drinkTokens == 1 -> add(stringResource(Res.string.billetterie_perk_drink_one))
        benefit.drinkTokens > 1 -> add(stringResource(Res.string.billetterie_perk_drinks, benefit.drinkTokens))
    }
    if (benefit.barDiscount > 0) add(stringResource(Res.string.billetterie_perk_bar, benefit.barDiscount))
}

/** "+1 invitation", "+2 invitations"; null without invitations. */
@Composable
fun billeterieInviteChip(count: Int): String? = when {
    count <= 0 -> null
    count == 1 -> stringResource(Res.string.billetterie_chip_invite_one)
    else -> stringResource(Res.string.billetterie_chip_invites, count)
}

/** "1 entrée unique", "3 entrées uniques"; null when none is left. */
@Composable
fun billeterieUniqueChip(count: Int): String? = when {
    count <= 0 -> null
    count == 1 -> stringResource(Res.string.billetterie_chip_unique_one)
    else -> stringResource(Res.string.billetterie_chip_uniques, count)
}

/** First name for the questions of the door ("Zoé comprise ?"). */
fun billeterieFirstName(name: String): String = name.trim().substringBefore(' ').ifBlank { name }

/**
 * The single-entry picker of the mockup: how many people come in, a −/+ stepper over the sizes the
 * volunteer's entries allow, what it uses and what will be left, then swipe (button on desktop).
 * [onDark] is the look on a verdict colour; otherwise it sits on a fiche card.
 */
@Composable
fun BilleterieUniqueEntryBox(
    groups: List<FutureEntryGroup>,
    question: String,
    onConfirm: (job: Job, invites: Int, people: Int) -> Unit,
    modifier: Modifier = Modifier,
    onDark: Boolean = true,
    extraPeople: Boolean = false,
    /** Extra people mode: companions the person's +n already covers; entries count only above it. */
    included: Int = 0,
) {
    val usable = remember(groups) { groups.filter { it.totalRemaining > 0 && it.jobs.isNotEmpty() }.sortedBy { it.invites } }
    if (usable.isEmpty()) return
    val totalEntries = usable.sumOf { it.totalRemaining }
    // Extra people (the person is already in): every extra person uses one whole entry, whatever
    // its +n. Otherwise the entry lets in the person and its +n, so the stepper walks group sizes.
    var index by remember(usable, extraPeople) { mutableIntStateOf(0) }
    val maxIndex = if (extraPeople) totalEntries - 1 else usable.lastIndex
    val group = usable[if (extraPeople) 0 else index.coerceIn(0, usable.lastIndex)]
    // In extra people mode [people] is the number of entries used; the stepper shows every
    // companion, those the +n covers included, so "2 with Luca" with a +1 uses one entry.
    val people = if (extraPeople) index.coerceIn(0, maxIndex) + 1 else group.invites + 1
    val covered = if (extraPeople) included.coerceAtLeast(0) else 0
    val leftAfter = totalEntries - (if (extraPeople) people else 1)
    val text = if (onDark) Color.White else MaterialTheme.colorScheme.onSurface
    val muted = if (onDark) Color.White.copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(if (onDark) Color.Black.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(question, style = MaterialTheme.typography.bodyLarge, color = text)
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepperButton("−", enabled = index > 0, onDark = onDark) { index-- }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    RollingNumber(people + covered, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = text)
                    if (extraPeople) {
                        Text(
                            when {
                                covered > 0 -> stringResource(if (people + covered > 1) Res.string.billetterie_companions_word else Res.string.billetterie_companion_word)
                                people > 1 -> stringResource(Res.string.billetterie_extra_people)
                                else -> stringResource(Res.string.billetterie_extra_person)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = muted,
                        )
                    }
                }
                StepperButton("+", enabled = index < maxIndex, onDark = onDark) { index++ }
            }
            if (covered > 0) {
                Text(
                    stringResource(Res.string.billetterie_covered_by_plus, covered),
                    style = MaterialTheme.typography.labelLarge,
                    color = text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                when {
                    extraPeople && people > 1 -> stringResource(Res.string.billetterie_unique_uses_n, people, leftAfter)
                    extraPeople -> stringResource(Res.string.billetterie_unique_uses, leftAfter)
                    group.invites > 0 -> stringResource(Res.string.billetterie_unique_uses_plus, group.invites, leftAfter)
                    else -> stringResource(Res.string.billetterie_unique_uses, leftAfter)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        EntryConfirmControl(
            onConfirm = {
                if (extraPeople) {
                    // One entry per extra person, smallest entries first.
                    usable.flatMap { g -> List(g.totalRemaining) { g } }.take(people).forEach { g ->
                        onConfirm(g.jobs.first(), g.invites, 1)
                    }
                } else {
                    onConfirm(group.jobs.first(), group.invites, people)
                }
            },
            onDark = onDark,
            swipeText = if (!extraPeople && people > 1) {
                stringResource(Res.string.billetterie_swipe_enter_n, people)
            } else {
                stringResource(Res.string.billetterie_swipe_validate)
            },
            buttonText = when {
                !extraPeople -> null
                people > 1 -> stringResource(Res.string.billetterie_validate_extras, people)
                else -> stringResource(Res.string.billetterie_validate_extra)
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun StepperButton(label: String, enabled: Boolean, onDark: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val bg = if (onDark) Color.White.copy(alpha = if (enabled) 0.16f else 0.06f) else MaterialTheme.colorScheme.surface
    val fg = (if (onDark) Color.White else MaterialTheme.colorScheme.onSurface).copy(alpha = if (enabled) 1f else 0.35f)
    Box(
        Modifier
            .size(56.dp)
            .adminPress(interaction, pressedScale = 0.92f)
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Medium, color = fg)
    }
}

/** The state of a person on a fiche, as on the Guest List boards. [Entered]: came in tonight. */
enum class FicheState { Pending, Granted, JustValidated, Used, Refused, Unique, Entered }

/**
 * The banner at the top of a fiche: neutral with a door while the entry is still to validate,
 * green once in or on the list, amber when already used, red when there is no entry.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun BilleterieFicheBanner(state: FicheState, title: String, subtitle: String?, modifier: Modifier = Modifier, chips: List<String> = emptyList()) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminanceIsDark()
    val ok = if (dark) Color(0xFF7BD89F) else Color(0xFF1F7A45)
    val okContainer = if (dark) Color(0xFF1E4A31) else Color(0xFFD7F3E1)
    val onOkContainer = if (dark) Color(0xFFB8F5CF) else Color(0xFF0B3D20)
    data class Look(val bg: Color, val fg: Color, val line: Color, val iconBg: Color, val iconFg: Color)
    val look = when (state) {
        FicheState.Pending, FicheState.Unique -> Look(
            scheme.surfaceVariant.copy(alpha = 0.55f), scheme.onSurface, scheme.outlineVariant,
            scheme.primaryContainer, scheme.onPrimaryContainer,
        )
        FicheState.Granted, FicheState.JustValidated, FicheState.Entered -> Look(okContainer, onOkContainer, ok, ok, okContainer)
        FicheState.Used -> if (dark) Look(Color(0xFF4A3A00), Color(0xFFFFE08A), Color(0xFFC9A227), Color(0xFFF2CC5B), Color(0xFF3A2C00))
        else Look(Color(0xFFFFF1C7), Color(0xFF4A3A00), Color(0xFFC9A227), Color(0xFFC9A227), Color.White)
        FicheState.Refused -> if (dark) Look(Color(0xFF5C1A16), Color(0xFFFFDAD6), Color(0xFFFFB4AB), Color(0xFFFFB4AB), Color(0xFF5C1A16))
        else Look(Color(0xFFFFE4E0), Color(0xFF5C1A16), Color(0xFFBA1A1A), Color(0xFFBA1A1A), Color.White)
    }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(look.bg)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(look.iconBg), contentAlignment = Alignment.Center) {
            Icon(
                when (state) {
                    FicheState.Pending -> Icons.AutoMirrored.Filled.Login
                    FicheState.Unique -> Icons.Default.ConfirmationNumber
                    FicheState.Granted, FicheState.JustValidated, FicheState.Entered -> Icons.Default.Check
                    FicheState.Used -> Icons.Default.PriorityHigh
                    FicheState.Refused -> Icons.Default.Close
                },
                contentDescription = null,
                tint = look.iconFg,
                modifier = Modifier.size(24.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = look.fg)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = look.fg.copy(alpha = 0.9f))
        }
    }
    if (chips.isNotEmpty()) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            chips.forEach { c ->
                Box(Modifier.height(32.dp).clip(RoundedCornerShape(50)).background(look.fg.copy(alpha = 0.12f)).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                    Text(c, style = MaterialTheme.typography.labelLarge, color = look.fg)
                }
            }
        }
    }
    }
}

private fun Color.luminanceIsDark(): Boolean = (0.299f * red + 0.587f * green + 0.114f * blue) < 0.5f
