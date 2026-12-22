package com.faracreative.workvault.capture

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.util.Urls
import com.faracreative.workvault.util.readUpTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun nameOf(ctx: android.content.Context, uri: Uri): String {
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0)?.let { return it }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "berkas"
}

/** Jalur paling andal: Bagikan dari WhatsApp/aplikasi apa pun -> WorkVault. Tanpa tampilan, selesai dalam sekejap. */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val i = intent
        lifecycleScope.launch {
            val msg = withContext(Dispatchers.IO) { runCatching { handle(i) }.getOrElse { "Gagal menyimpan: ${it.message}" } }
            Toast.makeText(applicationContext, msg, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun nameOf(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.let { return it }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "berkas"
    }

    private suspend fun handle(i: Intent): String {
        val streams = ArrayList<Uri>()
        when (i.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)?.let { streams += it }
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java)?.let { streams += it }
        }
        val text = i.getStringExtra(Intent.EXTRA_TEXT)
        var links = 0; var files = 0; var chats = 0; var dups = 0; var dupFolder: String? = null; var chatMsg: String? = null; var lastFolder: String? = null

        for (u in streams) {
            val name = nameOf(u); val mime = contentResolver.getType(u)
            val isTxt = name.endsWith(".txt", true) || mime == "text/plain"
            val isZip = name.endsWith(".zip", true)
            if (isTxt) {
                val sample = contentResolver.openInputStream(u)?.use { it.readUpTo(4096).toString(Charsets.UTF_8) } ?: ""
                if (ChatImport.looksLikeChat(sample)) {
                    val r = contentResolver.openInputStream(u)?.use { ChatImport.import(it, name) }
                    if (r != null) { chatMsg = "Chat “${r.chat}”: ${r.added} link baru dari ${r.links} ditemukan"; chats++ }
                    continue
                }
            } else if (isZip && (contentResolver.openInputStream(u)?.use { ChatImport.zipHasChat(it) } == true)) {
                val r = contentResolver.openInputStream(u)?.use { ChatImport.importAny(it, name) }
                if (r != null) { chatMsg = "Chat “${r.chat}”: ${r.added} link baru dari ${r.links} ditemukan"; chats++ }
                continue
            }
            val id = contentResolver.openInputStream(u)?.use { Repo.addFile(it, name, mime, null) }
            if (id != null) { files++; lastFolder = Repo.dao.byId(id)?.folder }
        }
        if (!text.isNullOrBlank()) {
            for (url in Urls.extract(text)) {
                val dup = Repo.findLink(url)
                val id = Repo.addLink(url, null)
                if (dup != null) { dups++; dupFolder = dup.folder }
                else if (id != null) { links++; lastFolder = Repo.dao.byId(id)?.folder; Shots.onLinkSaved(id) }
            }
        }
        if (chats > 1) return "$chats chat diimpor. Link baru masuk ke arsip."
        chatMsg?.let { return it }
        return when {
            links + files == 0 && dups > 0 -> "Sudah ada di WorkVault (folder $dupFolder), tidak disimpan dobel"
            links + files == 0 -> "Tidak ada link atau file yang bisa disimpan"
            else -> buildString {
                append("Tersimpan di WorkVault")
                if (links > 0) append(" · $links link")
                if (files > 0) append(" · $files file")
                lastFolder?.let { append(" → $it") }
                if (dups > 0) append(" · $dups sudah ada")
            }
        }
    }
}
