package com.faracreative.workvault.data

import android.content.Context
import androidx.room.Room
import com.faracreative.workvault.net.Extractors
import com.faracreative.workvault.net.Fetcher
import com.faracreative.workvault.net.Geo
import com.faracreative.workvault.net.followJs
import com.faracreative.workvault.net.Parsers
import com.faracreative.workvault.notif.Notifs
import com.faracreative.workvault.util.Fmt
import com.faracreative.workvault.util.Hash
import com.faracreative.workvault.util.Urls
import com.faracreative.workvault.util.safeName
import com.faracreative.workvault.util.subFromName
import com.faracreative.workvault.work.Jobs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest

data class Who(val name: String, val source: String, val chat: String)

sealed class PriceResult {
    data class Changed(val old: Long, val new: Long) : PriceResult()
    object Same : PriceResult()
    data class Failed(val why: String) : PriceResult()
}

object Repo {
    lateinit var app: Context
    lateinit var db: AppDb
    lateinit var dao: ItemDao
    lateinit var settings: Settings
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val vaultDir: File get() = File(app.filesDir, "vault").apply { mkdirs() }

    // ---- penyimpanan berkas
    // Mode "terlihat": Documents/WorkVault/<folder proyek>/<nama file> (butuh izin Akses semua file).
    // Mode "pribadi": filesDir/vault/<bulan>/<hash>_<nama> (cadangan bila izin belum ada). filePath mutlak (diawali "/") = mode terlihat.
    val sharedRoot: File get() = File(android.os.Environment.getExternalStorageDirectory(), "WorkVault")
    /** Lokasi lama (v1.1.0): Documents/WorkVault. Dipindah ke akar penyimpanan. */
    private val legacyRoot: File get() = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS), "WorkVault")

    /** Pindahkan isi Documents/WorkVault ke /WorkVault dan perbarui jalur di database. */
    suspend fun migrateLegacyRoot(): Int {
        if (!useShared()) return 0
        val old = legacyRoot; val new = sharedRoot
        var n = 0
        val oldP = old.absolutePath + "/"
        for (it in dao.withAbsPath()) {
            val p = it.filePath ?: continue
            if (!p.startsWith(oldP)) continue
            val dest = uniqueFile(File(new, p.removePrefix(oldP)).parentFile!!.apply { mkdirs() }, File(p).name)
            if (moveFile(File(p), dest)) { dao.update(it.copy(filePath = dest.absolutePath)); n++ }
        }
        // sisa folder kosong/berkas lain milik pengguna ikut dipindah bila memungkinkan
        runCatching { if (old.isDirectory) { old.walkBottomUp().filter { d -> d.isDirectory && d.list()?.isEmpty() == true }.forEach { d -> d.delete() } } }
        return n
    }
    private val trashDir: File get() = File(sharedRoot, ".Sampah")
    fun useShared(): Boolean = settings.sharedStorage.value && com.faracreative.workvault.capture.AutoFolders.hasAccess(app)
    fun resolve(path: String?): File? = path?.let { if (it.startsWith("/")) File(it) else File(vaultDir, it) }
    /** Berkas yang bisa dibaca: salinan WorkVault bila ada, jika tidak file asli (mis. di folder WhatsApp). */
    fun fileOf(it: Item): File? = resolve(it.filePath)?.takeIf { f -> f.exists() } ?: it.origPath?.let { p -> File(p) }?.takeIf { f -> f.exists() }
    fun copyOf(it: Item): File? = resolve(it.filePath)?.takeIf { f -> f.exists() }

    /** Status penyimpanan: "safe" (ada salinan / info link tersimpan), "wa" (masih asli di WhatsApp), "lost" (asli hilang, belum aman), "new" (link baru dicatat). */
    fun saveState(it: Item): String {
        if (it.kind == "link") return if (it.enriched) "safe" else "new"
        if (copyOf(it) != null) return "safe"
        if (it.origPath != null) return if (File(it.origPath).exists()) "wa" else "lost"
        return if (it.filePath != null) "lost" else "safe"   // salinan tercatat tapi berkasnya sudah dihapus dan tidak ada file asli
    }
    private fun folderDir(folder: String): File = File(sharedRoot, folder.safeName()).apply { mkdirs() }

    /** Nama berkas yang belum dipakai di folder tujuan: "nama.pdf" -> "nama (2).pdf". */
    private fun uniqueFile(dir: File, name: String): File {
        var f = File(dir, name); if (!f.exists()) return f
        val base = name.substringBeforeLast('.', name); val ext = name.substringAfterLast('.', "")
        var n = 2
        while (true) { f = File(dir, if (ext.isEmpty()) "$base ($n)" else "$base ($n).$ext"); if (!f.exists()) return f; n++ }
    }

    /** Pindahkan berkas fisik (rename, atau salin lalu hapus bila beda penyimpanan). */
    private fun moveFile(src: File, dest: File): Boolean {
        dest.parentFile?.mkdirs()
        if (src.renameTo(dest)) return true
        return try { src.copyTo(dest, true); src.delete(); true } catch (e: Exception) { false }
    }

    fun isReady() = ::settings.isInitialized

    fun init(ctx: Context) {
        app = ctx.applicationContext
        db = Room.databaseBuilder(app, AppDb::class.java, "workvault.db").addMigrations(object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE item ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE item ADD COLUMN note TEXT")
                db.execSQL("ALTER TABLE item ADD COLUMN priceTarget INTEGER NOT NULL DEFAULT 0")
            }
        }, object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE item ADD COLUMN gross INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE item ADD COLUMN thumb TEXT")
                // lokasi lama dibaca ulang supaya nama/alamat/gambar peta terisi; harga INAPROC dihitung ulang saat dicek berikutnya
                db.execSQL("UPDATE item SET enriched = 0, enrichTries = 0 WHERE sub = 'maps'")
            }
        }, object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // link Shopee/Tokopedia yang tersimpan sebagai "web" dibaca ulang dengan parser baru
                db.execSQL("UPDATE item SET sub = 'shopee', enriched = 0, enrichTries = 0 WHERE kind = 'link' AND sub = 'web' AND (url LIKE '%shp.ee%' OR url LIKE '%shopee.co.id%' OR url LIKE '%shopee.com%')")
                db.execSQL("UPDATE item SET sub = 'tokopedia', enriched = 0, enrichTries = 0 WHERE kind = 'link' AND sub = 'web' AND (url LIKE '%tokopedia.com%' OR url LIKE '%tokopedia.link%')")
            }
        }, object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) { db.execSQL("ALTER TABLE item ADD COLUMN origPath TEXT") }
        }).build()
        dao = db.dao()
        settings = Settings(app)
    }

    val DEFAULT_FOLDERS = listOf("Umum", "Pengadaan Alkes", "Katalog & Harga", "Lokasi Survei")

    /** Folder bawaan dibuat sekali (bertanda di pengaturan) supaya tetap lengkap walau aplikasi sempat berhenti di tengah. */
    suspend fun ensureFolders() {
        if (settings.foldersSeeded) return
        DEFAULT_FOLDERS.forEachIndexed { i, n -> dao.insertFolder(Folder(n, i, i)) }
        settings.foldersSeeded = true
    }

    suspend fun addFolder(name: String): Boolean {
        val n = name.trim().take(40)
        if (n.isBlank() || dao.folders().any { it.name.equals(n, true) }) return false
        val all = dao.folders()
        dao.insertFolder(Folder(n, all.size, (all.maxOfOrNull { it.sortOrder } ?: 0) + 1))
        if (useShared()) runCatching { folderDir(n) }
        return true
    }

    /** Ubah nama folder proyek: catatan, folder fisik di WorkVault, jalur salinan, aturan folder, dan indeks pencarian ikut diperbarui. */
    suspend fun renameFolder(old: String, newName: String): Boolean {
        val n = newName.trim().take(40)
        if (old == DEFAULT_FOLDERS.first() || n.isBlank() || n == old) return false
        if (dao.folders().any { it.name.equals(n, true) && !it.name.equals(old, true) }) return false
        val f = dao.folders().firstOrNull { it.name == old } ?: return false
        if (useShared()) {
            val od = File(sharedRoot, old.safeName()); val nd = File(sharedRoot, n.safeName())
            if (od.isDirectory && od.absolutePath != nd.absolutePath) {
                nd.mkdirs()
                val moved = HashMap<String, String>()
                od.listFiles().orEmpty().forEach { src -> val dest = uniqueFile(nd, src.name); if (moveFile(src, dest)) moved[src.absolutePath] = dest.absolutePath }
                od.delete()
                for (it in dao.withAbsPath()) { val to = moved[it.filePath] ?: continue; dao.update(it.copy(filePath = to)) }
            }
        }
        dao.insertFolder(Folder(n, f.colorIdx, f.sortOrder))
        dao.renameFolderItems(old, n)
        dao.deleteFolder(old)
        settings.renameFolderInRules(old, n)
        if (settings.lastFolder == old) settings.lastFolder = n
        for (it in dao.activeAll()) if (it.folder == n) reindex(it.id)
        return true
    }

    suspend fun deleteFolder(name: String): Boolean {
        if (name == "Umum" || dao.countInFolder(name) > 0) return false
        dao.deleteFolder(name)
        if (useShared()) runCatching { File(sharedRoot, name.safeName()).let { d -> if (d.isDirectory && (d.list()?.isEmpty() == true)) d.delete() } }
        return true
    }

    /** Kunci aturan folder: nama chat/grup, atau nama pengirim bila chat pribadi. */
    fun ruleKey(name: String, chat: String) = if (chat == "Pribadi" || chat.isBlank()) name else chat

    /** Terapkan aturan folder ke arsip yang sudah ada. */
    suspend fun applyFolderRules(): Int {
        val rules = settings.folderRules.value; if (rules.isEmpty()) return 0
        var n = 0
        for (it in dao.activeAll()) {
            val s = dao.sendersFor(it.id).firstOrNull { s -> s.source != "Folder" } ?: continue
            val target = rules[ruleKey(s.name, s.chat)] ?: continue
            if (target != it.folder) { move(listOf(it.id), target); n++ }
        }
        return n
    }

    private val PSEUDO_SOURCES = setOf("Folder", "Screenshot", "Clipboard", "PC", "Transfer Wi-Fi")

    private suspend fun suggestFolder(who: Who?, sub: String): String {
        val folders = dao.folders().map { it.name }
        who?.let { w -> settings.folderRules.value[ruleKey(w.name, w.chat)]?.takeIf { it in folders }?.let { return it } }
        // "Ikut folder terakhir pengirim" hanya untuk orang/grup sungguhan. Pengirim semu (folder pantauan, tangkapan layar,
        // clipboard, PC) dulu membuat semua file baru dari folder WhatsApp ikut ke folder proyek terakhir lalu otomatis disalin.
        who?.takeIf { it.source !in PSEUDO_SOURCES }?.let { w -> dao.lastFolderForSender(w.name, w.chat)?.takeIf { it in folders }?.let { return it } }
        if (sub == "maps") folders.firstOrNull { it.contains("Lokasi", true) }?.let { return it }
        if (sub == "inaproc") folders.firstOrNull { it.contains("Katalog", true) }?.let { return it }
        return settings.lastFolder.takeIf { it in folders } ?: folders.firstOrNull() ?: "Umum"
    }

    // ------------------------------------------------------------------ pengirim & indeks
    private suspend fun attachSender(id: Long, who: Who?, at: Long) {
        if (who == null) return
        val ex = dao.sendersFor(id)
        if (ex.any { it.name.equals(who.name, true) && it.chat.equals(who.chat, true) }) return
        dao.insertSender(Sender(itemId = id, name = who.name, source = who.source, chat = who.chat, at = at))
    }

    suspend fun reindex(id: Long) {
        val it = dao.byId(id) ?: return
        if (it.deletedAt != null) { dao.ftsDelete(id); return }
        val senders = dao.sendersFor(id)
        val body = dao.bodyFor(id) ?: ""
        val meta = buildList {
            add(it.folder); it.brand?.let(::add); it.vendor?.let(::add); it.address?.let(::add); it.url?.let(::add); it.tkdn?.let(::add)
            if (it.sub == "inaproc") add("PPN DPP harga")
            it.tagList.forEach { t -> add(t) }; it.note?.let(::add)
            senders.forEach { s -> add(s.name); add(s.chat) }
        }.joinToString(" ")
        dao.ftsDelete(id)
        dao.ftsInsert(ItemFts(id, it.title, body, meta))
    }

    // ------------------------------------------------------------------ tambah link
    /** Link yang sama sudah tersimpan? (dipakai untuk peringatan dobel) */
    suspend fun findLink(url: String): Item? {
        val u = Urls.trim(url.trim()); if (!u.startsWith("http", true)) return null
        return dao.findByNormUrl(Urls.normalize(u))?.takeIf { it.deletedAt == null }
    }

    /** Beri tag situs ke link lama yang belum punya tag itu. */
    suspend fun applySiteTags(): Int {
        var n = 0
        for (it in dao.activeAll()) {
            if (it.kind != "link") continue
            val t = Urls.siteTag(it.url ?: continue) ?: continue
            if (it.tagList.any { x -> x.equals(t, true) }) continue
            dao.update(it.copy(tags = (it.tagList + t).joinToString(","))); reindex(it.id); n++
        }
        return n
    }

    /** @return id item, atau null bila tidak valid. Link yang sudah ada tidak digandakan: pengirimnya saja yang ditautkan. */
    suspend fun addLink(url: String, who: Who?, clean: Boolean = false, folder: String? = null, at: Long = System.currentTimeMillis(), enqueue: Boolean = true): Long? {
        val u = Urls.trim(url.trim())
        if (!u.startsWith("http", true)) return null
        val norm = Urls.normalize(u)
        dao.findByNormUrl(norm)?.let { ex0 ->
            // Link yang ada di Sampah lalu dibagikan/diterima lagi: kembalikan, jangan ditautkan diam-diam ke item yang tak terlihat.
            val ex = if (ex0.deletedAt != null) { restore(listOf(ex0.id)); dao.byId(ex0.id) ?: ex0 } else ex0
            attachSender(ex.id, who, at); if (who != null && ex.clean) dao.update(ex.copy(clean = false))
            reindex(ex.id); return ex.id
        }
        val sub = Urls.classify(u)
        val f = folder ?: suggestFolder(who, sub)
        val now = System.currentTimeMillis()
        val id = dao.insert(Item(kind = "link", sub = sub, title = Urls.titleFromUrl(u), url = u, normUrl = norm, folder = f,
            clean = clean || who == null, isNew = !clean && who != null, createdAt = at, updatedAt = now,
            tags = if (settings.autoTag.value) Urls.siteTag(u) ?: "" else ""))
        attachSender(id, who, at)
        reindex(id)
        if (who != null) settings.markCapture()
        if (enqueue) Jobs.enrichLinks(app)
        return id
    }

    // ------------------------------------------------------------------ tambah file
    suspend fun addFile(input: InputStream, displayName: String, mime: String?, who: Who?, clean: Boolean = false, folder: String? = null, at: Long = System.currentTimeMillis(), enqueue: Boolean = true): Long? {
        val name = displayName.safeName()
        val tmp = File(app.cacheDir, "in_${System.nanoTime()}")
        val md = MessageDigest.getInstance("SHA-256")
        var size = 0L
        DigestInputStream(input, md).use { ins -> tmp.outputStream().use { out ->
            val buf = ByteArray(64 * 1024)
            while (true) { val n = ins.read(buf); if (n <= 0) break; out.write(buf, 0, n); size += n }
        } }
        if (size == 0L) { tmp.delete(); return null }
        val sha = md.digest().joinToString("") { "%02x".format(it) }
        dao.findBySha(sha)?.let { ex0 ->
            tmp.delete()
            val ex = if (ex0.deletedAt != null) { restore(listOf(ex0.id)); dao.byId(ex0.id) ?: ex0 } else ex0
            attachSender(ex.id, who, at)
            if (who != null && ex.clean) dao.update(ex.copy(clean = false))
            reindex(ex.id); return ex.id
        }
        val sub = subFromName(name, mime)
        val f = folder ?: suggestFolder(who, sub)
        val stored: String
        if (useShared()) {
            val dest = uniqueFile(folderDir(f), name)
            if (!moveFile(tmp, dest)) { tmp.delete(); return null }
            stored = dest.absolutePath
        } else {
            val month = java.text.SimpleDateFormat("yyyyMM", java.util.Locale.US).format(java.util.Date())
            val rel = "$month/${sha.take(8)}_$name"
            val dest = File(vaultDir, rel).apply { parentFile?.mkdirs() }
            if (!tmp.renameTo(dest)) { tmp.copyTo(dest, true); tmp.delete() }
            stored = rel
        }
        val now = System.currentTimeMillis()
        val id = dao.insert(Item(kind = "file", sub = sub, title = name, filePath = stored, mime = mime, size = size, sha256 = sha, folder = f,
            clean = clean || who == null, isNew = !clean && who != null, createdAt = at, updatedAt = now))
        attachSender(id, who, at)
        reindex(id)
        if (who != null) settings.markCapture()
        if (enqueue) Jobs.enrichFiles(app)
        return id
    }

    // ------------------------------------------------------------------ pengayaan (parser / OCR)
    suspend fun enrich(id: Long) {
        val it = dao.byId(id) ?: return
        if (it.deletedAt != null || it.enriched) return
        val now = System.currentTimeMillis()
        if (it.kind == "link") {
            val url = it.url ?: return
            val page = Fetcher.fetch(url)
            var p = when (it.sub) {
                "inaproc" -> Parsers.inaproc(page, url, settings.ppnPct.value / 100.0)
                "maps" -> Parsers.maps(page, url)
                "shopee", "tokopedia" -> Parsers.market(Fetcher.followJs(page), url)
                else -> Parsers.web(page, url)
            }
            var thumbName: String? = it.thumb
            if ((it.sub == "shopee" || it.sub == "tokopedia" || it.sub == "web") && p.image != null) runCatching {
                val f = java.io.File(app.filesDir, "thumbs/l${id}.jpg")
                if (Geo.image(p.image!!, f)) thumbName = f.name
            }
            if (it.sub == "maps" && p.lat != null && p.lng != null) {
                val geo = Geo.reverse(p.lat!!, p.lng!!)
                val generic = p.title == null || p.title == "Lokasi Google Maps"
                p = p.copy(title = if (generic) (geo?.name ?: p.title) else p.title, address = geo?.address ?: p.address)
                runCatching {
                    val f = java.io.File(app.filesDir, "thumbs/m${id}.jpg")
                    if (Geo.thumb(p.lat!!, p.lng!!, f)) thumbName = f.name
                }
                p = p.copy(text = listOfNotNull(p.title, p.address).joinToString(". "))
            }
            val cur0 = dao.byId(id) ?: return
            val upd = cur0.copy(
                title = p.title?.takeIf { t -> t.isNotBlank() } ?: it.title,
                brand = p.brand ?: it.brand, tkdn = p.tkdn ?: it.tkdn, vendor = p.vendor ?: it.vendor,
                dpp = if (p.dpp > 0) p.dpp else it.dpp, rate = if (p.dpp > 0) p.rate else it.rate, priceSrc = if (p.dpp > 0) p.priceSrc else it.priceSrc, gross = if (p.gross > 0) p.gross else it.gross,
                thumb = if (cur0.thumb?.startsWith("s") == true) cur0.thumb else (thumbName ?: cur0.thumb),   // tangkapan layar yang dipasangkan tidak ditimpa
                address = p.address ?: it.address, rating = p.rating ?: it.rating, hours = p.hours ?: it.hours, lat = p.lat ?: it.lat, lng = p.lng ?: it.lng,
                enriched = true, lastChecked = now, updatedAt = now)
            dao.update(upd)
            if (p.text.isNotBlank()) dao.upsertBody(ItemBody(id, p.text))
            if (upd.sub == "inaproc" && upd.dpp > 0) dao.insertPrice(PricePoint(itemId = id, at = now, total = upd.total))
        } else {
            val f = fileOf(it)
            val text = if (f != null) Extractors.extract(app, f, it.sub, it.title) else ""
            if (text.isNotBlank()) dao.upsertBody(ItemBody(id, text))
            dao.byId(id)?.let { c -> dao.update(c.copy(enriched = true, updatedAt = now)) }
        }
        reindex(id)
    }

    suspend fun markEnrichGaveUp(id: Long) {
        val it = dao.byId(id) ?: return
        dao.update(it.copy(enriched = true, updatedAt = System.currentTimeMillis())); reindex(id)
    }

    /** Cek ulang harga INAPROC untuk satu item. */
    suspend fun refreshPrice(id: Long, notify: Boolean = true): PriceResult {
        val it = dao.byId(id) ?: return PriceResult.Failed("Item tidak ditemukan")
        val url = it.url ?: return PriceResult.Failed("Tidak ada link")
        if (it.sub != "inaproc") return PriceResult.Same
        return try {
            val p = Parsers.inaproc(Fetcher.fetch(url), url, settings.ppnPct.value / 100.0)
            val now = System.currentTimeMillis()
            if (p.dpp <= 0) { dao.update(it.copy(lastChecked = now)); return PriceResult.Failed("Harga tidak terbaca di halaman") }
            val fresh = (dao.byId(id) ?: it).copy(dpp = p.dpp, rate = p.rate, priceSrc = p.priceSrc, gross = if (p.gross > 0) p.gross else it.gross, brand = p.brand ?: it.brand, tkdn = p.tkdn ?: it.tkdn, lastChecked = now, updatedAt = now)
            if (fresh.total != it.total && it.dpp > 0) {
                dao.update(fresh.copy(prevTotal = it.total, priceChanged = true))
                dao.insertPrice(PricePoint(itemId = id, at = now, total = fresh.total))
                val hit = it.priceTarget > 0 && fresh.total <= it.priceTarget && it.total > it.priceTarget
                if (notify) { if (hit) Notifs.priceTarget(app, it.title, fresh.total, it.priceTarget, id) else Notifs.priceChanged(app, it.title, it.total, fresh.total, id) }
                PriceResult.Changed(it.total, fresh.total)
            } else {
                dao.update(fresh)
                if (dao.pricesFor(id).isEmpty()) dao.insertPrice(PricePoint(itemId = id, at = now, total = fresh.total))
                PriceResult.Same
            }
        } catch (e: Exception) { PriceResult.Failed(e.message ?: "Gagal terhubung") }
    }

    // ------------------------------------------------------------------ aksi massal
    suspend fun move(ids: Collection<Long>, folder: String) {
        settings.lastFolder = folder
        dao.byIds(ids.toList()).forEach {
            var path = it.filePath
            // berkas fisik ikut pindah ke folder tujuan (hanya salinan WorkVault, bukan file asli WhatsApp)
            val cur = resolve(path)
            if (it.kind == "file" && path != null && path.startsWith("/") && cur != null && cur.exists() && useShared()) {
                val dest = uniqueFile(folderDir(folder), cur.name)
                if (moveFile(cur, dest)) path = dest.absolutePath
            }
            dao.update(it.copy(folder = folder, filePath = path, updatedAt = System.currentTimeMillis())); reindex(it.id)
            if (folder != DEFAULT_FOLDERS.first()) autoSecure(it.id)   // masuk folder proyek = diamankan
        }
    }

    suspend fun setStatus(ids: Collection<Long>, status: String) {
        dao.byIds(ids.toList()).forEach { dao.update(it.copy(status = status, isNew = false, updatedAt = System.currentTimeMillis())) }
    }

    suspend fun setPinned(ids: Collection<Long>, pinned: Boolean) {
        dao.byIds(ids.toList()).forEach { dao.update(it.copy(pinned = pinned, updatedAt = System.currentTimeMillis())); if (pinned) autoSecure(it.id) }
    }

    suspend fun rename(id: Long, title: String) {
        val it = dao.byId(id) ?: return
        val t = title.trim().take(200)
        var path = it.filePath
        val cur = resolve(path)
        // di folder WorkVault, nama berkas salinan ikut berubah (file asli di WhatsApp tidak tersentuh)
        if (it.kind == "file" && path != null && path.startsWith("/") && cur != null && cur.exists()) {
            val ext = cur.extension
            val newName = t.safeName().let { n -> if (ext.isNotEmpty() && !n.endsWith(".$ext", true)) "$n.$ext" else n }
            if (newName != cur.name) { val dest = uniqueFile(cur.parentFile!!, newName); if (cur.renameTo(dest)) path = dest.absolutePath }
        }
        dao.update(it.copy(title = t, filePath = path, updatedAt = System.currentTimeMillis())); reindex(id)
    }

    suspend fun markSeen(id: Long) {
        val it = dao.byId(id) ?: return
        if (it.isNew || it.priceChanged) dao.update(it.copy(isNew = false, priceChanged = false))
    }

    suspend fun setRemind(id: Long, at: Long?) {
        val it = dao.byId(id) ?: return
        dao.update(it.copy(remindAt = at, updatedAt = System.currentTimeMillis()))
        if (at != null) { Jobs.scheduleReminder(app, id, at); autoSecure(id) } else Jobs.cancelReminder(app, id)
    }

    /** Terapkan tarif PPN ke semua item INAPROC: harga dasar dihitung ulang dari harga di halaman (bila tersimpan). */
    suspend fun applyPpn(pct: Double): Pair<Int, Int> {
        val r = pct / 100.0; var n = 0; var missing = 0
        for (it in dao.activeAll()) {
            if (it.sub != "inaproc" || it.dpp <= 0) continue
            if (it.gross <= 0) { missing++; continue }   // belum punya harga halaman: dihitung setelah dicek ulang
            val dpp = Math.round(it.gross / (1.0 + r))
            if (dpp != it.dpp || it.rate != r) { dao.update(it.copy(dpp = dpp, rate = r, prevTotal = null, priceChanged = false)); n++ }
        }
        return n to missing
    }

    /** Baca teks (OCR) satu gambar atas permintaan pengguna. @return jumlah karakter terbaca */
    suspend fun readText(id: Long): Int {
        val it = dao.byId(id) ?: return 0
        dao.update(it.copy(enriched = false))
        enrich(id)
        return dao.bodyFor(id)?.length ?: 0
    }

    /** Baca ulang info lokasi (nama, alamat, gambar peta) untuk satu item Maps. */
    suspend fun reenrichMaps(id: Long) {
        val it = dao.byId(id) ?: return
        dao.update(it.copy(enriched = false, enrichTries = 0))
        enrich(id)   // langsung, tidak lewat antrean WorkManager (yang menunggu baterai tidak lemah)
    }

    /** Harga yang dicatat sendiri (mis. Shopee/Tokopedia menyembunyikan harga dari halaman). Perubahan dari catatan sebelumnya ditandai naik/turun. */
    suspend fun setManualPrice(id: Long, price: Long) {
        val it = dao.byId(id) ?: return
        val now = System.currentTimeMillis()
        val prev = if (it.dpp > 0) it.total else null
        val changed = prev != null && prev != price
        dao.update(it.copy(dpp = price, rate = 0.0, gross = price, priceSrc = "manual", lastChecked = now, updatedAt = now,
            prevTotal = if (changed) prev else it.prevTotal, priceChanged = changed))
        dao.insertPrice(PricePoint(itemId = id, at = now, total = price))
    }

    // ------------------------------------------------------------------ amankan (salin) / kembali ke asli
    /** Salin file asli ke WorkVault. Hasilnya bebas dipindah atau dihapus. */
    suspend fun secure(id: Long): Boolean {
        val it = dao.byId(id) ?: return false
        if (it.kind != "file") return true
        if (copyOf(it) != null) return true
        val src = it.origPath?.let { p -> File(p) }?.takeIf { f -> f.exists() } ?: return false
        val name = it.title.safeName().let { n -> if (n.contains('.')) n else src.name }
        val stored: String
        if (useShared()) {
            val dest = uniqueFile(folderDir(it.folder), name)
            try { src.copyTo(dest, false) } catch (e: Exception) { dest.delete(); return false }
            stored = dest.absolutePath
        } else {
            val month = java.text.SimpleDateFormat("yyyyMM", java.util.Locale.US).format(java.util.Date())
            val rel = "$month/${(it.sha256 ?: "x").take(8)}_$name"
            val dest = File(vaultDir, rel).apply { parentFile?.mkdirs() }
            try { src.copyTo(dest, true) } catch (e: Exception) { dest.delete(); return false }
            stored = rel
        }
        dao.update(it.copy(filePath = stored, updatedAt = System.currentTimeMillis())); reindex(id)
        return true
    }

    /** Hapus salinan WorkVault; item kembali membaca file asli (hanya bila file asli masih ada). */
    suspend fun unsecure(id: Long): Boolean {
        val it = dao.byId(id) ?: return false
        val orig = it.origPath?.let { p -> File(p) }?.takeIf { f -> f.exists() } ?: return false
        resolve(it.filePath)?.delete()
        dao.update(it.copy(filePath = null, updatedAt = System.currentTimeMillis()))
        return true
    }

    data class Reclaim(val ids: List<Long>, val bytes: Long, val linked: Int, val withOriginal: Int)

    /**
     * Cari file asli (di folder pantauan WhatsApp) untuk salinan lama dengan mencocokkan isi (ukuran lalu SHA-256), lalu hitung salinan
     * "tidak penting" yang aman dihapus: folder Umum, tidak disematkan, tanpa tag/catatan/pengingat, dan file aslinya masih ada.
     */
    suspend fun scanReclaim(): Reclaim {
        val cands = dao.activeAll().filter { it.kind == "file" && it.filePath != null && it.sha256 != null && it.origPath == null }
        val bySize = cands.groupBy { it.size }
        var linked = 0
        for (t in settings.trees.value) {
            if (!t.uri.startsWith("file:")) continue
            val dir = File(android.net.Uri.parse(t.uri).path ?: continue)
            for (f in dir.listFiles().orEmpty()) {
                if (!f.isFile) continue
                val group = bySize[f.length()] ?: continue
                val md = MessageDigest.getInstance("SHA-256")
                try { f.inputStream().use { ins -> val buf = ByteArray(64 * 1024); while (true) { val n = ins.read(buf); if (n <= 0) break; md.update(buf, 0, n) } } } catch (_: Exception) { continue }
                val sha = md.digest().joinToString("") { "%02x".format(it) }
                for (it in group) if (it.sha256 == sha) { dao.byId(it.id)?.let { c -> if (c.origPath == null) { dao.update(c.copy(origPath = f.absolutePath)); linked++ } } }
            }
        }
        val withOrig = dao.activeAll().filter { it.kind == "file" && copyOf(it) != null && it.origPath != null && File(it.origPath).exists() }
        val drop = withOrig.filter { it.folder == DEFAULT_FOLDERS.first() && !it.pinned && it.tagList.isEmpty() && it.note.isNullOrBlank() && it.remindAt == null }
        return Reclaim(drop.map { it.id }, drop.sumOf { it.size }, linked, withOrig.size)
    }

    /** Hapus salinan lalu kembali membaca file asli. Mengembalikan jumlah yang berhasil. */
    suspend fun reclaim(ids: Collection<Long>): Int { var n = 0; for (i in ids) if (unsecure(i)) n++; return n }

    suspend fun autoSecure(id: Long) { if (settings.autoSecure.value) runCatching { secure(id) } }

    suspend fun secureAll(ids: Collection<Long>): Int { var n = 0; for (i in ids) if (secure(i)) n++; return n }

    /** Daftarkan file di folder pantauan TANPA menyalinnya. Kembar (isi sama) hanya menambah pengirim. */
    suspend fun addFileRef(src: File, who: Who?, at: Long = System.currentTimeMillis(), enqueue: Boolean = true, folder: String? = null, enriched: Boolean = false): Long? {
        if (!src.isFile || src.length() == 0L) return null
        val md = MessageDigest.getInstance("SHA-256")
        src.inputStream().use { ins -> val buf = ByteArray(64 * 1024); while (true) { val n = ins.read(buf); if (n <= 0) break; md.update(buf, 0, n) } }
        val sha = md.digest().joinToString("") { "%02x".format(it) }
        dao.findBySha(sha)?.let { ex0 ->
            // file yang sama masuk lagi SETELAH dihapus (kiriman baru): kembalikan dari Sampah
            val del = ex0.deletedAt
            val ex = if (del != null && src.lastModified() > del) { restore(listOf(ex0.id)); dao.byId(ex0.id) ?: ex0 } else ex0
            attachSender(ex.id, who, at)
            if (who != null && ex.clean) dao.update(ex.copy(clean = false))
            if (ex.origPath == null && ex.filePath == null) dao.update(ex.copy(origPath = src.absolutePath))
            reindex(ex.id); return ex.id
        }
        val name = src.name.safeName()
        val sub = subFromName(name, null)
        val f = folder ?: suggestFolder(who, sub)
        val now = System.currentTimeMillis()
        val id = dao.insert(Item(kind = "file", sub = sub, title = name, filePath = null, origPath = src.absolutePath, size = src.length(), sha256 = sha, folder = f,
            clean = who == null, isNew = who != null, createdAt = at, updatedAt = now, enriched = enriched))
        attachSender(id, who, at)
        reindex(id)
        if (who != null) settings.markCapture()
        // folder aturan (grup yang ditandai) atau folder proyek = langsung diamankan
        if (who != null && settings.folderRules.value.containsKey(ruleKey(who.name, who.chat))) autoSecure(id)
        else if (f != DEFAULT_FOLDERS.first()) autoSecure(id)
        if (enqueue) Jobs.enrichFiles(app)
        return id
    }

    suspend fun setTags(id: Long, tags: List<String>) {
        val it = dao.byId(id) ?: return
        dao.update(it.copy(tags = tags.map { t -> t.trim().trimStart('#').replace(',', ' ') }.filter { t -> t.isNotEmpty() }.distinctBy { t -> t.lowercase() }.joinToString(","), updatedAt = System.currentTimeMillis())); reindex(id)
        if (tags.isNotEmpty()) autoSecure(id)
    }

    suspend fun setNote(id: Long, note: String?) {
        val it = dao.byId(id) ?: return
        dao.update(it.copy(note = note?.trim()?.ifEmpty { null }, updatedAt = System.currentTimeMillis())); reindex(id)
        if (!note.isNullOrBlank()) autoSecure(id)
    }
    suspend fun setPriceTarget(id: Long, v: Long) {
        val it = dao.byId(id) ?: return
        dao.update(it.copy(priceTarget = v.coerceAtLeast(0)))
    }

    suspend fun makeClean(id: Long) {
        val it = dao.byId(id) ?: return
        dao.deleteSenders(id)
        dao.update(it.copy(clean = true, isNew = false, updatedAt = System.currentTimeMillis())); reindex(id)
    }

    suspend fun trash(ids: Collection<Long>) {
        val now = System.currentTimeMillis()
        dao.byIds(ids.toList()).forEach {
            var path = it.filePath
            val cur = resolve(path)
            // berkas fisik masuk .Sampah supaya tidak tertinggal di folder proyek
            if (it.kind == "file" && path != null && path.startsWith("/") && cur != null && cur.exists()) {
                val dest = uniqueFile(trashDir.apply { mkdirs() }, "${it.id}_${cur.name}")
                if (moveFile(cur, dest)) path = dest.absolutePath
            }
            dao.update(it.copy(deletedAt = now, filePath = path)); dao.ftsDelete(it.id); Jobs.cancelReminder(app, it.id)
        }
    }

    suspend fun restore(ids: Collection<Long>) {
        dao.byIds(ids.toList()).forEach {
            var path = it.filePath
            val cur = resolve(path)
            if (it.kind == "file" && path != null && path.startsWith("/") && cur != null && cur.exists() && cur.parentFile?.name == ".Sampah") {
                val dest = uniqueFile(folderDir(it.folder), cur.name.substringAfter('_'))
                if (moveFile(cur, dest)) path = dest.absolutePath
            }
            dao.update(it.copy(deletedAt = null, filePath = path)); reindex(it.id)
        }
    }

    /** Pindahkan berkas lama dari penyimpanan pribadi ke Documents/WorkVault/<folder>. */
    suspend fun migrateToShared(): Int {
        if (!useShared()) return 0
        var n = migrateLegacyRoot()
        for (it in dao.activeList()) {
            val p = it.filePath ?: continue
            if (p.startsWith("/")) continue
            val cur = resolve(p) ?: continue
            if (!cur.exists()) continue
            val dest = uniqueFile(folderDir(it.folder), it.title.safeName().let { t -> if (t.contains('.')) t else cur.name })
            if (moveFile(cur, dest)) { dao.update(it.copy(filePath = dest.absolutePath)); n++ }
        }
        return n
    }

    suspend fun purge(ids: Collection<Long>) {
        dao.byIds(ids.toList()).forEach { it0 ->
            resolve(it0.filePath)?.delete()
            Jobs.cancelReminder(app, it0.id)
            dao.ftsDelete(it0.id); dao.deleteBody(it0.id); dao.deleteSenders(it0.id); dao.deletePrices(it0.id); dao.delete(it0.id)
        }
    }

    /**
     * Cocokkan catatan dengan berkas yang benar-benar ada. Salinan yang dihapus manual (mis. folder WorkVault dikosongkan):
     * bila file asli masih ada -> item kembali membaca asli; bila tidak, coba temukan lagi lewat isi (SHA-256) di folder pantauan; sisanya ditandai "Berkas hilang".
     * @return jumlah item yang diperbaiki otomatis
     */
    suspend fun reconcile(): Int {
        val missing = dao.activeAll().filter { it.kind == "file" && it.filePath != null && copyOf(it) == null }
        if (missing.isEmpty()) return 0
        var fixed = 0
        val rest = ArrayList<Item>()
        for (it in missing) {
            val orig = it.origPath?.let { p -> File(p) }?.takeIf { f -> f.exists() }
            if (orig != null) { dao.update(it.copy(filePath = null, updatedAt = System.currentTimeMillis())); fixed++ } else rest.add(it)
        }
        if (rest.isNotEmpty()) {
            val bySize = rest.filter { it.sha256 != null }.groupBy { it.size }
            for (t in settings.trees.value) {
                if (!t.uri.startsWith("file:")) continue
                val dir = File(android.net.Uri.parse(t.uri).path ?: continue)
                for (f in dir.listFiles().orEmpty()) {
                    if (!f.isFile) continue
                    val group = bySize[f.length()] ?: continue
                    val md = MessageDigest.getInstance("SHA-256")
                    try { f.inputStream().use { ins -> val buf = ByteArray(64 * 1024); while (true) { val n = ins.read(buf); if (n <= 0) break; md.update(buf, 0, n) } } } catch (_: Exception) { continue }
                    val sha = md.digest().joinToString("") { "%02x".format(it) }
                    for (it in group) if (it.sha256 == sha) { dao.byId(it.id)?.let { c -> if (copyOf(c) == null) { dao.update(c.copy(origPath = f.absolutePath, filePath = null, updatedAt = System.currentTimeMillis())); fixed++ } } }
                }
            }
        }
        return fixed
    }

    suspend fun purgeExpiredTrash() {
        val cutoff = System.currentTimeMillis() - 30L * 86_400_000L
        purge(dao.trashOlderThan(cutoff).map { it.id })
    }

    // ------------------------------------------------------------------ pencarian
    /** Pencarian penuh-teks dengan awalan kata ("hend" menemukan "Hendra"). */
    suspend fun search(q: String): Set<Long> {
        val tokens = q.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotBlank() }.take(6)
        if (tokens.isEmpty()) return emptySet()
        val fts = tokens.joinToString(" ") { "$it*" }
        val ids = HashSet<Long>()
        runCatching { ids += dao.ftsIds(fts) }
        return ids
    }
}
