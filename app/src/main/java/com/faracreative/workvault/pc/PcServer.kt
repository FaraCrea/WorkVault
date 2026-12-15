package com.faracreative.workvault.pc

import androidx.room.InvalidationTracker
import com.faracreative.workvault.data.Item
import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.data.Who
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.GZIPOutputStream

/**
 * Server HTTP lokal untuk mengelola arsip dari browser PC. Hidup hanya saat sakelar Koneksi PC dinyalakan, dilindungi PIN 6 digit.
 * Dibuat cepat: sambungan dipertahankan (keep-alive), jawaban dikompres (gzip), daftar dikirim sekali lalu hanya dicek nomor versinya.
 */
class PcServer(private val port: Int, private val pin: String, private val onActivity: () -> Unit = {}) {
    private var server: ServerSocket? = null
    private val pool = ThreadPoolExecutor(8, 8, 30, TimeUnit.SECONDS, LinkedBlockingQueue()).apply { allowCoreThreadTimeOut(true) }
    private val token = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    @Volatile private var fails = 0
    @Volatile private var lockedUntil = 0L
    private val version = AtomicLong(1)
    private val observer = object : InvalidationTracker.Observer(arrayOf("item", "folder", "sender")) {
        override fun onInvalidated(tables: Set<String>) { version.incrementAndGet() }
    }

    // ---- kiriman dari HP ke PC ("Kirim ke PC" di aplikasi): halaman PC mengunduhnya otomatis
    private val pushes = java.util.concurrent.CopyOnWriteArrayList<Pair<Long, Long>>()
    private val pushSeq = AtomicLong(0)
    fun push(ids: Collection<Long>) { ids.forEach { pushes.add(pushSeq.incrementAndGet() to it) }; while (pushes.size > 200) pushes.removeAt(0) }
    private val zips = java.util.concurrent.ConcurrentHashMap<String, List<Long>>()

    companion object { @Volatile var live: PcServer? = null }

    fun start() {
        val s = ServerSocket(); s.reuseAddress = true; s.bind(InetSocketAddress(port), 50); server = s; live = this
        runCatching { Repo.db.invalidationTracker.addObserver(observer) }
        Thread({ while (!s.isClosed) { try { val c = s.accept(); pool.execute { handle(c) } } catch (_: Exception) {} } }, "wv-pc").apply { isDaemon = true }.start()
    }

    fun stop() {
        if (live === this) live = null
        try { server?.close() } catch (_: Exception) {}
        runCatching { Repo.db.invalidationTracker.removeObserver(observer) }
        pool.shutdownNow()
    }

    private class Req(val method: String, val path: String, val query: Map<String, String>, val headers: Map<String, String>, val ins: InputStream) {
        var bodyLeft: Long = headers["content-length"]?.toLongOrNull()?.coerceAtLeast(0) ?: 0
        val gzip get() = headers["accept-encoding"]?.contains("gzip") == true
        fun body(max: Int): ByteArray? {
            if (bodyLeft > max) return null
            val len = bodyLeft.toInt(); val b = ByteArray(len); var o = 0
            while (o < len) { val n = ins.read(b, o, len - o); if (n <= 0) return null; o += n }
            bodyLeft = 0; return b
        }
    }

    private fun readLine(ins: InputStream, max: Int = 8192): String? {
        val sb = StringBuilder()
        while (true) {
            val b = ins.read(); if (b < 0) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(b.toChar()); if (sb.length > max) return null
        }
    }

    private fun handle(sock: Socket) {
        try {
            sock.soTimeout = 30_000; sock.tcpNoDelay = true
            val ins = BufferedInputStream(sock.getInputStream(), 64 * 1024)
            val out = BufferedOutputStream(sock.getOutputStream(), 64 * 1024)
            while (true) {   // keep-alive: satu sambungan melayani banyak permintaan
                val first = readLine(ins) ?: return
                val parts = first.split(" "); if (parts.size < 2) return
                val headers = HashMap<String, String>()
                while (true) { val l = readLine(ins) ?: return; if (l.isEmpty()) break; val i = l.indexOf(':'); if (i > 0) headers[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim() }
                val rawPath = parts[1]; val path = rawPath.substringBefore('?')
                val q = HashMap<String, String>()
                rawPath.substringAfter('?', "").split('&').filter { it.contains('=') }.forEach { q[it.substringBefore('=')] = URLDecoder.decode(it.substringAfter('='), "UTF-8") }
                val r = Req(parts[0].uppercase(), path, q, headers, ins)
                route(r, out); out.flush()
                if (r.bodyLeft > 0 || headers["connection"]?.equals("close", true) == true) return   // isi permintaan tidak terbaca habis: tutup
            }
        } catch (_: Exception) {
        } finally { try { sock.close() } catch (_: Exception) {} }
    }

    private fun authed(r: Req): Boolean {
        val cs = r.headers["cookie"]?.split(';')?.map { it.trim() } ?: return false
        if (cs.any { it == "wv=$token" }) return true
        val trust = Repo.settings.pcTrust
        // token "acak.kedaluwarsa": berlaku 30 hari di sisi HP juga, bukan hanya di cookie browser
        val exp = trust.substringAfter('.', "").toLongOrNull() ?: return false
        if (System.currentTimeMillis() > exp) return false
        return trust.length >= 32 && cs.any { it.startsWith("wvt=") && MessageDigest.isEqual(it.substring(4).toByteArray(), trust.toByteArray()) }
    }

    private fun head(out: OutputStream, code: Int, type: String, len: Long, extra: String = "") {
        val status = when (code) { 200 -> "OK"; 303 -> "See Other"; 400 -> "Bad Request"; 401 -> "Unauthorized"; 403 -> "Forbidden"; 404 -> "Not Found"; 429 -> "Too Many Requests"; else -> "Error" }
        out.write(("HTTP/1.1 $code $status\r\nContent-Type: $type\r\nContent-Length: $len\r\nConnection: keep-alive\r\nX-Content-Type-Options: nosniff\r\n" +
            (if (extra.contains("Cache-Control")) "" else "Cache-Control: no-store\r\n") + extra + "\r\n").toByteArray())
    }

    private fun respond(out: OutputStream, code: Int, type: String, body: ByteArray, extra: String = "", gzip: Boolean = false) {
        if (gzip && body.size > 1024) {
            val bo = ByteArrayOutputStream(body.size / 4 + 64); GZIPOutputStream(bo).use { it.write(body) }
            val z = bo.toByteArray(); head(out, code, type, z.size.toLong(), extra + "Content-Encoding: gzip\r\n"); out.write(z)
        } else { head(out, code, type, body.size.toLong(), extra); out.write(body) }
    }

    private fun html(out: OutputStream, code: Int, s: String, gzip: Boolean = false) = respond(out, code, "text/html; charset=utf-8", s.toByteArray(), gzip = gzip)
    private fun json(r: Req, out: OutputStream, s: String, code: Int = 200) = respond(out, code, "application/json; charset=utf-8", s.toByteArray(), gzip = r.gzip)
    private fun ok(r: Req, out: OutputStream, extra: JSONObject? = null) = json(r, out, (extra ?: JSONObject()).put("ok", true).put("v", version.get()).toString())
    private fun fail(r: Req, out: OutputStream, msg: String) = json(r, out, JSONObject().put("ok", false).put("error", msg).toString())

    private val appPage: String by lazy { Repo.app.assets.open("pc/index.html").use { it.readBytes().toString(Charsets.UTF_8) } }

    private fun mimeOf(it: Item): String = it.mime ?: when (it.title.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"; "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "webp" -> "image/webp"; "gif" -> "image/gif"
        "txt", "csv" -> "text/plain; charset=utf-8"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"; "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "zip" -> "application/zip"; else -> "application/octet-stream"
    }

    private fun sendFile(out: OutputStream, f: File, type: String, extra: String) {
        head(out, 200, type, f.length(), extra)
        f.inputStream().use { it.copyTo(out, 64 * 1024) }
    }

    private fun ids(o: JSONObject): List<Long> = o.optJSONArray("ids")?.let { a -> (0 until a.length()).map { a.getLong(it) } } ?: emptyList()

    private fun dataJson(): String = runBlocking {
        val senders = Repo.dao.allSenders().groupBy { it.itemId }
        val items = JSONArray()
        for (it in Repo.dao.activeAll()) {
            val s = senders[it.id]?.minByOrNull { x -> x.at }
            val o = JSONObject().put("id", it.id).put("k", it.kind).put("s", it.sub).put("t", it.title).put("f", it.folder).put("c", it.createdAt)
                .put("st", it.status).put("sv", Repo.saveState(it))
            if (it.url != null) o.put("u", it.url)
            if (it.pinned) o.put("p", 1)
            if (it.isNew) o.put("nw", 1)
            if (it.tags.isNotEmpty()) o.put("g", it.tags)
            if (!it.note.isNullOrBlank()) o.put("n", it.note)
            if (it.size > 0) o.put("z", it.size)
            if (it.thumb != null) o.put("th", it.thumb)
            if (it.dpp > 0) o.put("pr", it.total)
            if (it.address != null) o.put("ad", it.address)
            if (it.brand != null) o.put("br", it.brand)
            if (it.vendor != null) o.put("vd", it.vendor)
            if (s != null) o.put("w", if (s.chat == "Pribadi" || s.chat.isBlank() || s.chat == s.name) s.name else "${s.name} · ${s.chat}")
            items.put(o)
        }
        val folders = JSONArray(); Repo.dao.folders().forEach { folders.put(it.name) }
        JSONObject().put("v", version.get()).put("folders", folders).put("items", items).put("trash", Repo.settings.trashEnabled.value).put("tc", Repo.dao.trashList().size).put("p", pushSeq.get()).toString()
    }

    private fun act(r: Req, out: OutputStream) {
        val o = try { JSONObject((r.body(512 * 1024) ?: return fail(r, out, "Permintaan terlalu besar")).toString(Charsets.UTF_8)) } catch (e: Exception) { return fail(r, out, "Permintaan tidak terbaca") }
        val ids = ids(o)
        try {
            runBlocking {
                when (o.optString("op")) {
                    "move" -> { val f = o.getString("folder"); if (Repo.dao.folders().none { it.name == f }) throw IllegalArgumentException("Folder tidak ada"); Repo.move(ids, f) }
                    "status" -> Repo.setStatus(ids, o.getString("status").takeIf { it in setOf("baru", "proses", "selesai") } ?: "baru")
                    "pin" -> Repo.setPinned(ids, o.optBoolean("on", true))
                    "trash" -> if (Repo.settings.trashEnabled.value) Repo.trash(ids) else Repo.purge(ids)
                    "rename" -> Repo.rename(o.getLong("id"), o.getString("title").ifBlank { throw IllegalArgumentException("Nama kosong") })
                    "note" -> Repo.setNote(o.getLong("id"), o.optString("note"))
                    "tags" -> Repo.setTags(o.getLong("id"), o.optString("tags").split(','))
                    "addtag", "deltag" -> {
                        val t = o.getString("tag").trim().trimStart('#'); if (t.isEmpty()) throw IllegalArgumentException("Tag kosong")
                        for (it in Repo.dao.byIds(ids)) {
                            val cur = it.tagList
                            val next = if (o.getString("op") == "addtag") (if (cur.any { x -> x.equals(t, true) }) cur else cur + t) else cur.filterNot { x -> x.equals(t, true) }
                            if (next != cur) Repo.setTags(it.id, next)
                        }
                    }
                    "secure" -> Repo.secureAll(ids)
                    "restore" -> Repo.restore(ids)
                    "purge" -> Repo.purge(ids.filter { i -> Repo.dao.byId(i)?.deletedAt != null })
                    "clip" -> {
                        val t = o.getString("text").take(100_000); if (t.isBlank()) throw IllegalArgumentException("Teks kosong")
                        android.os.Handler(android.os.Looper.getMainLooper()).post { runCatching { (Repo.app.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("Dari PC", t)) } }
                    }
                    "zip" -> {
                        if (ids.isEmpty()) throw IllegalArgumentException("Tidak ada file")
                        val k = ByteArray(8).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
                        if (zips.size > 20) zips.clear(); zips[k] = ids
                        return@runBlocking ok(r, out, JSONObject().put("k", k))
                    }
                    "addlink" -> {
                        val urls = com.faracreative.workvault.util.Urls.extract(o.getString("url"))
                        if (urls.isEmpty()) throw IllegalArgumentException("Tidak ada link yang valid")
                        var dup = 0
                        for (u in urls) { if (Repo.findLink(u) != null) dup++; Repo.addLink(u, Who("Komputer (PC)", "PC", "Pribadi"), folder = o.optString("folder").takeIf { f -> f.isNotBlank() && Repo.dao.folders().any { it.name == f } }) }
                        return@runBlocking ok(r, out, JSONObject().put("added", urls.size - dup).put("dup", dup))
                    }
                    "newfolder" -> if (!Repo.addFolder(o.getString("name"))) throw IllegalArgumentException("Nama kosong atau sudah dipakai")
                    "renamefolder" -> if (!Repo.renameFolder(o.getString("old"), o.getString("name"))) throw IllegalArgumentException("Nama kosong, sudah dipakai, atau folder Umum")
                    "delfolder" -> if (!Repo.deleteFolder(o.getString("name"))) throw IllegalArgumentException("Folder belum kosong, atau folder Umum")
                    else -> throw IllegalArgumentException("Perintah tidak dikenal")
                }
                ok(r, out)
            }
        } catch (e: Exception) { fail(r, out, e.message ?: "Gagal") }
    }

    private fun route(r: Req, out: OutputStream) {
        when {
            r.method == "GET" && r.path == "/" -> html(out, 200, if (authed(r)) appPage else loginPage(null), r.gzip)
            r.method == "POST" && r.path == "/login" -> {
                val now = System.currentTimeMillis()
                if (now < lockedUntil) { r.body(400); html(out, 429, loginPage("Terlalu banyak percobaan. Tunggu semenit.")); return }
                val body = (r.body(400) ?: ByteArray(0)).toString(Charsets.UTF_8)
                val given = body.substringAfter("pin=", "").substringBefore('&').replace("+", "").replace("%20", "").trim()
                if (MessageDigest.isEqual(given.toByteArray(), pin.replace(" ", "").toByteArray())) {
                    fails = 0
                    var extra = "Location: /\r\nSet-Cookie: wv=$token; Path=/; HttpOnly; SameSite=Strict\r\n"
                    if (body.contains("keep=1")) {
                        var t = Repo.settings.pcTrust
                        val exp = t.substringAfter('.', "").toLongOrNull() ?: 0L
                        if (t.length < 32 || now > exp) { t = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) } + "." + (now + 2_592_000_000L); Repo.settings.pcTrust = t }
                        extra += "Set-Cookie: wvt=$t; Path=/; Max-Age=2592000; HttpOnly; SameSite=Strict\r\n"
                    }
                    respond(out, 303, "text/plain", ByteArray(0), extra)
                } else {
                    fails++; if (fails >= 5) { lockedUntil = now + 60_000; fails = 0 }
                    html(out, 401, loginPage("Kode salah."))
                }
            }
            r.method == "GET" && r.path == "/logout" -> respond(out, 303, "text/plain", ByteArray(0), "Location: /\r\nSet-Cookie: wv=; Path=/; Max-Age=0\r\nSet-Cookie: wvt=; Path=/; Max-Age=0\r\n")
            !authed(r) -> respond(out, 401, "application/json", """{"error":"unauthorized"}""".toByteArray())
            // perubahan hanya diterima dari halaman kita sendiri (header khusus tidak bisa dikirim situs lain)
            r.method == "POST" && r.headers["x-wv"] != "1" -> respond(out, 403, "text/plain", "x".toByteArray())
            else -> { onActivity(); api(r, out) }
        }
    }

    private fun api(r: Req, out: OutputStream) {
        when {
            r.method == "GET" && r.path == "/api/ver" -> json(r, out, """{"v":${version.get()},"p":${pushSeq.get()}}""")
            r.method == "GET" && r.path == "/api/pushes" -> {
                val after = r.query["after"]?.toLongOrNull() ?: 0
                val a = JSONArray()
                runBlocking { for ((seq, id) in pushes) { if (seq <= after) continue; val it = Repo.dao.byId(id) ?: continue; a.put(JSONObject().put("seq", seq).put("id", id).put("k", it.kind).put("t", it.title).put("u", it.url ?: "").put("z", it.size)) } }
                json(r, out, a.toString())
            }
            r.method == "GET" && r.path == "/api/trash" -> {
                val a = JSONArray()
                runBlocking { Repo.dao.trashList().forEach { a.put(JSONObject().put("id", it.id).put("k", it.kind).put("s", it.sub).put("t", it.title).put("f", it.folder).put("c", it.deletedAt ?: 0).put("z", it.size).put("u", it.url ?: "")) } }
                json(r, out, a.toString())
            }
            r.method == "GET" && r.path == "/api/zip" -> {
                val list = zips.remove(r.query["k"] ?: "") ?: return respond(out, 404, "text/plain", "x".toByteArray())
                out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/zip\r\nContent-Disposition: attachment; filename=\"WorkVault_${System.currentTimeMillis() / 1000}.zip\"\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray())
                val used = HashSet<String>()
                val z = java.util.zip.ZipOutputStream(out); z.setLevel(1)
                val links = StringBuilder()
                runBlocking { Repo.dao.byIds(list) }.forEach { item ->
                    if (item.kind == "link") { links.append(item.title).append("\r\n").append(item.url ?: "").append("\r\n\r\n"); return@forEach }
                    val f = Repo.fileOf(item) ?: return@forEach
                    var name = item.title.replace(Regex("""[\\/:*?"<>|]"""), "_"); var n = 2
                    while (!used.add(name.lowercase())) { name = item.title.substringBeforeLast('.') + " (${n++})" + (if (item.title.contains('.')) "." + item.title.substringAfterLast('.') else "") }
                    z.putNextEntry(java.util.zip.ZipEntry(name)); f.inputStream().use { it.copyTo(z, 64 * 1024) }; z.closeEntry()
                }
                if (links.isNotEmpty()) { z.putNextEntry(java.util.zip.ZipEntry("Daftar link.txt")); z.write(links.toString().toByteArray()); z.closeEntry() }
                z.finish(); out.flush()
                r.bodyLeft = 1   // panjang tidak diketahui: tutup sambungan setelah selesai
            }
            r.method == "GET" && r.path == "/api/data" -> json(r, out, dataJson())
            r.method == "GET" && r.path == "/api/search" -> {
                val ids = runBlocking { Repo.search(r.query["q"] ?: "") }
                json(r, out, JSONArray(ids.toList()).toString())
            }
            r.method == "GET" && r.path == "/api/detail" -> {
                val id = r.query["id"]?.toLongOrNull() ?: return respond(out, 404, "text/plain", "x".toByteArray())
                val o = JSONObject()
                runBlocking {
                    o.put("body", (Repo.dao.bodyFor(id) ?: "").take(20_000))
                    o.put("senders", JSONArray().also { a -> Repo.dao.sendersFor(id).forEach { s -> a.put(JSONObject().put("n", s.name).put("c", s.chat).put("s", s.source).put("at", s.at)) } })
                }
                json(r, out, o.toString())
            }
            r.method == "GET" && r.path == "/api/thumb" -> {
                val name = r.query["n"]?.takeIf { it.matches(Regex("""[A-Za-z0-9_.-]+""")) }
                val f = name?.let { File(Repo.app.filesDir, "thumbs/$it") }?.takeIf { it.isFile }
                if (f == null) respond(out, 404, "text/plain", "x".toByteArray()) else sendFile(out, f, "image/jpeg", "Cache-Control: private, max-age=3600\r\n")
            }
            r.method == "GET" && r.path == "/api/file" -> {
                val id = r.query["id"]?.toLongOrNull() ?: return respond(out, 404, "text/plain", "x".toByteArray())
                val item = runBlocking { Repo.dao.byId(id) }
                val f = item?.let { Repo.fileOf(it) }
                if (item == null || f == null) { respond(out, 404, "text/plain; charset=utf-8", "Berkas tidak ditemukan di HP".toByteArray()); return }
                val enc = URLEncoder.encode(item.title, "UTF-8").replace("+", "%20")
                sendFile(out, f, mimeOf(item), "Content-Disposition: ${if (r.query["inline"] == "1") "inline" else "attachment"}; filename*=UTF-8''$enc\r\n")
            }
            r.method == "POST" && r.path == "/api/act" -> act(r, out)
            r.method == "POST" && r.path == "/api/export" -> {
                val o = try { JSONObject((r.body(512 * 1024) ?: return fail(r, out, "Terlalu besar")).toString(Charsets.UTF_8)) } catch (e: Exception) { return fail(r, out, "Tidak terbaca") }
                val f = runBlocking { val items = Repo.dao.byIds(ids(o)).sortedByDescending { it.createdAt }; com.faracreative.workvault.export.Exporter.xlsx(Repo.app, items, "Daftar_WorkVault", false) }
                sendFile(out, f, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Content-Disposition: attachment; filename=\"${f.name}\"\r\n")
            }
            r.method == "POST" && r.path == "/api/upload" -> {
                val name = r.query["name"] ?: "dari-pc"
                val len = r.bodyLeft
                if (len <= 0 || len > 600L * 1024 * 1024) { fail(r, out, "Ukuran file tidak didukung (maksimal 600 MB)"); return }
                val limited = object : InputStream() {
                    override fun read(): Int { if (r.bodyLeft <= 0) return -1; val b = r.ins.read(); if (b >= 0) r.bodyLeft--; return b }
                    override fun read(b: ByteArray, off: Int, l: Int): Int { if (r.bodyLeft <= 0) return -1; val n = r.ins.read(b, off, minOf(l.toLong(), r.bodyLeft).toInt()); if (n > 0) r.bodyLeft -= n; return n }
                }
                val folder = r.query["folder"]?.takeIf { f -> f.isNotBlank() && runBlocking { Repo.dao.folders().any { it.name == f } } }
                val id = runBlocking { Repo.addFile(limited, name, null, Who("Komputer (PC)", "Transfer Wi-Fi", "PC"), folder = folder) }
                json(r, out, JSONObject().put("ok", id != null).put("id", id ?: -1).put("v", version.get()).toString())
            }
            else -> respond(out, 404, "text/plain", "Tidak ditemukan".toByteArray())
        }
    }

    private fun loginPage(err: String?) = """<!doctype html><html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>WorkVault</title>
<style>body{font-family:system-ui,sans-serif;background:#f1f8f2;color:#11261a;display:flex;min-height:100vh;align-items:center;justify-content:center;margin:0}
.c{background:#fff;border:1px solid #d8e8dc;border-radius:20px;padding:28px;width:min(92vw,360px);text-align:center;box-shadow:0 8px 30px rgba(16,60,30,.1)}
.l{width:52px;height:52px;border-radius:15px;background:linear-gradient(135deg,#22a55b,#0d9488);color:#fff;font:800 26px system-ui;display:flex;align-items:center;justify-content:center;margin:0 auto 14px}
input{width:100%;box-sizing:border-box;font-size:28px;letter-spacing:8px;text-align:center;padding:12px;border:1px solid #bcd5c3;border-radius:12px;margin:14px 0}
button{width:100%;padding:13px;border:0;border-radius:12px;background:#15803d;color:#fff;font-size:16px;font-weight:700;cursor:pointer}
.e{color:#b91c1c;font-size:14px;margin-top:10px}p{color:#47604f;font-size:14px;margin:6px 0}</style></head><body><form class="c" method="post" action="/login">
<div class="l">W</div><h2 style="margin:0">WorkVault</h2><p>Masukkan kode 6 digit yang tampil di layar HP.</p>
<input name="pin" inputmode="numeric" maxlength="7" autocomplete="off" autofocus placeholder="••••••"><label style="display:flex;gap:8px;align-items:center;justify-content:center;font-size:14px;color:#47604f;margin-bottom:12px"><input type="checkbox" name="keep" value="1" style="width:18px;height:18px;margin:0"> Ingat PC ini 30 hari (hanya untuk laptop pribadi)</label><button>Masuk</button>${if (err != null) "<div class=\"e\">$err</div>" else ""}</form></body></html>"""
}
