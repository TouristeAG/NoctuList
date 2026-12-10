package com.eventmanager.app.ui.utils

import androidx.compose.runtime.Composable
import com.eventmanager.app.data.models.RankNames
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * A translated text that mentions a rank or the automatic benefit system. Its placeholders
 * (`{orion|Orion}`) are filled with the names the association chose, see [RankNames.applyTo].
 * Every text with such a placeholder must be read through this function or [getRankString].
 */
@Composable
fun rankStringResource(resource: StringResource): String = RankNames.applyTo(stringResource(resource))

suspend fun getRankString(resource: StringResource): String = RankNames.applyTo(getString(resource))
