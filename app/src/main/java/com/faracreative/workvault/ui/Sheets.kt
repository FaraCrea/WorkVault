package com.faracreative.workvault.ui

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faracreative.workvault.data.Item
import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.export.Exporter
import com.faracreative.workvault.notif.Notifs
import com.faracreative.workvault.pc.PcInfo
import com.faracreative.workvault.pc.PcState
import com.faracreative.workvault.util.Fmt
import com.faracreative.workvault.util.Urls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar

// ======================================================================= util aksi
fun openItem(ctx: Context, it: Item, toast: (String) -> Unit) {
    try {
        if (it.kind == "link") {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            val f = Repo.fileOf(it) ?: return toast("File tidak ditemukan di brankas")
            val ext = it.title.substringAfterLast('.', "").lowercase()
            val mime = it.mime?.takeIf { m -> m != "application/octet-stream" } ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
            ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Exporter.uriFor(ctx, f), mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    } catch (e: ActivityNotFoundException) { toast("Tidak ada aplikasi untuk membuka ini") }
    catch (e: Exception) { toast("Gagal membuka: ${e.message}") }
}

fun priceSummary(it: Item): String = buildString {
    append(it.title)
    it.brand?.let { b -> append("\nMerek: $b" + (it.tkdn?.let { t -> " (TKDN $t)" } ?: "")) }
    it.vendor?.let { v -> append("\nPenyedia: $v") }
    append("\nHarga sebelum PPN: ${Fmt.rupiah(it.dpp)}\nPPN ${Math.round(it.rate * 100)}%: ${Fmt.rupiah(Math.round(it.dpp * it.rate))}\nTotal + PPN: ${Fmt.rupiah(it.total)}" + if (it.priceSrc == "calc") " (estimasi)" else "")
    it.url?.let { u -> append("\n$u") }
}

fun copyText(ctx: Context, label: String, text: String) {
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun reminderAt(daysAhead: Int, hour: Int = 9): Long = Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, daysAhead); set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

// ======================================================================= DETAIL
@Composable
fun DetailSheet(vm: MainViewModel, id: Long, actions: HomeActions) {
    val w = Wv
    val ctx = LocalContext.current
    val list by vm.items.collectAsStateWithLifecycle()
    val senders by vm.senders.collectAsStateWithLifecycle()
    val prices by vm.prices.collectAsStateWithLifecycle()
    val showSender by vm.settings.showSender.collectAsStateWithLifecycle()
    val it = list.firstOrNull { x -> x.id == id } ?: return
    val t = tinfo(it)
    val body by produceState<String?>(null, id, it.enriched) { value = withContext(Dispatchers.IO) { Repo.dao.bodyFor(id) } }
    var showBody by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    val sn = senders[id].orEmpty()

    SheetFrame(t.label, { vm.sheet = null }) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            T(it.title, 18, Bold, modifier = Modifier.weight(1f), lineHeight = 25)
            IconBtn("edit", { vm.dialog = Dlg.Ask("Ubah nama", it.title, "Nama baru") { n -> vm.rename(id, n) } }, w.mu, w.card)
        }
        if (it.kind == "file" && it.title.let { n -> n.endsWith(".zip", true) || n.endsWith(".txt", true) }) {
            Btn("Ambil link dari chat ini", { vm.importFromItem(it) }, Modifier.fillMaxWidth(), BtnKind.Pri, "chat")
            T("Jika berkas ini ekspor chat WhatsApp, semua link di dalamnya masuk ke arsip.", 12.5, color = w.mu)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Buka", { openItem(ctx, it) { m -> vm.toast(m) } }, Modifier.weight(1f), BtnKind.Pri, "open")
            if (it.kind == "file" && it.sub in setOf("pdf", "img", "xlsx", "doc")) Btn("Pratinjau", { vm.preview = id }, Modifier.weight(1f), icon = "eye")
            Btn("Kirim", { actions.share(listOf(id)) }, Modifier.weight(1f), icon = "share")
        }
        // Status keamanan file ditaruh di atas, karena ini hal terpenting yang perlu diputuskan untuk file dari WhatsApp.
        if (it.kind == "file" && it.sub != "inaproc") SavePanel(vm, it)
        if (PcState.state.collectAsStateWithLifecycle().value.on) Btn("Kirim ke PC", { vm.toast(if (PcState.push(listOf(id))) "Dikirim ke PC. Halaman WorkVault di PC mengunduhnya otomatis." else "Koneksi PC sedang mati") }, Modifier.fillMaxWidth(), icon = "pc")
        if (it.kind == "file" && it.sub == "img" && body.isNullOrBlank()) {
            Btn("Baca teks di gambar", { vm.readText(id) }, Modifier.fillMaxWidth(), icon = "text")
            T("Teks di gambar dibaca di HP (tanpa internet) supaya gambar ini bisa ditemukan lewat pencarian.", 12.5, color = w.mu)
        }
        val statusOn by vm.settings.showStatus.collectAsStateWithLifecycle()
        if (statusOn && more) Field("Status tindak lanjut") {
            Seg(listOf("baru" to "Baru", "proses" to "Diproses", "selesai" to "Selesai"), it.status, { s -> vm.setStatus(listOf(id), s) }, mapOf("baru" to w.cBaru, "proses" to w.cProses, "selesai" to w.cSelesai))
        }
        Field("Pengingat") {
            HScroll {
                val pickTime = {
                    val c = Calendar.getInstance()
                    DatePickerDialog(ctx, { _, y, m, d -> TimePickerDialog(ctx, { _, h, mi -> vm.setRemind(id, Calendar.getInstance().apply { set(y, m, d, h, mi, 0) }.timeInMillis) }, 9, 0, true).show() }, c[Calendar.YEAR], c[Calendar.MONTH], c[Calendar.DAY_OF_MONTH]).show()
                }
                if (it.remindAt != null) { Chip(Fmt.remind(it.remindAt) + " · ubah", true, icon = "bell") { pickTime() }; Chip("Hapus pengingat", false) { vm.setRemind(id, null) } }
                else {
                    Chip("Besok, 09.00", false, icon = "bell") { vm.setRemind(id, reminderAt(1)) }
                    Chip("3 hari lagi", false, icon = "bell") { vm.setRemind(id, reminderAt(3)) }
                    Chip("Minggu depan", false, icon = "bell") { vm.setRemind(id, reminderAt(7)) }
                    Chip("Pilih waktu…", false, icon = "clock") { pickTime() }
                }
            }
        }

        when {
            it.sub == "inaproc" -> {
                Box2 {
                    if (it.brand != null) KV("Merek · TKDN", it.brand + (it.tkdn?.let { t2 -> " · $t2" } ?: ""))
                    if (it.vendor != null) KV("Penyedia", it.vendor)
                    if (it.dpp > 0) {
                        Spacer(Modifier.height(2.dp))
                        KV("Harga sebelum PPN (DPP)", Fmt.rupiah(it.dpp)); KV("PPN (${Math.round(it.rate * 100)}%)", Fmt.rupiah(Math.round(it.dpp * it.rate)))
                        Box(Modifier.fillMaxWidth().height(1.dp).background(w.bd2))
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { T("Total + PPN", 16, FontWeight.ExtraBold, w.ok); T(Fmt.rupiah(it.total), 16, FontWeight.ExtraBold, w.ok) }
                        T(if (it.priceSrc == "page") "✓ Angka dibaca langsung dari halaman" else "≈ Estimasi: dihitung dari satu harga di halaman", 12, Bold, if (it.priceSrc == "page") w.ok else w.wa)
                        if (it.prevTotal != null) KV("Harga sebelumnya", Fmt.rupiah(it.prevTotal) + "  " + (if (it.total > it.prevTotal) "▲ naik " else "▼ turun ") + Fmt.rupiah(Math.abs(it.total - it.prevTotal)), w.wa, true)
                        Spark(prices[id].orEmpty())
                    } else T(if (it.enriched) "Harga tidak terbaca dari halaman ini." else "Membaca halaman katalog…", 13, color = w.mu)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn(if (id in vm.refreshing) "Memeriksa…" else "Cek harga sekarang", { vm.refreshPrice(id) }, Modifier.weight(1f), small = true, icon = "refresh", enabled = id !in vm.refreshing)
                    Btn("Salin ringkasan", { copyText(ctx, "Ringkasan harga", priceSummary(it)); vm.toast("Ringkasan harga disalin, siap ditempel ke chat") }, Modifier.weight(1f), small = true, icon = "copy", enabled = it.dpp > 0)
                }
                Field("Peringatan harga") {
                    HScroll {
                        if (it.priceTarget > 0) { Chip("Beri tahu bila ≤ " + Fmt.rupiah(it.priceTarget), true, icon = "bell") { vm.dialog = Dlg.Ask("Batas harga total (Rp)", it.priceTarget.toString(), "Contoh: 5000000") { n -> vm.setPriceTarget(id, n.filter { c -> c.isDigit() }.toLongOrNull() ?: 0L) } }; Chip("Hapus", false) { vm.setPriceTarget(id, 0) } }
                        else Chip("Atur batas harga", false, icon = "bell") { vm.dialog = Dlg.Ask("Beri tahu bila total ≤ (Rp)", "", "Contoh: 5000000") { n -> vm.setPriceTarget(id, n.filter { c -> c.isDigit() }.toLongOrNull() ?: 0L) } }
                    }
                }
                if (it.lastChecked > 0) T("Terakhir dicek: ${Fmt.dateTime(it.lastChecked)} · otomatis 1x sehari saat Wi-Fi dan di-charge.", 12, color = w.mu)
            }
            it.sub == "shopee" || it.sub == "tokopedia" -> {
                MapThumb(it, 180)
                Box2 {
                    KV("Nama", it.title)
                    if (it.vendor != null) KV("Penjual", it.vendor)
                    if (it.address != null) KV("Lokasi toko", it.address)
                    if (it.brand != null) KV("Varian", it.brand)
                    if (it.gross > 0) KV(if (it.priceSrc == "manual") "Harga (dicatat " + Fmt.date(it.lastChecked) + ")" else "Harga", Fmt.rupiah(it.gross), w.ok, true)
                    if (it.prevTotal != null && it.gross > 0) KV("Harga sebelumnya", Fmt.rupiah(it.prevTotal) + "  " + (if (it.total > it.prevTotal) "\u25B2 naik " else "\u25BC turun ") + Fmt.rupiah(Math.abs(it.total - it.prevTotal)), w.wa, true)
                    KV("Alamat", it.url ?: "", w.pr)
                    if (it.gross > 0 && (prices[id]?.size ?: 0) > 1) Spark(prices[id].orEmpty())
                }
                Hint("Shopee dan Tokopedia tidak memberi harga lewat halaman publik, dan harganya berbeda tiap varian. Catat harga sendiri; setiap perubahan tersimpan sebagai riwayat dan ditandai naik/turun.")
                Btn(if (it.gross > 0) "Perbarui harga" else "Catat harga", { vm.dialog = Dlg.Ask("Harga sekarang (Rp), varian ditulis di catatan", if (it.gross > 0) it.gross.toString() else "", "Contoh: 1250000") { n -> n.filter { c -> c.isDigit() }.toLongOrNull()?.takeIf { v -> v > 0 }?.let { v -> vm.setManualPrice(id, v) } ?: vm.toast("Angka tidak valid") } }, Modifier.fillMaxWidth(), BtnKind.Pri, "pen")
                Btn(if (id in vm.reading) "Membaca ulang… mohon tunggu" else "Baca ulang halaman", { vm.reenrichMaps(id) }, Modifier.fillMaxWidth(), small = true, icon = "refresh", enabled = id !in vm.reading)
            }
            it.sub == "maps" -> {
                MapThumb(it, 170)
                Box2 {
                    KV("Nama", it.title)
                    if (it.address != null) KV("Alamat", it.address)
                    if (it.rating != null) KV("Rating", "⭐ ${it.rating}")
                    if (it.hours != null) KV("Jam", it.hours)
                    if (it.lat != null) KV("Koordinat", "${it.lat}, ${it.lng}")
                    if (it.address == null && it.rating == null) T(if (it.enriched) "Titik lokasi tersimpan." else "Membaca lokasi…", 13, color = w.mu)
                }
                Btn(if (id in vm.reading) "Membaca ulang… mohon tunggu" else "Baca ulang info lokasi", { vm.reenrichMaps(id) }, Modifier.fillMaxWidth(), small = true, icon = "refresh", enabled = id !in vm.reading)
                if (it.lat != null) Btn("Buka di aplikasi Peta", { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${it.lat},${it.lng}?q=${it.lat},${it.lng}(${Uri.encode(it.title)})")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { openItem(ctx, it) { m -> vm.toast(m) } } }, Modifier.fillMaxWidth(), small = true, icon = "pin")
            }
            it.kind == "file" -> { Box2 { KV("Ukuran", Fmt.size(it.size)); if (more) KV("Kode unik file", (it.sha256?.take(12) ?: "-") + "…") } }
            else -> Box2 { KV("Alamat", it.url ?: "", w.pr) }
        }

        // Bagian yang jarang dipakai disembunyikan di balik "Pilihan lain" supaya detail tidak panjang.
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.soft).clickable { more = !more }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(if (more) "Sembunyikan pilihan lain" else "Pilihan lain", 14, Bold)
                if (!more) T("Tag, status, asal pesan, teks yang bisa dicari", 12, color = w.mu)
            }
            Ic(if (more) "x" else "chev", w.di, 18.dp)
        }
        if (more) Field("Tag") {
            HScroll {
                it.tagList.forEach { tg -> Chip("#$tg  ✕", true) { vm.setTags(id, it.tagList - tg) } }
                Chip("+ Tag", false) { vm.dialog = Dlg.Ask("Tag baru", "", "Contoh: urgent, menunggu-ttd") { n -> vm.setTags(id, it.tagList + n.split(',', ' ').filter { x -> x.isNotBlank() }) } }
            }
        }
        Field("Catatan") {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.inp).border(1.dp, w.bd, RoundedCornerShape(14.dp)).clickable { vm.dialog = Dlg.Ask("Catatan untuk arsip ini", it.note ?: "", "Tulis catatan…") { n -> vm.setNote(id, n) } }.padding(12.dp)) {
                if (it.note.isNullOrBlank()) T("Ketuk untuk menulis catatan (ikut dicari)", 13.5, color = w.di) else T(it.note, 14, lineHeight = 20)
            }
        }
        Field("Folder") {
            ListRow("folder", it.folder, "Ketuk untuk memindahkan", { vm.dialog = Dlg.Folders("Pindahkan ke folder", it.folder) { f -> vm.move(listOf(id), f) } })
            val s0 = sn.firstOrNull { s -> s.source != "Folder" }
            if (s0 != null) {
                val key = Repo.ruleKey(s0.name, s0.chat)
                val rules by vm.settings.folderRules.collectAsStateWithLifecycle()
                val cur = rules[key]
                if (cur == it.folder) Chip("\u2713 Aturan aktif: $key \u2192 ${it.folder} (ketuk untuk hapus)", true, icon = "check") { vm.settings.removeRule(key); vm.toast("Aturan dihapus") }
                else Chip("Selalu simpan dari \u201c$key\u201d ke folder ini", false, icon = "folder") { vm.settings.setRule(key, it.folder); vm.toast("Aturan dibuat: $key \u2192 ${it.folder}") }
            }
        }
        if (more) Field("Dikirim oleh") {
            if (it.clean || sn.isEmpty()) Note("Tidak ada catatan pengirim untuk arsip ini.")
            else if (!showSender) Note("Nama pengirim sedang disembunyikan. Tampilkan lagi di Pengaturan, bagian Tampilan.", true)
            else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sn.forEach { s -> Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Column(Modifier.weight(1f)) {
                    if (s.source == "Folder") { T("Pengirim tidak diketahui", 13.5, Bold); T("Masuk dari folder " + s.name, 12.5, color = w.mu) } else { T(s.name, 13.5, Bold); T(s.source + " · " + s.chat, 12.5, color = w.mu) } }
                    T(Fmt.dateTime(s.at), 12, color = w.di) } }
                if (it.kind == "file" && sn.size > 1) Note("File yang sama dikirim ${sn.size}x. Fisiknya hanya disimpan sekali, hemat ${Fmt.size(it.size)}.")
                if (it.kind == "link" && sn.size > 1) Note("Link yang sama dibagikan ${sn.size}x. Hanya satu arsip yang dibuat.")
            }
        }
        if (more) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.inp).border(1.dp, w.bd, RoundedCornerShape(14.dp)).clickable { showBody = !showBody }.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { T("Teks yang bisa dicari", 13.5, Semi, w.mu); Ic("chev", w.di, 18.dp) }
            if (showBody) T(body?.takeIf { b -> b.isNotBlank() } ?: if (it.enriched) "Belum ada teks yang terbaca dari item ini." else "Sedang dibaca di latar belakang…", 13, color = w.mu, lineHeight = 19)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(if (it.pinned) "Lepas dari atas" else "Sematkan di atas", { vm.pin(listOf(id), !it.pinned) }, Modifier.weight(1f), small = true, icon = "star")
        }
        Btn("Hapus ke Sampah", { vm.trashIds(listOf(id)) }, Modifier.fillMaxWidth(), BtnKind.Danger, "trash", small = true)
    }
}

// ======================================================================= TAMBAH
/** "www.contoh.com/a" atau "contoh.com" dilengkapi menjadi "https://…"; teks yang bukan alamat dibiarkan apa adanya. */
fun withScheme(raw: String): String {
    val t = raw.trim()
    if (t.isEmpty() || t.startsWith("http://", true) || t.startsWith("https://", true)) return t
    return if (!t.contains(' ') && Regex("""^[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+([/:?#].*)?$""").matches(t)) "https://$t" else t
}
@Composable
fun AddSheet(vm: MainViewModel) {
    val w = Wv
    val ctx = LocalContext.current
    val folders by vm.folders.collectAsStateWithLifecycle()
    val trees by vm.settings.trees.collectAsStateWithLifecycle()
    val tab = vm.addStep
    fun step(s: String) { vm.addStep = s }
    var url by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf(Repo.settings.lastFolder.ifBlank { folders.firstOrNull()?.name ?: "Umum" }) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }

    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> val u = photoUri; if (ok && u != null) { vm.addUris(listOf(u)); vm.sheet = null } }
    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { l -> if (l.isNotEmpty()) { vm.addUris(l); vm.sheet = null } }
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l -> if (l.isNotEmpty()) { vm.addUris(l, folder); vm.sheet = null } }
    val pickChat = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l -> if (l.isNotEmpty()) { vm.importChats(l); vm.sheet = null } }
    val pickTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u -> if (u != null) vm.addTree(u) }
    val waHint = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents")

    val takeScan = {
        val f = File(ctx.cacheDir, "share").apply { mkdirs() }.let { d -> File(d, "Scan_${Fmt.stamp()}.jpg") }
        val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f); photoUri = u; takePhoto.launch(u)
    }
    val title = when (tab) { "link" -> "Simpan link"; "folder" -> "Ambil dari folder WhatsApp"; "chat" -> "Impor link dari chat lama"; else -> "Simpan ke WorkVault" }
    SheetFrame(title, { vm.sheet = null }, if (tab == "menu") null else ({ step("menu") })) {
        when (tab) {
            "menu" -> {
                Note("Paling mudah: di WhatsApp tekan lama pesan atau file, ketuk Bagikan, lalu pilih WorkVault. Atau pilih salah satu cara di bawah.")
                ListRow("link", "Tempel atau ketik link", "Link INAPROC, Google Maps, Shopee, atau situs apa saja", { step("link") })
                ListRow("upload", "Pilih file dari HP", "PDF, Excel, Word, foto, ZIP", { pickFiles.launch(arrayOf("*/*")) })
                ListRow("camera", "Foto dokumen", "Surat jalan, faktur, brosur. Tulisannya dibaca agar bisa dicari", { takeScan() })
                ListRow("image", "Ambil foto dari galeri", "Foto yang sudah ada di HP", { pickImages.launch("image/*") })
                ListRow("folder", "Ambil otomatis dari folder WhatsApp", "File yang kamu terima masuk sendiri, termasuk bila pesannya dihapus", { step("folder") })
                ListRow("chat", "Impor link dari chat lama", "Ambil semua link lama di satu grup sekaligus", { step("chat") })
            }
            "link" -> {
                Field("Alamat link") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextBox(url, { url = it }, "https://…", Modifier.weight(1f), KeyboardType.Uri)
                        Btn("Tempel", { val cb = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager; url = cb.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim().orEmpty() }, small = true)
                    }
                    val d = when (Urls.classify(withScheme(url))) { "inaproc" -> "✓ Terdeteksi: produk INAPROC (harga dan PPN dibaca otomatis)"; "maps" -> "✓ Terdeteksi: lokasi Google Maps"; else -> if (url.isBlank()) "" else "Link web biasa: isinya dibaca agar bisa dicari" }
                    if (d.isNotBlank()) T(d, 12.5, color = w.mu)
                }
                Field("Simpan ke folder") { HScroll { folders.forEach { f -> Chip(f.name, folder == f.name, icon = "folder") { folder = f.name } } } }
                // Orang sering menempel "www.situs.com" atau "situs.com/..." tanpa https://. Lengkapi otomatis supaya tidak ditolak.
                val fixed = withScheme(url)
                Btn("Simpan link", { vm.saveLink(fixed, folder); if (fixed.startsWith("http", true)) vm.sheet = null }, Modifier.fillMaxWidth(), BtnKind.Pri, "check", enabled = url.isNotBlank())
            }
            "ocr" -> {
                Hint("Foto surat jalan, faktur, atau brosur. Teks di dalam foto dibaca otomatis tanpa internet, jadi bisa dicari nanti.")
                Btn("Ambil foto dokumen", { takeScan() }, Modifier.fillMaxWidth(), BtnKind.Pri, "camera")
                Btn("Pilih foto dari galeri", { pickImages.launch("image/*") }, Modifier.fillMaxWidth(), icon = "image")
            }
            "folder" -> {
                Hint("Pantau folder WhatsApp Documents (dan Downloads) agar file baru masuk otomatis, termasuk bila pengirim menghapus pesannya.")
                trees.forEach { tr ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Ic("folder", w.pr, 20.dp); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { T(tr.label, 14, Bold, maxLines = 1); T("Dipantau", 12, color = w.ok) }
                        IconBtn("x", { vm.removeTree(tr) }, w.mu)
                    }
                }
                Btn(if (trees.isEmpty()) "Deteksi folder WhatsApp otomatis" else "Deteksi ulang folder WhatsApp", { vm.autoSetup() }, Modifier.fillMaxWidth(), if (trees.isEmpty()) BtnKind.Pri else BtnKind.Normal, "sparkle")
                Btn("Pilih folder manual (mis. Downloads)", { pickTree.launch(waHint) }, Modifier.fillMaxWidth(), icon = "folder")
                if (trees.isNotEmpty()) Btn("Pindai arsip lama sekarang", { vm.scanOld() }, Modifier.fillMaxWidth(), icon = "refresh")
                Btn("Impor link dari chat lama", { step("chat") }, Modifier.fillMaxWidth(), icon = "chat")
            }
            "chat" -> {
                Hint("Link lama yang pernah dikirim di grup atau chat WhatsApp bisa diambil sekaligus lewat fitur Ekspor chat di WhatsApp.")
                Btn("Impor chat WhatsApp (.txt / .zip)", { pickChat.launch(arrayOf("text/plain", "application/zip", "*/*")) }, Modifier.fillMaxWidth(), BtnKind.Pri, "chat")
                T("Cara: di WhatsApp buka grup atau chat, ketuk ⋮ → Ekspor chat → Tanpa media → pilih WorkVault (langsung masuk), atau simpan ke Files lalu pilih banyak berkas di sini sekaligus. Berkas .zip dan .txt sama-sama dikenali. Link yang cocok aturan sumber dimasukkan dan duplikat dilewati.", 12.5, color = w.mu, lineHeight = 18)
            }
        }
    }
}

@Composable
fun TextBox(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text) {
    val w = Wv
    Box(modifier.height(46.dp).clip(RoundedCornerShape(12.dp)).background(w.inp).border(1.dp, w.bd2, RoundedCornerShape(12.dp)).padding(horizontal = 13.dp), Alignment.CenterStart) {
        if (value.isEmpty()) T(hint, 14.5, color = w.di, maxLines = 1)
        BasicTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(color = w.tx, fontSize = 15.sp), cursorBrush = SolidColor(w.pr), keyboardOptions = KeyboardOptions(keyboardType = keyboard))
    }
}

// ======================================================================= PC
@Composable
fun PcSheet(vm: MainViewModel, pc: PcInfo) {
    val w = Wv
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(pc.on) { while (pc.on) { now = System.currentTimeMillis(); delay(1000) } }
    val askPost = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { PcState.start(ctx) }
    val rem = ((pc.until - now) / 1000).coerceAtLeast(0)

    SheetFrame("Koneksi PC via Wi-Fi", { vm.sheet = null }) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(16.dp)).clickable {
            if (pc.on) PcState.stop(ctx) else if (!Notifs.canPost(ctx)) askPost.launch(Manifest.permission.POST_NOTIFICATIONS) else PcState.start(ctx)
        }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(w.prbg), Alignment.Center) { Ic("pc", w.pr, 20.dp) }
            Column(Modifier.weight(1f)) { T(if (pc.on) "Koneksi aktif" else "Koneksi mati", 14.5, Bold); T(if (pc.on) "Server lokal menyala" else "Tidak memakai baterai sama sekali", 12.5, color = w.mu) }
            Switch(pc.on)
        }
        if (pc.error != null) Note(pc.error, true)
        if (pc.on) {
            Box2 {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    T("Buka di browser PC (Wi-Fi yang sama)", 13, color = w.mu)
                    T(pc.url, 17, FontWeight.ExtraBold, w.pr)
                    T("Lalu masukkan kode ini", 13, color = w.mu)
                    T(pc.pin, 32, FontWeight.ExtraBold, w.pr)
                }
            }
            Note("Mati otomatis bila tidak dipakai ${rem / 60}:${"%02d".format(rem % 60)} lagi. Selama dipakai dari PC, waktunya diperpanjang sendiri.", true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn("+15 menit", { PcState.extend(ctx) }, Modifier.weight(1f), small = true)
                Btn("Salin alamat", { copyText(ctx, "Alamat WorkVault", pc.url); vm.toast("Alamat disalin") }, Modifier.weight(1f), small = true, icon = "copy")
            }
            T("Di browser PC kamu bisa mengelola seluruh arsip: cari, pindah folder, beri tag, ubah nama, catatan, hapus, unduh, dan tarik file dari PC. Perubahan langsung tampil di HP.", 12.5, color = w.mu, lineHeight = 18)
            T("Kirim dari HP ke PC: buka arsip lalu ketuk “Kirim ke PC”, atau pilih beberapa arsip lalu ketuk Lainnya › Kirim ke PC. PC yang dicentang “Ingat PC ini” tidak perlu kode lagi selama 30 hari.", 12.5, color = w.mu, lineHeight = 18)
            Btn("Lupakan semua PC yang diingat", { PcState.forgetPcs(); vm.toast("Semua PC harus memasukkan kode lagi") }, Modifier.fillMaxWidth(), small = true)
            Hint("Tidak ada Wi-Fi bersama? Nyalakan Hotspot HP lalu sambungkan PC ke hotspot itu, atau sambungkan kabel USB dan aktifkan “Tethering USB” di pengaturan HP. Alamatnya menyesuaikan otomatis.")
        } else {
            Hint("Kelola seluruh arsip dari browser PC: layar besar, keyboard, dan tarik-lepas file. Sambungan dilindungi kode 6 digit, mati sendiri setelah 15 menit tidak dipakai, dan datanya tidak melewati internet.")
            Btn("Nyalakan koneksi PC", { if (!Notifs.canPost(ctx)) askPost.launch(Manifest.permission.POST_NOTIFICATIONS) else PcState.start(ctx) }, Modifier.fillMaxWidth(), BtnKind.Pri, "pc")
        }
    }
}

// ======================================================================= ONBOARDING
@Composable
fun OnboardSheet(vm: MainViewModel) {
    val w = Wv
    val ctx = LocalContext.current
    var step by remember { mutableStateOf(0) }
    val askPost = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshHealth() }
    val pickTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u -> if (u != null) { vm.addTree(u); step = 2 } }
    val waHint = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents")
    fun finish() { Repo.settings.onboardingDone = true; vm.sheet = null; vm.refreshHealth() }

    data class S(val icon: String, val title: String, val text: String, val btn: String, val act: () -> Unit)
    val steps = listOf(
        S("bell", "Izinkan membaca notifikasi", "WorkVault hanya mengambil link dan nama pengirim dari notifikasi WhatsApp dan Outlook, lalu menyimpannya di HP ini. Tidak ada yang dikirim keluar. Cari WorkVault di daftar dan nyalakan.", "Buka pengaturan") {
            if (!Notifs.canPost(ctx)) askPost.launch(Manifest.permission.POST_NOTIFICATIONS)
            try { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        },
        S("folder", "Pantau folder WhatsApp otomatis", "WorkVault mencari sendiri folder dokumen WhatsApp (dan WhatsApp Business), menarik arsip yang sudah ada, lalu menyalin file baru otomatis, termasuk bila pengirim menghapusnya. Ketuk tombol, nyalakan “Izinkan akses semua file”, lalu kembali ke sini.", "Deteksi otomatis") { vm.autoSetup(); step = 2 },
        S("battery", "Jangan biarkan HP mematikan WorkVault", "Satu pengaturan sekali jalan agar tidak ada link terlewat. WorkVault tidak berjalan terus-menerus, jadi penggunaan baterai tetap sangat kecil. Pilih WorkVault lalu “Tanpa batasan”.", "Atur sekarang") {
            try { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        },
    )
    val s = steps[step]
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { steps.indices.forEach { i -> Box(Modifier.height(7.dp).width(if (i == step) 22.dp else 7.dp).clip(CircleShape).background(if (i == step) w.pr else w.bd2)) } }
        Box(Modifier.size(66.dp).clip(RoundedCornerShape(20.dp)).background(w.prbg), Alignment.Center) { Ic(s.icon, w.pr, 32.dp) }
        T(s.title, 19, Bold, align = TextAlign.Center)
        T(s.text, 14, color = w.mu, align = TextAlign.Center, lineHeight = 21)
        Btn(s.btn, s.act, Modifier.fillMaxWidth(), BtnKind.Pri)
        if (step == 1) Btn("Pilih folder manual", { pickTree.launch(waHint) }, Modifier.fillMaxWidth())
        Btn(if (step < 2) "Lanjut" else "Selesai", { if (step < 2) step++ else finish() }, Modifier.fillMaxWidth())
        Btn("Nanti saja", { finish() }, Modifier.fillMaxWidth(), BtnKind.Ghost)
    }
}

/** Panel status simpan di detail: Masih asli (file WA) -> Amankan; Aman (salin) -> bisa kembali ke asli; Asli hilang. */
@Composable
fun SavePanel(vm: MainViewModel, it: Item) {
    val w = Wv
    val st = remember(it.id, it.filePath, it.origPath) { Repo.saveState(it) }
    val c = when (st) { "wa" -> w.wa; "lost" -> w.er; else -> w.ok }
    val copy = remember(it.id, it.filePath) { Repo.copyOf(it)?.absolutePath }
    val origOk = it.origPath != null && remember(it.id, it.origPath, st) { java.io.File(it.origPath).exists() }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.copy(alpha = .12f)).border(1.dp, c.copy(alpha = .35f), RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Ic(if (st == "lost") "warn" else if (st == "wa") "chat" else "shield", c, 20.dp)
            T(when (st) { "wa" -> "Belum diamankan"; "lost" -> "File hilang dari HP"; else -> "Sudah aman" }, 15, FontWeight.ExtraBold, c)
        }
        T(when (st) {
            "wa" -> "File ini masih hanya ada di folder WhatsApp. WorkVault sudah mencatat dan membaca isinya, tapi kalau chat atau medianya dihapus, file ikut hilang."
            "lost" -> "File ini sudah tidak ada di HP, jadi tidak bisa dibuka. Hanya catatannya yang tersisa. Minta pengirim mengirim ulang, atau hapus dari daftar."
            else -> "WorkVault menyimpan salinannya sendiri, jadi file ini tetap ada walau chat WhatsApp dihapus."
        }, 13, color = w.mu, lineHeight = 19)
        val shown = if (st == "wa") it.origPath else copy
        if (shown != null) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(w.soft).padding(horizontal = 9.dp, vertical = 6.dp)) { T(shown.removePrefix("/storage/emulated/0/"), 11.5, color = w.tx, lineHeight = 16) }
        if (st == "lost") Btn("Hapus dari daftar", { vm.dialog = Dlg.Confirm("Hapus dari daftar?", "File ini sudah tidak ada di HP. Yang dihapus hanya catatannya, dan tidak bisa dikembalikan.", "Hapus dari daftar", true) { vm.purgeNow(listOf(it.id)) } }, Modifier.fillMaxWidth(), BtnKind.Danger, "trash", small = true)
        if (st == "wa") Btn("Amankan (simpan salinan)", { vm.secure(it.id) }, Modifier.fillMaxWidth(), BtnKind.Pri, "shield")
        if (st == "safe" && origOk) Btn("Hapus salinan (kembali hanya di WhatsApp)", { vm.dialog = Dlg.Confirm("Hapus salinan file ini?", "File kembali hanya ada di WhatsApp. Kalau nanti chat atau medianya dihapus, file ikut hilang dari WorkVault.", "Hapus salinan", true) { vm.unsecure(it.id) } }, Modifier.fillMaxWidth(), small = true)
    }
}
