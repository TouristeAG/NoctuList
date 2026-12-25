package com.eventmanager.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.adminTween
import com.eventmanager.app.ui.components.admin.popOn
import com.eventmanager.app.ui.components.admin.positiveColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.isDesktop
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Entry validation control: swipe to validate on touch devices, a button on desktop. Both end on
 * a green check. [onDark] is the look on a coloured verdict screen.
 */
@Composable
fun EntryConfirmControl(
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isConfirmed: Boolean = false,
    onDark: Boolean = false,
    swipeText: String? = null,
    /** Desktop button text; default "Valider l'entrée". */
    buttonText: String? = null,
) {
    if (LocalPlatformContext.current.isDesktop) {
        DesktopEntryConfirmButton(
            onConfirm = onConfirm,
            modifier = modifier,
            enabled = enabled,
            isConfirmed = isConfirmed,
            onDark = onDark,
            buttonText = buttonText,
        )
    } else {
        SlideToConfirmButton(
            text = swipeText ?: stringResource(Res.string.slide_to_confirm),
            doneText = stringResource(Res.string.desktop_entry_confirmed),
            onConfirm = onConfirm,
            enabled = enabled,
            isConfirmed = isConfirmed,
            onDark = onDark,
            modifier = modifier,
        )
    }
}

@Composable
private fun DesktopEntryConfirmButton(
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isConfirmed: Boolean = false,
    onDark: Boolean = false,
    buttonText: String? = null,
) {
    var clicked by remember { mutableStateOf(false) }
    // Callers that confirm several entries in a row clear isConfirmed to rearm the button.
    androidx.compose.runtime.LaunchedEffect(isConfirmed) { if (!isConfirmed) clicked = false }
    val done = isConfirmed || clicked
    val interaction = remember { MutableInteractionSource() }
    val green = if (onDark) Color(0xFF2E9E5B) else positiveColor()
    val container by animateColorAsState(
        when {
            done -> green
            onDark -> Color.White
            else -> MaterialTheme.colorScheme.primary
        },
        adminTween(240),
        label = "confirmButton",
    )
    val content = when {
        done -> Color.White
        onDark -> Color(0xFF1C1B1F)
        else -> MaterialTheme.colorScheme.onPrimary
    }
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Button(
            onClick = { if (!done) { clicked = true; onConfirm() } },
            enabled = enabled,
            interactionSource = interaction,
            modifier = Modifier
                .adminPress(interaction, pressedScale = 0.96f, hoverScale = 1.02f)
                .popOn(done)
                .widthIn(min = 280.dp, max = 420.dp)
                .fillMaxWidth()
                .height(60.dp),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = container,
                contentColor = content,
                disabledContainerColor = container.copy(alpha = 0.55f),
                disabledContentColor = content.copy(alpha = 0.85f),
            ),
        ) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (done) Icons.Default.Check else Icons.Default.ConfirmationNumber,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (!done && buttonText != null) buttonText else stringResource(
                        if (done) Res.string.desktop_entry_confirmed
                        else Res.string.desktop_confirm_entry_button,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
