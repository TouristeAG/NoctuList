package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.eventmanager.app.photobooth.LookRenderer
import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.PhotoComposer
import com.eventmanager.app.photobooth.PhotoFrame
import com.eventmanager.app.photobooth.PhotoFrameCodec
import com.eventmanager.app.photobooth.PhotoFrameOps
import com.eventmanager.app.photobooth.RenderQuality
import com.eventmanager.app.photobooth.ResolvedLook
import com.eventmanager.app.photobooth.camera.PHOTOBOOTH_PREVIEW_MAX_EDGE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

/** What the preview follows: the camera, the last picture kept still, or nothing at all. */
internal enum class BoothPreviewFeed { LIVE, STILL, OFF }

/**
 * The picture the booth's screens show of the camera. It belongs to the booth, not to one screen, so it goes on
 * living when the screen changes (capture, countdown, developing).
 */
@Stable
internal class BoothPreview {
    var image: ImageBitmap? by mutableStateOf(null)
        internal set

    private val _shot = MutableStateFlow<PhotoFrame?>(null)

    /** The shot that was just taken, shown in place of the camera until [releaseShot]. */
    val shot: StateFlow<PhotoFrame?> = _shot

    fun showShot(frame: PhotoFrame) { _shot.value = frame }

    fun releaseShot() { _shot.value = null }
}

/**
 * Renders the camera's [frames] with the look of the chosen camera, cropped to the shape of one shot of [mode] and
 * mirrored. The colours go through the same [LookRenderer] as the final photo, at preview quality.
 *
 * One frame is rendered at a time on a background thread; while a render runs only the newest camera frame is
 * kept, so the preview never falls behind the camera. With [BoothPreviewFeed.STILL] the camera is ignored and the
 * last picture stays; a shot handed to [BoothPreview.showShot] is shown in both.
 *
 * The last picture never outlives its group: it goes as soon as the camera has no frame (asleep, stopped, stalled),
 * with [BoothPreviewFeed.OFF], and when [group] changes (a session ended) unless a new frame replaces it within
 * [GROUP_CHANGE_GRACE_MS], so a live camera shows no black flash and a silent one shows nobody.
 */
@Composable
internal fun rememberBoothPreview(
    frames: StateFlow<PhotoFrame?>,
    look: ResolvedLook,
    mode: PhotoBoothMode,
    feed: BoothPreviewFeed,
    group: Int,
): BoothPreview {
    val preview = remember(frames) { BoothPreview() }
    val currentFeed by rememberUpdatedState(feed)
    val currentGroup by rememberUpdatedState(group)
    val imageGroup = remember(preview) { intArrayOf(group) }
    LaunchedEffect(preview, feed) {
        if (feed == BoothPreviewFeed.OFF) {
            preview.image = null
            preview.releaseShot()
        }
    }
    LaunchedEffect(preview, group) {
        delay(GROUP_CHANGE_GRACE_MS)
        if (imageGroup[0] != group) preview.image = null
    }
    val (aspectW, aspectH) = PhotoComposer.shotAspect(mode, look)
    val renderer = remember(look.look) { LookRenderer(look.look) }

    LaunchedEffect(preview, frames, renderer, aspectW, aspectH) {
        var seed = 0
        var shownShot: PhotoFrame? = null
        combine(frames, preview.shot) { live, shot -> live to shot }
            .conflate()
            .collect { (live, shot) ->
                if (live == null) {
                    preview.image = null
                    shownShot = null
                    return@collect
                }
                val feedNow = currentFeed
                val source = when {
                    feedNow == BoothPreviewFeed.OFF -> null
                    // A shot is rendered once, then stays until it is released.
                    shot != null -> shot.takeIf { it !== shownShot }
                    feedNow == BoothPreviewFeed.LIVE -> live
                    else -> null
                }
                if (shot == null) shownShot = null
                if (source == null) return@collect
                seed++
                val rendered = withContext(Dispatchers.Default) {
                    runCatching { renderPreview(source, renderer, aspectW, aspectH, seed) }.getOrNull()
                }
                // A render that ends after the camera went silent or the preview was switched off is not shown.
                if (rendered != null && frames.value != null && currentFeed != BoothPreviewFeed.OFF) {
                    preview.image = rendered
                    imageGroup[0] = currentGroup
                    if (source === shot) shownShot = shot
                }
            }
    }
    return preview
}

/** Draws [preview] on black, filling [modifier]. Only this redraws when a new frame arrives. */
@Composable
internal fun BoothPreviewImage(preview: BoothPreview, modifier: Modifier) {
    // The shot just taken lands like a print snapping out: it starts a little small and springs into place.
    val motion = com.eventmanager.app.ui.components.admin.adminMotionOn()
    val shot by preview.shot.collectAsState()
    val snapIn = remember { Animatable(1f) }
    LaunchedEffect(shot != null) {
        if (shot == null || !motion) return@LaunchedEffect
        snapIn.snapTo(0.93f)
        snapIn.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 380f))
    }
    Box(modifier.background(Color.Black)) {
        preview.image?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = snapIn.value; scaleY = snapIn.value },
            )
        }
    }
}

/** Time a new frame has to replace the picture of the group before, once a session ended. */
private const val GROUP_CHANGE_GRACE_MS = 400L

private fun renderPreview(raw: PhotoFrame, renderer: LookRenderer, aspectW: Int, aspectH: Int, seed: Int): ImageBitmap {
    // A shot is far larger than a preview frame; a preview frame comes back as it is.
    val small = PhotoFrameOps.scaleToMaxEdge(raw, PHOTOBOOTH_PREVIEW_MAX_EDGE)
    val cropped = PhotoFrameOps.centerCrop(small, aspectW, aspectH)
    val rendered = renderer.render(cropped, RenderQuality.PREVIEW, seed)
    return PhotoFrameCodec.toImageBitmap(PhotoFrameOps.mirror(rendered))
}
