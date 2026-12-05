package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withContext

/**
 * The live camera with the look of the chosen camera, cropped to the shape of one shot of [mode] and mirrored.
 * The colours go through the same [LookRenderer] as the final photo, at preview quality.
 *
 * One frame is rendered at a time on a background thread; while a render runs only the newest camera frame is
 * kept, so the preview never falls behind the camera.
 */
@Composable
fun PhotoBoothPreview(frame: PhotoFrame?, look: ResolvedLook, mode: PhotoBoothMode, modifier: Modifier) {
    val latest by rememberUpdatedState(frame)
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    val (aspectW, aspectH) = PhotoComposer.shotAspect(mode, look)
    val renderer = remember(look.look) { LookRenderer(look.look) }

    LaunchedEffect(renderer, aspectW, aspectH) {
        var seed = 0
        snapshotFlow { latest }
            .filterNotNull()
            .conflate()
            .collect { raw ->
                seed++
                val rendered = withContext(Dispatchers.Default) {
                    runCatching { renderPreview(raw, renderer, aspectW, aspectH, seed) }.getOrNull()
                }
                if (rendered != null) image = rendered
            }
    }

    Box(modifier.background(Color.Black)) {
        image?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun renderPreview(raw: PhotoFrame, renderer: LookRenderer, aspectW: Int, aspectH: Int, seed: Int): ImageBitmap {
    val cropped = PhotoFrameOps.centerCrop(raw, aspectW, aspectH)
    val rendered = renderer.render(cropped, RenderQuality.PREVIEW, seed)
    return PhotoFrameCodec.toImageBitmap(PhotoFrameOps.mirror(rendered))
}
