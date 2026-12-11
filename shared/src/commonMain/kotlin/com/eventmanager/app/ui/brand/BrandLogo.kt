package com.eventmanager.app.ui.brand

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp

/** Width over height of the mark's tight box. */
val BrandMark.aspectRatio: Float get() = (right - left) / (bottom - top)

private class BrandMarkGeometry(val base: Path, val accent: Path)

private fun BrandMark.geometry() = BrandMarkGeometry(
    base = PathParser().parsePathString(basePath).toPath(),
    accent = PathParser().parsePathString(accentPath).toPath(),
)

/**
 * The brand logo drawn in two colours. By default it follows the active theme: the base
 * letters take the text colour and the accent letters the primary colour.
 * Give it one bounded dimension (usually a height); the other follows the mark's ratio.
 */
@Composable
fun BrandLogo(
    mark: BrandMark,
    modifier: Modifier = Modifier,
    baseColor: Color = MaterialTheme.colorScheme.onSurface,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    contentDescription: String? = null,
) {
    val geometry = remember(mark) { mark.geometry() }
    val described = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    Canvas(modifier.aspectRatio(mark.aspectRatio).then(described)) {
        val markWidth = mark.right - mark.left
        val markHeight = mark.bottom - mark.top
        val scale = minOf(size.width / markWidth, size.height / markHeight)
        withTransform({
            translate((size.width - markWidth * scale) / 2f, (size.height - markHeight * scale) / 2f)
            scale(scale, scale, pivot = Offset.Zero)
            translate(-mark.left, -mark.top)
        }) {
            drawPath(geometry.base, baseColor)
            drawPath(geometry.accent, accentColor)
        }
    }
}

/** A launcher icon choice as it looks on a home screen: rounded plate with the N mark. */
@Composable
fun BrandIconTile(
    style: BrandIconStyle,
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.24f))
            .background(Color(style.background)),
        contentAlignment = Alignment.Center,
    ) {
        BrandLogo(
            mark = BrandMark.NoctuListIcon,
            modifier = Modifier.fillMaxSize().padding(size * 0.17f),
            baseColor = Color(style.base),
            accentColor = Color(style.accent),
            contentDescription = contentDescription,
        )
    }
}
