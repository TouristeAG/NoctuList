package com.eventmanager.app.ui.screens.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.eventmanager.app.ui.components.admin.AdminDrawMillis
import com.eventmanager.app.ui.components.admin.AdminEasing
import com.eventmanager.app.ui.components.admin.AdminHoverScale
import com.eventmanager.app.ui.components.admin.AdminPressScale
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.RollingNumber
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.animatedCount
import kotlin.math.roundToInt

/** A block rises into place when the page opens, each one a little after the previous: the admin entrance. */
@Composable
internal fun Modifier.riseIn(order: Int): Modifier = this.adminEntrance(order)

/** Gives a little under the finger and lifts slightly under the pointer: the admin press. */
@Composable
internal fun Modifier.springy(interaction: InteractionSource, hoverScale: Float = AdminHoverScale): Modifier =
    this.adminPress(interaction, AdminPressScale, hoverScale)

/**
 * Progress of a bar towards [target], filling from empty the first time, then gliding: the same
 * timing as [com.eventmanager.app.ui.components.admin.animatedProgress]. Returned as a lambda so
 * it can be read while drawing only.
 */
@Composable
internal fun rememberFill(target: Float): () -> Float {
    val motion = adminMotionOn()
    val fill = remember { Animatable(if (motion) 0f else target) }
    LaunchedEffect(target, motion) {
        if (motion) fill.animateTo(target, tween(AdminDrawMillis, easing = AdminEasing)) else fill.snapTo(target)
    }
    return { fill.value }
}

/** A figure that counts up to its value, and glides to the next one when the data changes. */
@Composable
internal fun CountUp(value: Double, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, format: (Double) -> String = { it.roundToInt().toString() }) {
    val shown = animatedCount(value)
    // The animation runs on a float: show the exact value once it has landed.
    val now = if (kotlin.math.abs(shown - value) < 1e-3) value else shown
    Text(format(now), modifier.clearAndSetSemantics { contentDescription = format(value) }, color = color, style = style.copy(fontFeatureSettings = "tnum"), maxLines = 1)
}

/**
 * Text that rolls up or down when it changes, for the clock and the counter. A plain number rolls
 * as a whole like every admin count; other text (the clock) rolls only the characters that changed.
 */
@Composable
internal fun RollingText(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, up: Boolean = true) {
    val motion = adminMotionOn()
    val tabular = style.copy(fontFeatureSettings = "tnum")
    val number = text.toIntOrNull()
    if (number != null) {
        RollingNumber(
            number,
            modifier.clipToBounds().clearAndSetSemantics { contentDescription = text },
            style = tabular,
            fontWeight = style.fontWeight ?: FontWeight.Normal,
            color = color,
        )
        return
    }
    Row(modifier.clearAndSetSemantics { contentDescription = text }, verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { i, char ->
            // Counted from the right, so units stay units when a digit is added.
            key(text.length - i) {
                if (!motion) {
                    Text(char.toString(), color = color, style = tabular)
                } else {
                    AnimatedContent(
                        targetState = char,
                        transitionSpec = {
                            // Same roll as RollingNumber.
                            val sign = if (up) 1 else -1
                            (slideInVertically(tween(220, easing = AdminEasing)) { it * sign } + fadeIn(tween(220))) togetherWith
                                (slideOutVertically(tween(180)) { -it * sign } + fadeOut(tween(160)))
                        },
                        modifier = Modifier.clipToBounds(),
                        label = "rolling",
                    ) { Text(it.toString(), color = color, style = tabular) }
                }
            }
        }
    }
}
