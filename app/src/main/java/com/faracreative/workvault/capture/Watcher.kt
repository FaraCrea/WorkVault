package com.faracreative.workvault.capture

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.data.Who
import com.faracreative.workvault.data.WatchTree
import com.faracreative.workvault.util.RuleEngine
import java.io.File
import java.io.InputStream

/**
 * Memindai folder yang dipantau: folder biasa (setelah izin "Akses semua file", terdeteksi otomatis) atau folder pilihan SAF.
 * Dipanggil oleh pemicu kejadian sistem, bukan polling.
 */
object Watcher {
    private val EXT = setOf("pdf", "doc", "docx", "xls", "xlsx", "csv", "ppt", "pptx", "txt", "zip")
    private const val MAX_PER_SCAN = 250
    private const val MAX_SIZE = 150L * 1024 * 1024
    @Volatile private var lastRun = 0L

    private class Entry(val name: String, val mime: String?, val mod: Long, val path: String? = null, val open: () -> InputStream?)

    suspend fun scanAll(ctx: Context, includeOld: Boolean): Int {
        val now = System.currentTimeMillis()
        if (!includeOld && now - lastRun < 20_000) return 0
        lastRun = now
        var total = 0
        for (t in Repo.settings.trees.value) total += scanTree(ctx, t, includeOld)
        return total
    }

    private fun listEntries(ctx: Context, tree: WatchTree, watermark: Long): List<Entry>? {
        val out = ArrayList<Entry>()
        if (tree.uri.startsWith("file:")) {
            val dir = File(Uri.parse(tree.uri).path ?: return null)
            val files = (dir.listFiles() ?: return null).toList() + (if (Repo.settings.watchSent.value) File(dir, "Sent").listFiles()?.toList().orEmpty() else emptyList())
            for (f in files) {
                if (!f.isFile || f.lastModified() <= watermark || f.length() <= 0 || f.length() > MAX_SIZE) continue
                if (f.extension.lowercase() !in EXT) continue
                out += Entry(f.name, null, f.lastModified(), f.absolutePath) { try { f.inputStream() } catch (e: Exception) { null } }
            }
            return out
        }
        val treeUri = Uri.parse(tree.uri)
        val rootId = try { DocumentsContract.getTreeDocumentId(treeUri) } catch (e: Exception) { return null }
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootId)
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_LAST_MODIFIED, DocumentsContract.Document.COLUMN_SIZE)
        try {
            ctx.contentResolver.query(children, cols, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val mime = c.getString(2)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val name = c.getString(1) ?: continue
                    val mod = c.getLong(3); val size = c.getLong(4)
                    if (mod <= watermark || size <= 0 || size > MAX_SIZE) continue
                    if (name.substringAfterLast('.', "").lowercase() !in EXT) continue
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, c.getString(0))
                    out += Entry(name, mime, mod) { try { ctx.contentResolver.openInputStream(docUri) } catch (e: Exception) { null } }
                }
            }
        } catch (e: Exception) { return null }
        return out
    }

    private suspend fun scanTree(ctx: Context, tree: WatchTree, includeOld: Boolean): Int {
        val watermark = if (includeOld) 0L else tree.watermark
        val files = (listEntries(ctx, tree, watermark) ?: return 0).sortedBy { it.mod }
        // Jangan memotong di tengah file yang waktu ubahnya sama: batas berikutnya memakai "lebih baru dari", jadi file kembar waktu di luar potongan akan terlewat selamanya.
        var cut = minOf(MAX_PER_SCAN, files.size)
        while (cut in 1 until files.size && files[cut].mod == files[cut - 1].mod) cut++
        val batch = files.take(cut)
        var added = 0; var maxMod = watermark
        for (f in batch) {
            maxMod = maxOf(maxMod, f.mod)
            val hint = Repo.settings.findHint(f.name, System.currentTimeMillis())
            val chat = hint?.chat ?: tree.label
            if (!RuleEngine.allow(Repo.settings, chat, hint != null && hint.chat != "Pribadi", f.name)) continue
            val who = if (hint != null) Who(hint.name, hint.source, hint.chat) else Who(tree.label, "Folder", tree.label)
            val refOnly = f.path != null && Repo.settings.storageMode.value == "ref"
            if (refOnly) {
                try { if (Repo.addFileRef(File(f.path!!), who, at = f.mod.coerceAtMost(System.currentTimeMillis()), enqueue = false) != null) added++ } catch (_: Exception) {}
                continue
            }
            try {
                f.open()?.use { ins ->
                    if (Repo.addFile(ins, f.name, f.mime, who, at = f.mod.coerceAtMost(System.currentTimeMillis()), enqueue = false) != null) added++
                }
            } catch (_: Exception) {}
        }
        if (added > 0) com.faracreative.workvault.work.Jobs.enrichFiles(ctx)
        val more = files.size > batch.size
        val newMark = if (more) maxMod else if (includeOld) System.currentTimeMillis() else maxOf(maxMod, tree.watermark)
        Repo.settings.updateTrees { l -> l.map { if (it.uri == tree.uri) it.copy(watermark = newMark) else it } }
        // masih ada sisa (lebih dari satu batch): lanjutkan segera
        if (more) added += scanTree(ctx, tree.copy(watermark = newMark), false)
        return added
    }
}
