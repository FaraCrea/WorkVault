package com.faracreative.workvault.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import com.faracreative.workvault.data.Item
import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.data.Who
import java.io.File
import kotlin.math.abs

/**
 * Tangkapan layar:
 * 1) Pasangan otomatis: link yang kamu simpan sendiri (ubin "Simpan link", Bagikan, tawaran clipboard) dan tangkapan layar yang
 *    dibuat dalam 3 menit (urutan bebas) digabung: tangkapan layar menjadi gambar pratinjau link itu.
 * 2) Catat semua tangkapan layar (opsional, bawaan mati): hanya dicatat, TANPA membaca teks (OCR), jadi nyaris tanpa baterai.
 * Digerakkan pemicu sistem yang sama dengan file WhatsApp; tidak ada polling.
 */
object Shots {
    private const val WINDOW = 3 * 60_000L
    private val IMG = setOf("jpg", "jpeg", "png", "webp")
    val WHO = Who("Tangkapan layar", "Screenshot", "Pribadi")

    fun dirs(): List<File> {
        val root = Environment.getExternalStorageDirectory()
        return listOf("DCIM/Screenshots", "Pictures/Screenshots", "Screenshots", "DCIM/Screen captures").map { File(root, it) }.filter { it.isDirectory }
    }

    fun isShot(path: String?) = path != null && (path.contains("/Screenshots/", true) || path.contains("/Screen captures/", true))

    private fun newer(since: Long): List<File> = dirs().flatMap { it.listFiles()?.toList().orEmpty() }
        .filter { it.isFile && it.lastModified() > since && it.length() > 0 && it.extension.lowercase() in IMG }.sortedBy { it.lastModified() }

    /** Link yang disimpan sendiri (bukan tangkapan notifikasi WhatsApp) di sekitar waktu itu, paling dekat lebih dulu. */
    private suspend fun ownLinkNear(t: Long): Item? {
        for (it in Repo.dao.linksBetween(t - WINDOW, t + WINDOW).sortedBy { abs(it.createdAt - t) }) {
            if (it.thumb?.startsWith("s") == true) continue
            val s = Repo.dao.sendersFor(it.id)
            if (s.isEmpty() || s.all { x -> x.source == "Clipboard" || x.source == "PC" }) return it
        }
        return null
    }

    /** Simpan versi kecil tangkapan layar sebagai gambar pratinjau link. */
    private suspend fun attach(id: Long, shot: File): Boolean = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(shot.path, o)
        var sample = 1; while (o.outWidth / (sample * 2) >= 540) sample *= 2
        val raw = BitmapFactory.decodeFile(shot.path, BitmapFactory.Options().apply { inSampleSize = sample })
        if (raw == null) false else {
            val w = minOf(540, raw.width); val h = (raw.height.toLong() * w / raw.width).toInt().coerceAtLeast(1)
            val bmp = if (w == raw.width) raw else Bitmap.createScaledBitmap(raw, w, h, true)
            val dir = File(Repo.app.filesDir, "thumbs").apply { mkdirs() }
            val f = File(dir, "s$id.jpg")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }
            if (bmp !== raw) bmp.recycle(); raw.recycle()
            val cur = Repo.dao.byId(id)
            if (cur == null) { f.delete(); false } else { Repo.dao.update(cur.copy(thumb = f.name, updatedAt = System.currentTimeMillis())); true }
        }
    } catch (e: Throwable) { false }

    /** Dipanggil pemicu sistem / saat aplikasi dibuka. @return jumlah yang dipasangkan + dicatat */
    suspend fun scan(ctx: Context): Int {
        val s = Repo.settings
        val pair = s.pairShots.value; val watch = s.watchShots.value
        if (!pair && !watch) return 0
        if (!AutoFolders.hasAccess(ctx)) return 0
        val now = System.currentTimeMillis()
        val mark = s.shotMark
        if (mark == 0L) { s.shotMark = now; return 0 }   // pertama kali: tangkapan layar lama tidak ikut
        var n = 0; var maxMod = mark; var recorded = false
        for (f in newer(mark).take(60)) {
            maxMod = maxOf(maxMod, f.lastModified())
            if (pair) { val link = ownLinkNear(f.lastModified()); if (link != null && attach(link.id, f)) { n++; continue } }
            if (watch) {
                val id = runCatching { Repo.addFileRef(f, WHO, at = f.lastModified().coerceAtMost(now), enqueue = false, folder = Repo.DEFAULT_FOLDERS.first(), enriched = !s.shotOcr.value) }.getOrNull()
                if (id != null) { n++; recorded = true }
            }
        }
        s.shotMark = maxMod
        if (recorded && s.shotOcr.value) com.faracreative.workvault.work.Jobs.enrichShots(ctx)
        return n
    }

    /** Link baru saja disimpan sendiri: bila ada tangkapan layar dalam 3 menit terakhir, langsung pasangkan. */
    suspend fun onLinkSaved(id: Long) {
        if (!Repo.settings.pairShots.value || !AutoFolders.hasAccess(Repo.app)) return
        val it = Repo.dao.byId(id) ?: return
        if (it.kind != "link" || it.thumb?.startsWith("s") == true) return
        val shot = newer(System.currentTimeMillis() - WINDOW).lastOrNull() ?: return
        attach(id, shot)
    }
}
