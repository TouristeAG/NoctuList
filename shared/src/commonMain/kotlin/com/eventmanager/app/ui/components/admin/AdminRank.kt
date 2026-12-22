package com.eventmanager.app.ui.components.admin

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.eventmanager.app.data.models.VolunteerRank

/**
 * The colours of a rank on every admin page: the chip uses [container] and [content], dots and
 * bars use [accent]. One mapping, so a rank looks the same on Shifts, Bénévoles, Guest-List,
 * Avantages and in the profiles.
 */
@Immutable
data class RankColors(val container: Color, val content: Color, val accent: Color)

@Composable
fun rankColors(rank: VolunteerRank?): RankColors {
    val scheme = MaterialTheme.colorScheme
    return when (rank) {
        VolunteerRank.GALAXIE -> RankColors(scheme.primaryContainer, scheme.onPrimaryContainer, scheme.primary)
        VolunteerRank.ORION -> RankColors(scheme.tertiaryContainer, scheme.onTertiaryContainer, scheme.tertiary)
        // Manual rewards: neutral and strong, so they never read as Orion.
        VolunteerRank.SPECIAL -> RankColors(scheme.inverseSurface, scheme.inverseOnSurface, scheme.inverseSurface)
        VolunteerRank.VETERAN -> RankColors(scheme.surfaceVariant, scheme.onSurfaceVariant, scheme.outline)
        VolunteerRank.NOVA, VolunteerRank.ETOILE -> RankColors(scheme.secondaryContainer, scheme.onSecondaryContainer, scheme.secondary)
        null -> RankColors(scheme.surfaceVariant, scheme.onSurfaceVariant, scheme.outlineVariant)
    }
}
