package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.billetterie_cover_validated_n
import com.eventmanager.app.resources.billetterie_word_validated
import com.eventmanager.app.ui.components.SwipeDoneOnDark
import com.eventmanager.app.ui.components.admin.AdminEasing
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.positiveColor
import org.jetbrains.compose.resources.stringResource
import kotlin.math.hypot
import kotlin.math.max

/** One validated entry to celebrate: who, how many people, when. */
@Immutable
class EntrySuccess(val name: String, val people: Int, val at: Long, internal val id: Long, internal val origin: Offset? = null)

/**
 * Drives the green cover of a fiche or a verdict. [play] it right where the entry is confirmed; it
 * goes away by itself (or on a tap), and the container then shows its new state underneath.
 */
@Stable
class EntryCoverState {
    var current by mutableStateOf<EntrySuccess?>(null)
        private set

    /** Where the last touch or click was in the host, so the green grows from the swipe thumb. */
    internal var lastPointer: Offset? = null
    private var seq = 0L

    fun play(name: String, people: Int = 1, at: Long = System.currentTimeMillis()) {
        // The touch that confirmed is used once: a later keyboard confirm grows from the bottom centre.
        current = EntrySuccess(name, people.coerceAtLeast(1), at, ++seq, lastPointer)
        lastPointer = null
    }

    fun dismiss() {
        current = null
    }
}

@Composable
fun rememberEntryCoverState(): EntryCoverState = remember { EntryCoverState() }

/**
 * A box that holds a fiche or a verdict and draws the cover over the whole of it while
 * [state] has an entry to show. Give it the container's shape (clip) so the cover follows it.
 */
@Composable
fun EntryCoverHost(
    state: EntryCoverState,
    modifier: Modifier = Modifier,
    onDark: Boolean = false,
    discSize: Dp = 120.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier.pointerInput(state) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.lastOrNull()?.let { state.lastPointer = it.position }
                }
            }
        },
    ) {
        content()
        val shown = state.current
        if (shown != null) {
            key(shown.id) {
                EntrySuccessCover(
                    success = shown,
                    origin = shown.origin,
                    onDark = onDark,
                    discSize = discSize,
                    onFinished = { if (state.current?.id == shown.id) state.dismiss() },
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
    }
}

/** Length of the whole cover, fade out included. */
internal const val EntryCoverMillis = 1600

/** How far each part of the cover is at [ms] (0..1 each); [alpha] is the whole cover's opacity. */
internal class CoverFrame(val reveal: Float, val disc: Float, val check: Float, val text: Float, val alpha: Float)

/**
 * The cover's timeline: the green grows (0-380 ms), the white disc pops (180-560), the check is
 * drawn (420-760), the words rise in (620-920), then it holds and fades out over the last 260 ms.
 * Without motion everything is there from the start and the cover leaves at the end without a fade.
 */
internal fun coverFrame(ms: Float, motion: Boolean, total: Int = EntryCoverMillis): CoverFrame {
    if (!motion) return CoverFrame(1f, 1f, 1f, 1f, if (ms < total) 1f else 0f)
    fun phase(from: Float, to: Float) = ((ms - from) / (to - from)).coerceIn(0f, 1f)
    val fadeFrom = (total - 260).toFloat()
    return CoverFrame(
        reveal = AdminEasing.transform(phase(0f, 380f)),
        disc = backOut(phase(180f, 560f)),
        check = AdminEasing.transform(phase(420f, 760f)),
        text = AdminEasing.transform(phase(620f, 920f)),
        alpha = 1f - phase(fadeFrom, total.toFloat()),
    )
}

/** An ease out that overshoots a little and settles, like a soft spring. */
private fun backOut(t: Float): Float {
    if (t <= 0f) return 0f
    if (t >= 1f) return 1f
    val s = 1.9f
    val u = t - 1f
    return u * u * ((s + 1f) * u + s) + 1f
}

/**
 * The cover itself: the green grows as a circle from [origin] (the bottom centre when unknown), a
 * white disc pops with a check drawn in it, then "Entrée validée" (or "N entrées validées") and
 * "Full Name · HH:MM". A tap skips it. [durationMillis] is only changed by the render tests.
 */
@Composable
fun EntrySuccessCover(
    success: EntrySuccess,
    origin: Offset?,
    onDark: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    discSize: Dp = 120.dp,
    durationMillis: Int = EntryCoverMillis,
) {
    val motion = adminMotionOn()
    val latestFinished by rememberUpdatedState(onFinished)
    val clock = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        // A frame clock timeline (not delay()), so it also runs in the still render tests.
        clock.animateTo(durationMillis.toFloat(), tween(durationMillis, easing = LinearEasing))
        latestFinished()
    }
    val frame = coverFrame(clock.value, motion, durationMillis)
    val green = if (onDark) SwipeDoneOnDark else positiveColor()
    val title = if (success.people > 1) {
        stringResource(Res.string.billetterie_cover_validated_n, success.people)
    } else {
        stringResource(Res.string.billetterie_word_validated)
    }
    val subtitle = "${success.name} · ${billeterieEntryTime(success.at)}"
    Box(
        modifier
            .graphicsLayer { alpha = frame.alpha }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { latestFinished() }
            .drawBehind {
                val o = origin ?: Offset(size.width / 2f, size.height * 0.85f)
                val far = max(
                    max(hypot(o.x, o.y), hypot(size.width - o.x, o.y)),
                    max(hypot(o.x, size.height - o.y), hypot(size.width - o.x, size.height - o.y)),
                )
                if (frame.reveal >= 1f) drawRect(green) else drawCircle(green, radius = far * frame.reveal, center = o)
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier
                    .size(discSize)
                    .graphicsLayer { scaleX = frame.disc; scaleY = frame.disc }
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                DrawnCheck(frame.check, green, Modifier.size(discSize * 0.5f))
            }
            Spacer(Modifier.height(24.dp))
            Column(
                Modifier.graphicsLayer {
                    alpha = frame.text
                    translationY = (1f - frame.text) * 18.dp.toPx()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.92f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A check stroke drawn up to [progress] of its length. */
@Composable
private fun DrawnCheck(progress: Float, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.08f, h * 0.54f)
            lineTo(w * 0.38f, h * 0.82f)
            lineTo(w * 0.94f, h * 0.2f)
        }
        val shown = if (progress >= 1f) {
            path
        } else {
            val measure = PathMeasure().apply { setPath(path, false) }
            Path().also { measure.getSegment(0f, measure.length * progress, it, true) }
        }
        if (progress > 0f) {
            drawPath(shown, color, style = Stroke(width = w * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
