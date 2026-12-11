package com.eventmanager.app.ui.screens

import com.eventmanager.app.ui.brand.BrandLogo
import com.eventmanager.app.ui.brand.BrandMark
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.admin_mode
import com.eventmanager.app.resources.cloakroom_mode
import com.eventmanager.app.resources.photobooth_mode
import com.eventmanager.app.resources.welcome_photobooth_hint
import com.eventmanager.app.resources.nunito_black
import com.eventmanager.app.resources.nunito_bold
import com.eventmanager.app.resources.nunito_extrabold
import com.eventmanager.app.resources.nunito_light
import com.eventmanager.app.resources.nunito_light_italic
import com.eventmanager.app.resources.nunito_medium
import com.eventmanager.app.resources.nunito_regular
import com.eventmanager.app.resources.nunito_regular_italic
import com.eventmanager.app.resources.nunito_semibold
import com.eventmanager.app.resources.pos_welcome_button
import com.eventmanager.app.resources.ticket_check_mode
import com.eventmanager.app.resources.welcome_cloakroom_hint
import com.eventmanager.app.resources.welcome_desktop_tagline
import com.eventmanager.app.resources.welcome_pos_hint
import com.eventmanager.app.resources.welcome_ticketing_hint
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

@Composable
fun rememberWideWelcomeFontFamily(): FontFamily {
    val light = Font(Res.font.nunito_light, weight = FontWeight.Light)
    val regular = Font(Res.font.nunito_regular, weight = FontWeight.Normal)
    val medium = Font(Res.font.nunito_medium, weight = FontWeight.Medium)
    val semiBold = Font(Res.font.nunito_semibold, weight = FontWeight.SemiBold)
    val bold = Font(Res.font.nunito_bold, weight = FontWeight.Bold)
    val extraBold = Font(Res.font.nunito_extrabold, weight = FontWeight.ExtraBold)
    val black = Font(Res.font.nunito_black, weight = FontWeight.Black)
    val lightItalic = Font(Res.font.nunito_light_italic, weight = FontWeight.Light, style = FontStyle.Italic)
    val regularItalic = Font(Res.font.nunito_regular_italic, weight = FontWeight.Normal, style = FontStyle.Italic)
    val extraLight = Font(Res.font.nunito_light, weight = FontWeight.ExtraLight)
    val extraLightItalic = Font(Res.font.nunito_light_italic, weight = FontWeight.ExtraLight, style = FontStyle.Italic)
    return remember(
        light, regular, medium, semiBold, bold, extraBold, black,
        lightItalic, regularItalic, extraLight, extraLightItalic,
    ) {
        FontFamily(
            light, regular, medium, semiBold, bold, extraBold, black,
            lightItalic, regularItalic, extraLight, extraLightItalic,
        )
    }
}

/**
 * Welcome chooser used on desktop and large tablets: one card per space that is on (a null
 * callback hides its card), Admin always below.
 * Callers own backgrounds / org switcher / platform-specific sync banners.
 */
@Composable
fun WideWelcomeContent(
    appName: String,
    onAdminSelected: () -> Unit,
    onTicketCheckSelected: (() -> Unit)?,
    onPosSelected: (() -> Unit)?,
    modifier: Modifier = Modifier,
    hoverEnabled: Boolean = false,
    syncSlot: @Composable () -> Unit = {},
    onCloakroomSelected: (() -> Unit)? = null,
    onPhotoBoothSelected: (() -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDarkWelcomeUi = colorScheme.surface.luminance() < 0.5f
    val welcomeTaglineColor = if (isDarkWelcomeUi) {
        colorScheme.onSurface.copy(alpha = 0.92f)
    } else {
        colorScheme.primary.copy(alpha = 0.78f)
    }
    val welcomeAdminContentColor = if (isDarkWelcomeUi) {
        colorScheme.onSurface.copy(alpha = 0.9f)
    } else {
        colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    }
    val welcomeFont = rememberWideWelcomeFontFamily()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 48.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        WideWelcomeBrand(appName = appName, fontFamily = welcomeFont)

        syncSlot()

        val cardCount = listOfNotNull(onTicketCheckSelected, onPosSelected, onCloakroomSelected, onPhotoBoothSelected).size
        val subtitleMinLines = wideWelcomeSubtitleMinLines(cardCount)
        if (cardCount > 0) {
            Spacer(Modifier.height(32.dp))

            Text(
                text = stringResource(Res.string.welcome_desktop_tagline),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = welcomeFont,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.8.sp,
                ),
                color = welcomeTaglineColor,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .widthIn(max = 380.dp * cardCount)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                if (onTicketCheckSelected != null) {
                    WideWelcomeModeCard(
                        title = stringResource(Res.string.ticket_check_mode),
                        subtitle = stringResource(Res.string.welcome_ticketing_hint),
                        icon = Icons.Default.ConfirmationNumber,
                        emphasized = false,
                        fontFamily = welcomeFont,
                        onClick = onTicketCheckSelected,
                        hoverEnabled = hoverEnabled,
                        subtitleMinLines = subtitleMinLines,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (onPosSelected != null) {
                    WideWelcomeModeCard(
                        title = stringResource(Res.string.pos_welcome_button),
                        subtitle = stringResource(Res.string.welcome_pos_hint),
                        icon = Icons.Default.PointOfSale,
                        emphasized = false,
                        fontFamily = welcomeFont,
                        onClick = onPosSelected,
                        hoverEnabled = hoverEnabled,
                        subtitleMinLines = subtitleMinLines,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (onCloakroomSelected != null) {
                    WideWelcomeModeCard(
                        title = stringResource(Res.string.cloakroom_mode),
                        subtitle = stringResource(Res.string.welcome_cloakroom_hint),
                        icon = Icons.Default.Checkroom,
                        emphasized = false,
                        fontFamily = welcomeFont,
                        onClick = onCloakroomSelected,
                        hoverEnabled = hoverEnabled,
                        subtitleMinLines = subtitleMinLines,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (onPhotoBoothSelected != null) {
                    WideWelcomeModeCard(
                        title = stringResource(Res.string.photobooth_mode),
                        subtitle = stringResource(Res.string.welcome_photobooth_hint),
                        icon = Icons.Default.PhotoCamera,
                        emphasized = false,
                        fontFamily = welcomeFont,
                        onClick = onPhotoBoothSelected,
                        hoverEnabled = hoverEnabled,
                        subtitleMinLines = subtitleMinLines,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Spacer(Modifier.height(28.dp))

        TextButton(
            onClick = onAdminSelected,
            colors = ButtonDefaults.textButtonColors(
                contentColor = welcomeAdminContentColor,
            ),
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(Res.string.admin_mode),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = welcomeFont,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                ),
            )
        }
    }
}

/**
 * Phone and small tablet version of [WideWelcomeContent]: same brand and mode cards,
 * with the cards stacked at the bottom (side by side in landscape).
 * Callers own backgrounds / org switcher / platform-specific sync banners.
 */
@Composable
fun CompactWelcomeContent(
    appName: String,
    onAdminSelected: () -> Unit,
    onTicketCheckSelected: (() -> Unit)?,
    onPosSelected: (() -> Unit)?,
    isLandscape: Boolean,
    modifier: Modifier = Modifier,
    syncSlot: @Composable () -> Unit = {},
    onCloakroomSelected: (() -> Unit)? = null,
    onPhotoBoothSelected: (() -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDarkWelcomeUi = colorScheme.surface.luminance() < 0.5f
    val welcomeTaglineColor = if (isDarkWelcomeUi) {
        colorScheme.onSurface.copy(alpha = 0.92f)
    } else {
        colorScheme.primary.copy(alpha = 0.78f)
    }
    val welcomeAdminContentColor = if (isDarkWelcomeUi) {
        colorScheme.onSurface.copy(alpha = 0.9f)
    } else {
        colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    }
    val welcomeFont = rememberWideWelcomeFontFamily()

    val modes = buildList {
        if (onTicketCheckSelected != null) {
            add(
                CompactWelcomeMode(
                    title = stringResource(Res.string.ticket_check_mode),
                    subtitle = stringResource(Res.string.welcome_ticketing_hint),
                    icon = Icons.Default.ConfirmationNumber,
                    onClick = onTicketCheckSelected,
                ),
            )
        }
        if (onPosSelected != null) {
            add(
                CompactWelcomeMode(
                    title = stringResource(Res.string.pos_welcome_button),
                    subtitle = stringResource(Res.string.welcome_pos_hint),
                    icon = Icons.Default.PointOfSale,
                    onClick = onPosSelected,
                ),
            )
        }
        if (onCloakroomSelected != null) {
            add(
                CompactWelcomeMode(
                    title = stringResource(Res.string.cloakroom_mode),
                    subtitle = stringResource(Res.string.welcome_cloakroom_hint),
                    icon = Icons.Default.Checkroom,
                    onClick = onCloakroomSelected,
                ),
            )
        }
        if (onPhotoBoothSelected != null) {
            add(
                CompactWelcomeMode(
                    title = stringResource(Res.string.photobooth_mode),
                    subtitle = stringResource(Res.string.welcome_photobooth_hint),
                    icon = Icons.Default.PhotoCamera,
                    onClick = onPhotoBoothSelected,
                ),
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(
                horizontal = if (isLandscape) 32.dp else 20.dp,
                vertical = if (isLandscape) 12.dp else 16.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            WideWelcomeBrand(
                appName = appName,
                fontFamily = welcomeFont,
                fontSizeSp = if (isLandscape) 34 else 46,
            )
            syncSlot()
        }

        if (modes.isNotEmpty()) {
            Text(
                text = stringResource(Res.string.welcome_desktop_tagline),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = welcomeFont,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                ),
                color = welcomeTaglineColor,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(if (isLandscape) 8.dp else 12.dp))
        }

        if (isLandscape) {
            Row(
                modifier = Modifier
                    .widthIn(max = compactWelcomeLandscapeRowMaxWidth(modes.size))
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                modes.forEach { mode ->
                    CompactWelcomeModeCard(
                        mode = mode,
                        fontFamily = welcomeFont,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                modes.forEach { mode ->
                    CompactWelcomeModeCard(
                        mode = mode,
                        fontFamily = welcomeFont,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        Spacer(Modifier.height(if (isLandscape) 4.dp else 12.dp))

        TextButton(
            onClick = onAdminSelected,
            colors = ButtonDefaults.textButtonColors(
                contentColor = welcomeAdminContentColor,
            ),
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(Res.string.admin_mode),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = welcomeFont,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                ),
            )
        }
    }
}

private class CompactWelcomeMode(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
private fun CompactWelcomeModeCard(
    mode: CompactWelcomeMode,
    fontFamily: FontFamily,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = tween(durationMillis = 160),
        label = "compactWelcomeModeCardScale",
    )
    val shape = RoundedCornerShape(20.dp)

    Row(
        modifier = modifier
            .graphicsLayer {
                if (scale != 1f) {
                    scaleX = scale
                    scaleY = scale
                }
            }
            .clip(shape)
            .background(if (isPressed) colorScheme.surfaceContainerHigh else colorScheme.surface)
            .border(
                width = 1.dp,
                color = if (isPressed) {
                    colorScheme.primary.copy(alpha = 0.35f)
                } else {
                    colorScheme.outline.copy(alpha = 0.28f)
                },
                shape = shape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = mode.onClick,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(colorScheme.primary.copy(alpha = if (isPressed) 0.14f else 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = mode.icon,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = mode.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.2.sp,
                ),
                color = colorScheme.onSurface,
            )
            Text(
                text = mode.subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.1.sp,
                    lineHeight = 17.sp,
                ),
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.9f),
            )
        }
    }
}

/** Name the drawn logo stands for; any other app name falls back to styled text. */
const val BRAND_APP_NAME = "NoctuList"

@Composable
fun WideWelcomeBrand(
    appName: String,
    fontFamily: FontFamily,
    fontSizeSp: Int = 58,
) {
    val colorScheme = MaterialTheme.colorScheme
    val splitAt = appName.indexOf("List").takeIf { it > 0 } ?: appName.length
    val lead = appName.substring(0, splitAt)
    val trail = appName.substring(splitAt)

    if (appName == BRAND_APP_NAME) {
        // The drawn logo stacks on two lines, so it stands about 2.6 text lines tall.
        BrandLogo(
            mark = BrandMark.NoctuList,
            modifier = Modifier.height((fontSizeSp * 2.6f).dp),
            contentDescription = appName,
        )
        return
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontStyle = FontStyle.Normal,
                        color = colorScheme.onSurface,
                        letterSpacing = 0.8.sp,
                    ),
                ) {
                    append(lead)
                }
                if (trail.isNotEmpty()) {
                    withStyle(
                        SpanStyle(
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.Light,
                            fontStyle = FontStyle.Italic,
                            color = colorScheme.primary,
                            letterSpacing = 2.4.sp,
                        ),
                    ) {
                        append(trail)
                    }
                }
            },
            style = MaterialTheme.typography.displayLarge.copy(
                fontFamily = fontFamily,
                fontSize = fontSizeSp.sp,
                lineHeight = (fontSizeSp + 4).sp,
            ),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(if (fontSizeSp >= 50) 16.dp else 10.dp))
        Box(
            modifier = Modifier
                .width(if (fontSizeSp >= 50) 56.dp else 40.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(colorScheme.primary.copy(alpha = 0.55f)),
        )
    }
}

@Composable
fun WideWelcomeModeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    emphasized: Boolean,
    fontFamily: FontFamily,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hoverEnabled: Boolean = false,
    subtitleMinLines: Int = 1,
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isHoveredRaw by interactionSource.collectIsHoveredAsState()
    val isHovered = hoverEnabled && isHoveredRaw
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.975f
            isHovered -> 1.015f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 160),
        label = "welcomeModeCardScale",
    )
    val shape = RoundedCornerShape(24.dp)

    val containerColor = when {
        emphasized && isHovered -> colorScheme.primary
        emphasized -> colorScheme.primaryContainer
        isHovered -> colorScheme.surfaceContainerHigh
        else -> colorScheme.surface
    }
    val contentColor = when {
        emphasized && isHovered -> colorScheme.onPrimary
        emphasized -> colorScheme.onPrimaryContainer
        else -> colorScheme.onSurface
    }
    val mutedColor = when {
        emphasized && isHovered -> colorScheme.onPrimary.copy(alpha = 0.82f)
        emphasized -> colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
        else -> colorScheme.onSurfaceVariant.copy(alpha = 0.9f)
    }
    val iconWellColor = when {
        emphasized && isHovered -> colorScheme.onPrimary.copy(alpha = 0.16f)
        emphasized -> colorScheme.primary.copy(alpha = 0.16f)
        isHovered -> colorScheme.primary.copy(alpha = 0.14f)
        else -> colorScheme.primary.copy(alpha = 0.10f)
    }
    val borderColor = when {
        emphasized && isHovered -> colorScheme.onPrimary.copy(alpha = 0.18f)
        emphasized -> colorScheme.primary.copy(alpha = 0.28f)
        isHovered -> colorScheme.primary.copy(alpha = 0.35f)
        else -> colorScheme.outline.copy(alpha = 0.28f)
    }

    Box(
        modifier = modifier
            .height(196.dp)
            .graphicsLayer {
                if (scale != 1f) {
                    scaleX = scale
                    scaleY = scale
                }
            }
            .then(
                if (isHovered) {
                    Modifier.shadow(
                        elevation = 10.dp,
                        shape = shape,
                        clip = false,
                        ambientColor = colorScheme.primary.copy(alpha = 0.12f),
                        spotColor = colorScheme.primary.copy(alpha = 0.18f),
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(containerColor)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .then(if (hoverEnabled) Modifier.hoverable(interactionSource) else Modifier)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(iconWellColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (emphasized && isHovered) contentColor else colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.3.sp,
                    ),
                    color = contentColor,
                )
                Text(
                    text = subtitle,
                    minLines = subtitleMinLines,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.15.sp,
                        lineHeight = 21.sp,
                    ),
                    color = mutedColor,
                )
            }
        }
    }
}

/**
 * Lines every wide card's subtitle reserves. With four cards a hint may wrap in one card and not in another, which
 * would shift that card's icon and title: all reserve two lines. With fewer cards the cards are wide enough.
 */
internal fun wideWelcomeSubtitleMinLines(cardCount: Int): Int = if (cardCount >= 4) 2 else 1

/** Max width of the landscape card row on the compact welcome screen. */
internal fun compactWelcomeLandscapeRowMaxWidth(cardCount: Int): Dp = if (cardCount >= 2) 960.dp else 320.dp
