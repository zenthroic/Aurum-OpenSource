package online.primetriple4.work

import androidx.compose.runtime.saveable.listSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.net.URL

const val BASE_URL = BuildConfig.BASE_URL   // no trailing slash

/**
 * Raw /endpoint/init result. NOT parsed yet — passed as-is to the login screen.
 * code = HTTP status (200, 426, 503 ...), -1 if the request failed for another reason (body = error text),
 * or -2 (CODE_NO_INTERNET) if the server could not be reached at all (no connection / DNS / connect failure).
 */
const val CODE_NO_INTERNET = -2

data class InitRaw(val code: Int, val body: String)

val InitRawSaver = listSaver<InitRaw?, Any>(
    save = { r -> if (r == null) emptyList() else listOf(r.code, r.body) },
    restore = { v -> if (v.size < 2) null else InitRaw(v[0] as Int, v[1] as String) },
)

object NetApi {
    /** POST /endpoint/init {"app_version": "..."} -> raw status + body. Never throws. */
    suspend fun init(appVersion: String): InitRaw =
        postJson("/endpoint/init", "{\"app_version\":\"" + appVersion.replace("\\", "").replace("\"", "") + "\"}")

    /** GET /endpoint/ping -> round-trip time in ms, or null if the server did not answer with 200. Never throws. */
    suspend fun ping(): Int? = withContext(Dispatchers.IO) {
        var c: HttpURLConnection? = null
        try {
            c = (URL(BASE_URL + "/endpoint/ping").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 5_000
                useCaches = false
                setRequestProperty("Accept", "application/json")
            }
            val t0 = System.nanoTime()
            val code = c.responseCode
            c.inputStream.use { it.readBytes() }
            val ms = ((System.nanoTime() - t0) / 1_000_000L).toInt()
            if (code == 200) ms else null
        } catch (e: Exception) {
            null
        } finally {
            c?.disconnect()
        }
    }

    /** POST [payload] (JSON text) to BASE_URL + [path] -> raw status + body. Never throws (see InitRaw for codes). */
    suspend fun postJson(path: String, payload: String): InitRaw = withContext(Dispatchers.IO) {
        var c: HttpURLConnection? = null
        try {
            c = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 15_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
            }
            c.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            InitRaw(code, body)
        } catch (e: Exception) {
            if (e is UnknownHostException || e is ConnectException || e is NoRouteToHostException) InitRaw(CODE_NO_INTERNET, e.message ?: "")
            else InitRaw(-1, e.message ?: e.javaClass.simpleName)
        } finally {
            c?.disconnect()
        }
    }
}

/* ───────────────────────── init parsing ───────────────────────── */

/** Parsed /endpoint/init body. latest/link may be null (e.g. on 503). updateCode = server said 426. */
/** Server said "not available" (HTTP 503): maintenance / offline. title + message are ready to show. */
data class Blocked(val title: String, val message: String, val code: String? = null, val icon: SheetIcon? = null)

/** Shown until (or unless) the server sends an app name. */
const val DEFAULT_APP_NAME = "Aurum"

data class InitInfo(
    val latest: String?, val link: String?, val updateCode: Boolean, val blocked: Blocked? = null,
    val appName: String? = null, val appStatus: String? = null, val appMessage: String? = null,
    val serverName: String? = null, val serverStatus: String? = null,
    /** 400 / 413: raw reason from the server, shown as-is (title = error code, message = error message). */
    val rawError: Blocked? = null,
)

private fun org.json.JSONObject.strOrNull(k: String): String? =
    if (isNull(k)) null else optString(k).trim().ifEmpty { null }

fun parseInit(raw: InitRaw?): InitInfo {
    if (raw == null) return InitInfo(null, null, false)
    return try {
        val j = org.json.JSONObject(raw.body)
        var blocked: Blocked? = null
        var rawError: Blocked? = null
        val err = j.optJSONObject("error")
        val errMsg = err?.optString("message")?.trim().orEmpty()
        if (raw.code == 503) {
            // Server maintenance / offline. The message is the description set by the admin; shown as-is.
            val st = j.optString("status").ifEmpty { err?.optString("code").orEmpty().substringAfter('_', "") }
            blocked = Blocked(
                "Server ${if (st == "maintenance") "Under Maintenance" else "Offline"}",
                errMsg.ifEmpty { "Please try again later." },
                icon = if (st == "maintenance") SheetIcon.Clock else SheetIcon.Net,
            )
        } else if (raw.code == 400 || raw.code == 413) {
            rawError = Blocked(err?.optString("code").orEmpty().ifEmpty { "HTTP ${raw.code}" }, errMsg.ifEmpty { raw.body.trim().take(300) }, icon = SheetIcon.Alert)
        }
        val app = j.optJSONObject("app")
        val server = j.optJSONObject("server")
        InitInfo(
            latest = j.strOrNull("latest_version"), link = j.strOrNull("update_link"),
            updateCode = raw.code == 426, blocked = blocked,
            appName = app?.strOrNull("name"), appStatus = app?.strOrNull("status"), appMessage = app?.strOrNull("message"),
            serverName = server?.strOrNull("name"), serverStatus = server?.strOrNull("status"),
            rawError = rawError,
        )
    } catch (e: Exception) {
        InitInfo(
            null, null, raw.code == 426,
            if (raw.code == 503) Blocked("Server Unavailable", "Please try again later.", icon = SheetIcon.Net) else null,
            rawError = if (raw.code == 400 || raw.code == 413) Blocked("HTTP ${raw.code}", raw.body.trim().take(300), icon = SheetIcon.Alert) else null,
        )
    }
}

/** Numeric dotted compare ("1.2.10" > "1.2.9"). Returns <0 if a < b. null b = nothing to compare against. */
fun compareVersions(a: String, b: String?): Int {
    if (b == null) return 0
    val x = a.split('.').map { it.toIntOrNull() ?: 0 }
    val y = b.split('.').map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(x.size, y.size)) {
        val d = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
        if (d != 0) return d
    }
    return 0
}

/* ───────────────────────── apk download ───────────────────────── */

/** Downloads [url] to [dest] (via a .part file). onProgress(done, total); total is -1 when unknown. Throws on failure. */
suspend fun downloadApk(url: String, dest: File, onProgress: (Long, Long) -> Unit) = withContext(Dispatchers.IO) {
    dest.parentFile?.mkdirs()
    val part = File(dest.path + ".part")
    var c: HttpURLConnection? = null
    try {
        c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
        }
        val code = c.responseCode
        if (code !in 200..299) throw Exception("Server returned $code")
        val total = c.contentLengthLong
        c.inputStream.use { input ->
            part.outputStream().use { out ->
                val buf = ByteArray(32 * 1024)
                var done = 0L
                var last = 0L
                while (true) {
                    ensureActive()
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    val now = System.nanoTime()
                    if (now - last > 80_000_000L) { last = now; onProgress(done, total) }
                }
                onProgress(done, total)
            }
        }
        if (dest.exists()) dest.delete()
        if (!part.renameTo(dest)) throw Exception("Could not save the file")
    } catch (e: Exception) {
        part.delete()
        throw e
    } finally {
        c?.disconnect()
    }
}

/** App name from the server, trimmed; "Aurum" if missing or blank. */
val InitInfo.displayName: String get() = appName?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_APP_NAME
