package com.eventmanager.app.ui.components.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.CustomRankNames
import com.eventmanager.app.data.models.RankNames
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Lets an admin rename the ranks and the automatic benefit system for the whole association.
 * Each field is labelled with the built-in name and saved as it is typed.
 */
@Composable
fun RankNamesSettingsSection(
    initial: CustomRankNames,
    editable: Boolean,
    onChange: (CustomRankNames) -> Unit,
    modifier: Modifier = Modifier,
) {
    var names by remember { mutableStateOf(initial) }
    fun update(changed: CustomRankNames) {
        if (!editable) return
        names = changed
        onChange(changed)
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.rank_names_title), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(Res.string.rank_names_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(0.dp))
        RankNameField(RankNames.builtInOf(stringResource(Res.string.stats_rank_nova)), names.nova, editable) {
            update(names.copy(nova = it))
        }
        RankNameField(RankNames.builtInOf(stringResource(Res.string.stats_rank_galaxie)), names.galaxie, editable) {
            update(names.copy(galaxie = it))
        }
        RankNameField(RankNames.builtInOf(stringResource(Res.string.stats_rank_orion)), names.orion, editable) {
            update(names.copy(orion = it))
        }
        RankNameField(RankNames.builtInOf(stringResource(Res.string.stats_rank_veteran)), names.veteran, editable) {
            update(names.copy(veteran = it))
        }
        RankNameField("Special", names.special, editable) { update(names.copy(special = it)) }
        RankNameField(stringResource(Res.string.rank_names_stellar_label), names.stellar, editable) {
            update(names.copy(stellar = it))
        }
    }
}

@Composable
private fun RankNameField(builtInName: String, value: String, editable: Boolean, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.take(CustomRankNames.MAX_LENGTH)) },
        label = { Text(builtInName) },
        singleLine = true,
        enabled = editable,
        modifier = Modifier.fillMaxWidth(),
    )
}
