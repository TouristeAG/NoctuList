package com.eventmanager.app.ui.setup

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.ui.brand.BrandLogo
import com.eventmanager.app.ui.brand.BrandMark
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminChevronRotation
import com.eventmanager.app.ui.components.admin.adminContentSize
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMutedColor
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.adminTween
import com.eventmanager.app.ui.components.admin.panelEnter
import com.eventmanager.app.ui.components.admin.panelExit
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.popOn
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.components.admin.positiveContainerColor

/** How much room the setup has: drives the rail, the grids and the button bar. */
enum class SetupLayout { Phone, Tablet, Wide }

fun setupLayoutFor(width: Dp): SetupLayout = when {
    width >= 1000.dp -> SetupLayout.Wide
    width >= 600.dp -> SetupLayout.Tablet
    else -> SetupLayout.Phone
}

/** One entry of the step rail. */
data class SetupRailItem(val label: String, val icon: ImageVector)

/** The app logo on a soft halo, as on the welcome and final pages. */
@Composable
fun SetupLogoHalo(size: Dp = 76.dp) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(size * 1.9f)
            .background(
                Brush.radialGradient(
                    listOf(scheme.primary.copy(alpha = 0.22f), scheme.primary.copy(alpha = 0.06f), Color.Transparent),
                ),
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        BrandLogo(
            mark = BrandMark.NoctuListIcon,
            modifier = Modifier.size(size),
            baseColor = scheme.onSurface,
            accentColor = scheme.primary,
        )
    }
}

/**
 * The step list on wide screens: logo on top, then each step with a check once done, a filled
 * dot for the current one and a thin line between them.
 */
@Composable
fun SetupStepRail(items: List<SetupRailItem>, current: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    GlassCard(modifier) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 26.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BrandLogo(BrandMark.NoctuListIcon, Modifier.size(30.dp))
                Text("NoctuList", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(30.dp))
            items.forEachIndexed { index, item ->
                val done = index < current
                val active = index == current
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        RailDot(done = done, active = active, number = index + 1)
                        if (index < items.lastIndex) {
                            val lineColor by animateColorAsState(
                                if (done) scheme.primary.copy(alpha = 0.55f) else adminBorderColor(),
                                adminTween(300),
                                label = "railLine",
                            )
                            Box(Modifier.padding(vertical = 3.dp).width(2.dp).height(22.dp).background(lineColor, RoundedCornerShape(1.dp)))
                        }
                    }
                    Text(
                        item.label,
                        modifier = Modifier.padding(top = 3.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = when {
                            active -> scheme.onSurface
                            done -> scheme.onSurface.copy(alpha = 0.8f)
                            else -> adminMutedColor()
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun RailDot(done: Boolean, active: Boolean, number: Int) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(
        when {
            done -> scheme.primary
            active -> scheme.primaryContainer
            else -> Color.Transparent
        },
        adminTween(260),
        label = "railDot",
    )
    Surface(
        modifier = Modifier.size(26.dp).popOn(done),
        shape = CircleShape,
        color = container,
        border = if (!done && !active) BorderStroke(1.5.dp, adminBorderColor()) else if (active) BorderStroke(2.dp, scheme.primary) else null,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (done) {
                Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = scheme.onPrimary)
            } else {
                Text(
                    number.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (active) scheme.onPrimaryContainer else adminMutedColor(),
                )
            }
        }
    }
}

/** Phones and tablets: one short bar per step, filled up to the current one. */
@Composable
fun SetupSegmentedProgress(total: Int, current: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(total) { index ->
            val fill by animateFloatAsState(if (index <= current) 1f else 0f, adminTween(320), label = "segment")
            Box(
                Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(scheme.onSurface.copy(alpha = 0.12f)),
            ) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(scheme.primary, RoundedCornerShape(2.dp)))
            }
        }
    }
}

/** Title (and an optional line) at the top of a step page. */
@Composable
fun SetupPageTitle(title: String, body: String? = null, centered: Boolean = false) {
    val align = if (centered) TextAlign.Center else TextAlign.Start
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = align)
        if (!body.isNullOrBlank()) {
            Text(body, style = MaterialTheme.typography.bodyMedium, color = adminMutedColor(), textAlign = align)
        }
    }
}

/** Small uppercase-free section label inside a page. */
@Composable
fun SetupSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/** A large selectable tile: icon in a rounded square, title, one line, optional chip, a check. */
@Composable
fun SetupChoiceTile(
    selected: Boolean,
    title: String,
    body: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    chip: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val border by animateColorAsState(if (selected) scheme.primary else adminBorderColor(), adminTween(220), label = "tileBorder")
    val container by animateColorAsState(
        if (selected) scheme.primaryContainer.copy(alpha = 0.45f) else adminFieldColor(),
        adminTween(220),
        label = "tileColor",
    )
    Surface(
        onClick = onClick,
        modifier = modifier.adminPress(interaction),
        shape = AdminShapes.row,
        color = container,
        border = BorderStroke(if (selected) 2.dp else 1.dp, border),
        interactionSource = interaction,
    ) {
        Row(
            Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(44.dp).background(scheme.primary.copy(alpha = if (selected) 0.2f else 0.12f), AdminShapes.tile),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = scheme.primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (chip != null) {
                        Surface(shape = AdminShapes.pill, color = scheme.primary.copy(alpha = 0.14f)) {
                            Text(
                                chip,
                                Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.primary,
                            )
                        }
                    }
                }
                Text(body, style = MaterialTheme.typography.bodySmall, color = adminMutedColor())
            }
            SelectionMark(selected)
        }
    }
}

@Composable
fun SelectionMark(selected: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.size(22.dp).popOn(selected),
        shape = CircleShape,
        color = if (selected) scheme.primary else Color.Transparent,
        border = if (selected) null else BorderStroke(1.5.dp, adminBorderColor()),
    ) {
        if (selected) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Check, null, Modifier.size(14.dp), tint = scheme.onPrimary)
            }
        }
    }
}

/** A language button: code badge, name, check when picked. */
@Composable
fun SetupLanguageButton(code: String, label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val border by animateColorAsState(if (selected) scheme.primary else adminBorderColor(), adminTween(220), label = "langBorder")
    val container by animateColorAsState(
        if (selected) scheme.primaryContainer.copy(alpha = 0.5f) else adminFieldColor(),
        adminTween(220),
        label = "langColor",
    )
    Surface(
        onClick = onClick,
        modifier = modifier.adminPress(interaction),
        shape = AdminShapes.row,
        color = container,
        border = BorderStroke(if (selected) 2.dp else 1.dp, border),
        interactionSource = interaction,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .background(if (selected) scheme.primary else scheme.onSurface.copy(alpha = 0.08f), AdminShapes.tile),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    code,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) scheme.onPrimary else scheme.onSurface,
                )
            }
            Text(
                label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (selected) {
                Icon(Icons.Default.Check, null, Modifier.size(18.dp).popOn(selected), tint = scheme.primary)
            }
        }
    }
}

/**
 * One task of the Google Sheets page: a numbered circle that turns into a check, the title, a
 * short "done" line, and the guide that opens below.
 */
@Composable
fun SetupTaskCard(
    number: Int,
    title: String,
    done: Boolean,
    doneLabel: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()
    Surface(
        shape = AdminShapes.row,
        color = adminFieldColor(),
        border = BorderStroke(1.dp, if (expanded) scheme.primary.copy(alpha = 0.5f) else adminBorderColor()),
        modifier = Modifier.fillMaxWidth().adminContentSize(),
    ) {
        Column {
            Surface(onClick = onToggle, color = Color.Transparent) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(28.dp).popOn(done),
                        shape = CircleShape,
                        color = if (done) positiveContainerColor() else scheme.primary.copy(alpha = 0.14f),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (done) {
                                Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = positiveColor())
                            } else {
                                Text(number.toString(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = scheme.primary)
                            }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        if (done) {
                            Text(doneLabel, style = MaterialTheme.typography.bodySmall, color = positiveColor())
                        }
                    }
                    Icon(
                        Icons.Default.ExpandMore,
                        null,
                        Modifier.rotate(adminChevronRotation(expanded)),
                        tint = adminMutedColor(),
                    )
                }
            }
            AnimatedVisibility(visible = expanded, enter = panelEnter(motion), exit = panelExit(motion)) {
                Column(
                    Modifier.fillMaxWidth().padding(start = 54.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            }
        }
    }
}

/** A lettered sub-step of a guide: "a", title, explanation. */
@Composable
fun SetupGuideLine(letter: String, title: String, body: String? = null) {
    val scheme = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(22.dp).background(scheme.onSurface.copy(alpha = 0.07f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(letter, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = adminMutedColor())
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            if (!body.isNullOrBlank()) {
                Text(body, style = MaterialTheme.typography.bodySmall, color = adminMutedColor())
            }
        }
    }
}

/**
 * The square camera of the join page. The scanner view draws the app's own white viewfinder;
 * this adds a short hint at the bottom.
 */
@Composable
fun SetupCameraFrame(hint: String, modifier: Modifier = Modifier, camera: @Composable () -> Unit) {
    Box(
        modifier.clip(AdminShapes.panel).background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        camera()
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
            shape = AdminShapes.pill,
            color = Color.Black.copy(alpha = 0.55f),
            contentColor = Color.White,
        ) {
            Text(hint, Modifier.padding(horizontal = 12.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** A summary line of the final page: label on the left, value on the right. */
@Composable
fun SetupSummaryRow(icon: ImageVector, label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = adminMutedColor())
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Lays [count] cells out in rows of [columns], each cell the same width. */
@Composable
fun SetupGrid(count: Int, columns: Int, spacing: Dp = 10.dp, cell: @Composable (Int, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        (0 until count).chunked(columns.coerceAtLeast(1)).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(spacing), modifier = Modifier.fillMaxWidth()) {
                row.forEach { index -> cell(index, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** For callers that only need the width class of their own box. */
@Composable
fun SetupBoxWithLayout(modifier: Modifier = Modifier, content: @Composable (SetupLayout) -> Unit) {
    BoxWithConstraints(modifier) { content(setupLayoutFor(maxWidth)) }
}
