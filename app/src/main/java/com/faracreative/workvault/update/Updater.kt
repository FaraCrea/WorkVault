package com.faracreative.workvault.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.faracreative.workvault.BuildConfig
import com.faracreative.workvault.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Satu rilis baru di GitHub (repo publik, tanpa token di aplikasi). */
data class UpdateInfo(val version: String, val notes: String, val assetName: String, val url: String, val size: Long, val sha256: String?)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val read: Long, val total: Long) : UpdateState
    data class Ready(val info: UpdateInfo, val file: File) : UpdateState
    data class Error(val msg: String) : UpdateState
}

/**
 * Pembaruan otomatis dari rilis GitHub: cek rilis terbaru, unduh APK dengan bilah kemajuan, cocokkan SHA-256, lalu pasang lewat pemasang sistem.
 * Android mewajibkan persetujuan pengguna untuk memasang; aplikasi tidak bisa memasang diam-diam.
 */
object Updater {
    private const val REPO = "FaraCrea/WorkVault_Release"
    private const val UA = "WorkVault-Updater"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state
    private var job: Job? = null

    private fun parts(v: String) = v.trim().removePrefix("v").split('.', '-', '+').map { it.toIntOrNull() ?: 0 }
    fun isNewer(remote: String, local: String = BuildConfig.VERSION_NAME): Boolean {
        val a = parts(remote); val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) { val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }; if (x != y) return x > y }
        return false
    }

    private fun http(url: String, accept: String? = null): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000; c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", UA)
        if (accept != null) c.setRequestProperty("Accept", accept)
        return c
    }

    /** Pilih APK sesuai prosesor HP: arm64 bila ada, jika tidak versi universal. */
    private fun pickAsset(assets: List<Triple<String, String, Long>>): Triple<String, String, Long>? {
        val apks = assets.filter { it.first.endsWith(".apk", true) }
        val abis = Build.SUPPORTED_ABIS.toList()
        val pref = when { "arm64-v8a" in abis -> "arm64"; "armeabi-v7a" in abis -> "armeabi"; "x86_64" in abis -> "x86_64"; else -> "universal" }
        return apks.firstOrNull { it.first.contains(pref, true) } ?: apks.firstOrNull { it.first.contains("universal", true) } ?: apks.firstOrNull()
    }

    /** Cek rilis terbaru. Mengembalikan status akhir dan juga menyimpannya di [state]. */
    fun check(ctx: Context, silent: Boolean = false): UpdateState {
        if (_state.value is UpdateState.Downloading) return _state.value
        if (!silent) _state.value = UpdateState.Checking
        val res: UpdateState = try {
            val c = http("https://api.github.com/repos/$REPO/releases/latest", "application/vnd.github+json")
            try {
                if (c.responseCode == 404) UpdateState.UpToDate
                else if (c.responseCode != 200) throw java.io.IOException("GitHub menjawab HTTP ${c.responseCode}")
                else {
                    val j = JSONObject(c.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8))
                    val tag = j.optString("tag_name")
                    val body = j.optString("body")
                    val arr = j.optJSONArray("assets")
                    val assets = (0 until (arr?.length() ?: 0)).map { i -> arr!!.getJSONObject(i).let { Triple(it.getString("name"), it.getString("browser_download_url"), it.optLong("size")) } }
                    val a = pickAsset(assets)
                    if (a == null || !isNewer(tag)) UpdateState.UpToDate
                    else {
                        val sha = Regex("""sha256[: ]+${Regex.escape(a.first)}\s*[=:]\s*([0-9a-fA-F]{64})""").find(body)?.groupValues?.get(1)
                        UpdateState.Available(UpdateInfo(tag.removePrefix("v"), body.lines().filterNot { it.trim().startsWith("sha256", true) }.joinToString("\n").trim(), a.first, a.second, a.third, sha))
                    }
                }
            } finally { c.disconnect() }
        } catch (e: Exception) { if (silent) _state.value else UpdateState.Error("Tidak bisa memeriksa pembaruan: " + (e.message ?: e.javaClass.simpleName)) }
        _state.value = res
        if (res is UpdateState.UpToDate) runCatching { File(ctx.cacheDir, "update").deleteRecursively() }   // APK lama tidak perlu disimpan setelah terpasang
        Repo.settings.lastUpdateCheck = System.currentTimeMillis()
        return res
    }

    /** Cek otomatis paling sering tiap 12 jam. Dipanggil saat aplikasi dibuka. */
    fun maybeCheck(ctx: Context) {
        if (!Repo.settings.autoUpdate.value) return
        if (System.currentTimeMillis() - Repo.settings.lastUpdateCheck < 12 * 3_600_000L) return
        scope.launch { check(ctx, silent = true) }
    }

    fun checkAsync(ctx: Context) { scope.launch { check(ctx) } }

    fun download(ctx: Context, info: UpdateInfo) {
        if (_state.value is UpdateState.Downloading) return
        val host = runCatching { URL(info.url).host.lowercase() }.getOrDefault("")
        if (!(host == "github.com" || host.endsWith(".github.com") || host.endsWith(".githubusercontent.com"))) { _state.value = UpdateState.Error("Alamat unduhan tidak dikenal ($host). Dibatalkan demi keamanan."); return }
        job = scope.launch {
            _state.value = UpdateState.Downloading(info, 0, info.size)
            val dir = File(ctx.cacheDir, "update").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
            val out = File(dir, "WorkVault-${info.version}.apk")
            try {
                val c = http(info.url)
                try {
                    if (c.responseCode != 200) throw java.io.IOException("Unduhan ditolak: HTTP ${c.responseCode}")
                    val total = c.contentLengthLong.takeIf { it > 0 } ?: info.size
                    val md = MessageDigest.getInstance("SHA-256")
                    var read = 0L; var lastEmit = 0L
                    c.inputStream.use { ins -> out.outputStream().use { os ->
                        val buf = ByteArray(64 * 1024)
                        while (isActive) {
                            val n = ins.read(buf); if (n < 0) break
                            os.write(buf, 0, n); md.update(buf, 0, n); read += n
                            val now = System.nanoTime()
                            if (now - lastEmit > 80_000_000L) { lastEmit = now; _state.value = UpdateState.Downloading(info, read, total) }
                        }
                    } }
                    if (!isActive) { out.delete(); _state.value = UpdateState.Available(info); return@launch }
                    if (total > 0 && read != total) throw java.io.IOException("Unduhan terputus ($read dari $total byte)")
                    val got = md.digest().joinToString("") { "%02x".format(it) }
                    if (info.sha256 != null && !got.equals(info.sha256, true)) { out.delete(); throw java.io.IOException("Sidik jari berkas tidak cocok. Unduhan dibatalkan demi keamanan.") }
                    _state.value = UpdateState.Downloading(info, total, total)
                    _state.value = UpdateState.Ready(info, out)
                } finally { c.disconnect() }
            } catch (e: Exception) { out.delete(); _state.value = UpdateState.Error("Gagal mengunduh: " + (e.message ?: e.javaClass.simpleName)) }
        }
    }

    fun cancel(info: UpdateInfo) { job?.cancel(); _state.value = UpdateState.Available(info) }
    fun reset() { if (_state.value !is UpdateState.Downloading) _state.value = UpdateState.Idle }

    fun canInstall(ctx: Context) = Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    /** Buka layar izin "pasang aplikasi dari sumber ini" untuk WorkVault. */
    fun permissionIntent(ctx: Context) = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun installIntent(ctx: Context, f: File): Intent {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
