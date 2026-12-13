package com.ottertondev.onebuds.wear.ui

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ottertondev.onebuds.wear.ui.theme.OneBudsColors
import kotlin.math.floor

/**
 * Samsung-style four-dot buds loading spinner matching Figma nodes `40:17` and `39:267`.
 *
 * One shared 3.2 s timeline drives all four dots in lockstep: they spiral inward to the
 * centre, pause briefly with the green dot on top, fan back out, and orbit clockwise.
 * When system animations are disabled (`ANIMATOR_DURATION_SCALE == 0`), it renders at
 * the resting four-dot frame without animating.
 */
@Composable
fun BudsLoadingSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
    orbitFraction: Float = 15f / 51f,
    dotFraction: Float = 10.5f / 51f,
) {
    val context = LocalContext.current
    val animationsEnabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) > 0f
        }.getOrDefault(true)
    }

    val progress = if (animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "budsSpinner")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = CYCLE_DURATION_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase",
        )
        animated
    } else {
        0f
    }

    Canvas(modifier = modifier.size(size)) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val orbitRadius = this.size.minDimension * orbitFraction
        val dotRadius = (this.size.minDimension * dotFraction) / 2f

        val (nx, ny) = sampleNormalizedOrbit(progress)
        val dx = nx * orbitRadius
        val dy = ny * orbitRadius

        // Draw blue dots first, green dot last so the centre convergence shows green on top.
        drawPath(
            path = Path().apply { addOval(Rect(center = center + Offset(dx, dy), radius = dotRadius)) },
            color = OneBudsColors.SpinnerBlue,
        )
        drawPath(
            path = Path().apply { addOval(Rect(center = center + Offset(-dy, dx), radius = dotRadius)) },
            color = OneBudsColors.SpinnerBlue,
        )
        drawPath(
            path = Path().apply { addOval(Rect(center = center + Offset(-dx, -dy), radius = dotRadius)) },
            color = OneBudsColors.SpinnerBlue,
        )
        drawPath(
            path = Path().apply { addOval(Rect(center = center + Offset(dy, -dx), radius = dotRadius)) },
            color = OneBudsColors.SpinnerGreen,
        )
    }
}

private const val CYCLE_DURATION_MS = 3200

private data class OrbitKeyframe(val t: Float, val x: Float, val y: Float)

// Normalized from Figma `get_motion_context` (`35:141` / `40:30`, orbit = 15px, 3200ms).
private val ORBIT_KEYFRAMES = listOf(
    OrbitKeyframe(0.00000f, 0.0000f, -1.0000f),
    OrbitKeyframe(0.01563f, 0.1932f, -0.9713f),
    OrbitKeyframe(0.03125f, 0.3681f, -0.8887f),
    OrbitKeyframe(0.04688f, 0.5087f, -0.7614f),
    OrbitKeyframe(0.06250f, 0.6035f, -0.6035f),
    OrbitKeyframe(0.07813f, 0.6467f, -0.4321f),
    OrbitKeyframe(0.09375f, 0.6387f, -0.2645f),
    OrbitKeyframe(0.10938f, 0.5861f, -0.1166f),
    OrbitKeyframe(0.12500f, 0.5000f, 0.0000f),
    OrbitKeyframe(0.14063f, 0.3947f, 0.0785f),
    OrbitKeyframe(0.15625f, 0.2851f, 0.1181f),
    OrbitKeyframe(0.17188f, 0.1847f, 0.1235f),
    OrbitKeyframe(0.18750f, 0.1035f, 0.1035f),
    OrbitKeyframe(0.20313f, 0.0468f, 0.0701f),
    OrbitKeyframe(0.21875f, 0.0145f, 0.0351f),
    OrbitKeyframe(0.23438f, 0.0019f, 0.0094f),
    OrbitKeyframe(0.25000f, 0.0000f, 0.0000f),
    OrbitKeyframe(0.50000f, 0.0000f, 0.0000f),
    OrbitKeyframe(0.51563f, 0.0031f, -0.0157f),
    OrbitKeyframe(0.53125f, 0.0396f, -0.0957f),
    OrbitKeyframe(0.54688f, 0.1529f, -0.2288f),
    OrbitKeyframe(0.56250f, 0.3535f, -0.3535f),
    OrbitKeyframe(0.57813f, 0.6027f, -0.4027f),
    OrbitKeyframe(0.59375f, 0.8283f, -0.3431f),
    OrbitKeyframe(0.60938f, 0.9651f, -0.1919f),
    OrbitKeyframe(0.62500f, 1.0000f, 0.0000f),
    OrbitKeyframe(0.64063f, 0.9808f, 0.1951f),
    OrbitKeyframe(0.65625f, 0.9239f, 0.3827f),
    OrbitKeyframe(0.67188f, 0.8315f, 0.5556f),
    OrbitKeyframe(0.68750f, 0.7071f, 0.7071f),
    OrbitKeyframe(0.70313f, 0.5556f, 0.8315f),
    OrbitKeyframe(0.71875f, 0.3827f, 0.9239f),
    OrbitKeyframe(0.73438f, 0.1951f, 0.9808f),
    OrbitKeyframe(0.75000f, 0.0000f, 1.0000f),
    OrbitKeyframe(0.76563f, -0.1951f, 0.9808f),
    OrbitKeyframe(0.78125f, -0.3827f, 0.9239f),
    OrbitKeyframe(0.79688f, -0.5556f, 0.8315f),
    OrbitKeyframe(0.81250f, -0.7071f, 0.7071f),
    OrbitKeyframe(0.82813f, -0.8315f, 0.5556f),
    OrbitKeyframe(0.84375f, -0.9239f, 0.3827f),
    OrbitKeyframe(0.85938f, -0.9808f, 0.1951f),
    OrbitKeyframe(0.87500f, -1.0000f, 0.0000f),
    OrbitKeyframe(0.89063f, -0.9808f, -0.1951f),
    OrbitKeyframe(0.90625f, -0.9239f, -0.3827f),
    OrbitKeyframe(0.92188f, -0.8315f, -0.5556f),
    OrbitKeyframe(0.93750f, -0.7071f, -0.7071f),
    OrbitKeyframe(0.95313f, -0.5556f, -0.8315f),
    OrbitKeyframe(0.96875f, -0.3827f, -0.9239f),
    OrbitKeyframe(0.98438f, -0.1951f, -0.9808f),
    OrbitKeyframe(1.00000f, 0.0000f, -1.0000f),
)

private fun sampleNormalizedOrbit(phase: Float): Pair<Float, Float> {
    val t = phase - floor(phase)
    for (i in 0 until ORBIT_KEYFRAMES.lastIndex) {
        val a = ORBIT_KEYFRAMES[i]
        val b = ORBIT_KEYFRAMES[i + 1]
        if (t <= b.t) {
            val span = (b.t - a.t).coerceAtLeast(1e-6f)
            val f = ((t - a.t) / span).coerceIn(0f, 1f)
            return Pair(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
        }
    }
    return 0f to -1f
}
