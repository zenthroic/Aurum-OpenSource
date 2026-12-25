package online.primetriple4.work

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/** App-private folder for update APKs: needs no storage permission. */
private fun updateDir(ctx: Context): File = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "updates")

private fun canInstallApps(ctx: Context): Boolean = ctx.packageManager.canRequestPackageInstalls()

private fun openInstallSettings(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")))
    } catch (e: Exception) {}
}

fun installApk(ctx: Context, f: File) {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
    val i = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    ctx.startActivity(i)
}

private fun mb(b: Long) = String.format(Locale.US, "%.1f MB", b / 1048576.0)

/** Not cancellable. Download -> progress + path -> installs as soon as the download finishes. */
@Composable
fun UpdateDialog(ac: AC, latest: String?, link: String?, appName: String = DEFAULT_APP_NAME) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var phase by remember { mutableIntStateOf(0) }       // 0 idle, 1 downloading, 2 downloaded, 3 failed
    var done by remember { mutableLongStateOf(0L) }
    var total by remember { mutableLongStateOf(-1L) }
    var err by remember { mutableStateOf("") }
    val file = remember(latest, appName) { File(updateDir(ctx), "${appName.replace(Regex("[^A-Za-z0-9._-]+"), "_").trim('_').ifEmpty { DEFAULT_APP_NAME }}-${latest ?: "update"}.apk") }

    var needInstallPerm by remember { mutableStateOf(false) }

    fun install() {
        if (!canInstallApps(ctx)) {
            // Optional permission, asked only now. install() is re-run automatically when the user returns from Settings.
            needInstallPerm = true
            openInstallSettings(ctx)
            return
        }
        needInstallPerm = false
        try { installApk(ctx, file) } catch (e: Exception) { err = e.message ?: "Could not start install"; phase = 3 }
    }

    DisposableEffect(Unit) {
        val lc = (ctx as? ComponentActivity)?.lifecycle
        val ob = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME && phase == 2 && needInstallPerm && canInstallApps(ctx)) install()
        }
        lc?.addObserver(ob)
        onDispose { lc?.removeObserver(ob) }
    }

    fun start() {
        if (link.isNullOrBlank()) { err = "Update link is not available"; phase = 3; return }
        phase = 1; done = 0L; total = -1L; err = ""
        scope.launch {
            try {
                downloadApk(link, file) { d, t -> done = d; total = t }
                phase = 2
                install()
            } catch (e: Exception) {
                err = e.message ?: "Download failed"; phase = 3
            }
        }
    }

    val shape = RoundedCornerShape(22.dp)
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        Box(Modifier.fillMaxWidth().widthIn(max = 340.dp).clip(shape).background(ac.win).border(1.dp, ac.edge, shape)) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LogoMark(ac, 26.dp)
                    Text("Update Required", color = ac.ink, fontSize = 17.sp, fontWeight = FontWeight(700))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "A new version${if (latest != null) " (v$latest)" else ""} is available. Please update to continue.",
                    color = ac.dim, fontSize = 12.5.sp, lineHeight = 18.sp,
                )

                if (phase >= 1) {
                    Spacer(Modifier.height(14.dp))
                    val bar = RoundedCornerShape(50)
                    val frac = if (phase == 2) 1f else if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(bar).background(ac.track)) {
                        Box(
                            Modifier.fillMaxWidth(frac).fillMaxHeight().clip(bar)
                                .background(Brush.horizontalGradient(listOf(ac.gold, ac.gold2))),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    val label = when {
                        phase == 3 -> err
                        phase == 2 && needInstallPerm -> "Allow \"Install Unknown Apps\" for this app, then come back."
                        phase == 2 -> "Downloaded · ${mb(done)}"
                        total > 0 -> "${(frac * 100).toInt()}% · ${mb(done)} / ${mb(total)}"
                        else -> "Downloading · ${mb(done)}"
                    }
                    Text(label, color = if (phase == 3) ac.bad else ac.dim, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(10.dp))
                    Text("SAVED TO", color = ac.dim, fontSize = 10.sp, fontWeight = FontWeight(650), letterSpacing = .4.sp)
                    Spacer(Modifier.height(3.dp))
                    Text(file.absolutePath, color = ac.ink, fontSize = 11.sp, fontFamily = FontFamily.Monospace, lineHeight = 15.sp)
                } else if (phase == 0 && link.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text("Update link is not available.", color = ac.bad, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }

                Spacer(Modifier.height(16.dp))
                when (phase) {
                    0 -> Btn(ac, "Download", Modifier.fillMaxWidth(), primary = true, enabled = !link.isNullOrBlank()) { start() }
                    1 -> Btn(ac, "Downloading", Modifier.fillMaxWidth(), primary = true, enabled = false, spinner = true) {}
                    2 -> Btn(ac, "Install", Modifier.fillMaxWidth(), primary = true) { install() }
                    else -> Btn(ac, "Retry", Modifier.fillMaxWidth(), primary = true) { start() }
                }
            }
            Box(
                Modifier.align(Alignment.TopCenter).fillMaxWidth(.8f).height(1.dp)
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, ac.gold2, Color.Transparent))),
            )
        }
    }
}
