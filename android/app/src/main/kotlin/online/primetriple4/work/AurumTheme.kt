package online.primetriple4.work

import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/* ───────────────────────── palette ───────────────────────── */

@Immutable
class AC(
    val dark: Boolean, val bg: Color, val win: Color, val ink: Color, val dim: Color, val line: Color,
    val soft: Color, val card: Color, val track: Color, val off: Color, val acc: Color, val accT: Color,
    val raise: Color, val edge: Color, val ok: Color, val gold: Color, val gold2: Color,
) {
    val warn = Color(0xFFD9961A)
    val bad = Color(0xFFE5484D)
}

internal val LightAC = AC(
    false, Color(0xFFEBF1F0), Color(0xFFFFFFFF), Color(0xFF10181A), Color(0xFF6F7C80), Color(0x1710181A),
    Color(0x0A10181A), Color(0xB3FFFFFF), Color(0xFFDCE5E4), Color(0xFFD5DEDD), Color(0xFF0F766E), Color(0xFFFFFFFF),
    Color(0xFFFFFFFF), Color(0xF2FFFFFF), Color(0xFF2E9E4F), Color(0xFF0F766E), Color(0xFF179486),
)
internal val DarkAC = AC(
    true, Color(0xFF060A0A), Color(0xFF0F1415), Color(0xFFF0F5F4), Color(0xFF8A9A9C), Color(0x14FFFFFF),
    Color(0x0DFFFFFF), Color(0x09FFFFFF), Color(0x1FFFFFFF), Color(0x24FFFFFF), Color(0xFF2DD4BF), Color(0xFF042320),
    Color(0x1AFFFFFF), Color(0x1AFFFFFF), Color(0xFF4ADE80), Color(0xFF2DD4BF), Color(0xFF7BEBDB),
)

/* ───────────────────────── theme persistence ───────────────────────── */

@Composable
fun rememberDarkState(): MutableState<Boolean> {
    val ctx = LocalContext.current
    val sys = isSystemInDarkTheme()
    val prefs = remember { ctx.getSharedPreferences("aurum", Context.MODE_PRIVATE) }
    val st = rememberSaveable { mutableStateOf(if (prefs.contains("dark")) prefs.getBoolean("dark", sys) else sys) }
    LaunchedEffect(st.value) { prefs.edit().putBoolean("dark", st.value).apply() }
    return st
}

/** Keeps status/navigation bar icons readable for the chosen (not system) theme. */
@Composable
fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    SideEffect {
        val w = (view.context as? Activity)?.window ?: return@SideEffect
        val c = WindowCompat.getInsetsController(w, view)
        c.isAppearanceLightStatusBars = !dark
        c.isAppearanceLightNavigationBars = !dark
    }
}

@Composable
internal fun ThemeToggle(dark: Boolean, ac: AC, onSet: (Boolean) -> Unit) {
    val x by animateDpAsState(if (dark) 24.dp else 0.dp, spring(.55f, 380f), label = "th")
    val tap = rememberTap()
    Box(Modifier.clip(CircleShape).background(ac.soft).border(1.dp, ac.line, CircleShape).padding(2.dp)) {
        Box(Modifier.offset(x).size(24.dp, 22.dp).shadow(3.dp, CircleShape).background(ac.acc, CircleShape))
        Row {
            listOf(false, true).forEach { isDark ->
                Box(
                    Modifier.size(24.dp, 22.dp).clip(CircleShape).clickable(role = Role.Button) { if (dark != isDark) tap(); onSet(isDark) },
                    contentAlignment = Alignment.Center,
                ) {
                    val on = dark == isDark
                    Canvas(Modifier.size(13.dp)) {
                        val col = if (on) ac.accT else ac.dim
                        if (isDark) moonIcon(col) else sunIcon(col)
                    }
                }
            }
        }
    }
}

/* ───────────────────────── icons (24×24 grid) ───────────────────────── */

private val ST = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round)

internal fun DrawScope.sunIcon(c: Color) = scale(size.minDimension / 24f, Offset.Zero) {
    drawCircle(c, 4f, Offset(12f, 12f), style = ST)
    listOf(
        floatArrayOf(12f, 2f, 12f, 4f), floatArrayOf(12f, 20f, 12f, 22f), floatArrayOf(2f, 12f, 4f, 12f), floatArrayOf(20f, 12f, 22f, 12f),
        floatArrayOf(4.9f, 4.9f, 6.3f, 6.3f), floatArrayOf(17.7f, 17.7f, 19.1f, 19.1f),
        floatArrayOf(4.9f, 19.1f, 6.3f, 17.7f), floatArrayOf(17.7f, 6.3f, 19.1f, 4.9f),
    ).forEach { drawLine(c, Offset(it[0], it[1]), Offset(it[2], it[3]), 2f, StrokeCap.Round) }
}

internal fun DrawScope.moonIcon(c: Color) = scale(size.minDimension / 24f, Offset.Zero) {
    val big = Path().apply { addOval(Rect(Offset(12f, 12f), 9f)) }
    val cut = Path().apply { addOval(Rect(Offset(16.1f, 7.9f), 7f)) }
    drawPath(Path.combine(PathOperation.Difference, big, cut), c, style = ST)
}

@Composable
internal fun Btn(
    ac: AC, text: String, modifier: Modifier, primary: Boolean = false, danger: Boolean = false,
    enabled: Boolean = true, spinner: Boolean = false, compact: Boolean = false, onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) .97f else 1f, spring(.7f, 600f), label = "bs")
    val tap = rememberTap()
    val shape = RoundedCornerShape(if (compact) 10.dp else 13.dp)
    val fg = if (primary) ac.accT else if (danger) ac.bad else ac.ink
    val fill = when {
        primary -> Brush.linearGradient(listOf(ac.gold, ac.gold2))
        else -> SolidColor(ac.raise)
    }
    Row(
        modifier.graphicsLayer { scaleX = s; scaleY = s; alpha = if (enabled) 1f else .5f }
            .then(if (primary && enabled) Modifier.shadow(if (pressed) 3.dp else 9.dp, shape, ambientColor = ac.acc, spotColor = ac.acc) else Modifier)
            .clip(shape).background(fill)
            .then(if (pressed) Modifier.background(Color.Black.copy(alpha = if (ac.dark) .10f else .08f)) else Modifier)
            .border(1.dp, if (primary) Color.White.copy(alpha = .14f) else if (danger) ac.bad.copy(.4f) else ac.line, shape)
            .clickable(src, null, enabled = enabled, role = Role.Button, onClick = { tap(); onClick() })
            .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 8.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (spinner) {
            val r by rememberInfiniteTransition(label = "sp").animateFloat(
                0f, 360f, infiniteRepeatable(tween(700, easing = LinearEasing)), label = "sp",
            )
            Canvas(Modifier.size(12.dp).graphicsLayer { rotationZ = r }) {
                drawArc(fg, 0f, 270f, false, style = Stroke(2.dp.toPx()))
            }
        }
        Text(text, color = fg, fontSize = if (compact) 11.5.sp else 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, letterSpacing = .2.sp)
    }
}
