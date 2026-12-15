package com.faracreative.workvault.export

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.faracreative.workvault.data.Folder
import com.faracreative.workvault.data.Item
import com.faracreative.workvault.data.ItemBody
import com.faracreative.workvault.data.PricePoint
import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.data.Sender
import com.faracreative.workvault.util.Fmt
import com.faracreative.workvault.util.Urls
import com.faracreative.workvault.util.safeName
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Cadangan format 2: satu ZIP berisi `backup.json` (semua item, pengirim, riwayat harga, teks terindeks) + `files/…`.
 * Bisa digabung ke arsip yang sudah ada tanpa menimpa (kembar dikenali lewat hash dan alamat link).
 */
object BackupManager {
    data class RestoreResult(val links: Int, val files: Int, val merged: Int, val missingFiles: Int)

    private fun JSONObject.optStr(k: String): String? = if (has(k) && !isNull(k)) getString(k) else null
    private fun JSONObject.optLongN(k: String): Long? = if (has(k) && !isNull(k)) getLong(k) else null
    private fun JSONObject.optDoubleN(k: String): Double? = if (has(k) && !isNull(k)) getDouble(k) else null

    // ------------------------------------------------------------------ membuat cadangan
    suspend fun buildZip(ctx: Context, includeFiles: Boolean, name: String = "WorkVault_cadangan_" + Fmt.stamp() + ".zip"): File {
        val dir = File(ctx.cacheDir, "export").apply { mkdirs() }
        val out = File(dir, name)
        val items = Repo.dao.activeAll()
        val files = ArrayList<Pair<String, File>>()
        val arr = JSONArray()
        items.forEachIndexed { i, it ->
            val o = JSONObject()
                .put("kind", it.kind).put("sub", it.sub).put("title", it.title).put("url", it.url).put("normUrl", it.normUrl)
                .put("mime", it.mime).put("size", it.size).put("sha256", it.sha256).put("folder", it.folder).put("status", it.status)
                .put("remindAt", it.remindAt).put("pinned", it.pinned).put("clean", it.clean).put("createdAt", it.createdAt)
                .put("brand", it.brand).put("tkdn", it.tkdn).put("vendor", it.vendor).put("dpp", it.dpp).put("rate", it.rate).put("priceSrc", it.priceSrc)
                .put("prevTotal", it.prevTotal).put("priceChanged", it.priceChanged).put("lastChecked", it.lastChecked)
                .put("address", it.address).put("rating", it.rating).put("hours", it.hours).put("lat", it.lat).put("lng", it.lng).put("enriched", it.enriched)
                .put("origPath", it.origPath).put("ref", it.filePath == null).put("tags", it.tags).put("note", it.note).put("priceTarget", it.priceTarget).put("body", Repo.dao.bodyFor(it.id) ?: "")
            o.put("senders", JSONArray().also { a -> Repo.dao.sendersFor(it.id).forEach { s -> a.put(JSONObject().put("name", s.name).put("source", s.source).put("chat", s.chat).put("at", s.at)) } })
            o.put("prices", JSONArray().also { a -> Repo.dao.pricesFor(it.id).forEach { p -> a.put(JSONObject().put("at", p.at).put("total", p.total)) } })
            if (includeFiles && it.kind == "file") Repo.fileOf(it)?.let { f -> val zn = "files/${i}_${f.name.safeName()}"; files += zn to f; o.put("file", zn) }
            arr.put(o)
        }
        val root = JSONObject().put("version", 2).put("createdAt", System.currentTimeMillis())
            .put("folders", JSONArray().also { a -> Repo.dao.folders().forEach { f -> a.put(JSONObject().put("name", f.name).put("colorIdx", f.colorIdx).put("sortOrder", f.sortOrder)) } })
            .put("items", arr)
        ZipOutputStream(out.outputStream().buffered()).use { z ->
            z.putNextEntry(ZipEntry("backup.json")); z.write(root.toString().toByteArray()); z.closeEntry()
            files.forEach { (zn, f) -> z.putNextEntry(ZipEntry(zn)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
        }
        return out
    }

    // ------------------------------------------------------------------ memulihkan
    suspend fun restore(ctx: Context, input: InputStream): RestoreResult {
        val tmpDir = File(ctx.cacheDir, "restore_${System.nanoTime()}").apply { mkdirs() }
        var json: String? = null
        val extracted = HashMap<String, File>()
        try {
            ZipInputStream(input.buffered()).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    if (!e.isDirectory) {
                        if (e.name == "backup.json") json = z.readBytes().toString(Charsets.UTF_8)
                        else if (e.name.startsWith("files/")) { val f = File(tmpDir, "f${extracted.size}"); f.outputStream().use { o -> z.copyTo(o) }; extracted[e.name] = f }
                    }
                    e = z.nextEntry
                }
            }
            val root = JSONObject(json ?: throw IllegalArgumentException("Berkas ini bukan cadangan WorkVault (backup.json tidak ditemukan)"))
            val folders = root.optJSONArray("folders")
            if (folders != null) for (i in 0 until folders.length()) folders.getJSONObject(i).let { f -> Repo.dao.insertFolder(Folder(f.getString("name"), f.optInt("colorIdx", 0), f.optInt("sortOrder", 99))) }
            var links = 0; var files = 0; var merged = 0; var missing = 0
            val items = root.getJSONArray("items")
            for (i in 0 until items.length()) {
                val j = items.getJSONObject(i)
                val kind = j.getString("kind"); val folder = j.optString("folder", "Umum"); val at = j.optLong("createdAt", System.currentTimeMillis())
                Repo.dao.insertFolder(Folder(folder, 0, 99))
                val id: Long?; val existed: Boolean
                if (kind == "link") {
                    val url = j.optStr("url") ?: continue
                    existed = Repo.dao.findByNormUrl(Urls.normalize(Urls.trim(url))) != null
                    id = Repo.addLink(url, null, clean = true, folder = folder, at = at, enqueue = false)
                } else {
                    val zn = j.optStr("file"); val tmp = zn?.let { extracted[it] }
                    // File yang dulu hanya dibaca dari folder WhatsApp (belum disalin) dan aslinya masih ada di HP:
                    // daftarkan ulang sebagai rujukan, jangan disalin. Mencegah file ganda "nama (2).pdf" setelah pasang ulang.
                    val orig = j.optStr("origPath")?.let { File(it) }?.takeIf { it.isFile }
                    val asRef = orig != null && (tmp == null || j.optBoolean("ref", false))
                    if (tmp == null && !asRef) { missing++; continue }
                    val sha = j.optStr("sha256")
                    existed = sha != null && Repo.dao.findBySha(sha) != null
                    id = if (asRef) Repo.addFileRef(orig!!, null, at = at, enqueue = false, folder = folder)
                        else tmp!!.inputStream().use { Repo.addFile(it, j.getString("title"), j.optStr("mime"), null, clean = true, folder = folder, at = at, enqueue = false) }
                }
                if (id == null) continue
                // pengirim digabung (tanpa duplikat)
                val sj = j.optJSONArray("senders")
                if (sj != null) {
                    val have = Repo.dao.sendersFor(id)
                    for (k in 0 until sj.length()) sj.getJSONObject(k).let { s ->
                        if (have.none { h -> h.name.equals(s.getString("name"), true) && h.chat.equals(s.optString("chat"), true) })
                            Repo.dao.insertSender(Sender(itemId = id, name = s.getString("name"), source = s.optString("source"), chat = s.optString("chat"), at = s.optLong("at", at)))
                    }
                }
                if (existed) {
                    merged++
                    Repo.dao.byId(id)?.let { c -> val t = (c.tagList + (j.optStr("tags")?.split(',') ?: emptyList())).map { x -> x.trim() }.filter { x -> x.isNotEmpty() }.distinctBy { x -> x.lowercase() }.joinToString(",")
                        Repo.dao.update(c.copy(tags = t, note = c.note ?: j.optStr("note"), priceTarget = if (c.priceTarget > 0) c.priceTarget else j.optLong("priceTarget"))) }
                    Repo.reindex(id); continue
                }
                val cur = Repo.dao.byId(id) ?: continue
                val body = j.optString("body", "")
                Repo.dao.update(cur.copy(
                    title = j.optStr("title") ?: cur.title, status = j.optString("status", "baru"), pinned = j.optBoolean("pinned"), clean = j.optBoolean("clean") && (sj == null || sj.length() == 0),
                    isNew = false, brand = j.optStr("brand"), tkdn = j.optStr("tkdn"), vendor = j.optStr("vendor"),
                    dpp = j.optLong("dpp"), rate = j.optDouble("rate", 0.11), priceSrc = j.optString("priceSrc"), prevTotal = j.optLongN("prevTotal"),
                    priceChanged = false, lastChecked = j.optLong("lastChecked"), address = j.optStr("address"), rating = j.optStr("rating"), hours = j.optStr("hours"),
                    tags = j.optString("tags", ""), note = j.optStr("note"), priceTarget = j.optLong("priceTarget"),
                    lat = j.optDoubleN("lat"), lng = j.optDoubleN("lng"), enriched = j.optBoolean("enriched") || body.isNotBlank(), updatedAt = System.currentTimeMillis()))
                if (body.isNotBlank()) Repo.dao.upsertBody(ItemBody(id, body))
                if (j.optLongN("remindAt")?.let { r -> r > System.currentTimeMillis() } == true) Repo.setRemind(id, j.getLong("remindAt"))
                if (Repo.dao.pricesFor(id).isEmpty()) j.optJSONArray("prices")?.let { pa -> for (k in 0 until pa.length()) pa.getJSONObject(k).let { p -> Repo.dao.insertPrice(PricePoint(itemId = id, at = p.getLong("at"), total = p.getLong("total"))) } }
                Repo.reindex(id)
                if (kind == "link") links++ else files++
            }
            // link yang isinya belum terbaca dilanjutkan di latar belakang
            com.faracreative.workvault.work.Jobs.enrichLinks(ctx); com.faracreative.workvault.work.Jobs.enrichFiles(ctx)
            return RestoreResult(links, files, merged, missing)
        } finally { tmpDir.deleteRecursively() }
    }

    // ------------------------------------------------------------------ sinkron ke folder pilihan (mis. Google Drive)
    private fun writeToTree(ctx: Context, tree: Uri, name: String, mime: String, write: (OutputStream) -> Unit) {
        val dir = DocumentFile.fromTreeUri(ctx, tree) ?: throw IllegalStateException("Folder tujuan tidak bisa dibuka. Pilih ulang folder.")
        if (!dir.canWrite()) throw IllegalStateException("Tidak ada izin menulis ke folder tujuan. Pilih ulang folder.")
        val ex = dir.findFile(name)
        try {
            val target = ex ?: dir.createFile(mime, name) ?: throw IllegalStateException("Gagal membuat $name")
            ctx.contentResolver.openOutputStream(target.uri, "wt")?.use(write) ?: throw IllegalStateException("Gagal menulis $name")
        } catch (e: Exception) {
            // sebagian penyedia (Drive) tidak mendukung menimpa: hapus lalu buat ulang
            ex?.delete()
            val target = dir.createFile(mime, name) ?: throw e
            ctx.contentResolver.openOutputStream(target.uri)?.use(write) ?: throw e
        }
    }

    /** Menulis Daftar_WorkVault.xlsx (+ Cadangan_WorkVault.zip bila diminta) ke folder tujuan. Mengembalikan ringkasan. */
    suspend fun syncToTree(ctx: Context, treeUri: Uri, includeFiles: Boolean): String {
        val items = Repo.dao.activeAll()
        val xlsx = Exporter.xlsx(ctx, items, "Daftar_WorkVault", clean = false, stamp = false)
        writeToTree(ctx, treeUri, "Daftar_WorkVault.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") { o -> xlsx.inputStream().use { it.copyTo(o) } }
        xlsx.delete()
        var msg = "${items.size} item ditulis ke Daftar_WorkVault.xlsx"
        val zip = buildZip(ctx, includeFiles, "Cadangan_WorkVault.zip")
        try { writeToTree(ctx, treeUri, "Cadangan_WorkVault.zip", "application/zip") { o -> zip.inputStream().use { it.copyTo(o) } }; msg += " + Cadangan_WorkVault.zip (${Fmt.size(zip.length())})" }
        finally { zip.delete() }
        return msg
    }
}
