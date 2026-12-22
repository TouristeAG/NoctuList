package com.eventmanager.app.ui.components.settings.nav

import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.ui.components.admin.AdminEasing

/**
 * Where the anchored blocks of the page on screen sit inside its scrolling column, so a click on a
 * sub-category can scroll to its block.
 */
class SettingsAnchorRegistry {
    private var content: LayoutCoordinates? = null
    private val anchors = mutableMapOf<SettingsChildId, LayoutCoordinates>()

    internal fun setContent(coordinates: LayoutCoordinates) {
        content = coordinates
    }

    internal fun setAnchor(id: SettingsChildId, coordinates: LayoutCoordinates) {
        anchors[id] = coordinates
    }

    /** Distance in pixels from the top of the scrolling content to the block, once both are laid out. */
    fun offsetOf(id: SettingsChildId): Int? {
        val root = content?.takeIf { it.isAttached } ?: return null
        val anchor = anchors[id]?.takeIf { it.isAttached } ?: return null
        return root.localPositionOf(anchor, Offset.Zero).y.toInt()
    }

    /**
     * Scrolls [scrollState] so the block sits just under the top edge. The block may not be laid out
     * yet when its page has just been opened, so this waits a few frames for it.
     */
    suspend fun scrollTo(id: SettingsChildId, scrollState: ScrollState, animated: Boolean, topMarginPx: Int = 0) {
        var offset = offsetOf(id)
        var frames = 0
        while (offset == null && frames < MAX_WAIT_FRAMES) {
            withFrameNanos { }
            offset = offsetOf(id)
            frames++
        }
        val target = ((offset ?: return) - topMarginPx).coerceAtLeast(0)
        // A block that has just opened makes the page longer one frame later: wait for that room.
        frames = 0
        while (scrollState.maxValue < target && frames < MAX_WAIT_FRAMES) {
            withFrameNanos { }
            frames++
        }
        if (animated) {
            scrollState.animateScrollTo(target, tween(SETTINGS_SCROLL_MS, easing = AdminEasing))
        } else {
            scrollState.scrollTo(target)
        }
    }

    private companion object {
        const val MAX_WAIT_FRAMES = 30
    }
}

val LocalSettingsAnchors = compositionLocalOf<SettingsAnchorRegistry?> { null }

/** Put on the scrolling column of a page, after `verticalScroll`. */
fun Modifier.settingsAnchorContent(registry: SettingsAnchorRegistry): Modifier =
    onGloballyPositioned { registry.setContent(it) }

/** Marks a block as the target of a sub-category. Does nothing outside a settings page. */
@Composable
fun Modifier.settingsAnchor(id: SettingsChildId): Modifier {
    val registry = LocalSettingsAnchors.current ?: return this
    return onGloballyPositioned { registry.setAnchor(id, it) }
}

/** The small title that starts an anchored block inside a page. */
@Composable
fun SettingsAnchorHeader(id: SettingsChildId, modifier: Modifier = Modifier) {
    Text(
        text = settingsChildTitle(id),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.settingsAnchor(id).padding(top = 6.dp, bottom = 2.dp),
    )
}
