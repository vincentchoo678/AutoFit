package com.autofit.presentation.summary

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.workout.BestSet
import com.autofit.domain.workout.ExerciseSessionSummary
import com.autofit.domain.workout.SessionEffort
import com.autofit.domain.workout.WorkoutSessionSummary
import com.autofit.presentation.theme.AutoFitTheme
import com.autofit.presentation.workout.SummaryContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// Completion animation timeline (UI timing, so these live here and not in AutoFitConstants), in milliseconds:
//   0-600 ring draws, 600-850 check draws, 850-1500 ring+check shrink up and fade while the summary staggers in.
const val RING_END_MS = 600f
const val CHECK_END_MS = 850f
const val COMPLETION_END_MS = 1500f
const val REVEAL_STAGGER_MS = 60f
const val REVEAL_DURATION_MS = 450f
/** The count-up fills the settle phase exactly, so it is complete when the clock ends (never short of the total). */
const val COUNT_UP_MS = COMPLETION_END_MS - CHECK_END_MS
private const val RING_DP = 64
private const val RING_STROKE_DP = 3
private const val REVEAL_SLIDE_DP = 16
private const val SETTLE_SCALE = 0.5f
/** Where the ring settles: this far below the top of the screen (the header position). */
private const val SETTLE_TOP_DP = 72

private val CountUpEasing = CubicBezierEasing(0f, 0f, 0.2f, 1f) // ease-out

private fun clamp01(x: Float) = x.coerceIn(0f, 1f)

/** Ring sweep in degrees at [timeMs] (0 -> 360 over the first 600 ms, FastOutSlowIn). */
fun ringSweepDegrees(timeMs: Float): Float = 360f * FastOutSlowInEasing.transform(clamp01(timeMs / RING_END_MS))

/** How much of the check mark is drawn (0..1) between 600 and 850 ms. */
fun checkProgress(timeMs: Float): Float = clamp01((timeMs - RING_END_MS) / (CHECK_END_MS - RING_END_MS))

/** 0..1 across the shrink/fade phase (850-1500 ms). */
fun settleProgress(timeMs: Float): Float = clamp01((timeMs - CHECK_END_MS) / (COMPLETION_END_MS - CHECK_END_MS))

/** 0..1 reveal of the [index]-th summary section: staggered 60 ms apart, starting when the settle phase starts. */
fun revealProgress(timeMs: Float, index: Int): Float =
    FastOutSlowInEasing.transform(clamp01((timeMs - CHECK_END_MS - index * REVEAL_STAGGER_MS) / REVEAL_DURATION_MS))

/** Progress 0..1 of the volume count-up (the whole settle phase: 850-1500 ms). */
fun countUpProgress(timeMs: Float): Float = clamp01((timeMs - CHECK_END_MS) / COUNT_UP_MS)

/** Ease-out count-up: 0 at progress 0, exactly [total] at progress 1, never decreasing. */
fun countUpValue(progress: Float, total: Float): Float = total * CountUpEasing.transform(clamp01(progress))

/** "1 new PR" / "3 new PRs"; null (chip hidden) when there is none. */
fun prChipText(count: Int): String? = when {
    count <= 0 -> null
    count == 1 -> "1 new PR"
    else -> "$count new PRs"
}

/**
 * Reduced motion: an animator duration scale of 0 (Developer options, or the accessibility "Remove animations")
 * skips straight to the final state. A workout that already played its animation never plays it again.
 */
fun completionStartsAnimated(animatorDurationScale: Float, alreadyPlayed: Boolean): Boolean =
    !alreadyPlayed && animatorDurationScale > 0f

/** One clock for the whole animation; everything is derived from [timeMs], so a skip is just a jump to the end. */
@Stable
class CompletionClock internal constructor(
    private val anim: Animatable<Float, *>,
    private val scope: CoroutineScope
) {
    val timeMs: Float get() = anim.value
    val finished: Boolean by derivedStateOf { anim.value >= COMPLETION_END_MS }

    fun skip() {
        scope.launch { anim.snapTo(COMPLETION_END_MS) }
    }
}

/** [animate] false = the clock starts at the end (final state, nothing plays). [onStarted] runs once when it plays. */
@Composable
fun rememberCompletionClock(animate: Boolean, onStarted: () -> Unit): CompletionClock {
    val scope = rememberCoroutineScope()
    val anim = remember { Animatable(if (animate) 0f else COMPLETION_END_MS) }
    val view = LocalView.current
    LaunchedEffect(Unit) {
        if (!animate) return@LaunchedEffect
        onStarted()
        launch {
            // One confirm haptic when the check completes; a skip jumps to the very end and stays silent.
            val reached = snapshotFlow { anim.value }.first { it >= CHECK_END_MS }
            if (reached < COMPLETION_END_MS) confirmHaptic(view)
        }
        anim.animateTo(COMPLETION_END_MS, tween(COMPLETION_END_MS.toInt(), easing = LinearEasing))
    }
    return remember { CompletionClock(anim, scope) }
}

private fun confirmHaptic(view: View) {
    val type = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
    view.performHapticFeedback(type)
}

/** Fades/slides a summary section in; [clock] null = final state (previews, reduced motion). */
fun Modifier.completionReveal(clock: CompletionClock?, index: Int): Modifier =
    if (clock == null) this else graphicsLayer {
        val p = revealProgress(clock.timeMs, index)
        alpha = p
        translationY = (1f - p) * REVEAL_SLIDE_DP.dp.toPx()
    }

/** The ring and check mark. Draws centred, then shrinks up toward the header while fading out. */
@Composable
fun CompletionRing(clock: CompletionClock, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val travelPx = with(density) { (maxHeight / 2 - SETTLE_TOP_DP.dp).toPx() }.coerceAtLeast(0f)
        val colors = AutoFitTheme.colors
        Canvas(
            Modifier
                .align(Alignment.Center)
                .size(RING_DP.dp)
                .graphicsLayer {
                    val settle = settleProgress(clock.timeMs)
                    alpha = 1f - settle
                    scaleX = 1f - (1f - SETTLE_SCALE) * settle
                    scaleY = scaleX
                    translationY = -travelPx * settle
                }
        ) {
            val stroke = RING_STROKE_DP.dp.toPx()
            val inset = stroke / 2
            val t = clock.timeMs
            drawArc(
                color = colors.Ink,
                startAngle = -90f, // 12 o'clock, clockwise
                sweepAngle = ringSweepDegrees(t),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            val check = checkProgress(t)
            if (check > 0f) {
                val full = Path().apply {
                    moveTo(size.width * 0.30f, size.height * 0.52f)
                    lineTo(size.width * 0.44f, size.height * 0.66f)
                    lineTo(size.width * 0.72f, size.height * 0.36f)
                }
                val measure = PathMeasure().apply { setPath(full, false) }
                val part = Path()
                measure.getSegment(0f, measure.length * check, part, true)
                drawPath(part, colors.Ink, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** Ink "<n> new PR(s)" chip. Pops in (0.85 -> 1 with a slight overshoot) once the animation is done. */
@Composable
fun PrChip(count: Int, clock: CompletionClock?, modifier: Modifier = Modifier) {
    val text = prChipText(count) ?: return
    val alreadyFinished = remember { clock == null || clock.finished }
    val reached = clock == null || clock.finished
    val scale = remember { Animatable(if (alreadyFinished) 1f else 0.85f) }
    LaunchedEffect(reached) {
        if (reached && !alreadyFinished) scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
    }
    Box(
        modifier
            .graphicsLayer {
                alpha = if (reached) 1f else 0f
                scaleX = scale.value
                scaleY = scale.value
            }
            .background(AutoFitTheme.colors.Ink, RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = AutoFitTheme.colors.OnInk)
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun CompletionFinalStatePreview() {
    AutoFitTheme {
        SummaryContent(
            summary = WorkoutSessionSummary(
                workoutId = 1, routineDayName = "Push A", completedAtMillis = 0L, durationSeconds = 3_120,
                totalSets = 14, totalVolumeKg = 2_340f,
                exercises = listOf(
                    ExerciseSessionSummary("Barbell Bench Press", 4, BestSet(84f, 8), 2_000f),
                    ExerciseSessionSummary("Overhead Press", 3, BestSet(47.5f, 8), 800f)
                ),
                effort = SessionEffort(2f, 2.1f, 0.1f, ReadinessLevel.GREEN)
            ),
            onDone = {},
            prCount = 2
        )
    }
}
