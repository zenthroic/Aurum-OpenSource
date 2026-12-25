package online.primetriple4.work

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/* ───────────────────────── auth (POST /endpoint/login) ───────────────────────── */

class AuthSession(
    val method: String,      // "Key" or "Username"
    val identity: String,    // the key or username used
    val registered: Long,
    val expires: Long,
    val plan: String,        // server "days" as text, e.g. "30 days"
    val seller: String = "—",
    val devices: String = "—",   // e.g. "1 from 2"
    val daysLeft: Int = 0,       // server "days_remaining"
    val username: String = "",   // server "user.username" (the key login does not give one otherwise)
)

/** Failed login: [title] and message are ready for the Failed sheet. */
class LoginFailure(val title: String, message: String, val code: String? = null, val icon: SheetIcon? = null) : Exception(message)

object AuthApi {
    suspend fun loginKey(ctx: Context, key: String): AuthSession =
        login(ctx, "Key", key, org.json.JSONObject().put("key", key))

    suspend fun loginUser(ctx: Context, user: String, pass: String): AuthSession =
        login(ctx, "Username", user, org.json.JSONObject().put("username", user).put("password", pass))

    private suspend fun login(ctx: Context, method: String, identity: String, body: org.json.JSONObject): AuthSession {
        body.put("device_id", deviceId(ctx))
        val raw = NetApi.postJson("/endpoint/login", body.toString())

        if (raw.code == CODE_NO_INTERNET || raw.code == -1) {
            throw LoginFailure("Connection Lost", "Could not reach the server. Check your connection and try again.", icon = SheetIcon.Net)
        }
        val j = try { org.json.JSONObject(raw.body) } catch (e: Exception) { null }

        if (raw.code == 200 && j != null && j.optBoolean("ok")) {
            val u = j.getJSONObject("user")
            val session = AuthSession(
                method = method, identity = identity,
                registered = isoMs(u, "registered_at"), expires = isoMs(u, "expires_at"),
                plan = if (u.isNull("days")) "—" else "${u.optInt("days")} days",
                seller = if (u.isNull("seller")) "—" else u.optString("seller").ifEmpty { "—" },
                devices = if (u.isNull("devices")) "—" else u.optString("devices").ifEmpty { "—" },
                daysLeft = u.optInt("days_remaining"),
                username = u.optString("username"),
            )
            return session
        }

        val err = j?.optJSONObject("error")
        val code = err?.optString("code").orEmpty()
        val msg = err?.optString("message").orEmpty()

        // Bad request / file too large: shown raw (error code as title, server reason as message), no formatting.
        if (raw.code == 400 || raw.code == 413 || code == "bad_request" || code == "file_too_large") {
            throw LoginFailure(
                code.ifEmpty { "HTTP ${raw.code}" },
                msg.ifEmpty { raw.body.trim().take(300).ifEmpty { "HTTP ${raw.code}" } },
                icon = SheetIcon.Alert,
            )
        }
        val (title, icon) = when (code) {
            "invalid_credentials" -> "Credentials Not Recognised" to SheetIcon.Lock
            "role_not_allowed" -> "Access Restricted" to SheetIcon.Lock
            "banned" -> "Account Suspended" to SheetIcon.Ban
            "not_activated" -> "Awaiting Activation" to SheetIcon.Clock
            "expired" -> "Subscription Expired" to SheetIcon.Clock
            "device_limit" -> "Device Limit Reached" to SheetIcon.Device
            "rate_limited" -> "Too Many Attempts" to SheetIcon.Clock
            "server_maintenance" -> "Server Under Maintenance" to SheetIcon.Clock
            "server_offline" -> "Server Offline" to SheetIcon.Net
            else -> "Login Unavailable" to SheetIcon.Cross
        }
        throw LoginFailure(
            title, msg.ifEmpty { "Something went wrong. Please try again." },
            code = "HTTP ${raw.code}" + if (code.isNotEmpty()) " · $code" else "", icon = icon,
        )
    }

    fun deviceId(ctx: Context): String {
        val ok = Regex("[A-Za-z0-9._:\\-]{1,128}")
        val id = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        if (ok.matches(id) && id != "9774d56d682e549c") return id        // 9774d56d682e549c = known broken value
        // ANDROID_ID unusable: one random id, created once and kept, so devices never share an id
        val p = ctx.getSharedPreferences("aurum_device", Context.MODE_PRIVATE)
        val saved = p.getString("fallback_id", null)
        if (saved != null && ok.matches(saved)) return saved
        val fresh = "fb-" + java.util.UUID.randomUUID().toString().replace("-", "")
        p.edit().putString("fallback_id", fresh).apply()
        return fresh
    }

    private fun isoMs(o: org.json.JSONObject, k: String): Long =
        if (o.isNull(k)) 0L else try { java.time.Instant.parse(o.optString(k)).toEpochMilli() } catch (e: Exception) { 0L }
}

private val SessionSaver = androidx.compose.runtime.saveable.Saver<AuthSession?, List<Any>>(
    save = { s -> if (s == null) emptyList() else listOf(s.method, s.identity, s.registered, s.expires, s.plan, s.seller, s.devices, s.daysLeft, s.username) },
    restore = { v ->
        if (v.size < 9) null
        else AuthSession(v[0] as String, v[1] as String, v[2] as Long, v[3] as Long, v[4] as String, v[5] as String, v[6] as String, v[7] as Int, v[8] as String)
    },
)

/* ───────────────────────── login screen ───────────────────────── */

// Server key rule: 8-64 chars of A-Z a-z 0-9 _ - (case kept as typed).
private fun fmtKey(raw: String): String =
    raw.filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' }.take(64)

@Composable
fun AurumLogin(dark: MutableState<Boolean>, initRaw: InitRaw?, onDone: (AuthSession) -> Unit) {
    // initRaw = raw /endpoint/init response from splash. Login stays disabled until it is known that no update is needed.
    val ctx = LocalContext.current
    val info = remember(initRaw) { parseInit(initRaw) }
    val appVersion = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0" } catch (e: Exception) { "0" }
    }
    val updateRequired = initRaw != null && (info.updateCode || compareVersions(appVersion, info.latest) < 0)
    val initBlock = info.blocked ?: info.rawError   // server maintenance/offline, or raw 400/413 error: login stays disabled
    val canLogin = initRaw != null && !updateRequired && initBlock == null
    var sheet by remember { mutableStateOf<Blocked?>(null) }   // "Failed" sheet: server maintenance/offline or login error
    val ac = if (dark.value) DarkAC else LightAC
    SystemBarIcons(dark.value)
    val scope = rememberCoroutineScope()
    val saved = remember { LoginStore.load(ctx) }   // last successful login, pre-filled
    var mode by rememberSaveable { mutableStateOf(saved?.mode ?: 0) }
    var key by rememberSaveable { mutableStateOf(saved?.key ?: "") }
    var user by rememberSaveable { mutableStateOf(saved?.user ?: "") }
    var pass by rememberSaveable { mutableStateOf(saved?.pass ?: "") }
    var show by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var session by rememberSaveable(stateSaver = SessionSaver) { mutableStateOf<AuthSession?>(null) }
    var toastMsg by remember { mutableStateOf("") }
    var toastOn by remember { mutableStateOf(false) }
    val toastJob = remember { arrayOfNulls<Job>(1) }

    val tap = rememberTap()
    val result = rememberResultHaptic()
    fun toast(m: String) {
        toastMsg = m; toastOn = true
        toastJob[0]?.cancel()
        toastJob[0] = scope.launch { delay(2200); toastOn = false }
    }

    fun submit() {
        if (loading || !canLogin) return
        if (mode == 0 && key.isEmpty()) { result(false); return toast("Login failed · Enter your key") }
        if (mode == 1 && (user.isEmpty() || pass.isEmpty())) { result(false); return toast("Login failed · Enter username and password") }
        loading = true
        scope.launch {
            try {
                val res = if (mode == 0) AuthApi.loginKey(ctx, key.trim()) else AuthApi.loginUser(ctx, user.trim(), pass)
                LoginStore.save(ctx, mode, key.trim(), user.trim(), pass)
                session = res
            } catch (e: LoginFailure) {
                sheet = Blocked(e.title, e.message ?: "Please try again.", e.code, e.icon)
            } catch (e: Exception) {
                sheet = Blocked("Login Unavailable", "Something went wrong. Please try again.", icon = SheetIcon.Cross)
            }
            loading = false
        }
    }

    // Server maintenance / offline / raw error from init: bottom sheet opens by itself, button stays disabled.
    LaunchedEffect(initBlock) { if (initBlock != null) sheet = initBlock }

    val shape = RoundedCornerShape(12.dp)
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(600)) }

    Box(Modifier.fillMaxSize().background(ac.bg).aurora(ac).windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier.padding(16.dp).widthIn(max = 380.dp).fillMaxWidth()
                    .graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 16.dp.toPx() }
                    .shadow(28.dp, shape, clip = false, ambientColor = Color.Black.copy(.35f), spotColor = Color.Black.copy(.55f))
                    .clip(shape)
                    .background(Brush.linearGradient(listOf(ac.win.copy(alpha = .91f), ac.win.copy(alpha = .84f))))
                    .border(1.dp, ac.edge, shape),
            ) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LogoMark(ac, 26.dp)
                        Text("Login - ${info.displayName}", color = ac.ink, fontSize = 12.5.sp, fontWeight = FontWeight(650), letterSpacing = .3.sp)
                        Text("v$appVersion", color = ac.dim, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.weight(1f))
                        ThemeToggle(dark.value, ac) { dark.value = it }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text("Welcome back", color = ac.ink, fontSize = 20.sp, fontWeight = FontWeight(700), letterSpacing = (-.2).sp)
                    Spacer(Modifier.height(3.dp))
                    Text("Sign in to continue.", color = ac.dim, fontSize = 12.5.sp)
                    Spacer(Modifier.height(14.dp))

                    // segmented selector
                    val sh14 = RoundedCornerShape(14.dp)
                    val sh11 = RoundedCornerShape(11.dp)
                    BoxWithConstraints(Modifier.fillMaxWidth().clip(sh14).background(ac.soft).border(1.dp, ac.line, sh14).padding(3.dp)) {
                        val tw = maxWidth / 2
                        val x by animateDpAsState(tw * mode, spring(.62f, 420f), label = "seg")
                        Box(Modifier.offset(x).width(tw).height(32.dp).shadow(2.dp, sh11).background(ac.raise, sh11).border(1.dp, ac.line, sh11))
                        Row {
                            listOf("License key", "Username").forEachIndexed { i, n ->
                                val tc by androidx.compose.animation.animateColorAsState(if (mode == i) ac.ink else ac.dim, tween(200), label = "sc")
                                Box(Modifier.weight(1f).height(32.dp).clip(sh11).clickable(role = Role.Tab) { if (!loading && mode != i) tap(); if (!loading) mode = i }, contentAlignment = Alignment.Center) {
                                    Text(n, color = tc, fontSize = 12.sp, fontWeight = FontWeight(550))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))

                    AnimatedContent(mode, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, label = "fields") { m ->
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (m == 0) {
                                LField(ac, "LICENSE KEY", key, "Enter license key", mono = true, enabled = !loading,
                                    caps = false, ime = ImeAction.Done, onDone = { submit() }, canPaste = true) { key = fmtKey(it) }
                            } else {
                                LField(ac, "USERNAME", user, "Enter username", enabled = !loading, ime = ImeAction.Next) {
                                    user = it.filter { c -> !c.isWhitespace() }.take(32)
                                }
                                LField(
                                    ac, "PASSWORD", pass, "Enter password", enabled = !loading, password = true, show = show,
                                    onToggle = { show = !show }, ime = ImeAction.Done, onDone = { submit() },
                                ) { pass = it.take(128) }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Btn(ac, if (loading) "Signing in" else "Login", Modifier.fillMaxWidth(), primary = true, enabled = !loading && canLogin, spinner = loading) { submit() }
                }
                val lineC = ac.gold2
                Box(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth(.8f).height(1.dp)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, lineC, Color.Transparent))),
                )
            }
        }

        // toast
        val ta by animateFloatAsState(if (toastOn) 1f else 0f, tween(250), label = "toast")
        if (ta > 0f) ToastPill(ac, toastMsg, ta, Modifier.align(Alignment.TopCenter).padding(top = 14.dp))
    }

    if (updateRequired) UpdateDialog(ac, info.latest, info.link, info.displayName)
    sheet?.let { f -> AurumSheet(ac, ok = false, title = f.title, message = f.message, button = "Okay", icon = f.icon, code = f.code) { sheet = null } }
    session?.let { s -> SuccessDialog(ac, s) { session = null; onDone(s) } }
}

@Composable
private fun LField(
    ac: AC, label: String, value: String, hint: String, enabled: Boolean = true, mono: Boolean = false,
    caps: Boolean = false, password: Boolean = false, show: Boolean = false, onToggle: () -> Unit = {},
    ime: ImeAction = ImeAction.Next, onDone: () -> Unit = {}, canPaste: Boolean = false, onChange: (String) -> Unit,
) {
    val focus = LocalFocusManager.current
    val ctxF = LocalContext.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val bc by androidx.compose.animation.animateColorAsState(if (focused) ac.acc else ac.line, tween(180), label = "fb")
    val lc by androidx.compose.animation.animateColorAsState(if (focused) ac.acc else ac.dim, tween(180), label = "fl")
    Column {
        Text(label, color = lc, fontSize = 10.5.sp, fontWeight = FontWeight(700), letterSpacing = .8.sp)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().alpha(if (enabled) 1f else .55f).clip(shape).background(ac.soft)
                .border(if (focused) 1.5.dp else 1.dp, bc, shape).padding(horizontal = 13.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value, onChange, Modifier.weight(1f).onFocusChanged { focused = it.isFocused }, enabled = enabled, singleLine = true,
                textStyle = TextStyle(
                    color = ac.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Medium,
                    fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default, letterSpacing = if (mono) .5.sp else 0.sp,
                ),
                cursorBrush = SolidColor(ac.acc),
                visualTransformation = if (password && !show) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    capitalization = if (caps) KeyboardCapitalization.Characters else KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = if (password) KeyboardType.Password else KeyboardType.Ascii,
                    imeAction = ime,
                ),
                keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }, onDone = { focus.clearFocus(); onDone() }),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) Text(hint, color = ac.dim.copy(alpha = .7f), fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        inner()
                    }
                },
            )
            val act: String? = when {
                password -> if (show) "Hide" else "Show"
                value.isNotEmpty() -> "Clear"
                canPaste -> "Paste"
                else -> null
            }
            if (act != null && enabled) {
                Text(
                    act, color = ac.acc, fontSize = 11.5.sp, fontWeight = FontWeight(650),
                    modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) {
                        when {
                            password -> onToggle()
                            value.isNotEmpty() -> onChange("")
                            else -> try {
                                val cm = ctxF.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                val t = cm.primaryClip?.getItemAt(0)?.coerceToText(ctxF)?.toString()?.trim().orEmpty()
                                if (t.isNotEmpty()) onChange(t)
                            } catch (e: Exception) {}
                        }
                    }.padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/* ───────────────────────── success modal ───────────────────────── */

@Composable
private fun SuccessDialog(ac: AC, s: AuthSession, onOk: () -> Unit) {
    val fmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US)
    AurumSheet(
        ac, ok = true, title = "Login successful", message = "Your session is ready.", button = "Okay",
        rows = listOf(
            SheetRow("Username", s.username.ifEmpty { s.identity }, mono = true),
            SheetRow("Login via", if (s.method == "Key") "License key" else "Username & password"),
            SheetRow("Seller", s.seller),
            SheetRow("Plan", s.plan),
            SheetRow("Registered", fmt.format(Date(s.registered))),
            SheetRow("Expires", fmt.format(Date(s.expires))),
            SheetRow("Remaining", "${s.daysLeft} days", color = if (s.daysLeft <= 3) ac.warn else null),
            SheetRow("Devices", s.devices),
            SheetRow("Status", "Active", color = ac.ok),
        ),
        onClick = onOk,
    )
}
