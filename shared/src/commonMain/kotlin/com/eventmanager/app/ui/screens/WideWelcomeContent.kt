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

/**
 * Lines every wide card's subtitle reserves. With four cards a hint may wrap in one card and not in another, which
 * would shift that card's icon and title: all reserve two lines. With fewer cards the cards are wide enough.
 */
internal fun wideWelcomeSubtitleMinLines(cardCount: Int): Int = if (cardCount >= 4) 2 else 1

/** Max width of the landscape card row on the compact welcome screen. */
internal fun compactWelcomeLandscapeRowMaxWidth(cardCount: Int): Dp = if (cardCount >= 2) 960.dp else 320.dp
