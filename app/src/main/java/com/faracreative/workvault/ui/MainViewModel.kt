package com.faracreative.workvault.ui

import android.app.Application
import android.content.Context
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.faracreative.workvault.capture.AutoFolders
import com.faracreative.workvault.capture.ChatImport
import com.faracreative.workvault.capture.Watcher
import com.faracreative.workvault.data.Folder
import com.faracreative.workvault.data.Item
import com.faracreative.workvault.data.PriceResult
import com.faracreative.workvault.data.PricePoint
import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.data.Sender
import com.faracreative.workvault.data.WatchTree
import com.faracreative.workvault.notif.Notifs
import com.faracreative.workvault.util.Fmt
import com.faracreative.workvault.work.Jobs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Sheet {
    data class Detail(val id: Long) : Sheet
    object Add : Sheet
    object Pc : Sheet
    data class Control(val page: String = "main") : Sheet
    data class Compare(val ids: List<Long>) : Sheet
    data class Export(val ids: List<Long>, val title: String) : Sheet
    object Onboard : Sheet
    object Filter : Sheet
    object Folders : Sheet
}

sealed interface Dlg {
    data class Confirm(val title: String, val msg: String, val ok: String, val danger: Boolean, val onOk: () -> Unit) : Dlg
    data class Ask(val title: String, val initial: String, val hint: String, val onOk: (String) -> Unit) : Dlg
    data class Folders(val title: String, val current: String?, val onPick: (String) -> Unit) : Dlg
    data class Share(val ids: List<Long>) : Dlg
    data class FolderMenu(val name: String) : Dlg
    data class Unsafe(val title: String, val msg: String, val dupLabel: String, val goLabel: String, val onDup: () -> Unit, val onGo: () -> Unit) : Dlg
}

data class ToastMsg(val text: String, val action: String? = null, val onAction: (() -> Unit)? = null, val seq: Long = System.nanoTime())

data class Health(val notif: Boolean = true, val folder: Boolean = true, val battery: Boolean = true, val post: Boolean = true) {
    val issues get() = listOf(notif, folder, battery, post).count { !it }
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Context get() = getApplication()
    val dao = Repo.dao
    val settings = Repo.settings

    val items: StateFlow<List<Item>> = dao.observeActive().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Status simpan tiap item ("safe"/"wa"/"lost"/"new"), dihitung di latar belakang (pengecekan berkas tidak boleh di thread utama). */
    private val statesTick = kotlinx.coroutines.flow.MutableStateFlow(0)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val states: StateFlow<Map<Long, String>> = kotlinx.coroutines.flow.combine(items, statesTick) { l, _ -> l }
        .mapLatest { l -> kotlinx.coroutines.withContext(Dispatchers.IO) { l.associate { it.id to Repo.saveState(it) } } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    fun refreshStates() { statesTick.value++ }
    val trash: StateFlow<List<Item>> = dao.observeTrash().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val senders: StateFlow<Map<Long, List<Sender>>> = dao.observeSenders().map { l -> l.groupBy { it.itemId } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val folders: StateFlow<List<Folder>> = dao.observeFolders().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val prices: StateFlow<Map<Long, List<PricePoint>>> = dao.observePrices().map { l -> l.groupBy { it.itemId } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    // ---- state tampilan
    var query by mutableStateOf("")
    var searchOpen by mutableStateOf(false)
    var typeFilter by mutableStateOf("all")   // bawaan 1.15: Semua (dulu Link; pengguna baru bingung file-nya tidak tampil)
    var folderFilter by mutableStateOf("all")
    /** Filter tanggal: all | today | 7d | 30d | month | year | custom (rentang dateFrom..dateTo, ms). */
    var dateFilter by mutableStateOf("all")
    var dateFrom by mutableStateOf(0L)
    var dateTo by mutableStateOf(Long.MAX_VALUE)
    /** Filter pengirim: "all" atau nama pengirim. */
    var senderFilter by mutableStateOf("all")
    var tagFilter by mutableStateOf("all")
    /** Filter status simpan: all | wa (masih asli file WA) | safe (aman/salin) | lost (asli hilang) */
    var stateFilter by mutableStateOf("all")
    /** Filter jenis file berdasarkan ekstensi: all | pdf | excel | word | ppt | gambar | zip | teks | lain */
    var extFilter by mutableStateOf("all")
    fun clearFilters() { typeFilter = "all"; folderFilter = "all"; dateFilter = "all"; senderFilter = "all"; tagFilter = "all"; extFilter = "all"; stateFilter = "all" }
    fun dateRange(): LongRange? {
        val c = java.util.Calendar.getInstance()
        fun sod(): Long { c.set(java.util.Calendar.HOUR_OF_DAY, 0); c.set(java.util.Calendar.MINUTE, 0); c.set(java.util.Calendar.SECOND, 0); c.set(java.util.Calendar.MILLISECOND, 0); return c.timeInMillis }
        return when (dateFilter) {
            "today" -> sod()..Long.MAX_VALUE
            "7d" -> { c.add(java.util.Calendar.DAY_OF_YEAR, -6); sod()..Long.MAX_VALUE }
            "30d" -> { c.add(java.util.Calendar.DAY_OF_YEAR, -29); sod()..Long.MAX_VALUE }
            "month" -> { c.set(java.util.Calendar.DAY_OF_MONTH, 1); sod()..Long.MAX_VALUE }
            "year" -> { c.set(java.util.Calendar.DAY_OF_YEAR, 1); sod()..Long.MAX_VALUE }
            "custom" -> dateFrom..dateTo
            else -> null
        }
    }
    val filtersActive get() = typeFilter != "all" || folderFilter != "all" || dateFilter != "all" || senderFilter != "all" || tagFilter != "all" || extFilter != "all" || stateFilter != "all"
    var selection by mutableStateOf<Set<Long>>(emptySet())
    // Lembar bertingkat: membuka lembar dari lembar lain mengingat induknya, sehingga Kembali kembali ke induk (bukan ke Beranda).
    private var _sheet by mutableStateOf<Sheet?>(null)
    var sheetParent by mutableStateOf<Sheet?>(null)
    var sheet: Sheet?
        get() = _sheet
        set(v) { if (v == null) { sheetParent = null; controlFromMain = false }; startAdd(v); _sheet = v }
    /** True bila halaman Pengaturan dibuka dari daftar Pengaturan, sehingga panah Kembali kembali ke daftar itu. Dari Beranda (lonceng, Panduan) panah tidak ditampilkan. */
    var controlFromMain by mutableStateOf(false)
    fun openSheet(s: Sheet) { sheetParent = _sheet; startAdd(s); _sheet = s }
    /** Saat lembar Simpan baru dibuka, mulai dari langkah yang diminta (mis. "chat"), lalu kembalikan permintaan ke daftar pilihan. */
    private fun startAdd(v: Sheet?) {
        if (v == Sheet.Add && _sheet != Sheet.Add) { addStep = addTab.let { t -> if (t == "link" || t == "ocr" || t.isBlank()) "menu" else t }; addTab = "menu" }
    }
    fun sheetBack() { val p = sheetParent; sheetParent = null; _sheet = p }
    var addTab by mutableStateOf("menu")
    /** Langkah yang sedang tampil di lembar Simpan, supaya tombol Kembali HP kembali ke daftar pilihan dulu. */
    var addStep by mutableStateOf("menu")
    var linkTip by mutableStateOf(!Repo.settings.linkTipDismissed)
    var priceBusy by mutableStateOf<Pair<Int, Int>?>(null)   // selesai / total
    var backupBusy by mutableStateOf(false)
    var dialog by mutableStateOf<Dlg?>(null)
    var preview by mutableStateOf<Long?>(null)
    var searchIds by mutableStateOf<Set<Long>?>(null)
    var refreshing by mutableStateOf<Set<Long>>(emptySet())
    var health by mutableStateOf(Health())
    var vaultBytes by mutableStateOf(0L)
    val toasts = MutableSharedFlow<ToastMsg>(extraBufferCapacity = 8)

    init {
        viewModelScope.launch {
            snapshotFlow { query }.debounce(150).collectLatest { q -> searchIds = if (q.isBlank()) null else Repo.search(q) }
        }
        viewModelScope.launch(Dispatchers.IO) {
            if (dao.pendingEnrich().isNotEmpty()) { Jobs.enrichLinks(ctx); Jobs.enrichFiles(ctx) }
        }
        refreshHealth()
    }

    fun toast(text: String, action: String? = null, onAction: (() -> Unit)? = null) { toasts.tryEmit(ToastMsg(text, action, onAction)) }

    // ---- kesehatan
    fun refreshHealth() {
        val pkg = ctx.packageName
        val notif = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(pkg)
        val trees = settings.trees.value
        val persisted = ctx.contentResolver.persistedUriPermissions.map { it.uri.toString() }
        val folder = trees.isNotEmpty() && trees.all { if (it.uri.startsWith("file:")) AutoFolders.hasAccess(ctx) else it.uri in persisted }
        val battery = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(pkg)
        health = Health(notif, folder, battery, Notifs.canPost(ctx))
        viewModelScope.launch(Dispatchers.IO) { vaultBytes = dao.totalBytes() ?: 0L }
    }

    // ---- pilihan
    fun toggleSelect(id: Long) { selection = if (id in selection) selection - id else selection + id }
    fun clearSelection() { selection = emptySet() }
    fun selectedItems(): List<Item> = items.value.filter { it.id in selection }

    // ---- aksi item
    fun openDetail(id: Long) { sheet = Sheet.Detail(id); viewModelScope.launch(Dispatchers.IO) { Repo.markSeen(id) } }

    fun cycleStatus(it: Item) {
        val n = when (it.status) { "baru" -> "proses"; "proses" -> "selesai"; else -> "baru" }
        viewModelScope.launch(Dispatchers.IO) { Repo.setStatus(listOf(it.id), n) }
    }

    fun setStatus(ids: Collection<Long>, s: String) { viewModelScope.launch(Dispatchers.IO) { Repo.setStatus(ids, s) } }
    fun pin(ids: Collection<Long>, pinned: Boolean) { viewModelScope.launch(Dispatchers.IO) { Repo.setPinned(ids, pinned) }; toast(if (pinned) "Disematkan di atas" else "Sematan dilepas") }
    fun rename(id: Long, t: String) { viewModelScope.launch(Dispatchers.IO) { Repo.rename(id, t) }; toast("Nama diperbarui") }
    fun move(ids: Collection<Long>, folder: String) { viewModelScope.launch(Dispatchers.IO) { Repo.move(ids, folder) }; toast("Dipindahkan ke $folder") }

    fun setManualPrice(id: Long, price: Long) {
        viewModelScope.launch(Dispatchers.IO) { Repo.setManualPrice(id, price) }
        toast("Harga dicatat: " + com.faracreative.workvault.util.Fmt.rupiah(price))
    }
    fun applyRules() { viewModelScope.launch(Dispatchers.IO) { val n = Repo.applyFolderRules(); toast(if (n > 0) "$n arsip dipindah sesuai aturan" else "Semua arsip sudah sesuai aturan") } }
    fun addTagBulk(ids: Collection<Long>, tag: String) {
        viewModelScope.launch(Dispatchers.IO) { dao.byIds(ids.toList()).forEach { Repo.setTags(it.id, it.tagList + tag) } }
        toast("Tag #${tag.trim().trimStart('#')} ditambahkan ke ${ids.size} arsip")
    }
    fun setPpn(pct: Double) {
        settings.setPpnPct(pct)
        viewModelScope.launch(Dispatchers.IO) {
            val (n, missing) = Repo.applyPpn(pct)
            toast("PPN ${fmtPct(pct)}% diterapkan" + (if (n > 0) " ke $n harga" else "") + (if (missing > 0) ". Membaca ulang $missing harga dari INAPROC…" else ""))
            if (missing > 0) refreshAllPrices()
        }
    }
    /** Baca ulang halaman/lokasi sekarang juga; pesan galat ditampilkan bila gagal. */
    val reading = androidx.compose.runtime.mutableStateListOf<Long>()
    fun reenrichMaps(id: Long) {
        if (id in reading) return
        reading.add(id)
        viewModelScope.launch(Dispatchers.IO) {
            try { Repo.reenrichMaps(id); toast("Selesai: info berhasil dibaca ulang") }
            catch (e: Exception) { toast("Gagal membaca ulang. " + (e.message ?: e.javaClass.simpleName) + ". Periksa koneksi internet lalu coba lagi.") }
            finally { reading.remove(id) }
        }
    }
    fun setTags(id: Long, tags: List<String>) { viewModelScope.launch(Dispatchers.IO) { Repo.setTags(id, tags) } }
    fun setNote(id: Long, note: String?) { viewModelScope.launch(Dispatchers.IO) { Repo.setNote(id, note) }; toast(if (note.isNullOrBlank()) "Catatan dihapus" else "Catatan disimpan") }
    fun setPriceTarget(id: Long, v: Long) {
        viewModelScope.launch(Dispatchers.IO) { Repo.setPriceTarget(id, v) }
        toast(if (v > 0) "Kamu akan diberi tahu bila total ≤ ${com.faracreative.workvault.util.Fmt.rupiah(v)}" else "Batas harga dihapus")
    }

    fun secure(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { val ok = Repo.secure(id); toast(if (ok) "File sudah diamankan. Tetap ada walau chat WhatsApp dihapus" else "File sudah tidak ada di HP, jadi tidak bisa diamankan") }
    }
    fun unsecure(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { val ok = Repo.unsecure(id); toast(if (ok) "Salinan dihapus. File kembali hanya ada di WhatsApp" else "File di WhatsApp tidak ditemukan, jadi salinannya tetap disimpan") }
    }
    fun secureAll(ids: Collection<Long>) {
        toast("Menyalin ${ids.size} file\u2026")
        viewModelScope.launch(Dispatchers.IO) { val n = Repo.secureAll(ids); toast("$n file sudah diamankan") }
    }

    /** Hapus. Bila ada file yang masih asli di WhatsApp (belum disalin), tanyakan dulu: salin ke Sampah atau hapus dari daftar saja. */
    fun trashIds(ids: Collection<Long>) {
        val list = ids.toList()
        val unsafe = items.value.filter { it.id in list && it.kind == "file" && states.value[it.id] == "wa" }
        if (unsafe.isNotEmpty()) {
            dialog = Dlg.Unsafe(
                "Hapus file yang belum diamankan?",
                (if (unsafe.size == 1) "\u201c${unsafe.first().title}\u201d" else "${unsafe.size} file") + " belum diamankan, jadi WorkVault belum punya salinannya. File di WhatsApp tidak ikut terhapus. Pilih apakah salinannya disimpan dulu di Sampah supaya masih bisa dipulihkan.",
                "Simpan salinan di Sampah (30 hari)", "Hapus dari daftar saja",
                { viewModelScope.launch(Dispatchers.IO) { Repo.secureAll(unsafe.map { it.id }); trashNow(list) } }, { trashNow(list) })
            return
        }
        trashNow(list)
    }

    /** Hapus permanen sekarang (tanpa Sampah). Hanya salinan WorkVault yang dihapus; file asli WhatsApp tidak disentuh. */
    // ---- link di clipboard
    var clipUrl by mutableStateOf<String?>(null)

    /** Dipanggil saat jendela fokus (Android hanya mengizinkan membaca clipboard saat aplikasi di depan). */
    fun checkClipboard(cm: android.content.ClipboardManager) {
        if (!settings.clipDetect.value) { clipUrl = null; return }
        val t = runCatching { cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim() }.getOrNull() ?: return
        if (!t.startsWith("http", true) || t.any { it.isWhitespace() } || t.length > 1500) { clipUrl = null; return }
        if (t == settings.lastClip) return
        viewModelScope.launch(Dispatchers.IO) {
            val exists = Repo.dao.findByNormUrl(com.faracreative.workvault.util.Urls.normalize(com.faracreative.workvault.util.Urls.trim(t))) != null
            kotlinx.coroutines.withContext(Dispatchers.Main) { clipUrl = if (exists) null else t }
        }
    }
    fun saveClip() {
        val u = clipUrl ?: return
        settings.lastClip = u; clipUrl = null
        viewModelScope.launch(Dispatchers.IO) { val id = Repo.addLink(u, com.faracreative.workvault.data.Who("Salinan sendiri", "Clipboard", "Pribadi")); if (id != null) com.faracreative.workvault.capture.Shots.onLinkSaved(id); toast("Link disimpan dari clipboard") }
    }
    fun dismissClip() { clipUrl?.let { settings.lastClip = it }; clipUrl = null }

    fun setWatchSent(on: Boolean) {
        settings.setWatchSent(on)
        if (on) { toast("Mencatat file yang kamu kirim\u2026"); viewModelScope.launch(Dispatchers.IO) { val n = com.faracreative.workvault.capture.Watcher.scanAll(ctx, includeOld = true); toast("$n file yang kamu kirim dicatat") } }
    }

    fun purgeNow(list: List<Long>) {
        viewModelScope.launch(Dispatchers.IO) { Repo.purge(list) }
        selection = emptySet()
        if (sheet is Sheet.Detail) sheet = null
        toast("${if (list.size == 1) "1 item" else "${list.size} item"} dihapus permanen")
    }

    /** Selaraskan daftar dengan berkas yang ada (mis. folder WorkVault dikosongkan manual). */
    fun reconcile() {
        viewModelScope.launch(Dispatchers.IO) { val n = Repo.reconcile(); refreshStates(); if (n > 0) toast("$n item disambungkan kembali ke file asli") }
    }

    private fun trashNow(list: List<Long>) {
        if (!settings.trashEnabled.value) { purgeNow(list); return }
        viewModelScope.launch(Dispatchers.IO) { Repo.trash(list) }
        selection = emptySet()
        if (sheet is Sheet.Detail) sheet = null
        toast("${if (list.size == 1) "1 item" else "${list.size} item"} dipindah ke Sampah (30 hari)", "Batalkan") { viewModelScope.launch(Dispatchers.IO) { Repo.restore(list) } }
    }

    fun restore(ids: Collection<Long>) { viewModelScope.launch(Dispatchers.IO) { Repo.restore(ids) }; toast("Dipulihkan") }
    fun purge(ids: Collection<Long>) { viewModelScope.launch(Dispatchers.IO) { Repo.purge(ids) } }

    fun setRemind(id: Long, at: Long?) {
        viewModelScope.launch(Dispatchers.IO) { Repo.setRemind(id, at) }
        if (at != null) toast("Pengingat: ${Fmt.remind(at)}" + if (!Notifs.canPost(ctx)) " (izinkan notifikasi agar muncul)" else "")
    }

    /** Hapus folder dengan penjelasan: folder berisi tidak bisa dihapus, jadi tawarkan melihat isinya, bukan tombol Hapus yang pasti gagal. */
    fun askDeleteFolder(name: String, count: Int) {
        dialog = if (count > 0) Dlg.Confirm("Folder \u201c$name\u201d masih berisi $count arsip", "Pindahkan dulu isinya ke folder lain, lalu hapus foldernya. Arsipmu tidak ikut terhapus.", "Lihat isinya", false) {
            folderFilter = name; searchOpen = false; query = ""; sheet = null
        } else Dlg.Confirm("Hapus folder \u201c$name\u201d?", "Folder ini kosong. Menghapusnya tidak menghapus arsip apa pun.", "Hapus folder", true) { deleteFolder(name) }
    }

    fun addFolder(name: String, thenMove: Collection<Long> = emptyList()) {
        viewModelScope.launch(Dispatchers.IO) {
            if (Repo.addFolder(name)) { if (thenMove.isNotEmpty()) Repo.move(thenMove, name.trim()); toast("Folder “${name.trim()}” dibuat") }
            else toast("Nama folder kosong atau sudah ada")
        }
    }

    /** Pilih banyak -> Salin: pindahkan ke folder yang dipilih dan salin file aslinya ke WorkVault (jadi "Aman (salin)"). */
    fun copyToFolder(ids: List<Long>, folder: String) {
        toast("Menyalin ${ids.size} item ke “$folder”…")
        viewModelScope.launch(Dispatchers.IO) {
            Repo.move(ids, folder)
            val files = dao.byIds(ids).filter { it.kind == "file" }.map { it.id }
            val n = Repo.secureAll(files)
            refreshStates()
            toast("$n file disalin ke folder “$folder”" + if (ids.size > files.size) " (${ids.size - files.size} link ikut dipindah)" else "")
        }
    }

    fun renameFolder(old: String, newName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (Repo.renameFolder(old, newName)) { if (folderFilter == old) folderFilter = newName.trim().take(40); toast("Folder diganti nama menjadi “${newName.trim().take(40)}”") }
            else toast("Nama kosong, sudah dipakai, atau folder “Umum” (tidak bisa diganti nama)")
        }
    }

    fun deleteFolder(name: String) {
        viewModelScope.launch(Dispatchers.IO) { if (Repo.deleteFolder(name)) { if (folderFilter == name) folderFilter = "all"; toast("Folder dihapus") } else toast("Folder hanya bisa dihapus bila kosong") }
    }

    fun refreshPrice(id: Long) {
        if (id in refreshing) return
        refreshing = refreshing + id
        viewModelScope.launch(Dispatchers.IO) {
            val r = Repo.refreshPrice(id, notify = false)
            refreshing = refreshing - id
            when (r) {
                is PriceResult.Changed -> toast("⚡ Harga ${if (r.new > r.old) "naik" else "turun"} ${Fmt.rupiah(Math.abs(r.new - r.old))}")
                PriceResult.Same -> toast("Harga tidak berubah")
                is PriceResult.Failed -> toast("Gagal cek harga: ${r.why}")
            }
        }
    }

    // ---- penangkapan manual
    fun saveLink(url: String, folder: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = Repo.addLink(url, null, clean = true, folder = folder)
            if (id == null) toast("Alamat link tidak valid (harus diawali http/https)") else { Repo.settings.lastFolder = folder; toast("Link tersimpan di $folder") }
        }
    }

    fun addUris(uris: List<android.net.Uri>, folder: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            var n = 0
            for (u in uris) {
                val name = com.faracreative.workvault.capture.nameOf(ctx, u)
                val mime = ctx.contentResolver.getType(u)
                val id = ctx.contentResolver.openInputStream(u)?.use { Repo.addFile(it, name, mime, null, clean = true, folder = folder) }
                if (id != null) n++
            }
            toast(if (n > 0) "$n file disalin ke brankas" else "Tidak ada file yang tersimpan")
        }
    }

    /** Impor satu atau banyak ekspor chat WhatsApp (.txt atau .zip). */
    fun importChats(uris: List<android.net.Uri>) {
        toast("Mengimpor ${uris.size} chat…")
        viewModelScope.launch(Dispatchers.IO) {
            var chats = 0; var links = 0; var added = 0; var bad = 0; var filtered = 0
            for (u in uris) {
                val name = com.faracreative.workvault.capture.nameOf(ctx, u)
                val r = try { ctx.contentResolver.openInputStream(u)?.use { ChatImport.importAny(it, name) } } catch (e: Exception) { null }
                if (r == null) bad++ else { chats++; links += r.links; added += r.added; filtered += r.links - r.matched }
            }
            toast(if (chats == 0) "Berkas bukan ekspor chat WhatsApp" else "$chats chat diimpor: $added link baru dari $links ditemukan" + (if (filtered > 0) " ($filtered disaring aturan)" else "") + (if (bad > 0) ", $bad berkas dilewati" else ""))
        }
    }

    /** Berkas .zip/.txt chat yang sudah terlanjur tersimpan sebagai berkas biasa: ambil link-nya. */
    fun importFromItem(item: Item) {
        val f = Repo.fileOf(item) ?: return toast("Berkas tidak ditemukan")
        val name = item.title
        toast("Membaca chat…")
        viewModelScope.launch(Dispatchers.IO) {
            val r = try { f.inputStream().use { ins -> ChatImport.importAny(ins, name) } } catch (e: Exception) { null }
            toast(if (r == null) "Berkas ini bukan ekspor chat WhatsApp" else "Chat “${r.chat}”: ${r.added} link baru dari ${r.links} ditemukan")
        }
    }

    // ---- cek harga massal
    fun refreshAllPrices() {
        if (priceBusy != null) return
        viewModelScope.launch(Dispatchers.IO) {
            val list = dao.activeInaproc()
            if (list.isEmpty()) { toast("Belum ada produk INAPROC yang disimpan"); return@launch }
            var changed = 0; var failed = 0
            list.forEachIndexed { i, it ->
                priceBusy = i to list.size
                when (Repo.refreshPrice(it.id, notify = false)) { is PriceResult.Changed -> changed++; is PriceResult.Failed -> failed++; else -> {} }
                kotlinx.coroutines.delay(600)
            }
            priceBusy = null; settings.markPriceRun()
            toast("${list.size} produk dicek: $changed harga berubah" + (if (failed > 0) ", $failed gagal dibaca" else ""))
        }
    }

    // ---- cadangan
    fun setSyncFolder(uri: android.net.Uri) {
        try { ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Exception) {}
        settings.setSyncTree(uri.toString()); Jobs.scheduleBackup(ctx)
        toast("Folder tujuan dipilih. Ketuk “Cadangkan sekarang” untuk mencoba.")
    }

    fun backupNow() {
        val tree = settings.syncTree.value ?: return toast("Pilih folder tujuan dulu")
        if (backupBusy) return
        backupBusy = true
        viewModelScope.launch(Dispatchers.IO) {
            try { val m = com.faracreative.workvault.export.BackupManager.syncToTree(ctx, android.net.Uri.parse(tree), settings.backupIncludeFiles.value); settings.markBackup(true, m); toast("Cadangan selesai: $m") }
            catch (e: Exception) { settings.markBackup(false, "Gagal: ${e.message}"); toast("Cadangan gagal: ${e.message}") }
            backupBusy = false
        }
    }

    fun restoreFrom(uri: android.net.Uri) {
        if (backupBusy) return
        backupBusy = true; toast("Memulihkan cadangan…")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val r = ctx.contentResolver.openInputStream(uri)?.use { com.faracreative.workvault.export.BackupManager.restore(ctx, it) }
                toast(if (r == null) "Gagal membuka berkas" else "Dipulihkan: ${r.links} link + ${r.files} file baru, ${r.merged} sudah ada digabung" + (if (r.missingFiles > 0) ", ${r.missingFiles} file tanpa isi dilewati" else ""))
            } catch (e: Exception) { toast("Gagal memulihkan: ${e.message}") }
            backupBusy = false
        }
    }

    // ---- penyimpanan folder induk
    fun setSharedStorage(on: Boolean) {
        settings.setSharedStorage(on)
        if (!on) { toast("Berkas baru disimpan di penyimpanan pribadi aplikasi"); return }
        if (!AutoFolders.hasAccess(ctx)) { autoSetupPermissionOnly(); return }
        migrateStorage()
    }

    fun migrateStorage() {
        viewModelScope.launch(Dispatchers.IO) {
            dao.folders().forEach { runCatching { java.io.File(Repo.sharedRoot, it.name.replace(Regex("""[\\/:*?"<>|]"""), "_")).mkdirs() } }
            val n = Repo.migrateToShared()
            toast(if (n > 0) "$n berkas dipindahkan ke WorkVault" else "Folder WorkVault siap di WorkVault")
        }
    }

    private fun autoSetupPermissionOnly() {
        pendingStorage = true
        val i = AutoFolders.accessIntent(ctx) ?: android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(i) } catch (_: Exception) {}
        toast("Nyalakan “Izinkan akses semua file”, lalu kembali. Berkas akan dipindah otomatis.")
    }
    private var pendingStorage = false

    // ---- folder pantauan
    private var pendingAuto = false

    /** Deteksi otomatis folder WhatsApp: minta izin "Akses semua file" sekali, lalu semuanya berjalan sendiri (pantau + tarik arsip lama). */
    fun autoSetup(silent: Boolean = false) {
        if (!AutoFolders.hasAccess(ctx)) {
            if (silent) return
            pendingAuto = true
            val i = AutoFolders.accessIntent(ctx) ?: android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            try { ctx.startActivity(i) } catch (_: Exception) {}
            toast("Nyalakan “Izinkan akses semua file” untuk WorkVault, lalu kembali. Sisanya otomatis.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val found = AutoFolders.detect()
            if (found.isEmpty()) { if (!silent) toast("Folder dokumen WhatsApp tidak ditemukan di HP ini. Pilih manual."); return@launch }
            found.forEach { f ->
                val uri = android.net.Uri.fromFile(java.io.File(f.path)).toString()
                settings.updateTrees { l -> if (l.any { it.uri == uri }) l else l + WatchTree(uri, f.label, 0L) }
            }
            refreshHealth(); Jobs.armContentTrigger(ctx)
            toast("Terdeteksi: ${found.joinToString { it.label }}. Menarik arsip lama…")
            val n = Watcher.scanAll(ctx, includeOld = true)
            toast(if (n > 0) "$n file WhatsApp diamankan ke brankas. File baru ikut masuk otomatis." else "Folder WhatsApp terpantau. File baru akan masuk otomatis.")
        }
    }

    /** Dipanggil saat aplikasi kembali tampil: lanjutkan pengaturan otomatis setelah izin diberikan. */
    fun onResumeCheck() {
        if (!AutoFolders.hasAccess(ctx)) return
        if (pendingStorage) { pendingStorage = false; migrateStorage() }
        else if (settings.sharedStorage.value) viewModelScope.launch(Dispatchers.IO) { val n = Repo.migrateToShared(); if (n > 0) toast("$n berkas dipindahkan ke WorkVault") }
        if (pendingAuto) { pendingAuto = false; autoSetup() }
        else if (!settings.autoFolderTried && settings.trees.value.isEmpty()) { settings.autoFolderTried = true; autoSetup(silent = true) }
    }

    fun addTree(uri: android.net.Uri) {
        val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
        try { ctx.contentResolver.takePersistableUriPermission(uri, flags) } catch (_: Exception) {}
        val label = android.net.Uri.decode(uri.lastPathSegment ?: "Folder").substringAfterLast('/').substringAfterLast(':').ifBlank { "Folder" }
        settings.updateTrees { l -> if (l.any { it.uri == uri.toString() }) l else l + WatchTree(uri.toString(), label, 0L) }
        refreshHealth(); Jobs.armContentTrigger(ctx)
        scanOld()   // folder dipilih -> langsung tarik arsip yang sudah ada
    }

    fun removeTree(t: WatchTree) {
        runCatching { ctx.contentResolver.releasePersistableUriPermission(android.net.Uri.parse(t.uri), android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        settings.updateTrees { l -> l.filter { it.uri != t.uri } }; refreshHealth()
    }

    fun scanOld() {
        toast("Memindai folder pantauan…")
        viewModelScope.launch(Dispatchers.IO) { val n = Watcher.scanAll(ctx, includeOld = true); toast(if (n > 0) "$n file lama diamankan ke brankas" else "Tidak ada file baru ditemukan") }
    }

    fun scanQuick() { viewModelScope.launch(Dispatchers.IO) { if (settings.trees.value.isNotEmpty()) Watcher.scanAll(ctx, false); runCatching { com.faracreative.workvault.capture.Shots.scan(ctx) } } }

    fun readText(id: Long) {
        toast("Membaca teks\u2026")
        viewModelScope.launch(Dispatchers.IO) { val n = runCatching { Repo.readText(id) }.getOrDefault(0); toast(if (n > 0) "Teks terbaca ($n huruf). Sekarang bisa dicari." else "Tidak ada teks yang terbaca di gambar ini") }
    }
    fun applySiteTags() { viewModelScope.launch(Dispatchers.IO) { val n = Repo.applySiteTags(); toast(if (n > 0) "$n link lama diberi tag situs" else "Semua link sudah bertag") } }
    fun setShotOcr(on: Boolean) { settings.setShotOcr(on) }

    suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }
}

fun fmtPct(p: Double): String = if (p == Math.floor(p)) p.toLong().toString() else p.toString().replace('.', ',')
