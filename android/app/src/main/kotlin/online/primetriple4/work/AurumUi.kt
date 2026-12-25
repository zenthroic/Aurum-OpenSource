package online.primetriple4.work

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* ───────────────────────── shared UI helpers (haptics, backdrop, logo, toast, pulse) ───────────────────────── */

/** Light tick for taps and toggles. */
@Composable
fun rememberTap(): () -> Unit {
    val h = LocalHapticFeedback.current
    return remember(h) { { h.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
}

/** Success / failure feedback for sheets and results. */
@Composable
fun rememberResultHaptic(): (Boolean) -> Unit {
    val h = LocalHapticFeedback.current
    return remember(h) { { ok: Boolean -> h.performHapticFeedback(if (ok) HapticFeedbackType.Confirm else HapticFeedbackType.Reject) } }
}

/** Soft primary-colour glow at the top (and a faint one at the bottom) of a screen. Apply right after the solid background. */
fun Modifier.aurora(ac: AC): Modifier = drawBehind {
    val top = if (ac.dark) .17f else .11f
    drawRect(
        Brush.radialGradient(
            listOf(ac.acc.copy(alpha = top), Color.Transparent),
            center = Offset(size.width * .5f, -size.height * .04f), radius = size.maxDimension * .75f,
        ),
    )
    drawRect(
        Brush.radialGradient(
            listOf(ac.gold2.copy(alpha = if (ac.dark) .07f else .05f), Color.Transparent),
            center = Offset(size.width * 1.05f, size.height * 1.02f), radius = size.maxDimension * .55f,
        ),
    )
}

/** The brand logo used on every screen (res/drawable-nodpi/aurum_logo.png). */
@Composable
fun LogoMark(ac: AC, size: Dp, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Image(
        androidx.compose.ui.res.painterResource(R.drawable.aurum_logo), contentDescription = null, modifier = modifier.size(size),
    )
}

/** Dot with an expanding ring; [pulse] = false draws it still. */
@Composable
fun StatusDot(color: Color, size: Dp = 8.dp, pulse: Boolean = true) {
    val t = rememberInfiniteTransition(label = "dot")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "dotp")
    Box(
        Modifier.size(size).drawBehind {
            val base = this.size.minDimension / 2
            if (pulse) drawCircle(color.copy(alpha = (1f - p) * .35f), base + base * 1.8f * p)
            else drawCircle(color.copy(alpha = .2f), base + 3.dp.toPx())
        }.background(color, CircleShape),
    )
}

/** Small toast pill that adapts to both themes (ink on bg). [a] = 0..1 animation progress. */
@Composable
fun ToastPill(ac: AC, text: String, a: Float, modifier: Modifier = Modifier) {
    Text(
        text, color = ac.bg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
        modifier = modifier
            .graphicsLayer { alpha = a; translationY = (a - 1f) * 8.dp.toPx(); scaleX = .96f + .04f * a; scaleY = .96f + .04f * a }
            .shadow(14.dp, CircleShape, ambientColor = Color.Black.copy(.3f), spotColor = Color.Black.copy(.4f))
            .background(ac.ink, CircleShape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}
