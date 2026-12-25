package online.primetriple4.work

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

class SheetRow(val label: String, val value: String, val mono: Boolean = false, val color: Color? = null)

/** Glyph shown in the sheet badge. warn = amber (temporary / recoverable), otherwise red (blocked / refused). */
enum class SheetIcon(val warn: Boolean) {
    Check(false), Cross(false), Alert(false), Lock(false), Ban(false),
    Clock(true), Device(true), Net(true), Sync(true),
}

/** Draws [icon] in a 24x24 space (caller scales). */
private fun DrawScope.glyph(icon: SheetIcon) {
    val st = Stroke(2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val w = Color.White
    when (icon) {
        SheetIcon.Check -> drawPath(Path().apply { moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f) }, Color(0xFF06361F), style = st)
        SheetIcon.Cross -> {
            drawLine(w, Offset(7f, 7f), Offset(17f, 17f), 2.6f, StrokeCap.Round)
            drawLine(w, Offset(17f, 7f), Offset(7f, 17f), 2.6f, StrokeCap.Round)
        }
        SheetIcon.Alert -> {
            drawLine(w, Offset(12f, 6f), Offset(12f, 13.5f), 2.6f, StrokeCap.Round)
            drawCircle(w, radius = 1.5f, center = Offset(12f, 17.5f))
        }
        SheetIcon.Lock -> {
            drawPath(Path().apply { moveTo(6.5f, 11f); lineTo(17.5f, 11f); lineTo(17.5f, 18.5f); lineTo(6.5f, 18.5f); close() }, w, style = st)
            drawPath(
                Path().apply {
                    moveTo(8.8f, 11f); lineTo(8.8f, 8.5f); quadraticTo(8.8f, 5.2f, 12f, 5.2f)
                    quadraticTo(15.2f, 5.2f, 15.2f, 8.5f); lineTo(15.2f, 11f)
                },
                w, style = st,
            )
        }
        SheetIcon.Ban -> {
            drawCircle(w, radius = 7.5f, center = Offset(12f, 12f), style = st)
            drawLine(w, Offset(6.8f, 6.8f), Offset(17.2f, 17.2f), 2.4f, StrokeCap.Round)
        }
        SheetIcon.Clock -> {
            drawCircle(w, radius = 8f, center = Offset(12f, 12f), style = st)
            drawPath(Path().apply { moveTo(12f, 7.5f); lineTo(12f, 12f); lineTo(15.5f, 14f) }, w, style = st)
        }
        SheetIcon.Device -> {
            drawPath(Path().apply { moveTo(8f, 4.5f); lineTo(16f, 4.5f); lineTo(16f, 19.5f); lineTo(8f, 19.5f); close() }, w, style = st)
            drawCircle(w, radius = 1.2f, center = Offset(12f, 16.5f))
        }
        SheetIcon.Net -> {
            drawPath(Path().apply { moveTo(4.5f, 10f); quadraticTo(12f, 3.5f, 19.5f, 10f) }, w, style = st)
            drawPath(Path().apply { moveTo(7.8f, 13.6f); quadraticTo(12f, 10f, 16.2f, 13.6f) }, w, style = st)
            drawCircle(w, radius = 1.4f, center = Offset(12f, 17.5f))
            drawLine(w, Offset(5f, 5f), Offset(19f, 19f), 2.2f, StrokeCap.Round)
        }
        SheetIcon.Sync -> {
            drawLine(w, Offset(12f, 5f), Offset(12f, 14f), 2.4f, StrokeCap.Round)
            drawPath(Path().apply { moveTo(8f, 10.5f); lineTo(12f, 14.5f); lineTo(16f, 10.5f) }, w, style = st)
            drawLine(w, Offset(6f, 18.5f), Offset(18f, 18.5f), 2.4f, StrokeCap.Round)
        }
    }
}

/**
 * Themed bottom sheet used for results (success / failed). Not dismissable except through its button.
 * ok = true -> green check, false -> glyph by [icon] (red = refused, amber = temporary). [code] = small mono chip under the title.
 */
@Composable
fun AurumSheet(
    ac: AC, ok: Boolean, title: String, message: String,
    button: String, rows: List<SheetRow> = emptyList(), icon: SheetIcon? = null, code: String? = null, onClick: () -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    val result = rememberResultHaptic()
    val pop = remember { androidx.compose.animation.core.Animatable(.55f) }
    LaunchedEffect(Unit) { shown = true; result(ok); pop.animateTo(1f, androidx.compose.animation.core.spring(.45f, 320f)) }
    val accent = if (ok) ac.ok else if (icon?.warn == true) ac.warn else ac.bad
    val maxList = (LocalConfiguration.current.screenHeightDp - 360).coerceIn(72, 300)
    val shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false, dismissOnClickOutside = false,
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
        ),
    ) {
        val win = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { win?.setDimAmount(0f) }
        val scrim by animateFloatAsState(if (shown) .5f else 0f, tween(260), label = "scrim")

        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrim)), contentAlignment = Alignment.BottomCenter) {
            AnimatedVisibility(
                visible = shown,
                enter = slideInVertically(tween(340)) { it } + fadeIn(tween(220)),
                exit = ExitTransition.None,
            ) {
                Box(Modifier.widthIn(max = 480.dp).fillMaxWidth().clip(shape).background(ac.win).border(1.dp, ac.edge, shape)) {
                    // soft tinted glow behind the badge (tone follows the severity)
                    Box(Modifier.fillMaxWidth().height(150.dp).background(Brush.verticalGradient(listOf(accent.copy(.14f), Color.Transparent))))
                    Column(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.width(36.dp).height(4.dp).background(ac.line, RoundedCornerShape(50)))
                        Spacer(Modifier.height(18.dp))

                        Box(
                            Modifier.size(56.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.drawBehind {
                                drawCircle(accent.copy(.14f), size.minDimension / 2 + 6.dp.toPx())
                                drawCircle(
                                    Brush.radialGradient(
                                        listOf(accent.copy(alpha = .72f), accent),
                                        Offset(size.width * .3f, size.height * .28f), size.width,
                                    ),
                                )
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(Modifier.size(24.dp)) {
                                scale(size.minDimension / 24f, Offset.Zero) {
                                    glyph(if (ok) SheetIcon.Check else (icon ?: SheetIcon.Cross))
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Text(title, color = ac.ink, fontSize = 18.sp, fontWeight = FontWeight(700), textAlign = TextAlign.Center)
                        Spacer(Modifier.height(4.dp))
                        if (code != null) {
                            Spacer(Modifier.height(8.dp))
                            val chip = RoundedCornerShape(50)
                            Text(
                                code, color = accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace,
                                letterSpacing = .4.sp,
                                modifier = Modifier.clip(chip).background(accent.copy(.12f)).border(1.dp, accent.copy(.35f), chip)
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(message, color = ac.dim, fontSize = 12.5.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)

                        if (rows.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            val box = RoundedCornerShape(12.dp)
                            Column(
                                Modifier.fillMaxWidth().heightIn(max = maxList.dp).clip(box).background(ac.soft)
                                    .border(1.dp, ac.line, box).verticalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                rows.forEachIndexed { i, r ->
                                    Row(
                                        Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(r.label, color = ac.dim, fontSize = 11.5.sp)
                                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                                            Text(
                                                r.value, Modifier.horizontalScroll(rememberScrollState()), color = r.color ?: ac.ink,
                                                fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false,
                                                fontFamily = if (r.mono) FontFamily.Monospace else FontFamily.Default,
                                            )
                                        }
                                    }
                                    if (i < rows.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(ac.line))
                                }
                            }
                        }

                        Spacer(Modifier.height(18.dp))
                        Btn(ac, button, Modifier.fillMaxWidth(), primary = true) { onClick() }
                    }
                    Box(
                        Modifier.align(Alignment.TopCenter).fillMaxWidth(.8f).height(1.dp)
                            .background(Brush.horizontalGradient(listOf(Color.Transparent, accent, Color.Transparent))),
                    )
                }
            }
        }
    }
}
