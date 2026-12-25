package online.primetriple4.work

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.async

/*
 * Single activity: Splash -> Login -> Home.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = rememberDarkState()
            AurumRoot(dark)
        }
    }
}

private const val STAGE_SPLASH = 0
private const val STAGE_LOGIN = 1
private const val STAGE_HOME = 2

/** Init responses the app knows about: success, update required, server maintenance/offline, bad request, too large. Anything else = hold on splash. */
private val INIT_DEFINED_CODES = setOf(200, 426, 503, 400, 413)

private val RootSessionSaver = Saver<AuthSession?, List<Any>>(
    save = { s -> if (s == null) emptyList() else listOf(s.method, s.identity, s.registered, s.expires, s.plan, s.seller, s.devices, s.daysLeft, s.username) },
    restore = { v ->
        if (v.size < 9) null
        else AuthSession(v[0] as String, v[1] as String, v[2] as Long, v[3] as Long, v[4] as String, v[5] as String, v[6] as String, v[7] as Int, v[8] as String)
    },
)

@Composable
private fun AurumRoot(dark: MutableState<Boolean>) {
    var stage by rememberSaveable { mutableIntStateOf(STAGE_SPLASH) }
    var session by rememberSaveable(stateSaver = RootSessionSaver) { mutableStateOf<AuthSession?>(null) }
    var initRaw by rememberSaveable(stateSaver = InitRawSaver) { mutableStateOf<InitRaw?>(null) }

    AnimatedContent(
        targetState = stage,
        transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(250)) },
        label = "root",
    ) { s ->
        val sess = session
        when {
            s == STAGE_SPLASH -> AurumSplash(dark) { r -> initRaw = r; stage = STAGE_LOGIN }
            s == STAGE_HOME && sess != null -> AurumHome(sess, dark, remember(initRaw) { parseInit(initRaw) }.displayName) { session = null; stage = STAGE_LOGIN }
            else -> AurumLogin(dark, initRaw) { done -> session = done; stage = STAGE_HOME }
        }
    }
}

/* ───────────────────────── splash (same floating-window look) ───────────────────────── */

@Composable
private fun AurumSplash(dark: MutableState<Boolean>, onDone: (InitRaw) -> Unit) {
    val ac = if (dark.value) DarkAC else LightAC
    SystemBarIcons(dark.value)
    val ctx = LocalContext.current
    val version = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "1.0" } catch (e: Exception) { "1.0" }
    }

    val enter = remember { Animatable(0f) }
    val progress = remember { Animatable(0f) }
    var status by remember { mutableStateOf("Starting") }
    var failed by remember { mutableStateOf(false) }
    val onDoneNow by rememberUpdatedState(onDone)

    LaunchedEffect(Unit) {
        enter.animateTo(1f, tween(600))
        progress.snapTo(0f)
        // /endpoint/init runs in parallel with the splash animation; response is forwarded raw (parsed on the login screen).
        val initCall = async { NetApi.init(version) }
        status = "Loading"
        progress.animateTo(1f, tween(1100, easing = LinearEasing))
        status = "Connecting"
        val raw = initCall.await()
        if (raw.code == CODE_NO_INTERNET) {
            ctx.startActivity(Intent(ctx, NoInternetActivity::class.java))
            (ctx as? Activity)?.finish()
            return@LaunchedEffect
        }
        if (raw.code !in INIT_DEFINED_CODES) {
            // Undefined response (500, no connection, etc.): hold on splash, show the message, do not continue.
            progress.snapTo(0f)
            failed = true
            return@LaunchedEffect
        }
        status = "Ready"
        kotlinx.coroutines.delay(150)
        onDoneNow(raw)
    }

    // ---- look only (the logic above is unchanged) ----
    val pulse by rememberInfiniteTransition(label = "sp").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    fun stage(from: Float) = ((enter.value - from) / (1f - from)).coerceIn(0f, 1f)   // staggered entrance
    val bar = RoundedCornerShape(50)

    Box(
        Modifier.fillMaxSize().background(ac.bg).aurora(ac).windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // centre: logo + name
        Column(
            Modifier.align(Alignment.Center).offset(y = (-40).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.graphicsLayer {
                    val sc = (.8f + .2f * stage(0f)) * (1f + .03f * pulse)
                    scaleX = sc; scaleY = sc; alpha = stage(0f)
                },
                contentAlignment = Alignment.Center,
            ) {
                LogoMark(ac, 104.dp)
            }
            Spacer(Modifier.height(26.dp))
            Text(
                DEFAULT_APP_NAME, color = ac.ink, fontSize = 28.sp, fontWeight = FontWeight(650), letterSpacing = 1.5.sp,
                modifier = Modifier.graphicsLayer { alpha = stage(.3f); translationY = (1f - stage(.3f)) * 14.dp.toPx() },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "v$version", color = ac.dim, fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = .6.sp,
                modifier = Modifier.graphicsLayer { alpha = stage(.5f) },
            )
        }

        // bottom: progress + status
        Column(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 340.dp).fillMaxWidth()
                .padding(start = 28.dp, end = 28.dp, bottom = 44.dp)
                .graphicsLayer { alpha = stage(.4f); translationY = (1f - stage(.4f)) * 20.dp.toPx() },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
                if (failed) {
                    Text("Failed To Initialise App!", color = ac.bad, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    Text("Please Try Again in a Moment!", color = ac.dim, fontSize = 12.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                } else {
                    Box(Modifier.fillMaxWidth().height(3.dp).clip(bar).background(ac.track)) {
                        Box(
                            Modifier.fillMaxWidth(progress.value).fillMaxHeight().clip(bar)
                                .background(Brush.horizontalGradient(listOf(ac.gold, ac.gold2))),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(status, color = ac.dim, fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = .4.sp)
                }
        }
    }
}
