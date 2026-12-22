package com.faracreative.workvault.capture

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.data.Who
import kotlinx.coroutines.launch

/** Ubin Pengaturan Cepat "Simpan link": salin link di aplikasi mana pun, tarik panel atas, ketuk ubin -> tersimpan ke WorkVault. */
class ClipTileService : TileService() {
    override fun onStartListening() { qsTile?.apply { state = Tile.STATE_INACTIVE; label = "Simpan link"; updateTile() } }
    @SuppressLint("StartActivityAndCollapseDeprecated") // jalur lama hanya untuk API < 34, sudah dicek di bawah
    override fun onClick() {
        val i = Intent(this, ClipSaveActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE))
        else @Suppress("DEPRECATION") startActivityAndCollapse(i)
    }
}

/** Tembus pandang: membaca clipboard saat mendapat fokus (syarat Android), menyimpan link, lalu menutup diri. */
class ClipSaveActivity : Activity() {
    private var done = false
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || done) return
        done = true
        val app = applicationContext
        val text = (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        val url = Regex("""https?://\S+""").find(text)?.value
        if (url == null) { Toast.makeText(app, "Tidak ada link di clipboard", Toast.LENGTH_LONG).show(); finish(); return }
        Repo.scope.launch {
            val dup = Repo.findLink(url)
            val id = Repo.addLink(url, Who("Salinan sendiri", "Clipboard", "Pribadi"))
            if (dup == null && id != null) Shots.onLinkSaved(id)
            val msg = if (dup != null) "Sudah ada di WorkVault (folder ${dup.folder}), tidak disimpan dobel" else "Link disimpan ke WorkVault"
            android.os.Handler(android.os.Looper.getMainLooper()).post { Toast.makeText(app, msg, Toast.LENGTH_LONG).show() }
        }
        finish()
    }
}
