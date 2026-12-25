package online.primetriple4.work

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* Shown when /endpoint/init cannot reach the server (no connection). Retry restarts the app flow from splash. */
class NoInternetActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = rememberDarkState()
            NoInternetScreen(dark) {
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                finish()
            }
        }
    }
}

@Composable
private fun NoInternetScreen(dark: MutableState<Boolean>, onRetry: () -> Unit) {
    val ac = if (dark.value) DarkAC else LightAC
    SystemBarIcons(dark.value)
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(600)) }

    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.fillMaxSize().background(ac.bg).aurora(ac).windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.padding(16.dp).widthIn(max = 300.dp).fillMaxWidth()
                .graphicsLayer { alpha = enter.value; translationY = (1f - enter.value) * 16.dp.toPx() }
                .shadow(28.dp, shape, clip = false, ambientColor = Color.Black.copy(.35f), spotColor = Color.Black.copy(.55f))
                .clip(shape)
                .background(Brush.linearGradient(listOf(ac.win.copy(alpha = .91f), ac.win.copy(alpha = .84f))))
                .border(1.dp, ac.edge, shape),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(56.dp).background(ac.bad.copy(alpha = .14f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val c = ac.bad
                    Canvas(Modifier.size(24.dp)) {
                        val st = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
                        val w = size.width
                        // wifi arcs + dot
                        drawArc(c, 225f, 90f, false, Offset(w * .02f, w * .12f), Size(w * .96f, w * .96f), style = st)
                        drawArc(c, 225f, 90f, false, Offset(w * .22f, w * .32f), Size(w * .56f, w * .56f), style = st)
                        drawCircle(c, 1.6.dp.toPx(), Offset(w * .5f, w * .82f))
                        // slash
                        drawLine(c, Offset(w * .12f, w * .1f), Offset(w * .88f, w * .9f), 2.dp.toPx(), StrokeCap.Round)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("No Internet", color = ac.ink, fontSize = 16.sp, fontWeight = FontWeight(650), textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Check your connection and try again.", color = ac.dim, fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                Btn(ac, "Retry", Modifier.fillMaxWidth(), primary = true) { onRetry() }
            }
            Box(
                Modifier.align(Alignment.TopCenter).fillMaxWidth(.8f).height(1.dp)
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, ac.gold2, Color.Transparent))),
            )
        }
    }
}
