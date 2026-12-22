package com.faracreative.workvault.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.faracreative.workvault.data.Item
import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.export.Exporter
import com.faracreative.workvault.util.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// ======================================================================= BANDINGKAN HARGA
@Composable
fun CompareSheet(vm: MainViewModel, ids: List<Long>) {
    val w = Wv
    val ctx = LocalContext.current
    val all by vm.items.collectAsStateWithLifecycle()
    val list = all.filter { it.id in ids && it.sub == "inaproc" && it.dpp > 0 }.take(4)
    SheetFrame("Bandingkan harga", { vm.sheet = null }) {
        if (list.size < 2) { Note("Pilih minimal 2 produk INAPROC yang harganya sudah terbaca.", true); return@SheetFrame }
        val min = list.minOf { it.total }
        val labelW = 104.dp; val colW = 150.dp
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).clip(RoundedCornerShape(16.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(16.dp))) {
            Column(Modifier.width(labelW).padding(vertical = 10.dp, horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                listOf("Produk" to 66, "Merek" to 20, "Penyedia" to 36, "TKDN" to 20, "Sebelum PPN" to 20, "PPN" to 20, "Total + PPN" to 44, "Selisih" to 36, "Sumber harga" to 36, "Dicek" to 20).forEach { (l, h) -> Box(Modifier.height(h.dp)) { T(l, 12, Bold, w.mu) } }
            }
            list.forEach { it ->
                val cheapest = it.total == min
                Column(Modifier.width(colW).background(if (cheapest) w.okbg else Color.Transparent).padding(vertical = 10.dp, horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.height(66.dp)) { T(it.title, 13, Bold, maxLines = 4, lineHeight = 17) }
                    Box(Modifier.height(20.dp)) { T(it.brand ?: "—", 13, maxLines = 1) }
                    Box(Modifier.height(36.dp)) { T(it.vendor ?: "—", 13, maxLines = 2, lineHeight = 17) }
                    Box(Modifier.height(20.dp)) { T(it.tkdn ?: "—", 13) }
                    Box(Modifier.height(20.dp)) { T(Fmt.rupiah(it.dpp), 13) }
                    Box(Modifier.height(20.dp)) { T(Fmt.rupiah(Math.round(it.dpp * it.rate)), 13) }
                    Box(Modifier.height(44.dp)) { Column { T(Fmt.rupiah(it.total), 14, FontWeight.ExtraBold, if (cheapest) w.ok else w.tx); if (cheapest) T("Termurah", 11, Bold, w.ok) } }
                    Box(Modifier.height(36.dp)) { if (cheapest) T("—", 13) else T("+" + Fmt.rupiah(it.total - min) + "\n(+${"%.1f".format((it.total - min) * 100.0 / min)}%)", 12.5, Bold, w.er, lineHeight = 16) }
                    Box(Modifier.height(36.dp)) { T(if (it.priceSrc == "page") "Dibaca dari halaman" else "Estimasi", 12, color = if (it.priceSrc == "page") w.ok else w.wa, lineHeight = 15) }
                    Box(Modifier.height(20.dp)) { T(if (it.lastChecked > 0) Fmt.date(it.lastChecked) else "—", 12, color = w.mu) }
                }
            }
        }
        val summary = buildString {
            append("Perbandingan harga (sudah termasuk PPN)\n")
            list.sortedBy { it.total }.forEachIndexed { i, it -> append("${i + 1}. ${it.title}\n   ${it.vendor ?: ""} · ${Fmt.rupiah(it.total)}" + (if (it.total == min) " (termurah)" else " (+${Fmt.rupiah(it.total - min)})") + "\n") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Bagikan ringkasan", { Exporter.shareText(ctx, summary) }, Modifier.weight(1f), BtnKind.Pri, "share", small = true)
            Btn("Ekspor Excel", { vm.openSheet(Sheet.Export(list.map { it.id }, "Perbandingan harga")) }, Modifier.weight(1f), icon = "download", small = true)
        }
        T("Harga dibaca dari katalog saat disimpan atau saat dicek ulang. Cek harga terbaru di detail masing-masing produk.", 12, color = w.mu, lineHeight = 17)
    }
}

// ======================================================================= EKSPOR
@Composable
fun ExportSheet(vm: MainViewModel, ids: List<Long>, title: String) {
    val w = Wv
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val all by vm.items.collectAsStateWithLifecycle()
    val list = all.filter { it.id in ids }
    var fmtSel by remember { mutableStateOf(if (list.any { it.kind == "file" }) "zip" else "xlsx") }
    var clean by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val files = list.count { it.kind == "file" }; val links = list.count { it.kind == "link" }
    SheetFrame("Ekspor: $title", { vm.sheet = null }) {
        Box2 { KV("Isi", "$files file · $links link"); KV("Ukuran file", Fmt.size(list.filter { it.kind == "file" }.sumOf { it.size })) }
        Field("Format") {
            Seg(listOf("zip" to "ZIP arsip", "xlsx" to "Excel", "csv" to "CSV"), fmtSel, { fmtSel = it })
            T(when (fmtSel) { "zip" -> "Semua file dikelompokkan per folder, ditambah daftar.csv dan daftar link."; "xlsx" -> "Daftar arsip dan harga INAPROC dalam satu lembar Excel (angka bisa dijumlah)."; else -> "Daftar arsip format CSV (UTF-8), bisa dibuka di Excel." }, 12.5, color = w.mu, lineHeight = 18)
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (clean) w.prbg else w.card).border(1.dp, if (clean) w.pr else w.bd, RoundedCornerShape(14.dp)).clickable { clean = !clean }.padding(13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Ic("shield", w.pr, 22.dp)
            Column(Modifier.weight(1f)) { T("Kirim bersih", 14, Bold); T("Tanpa nama pengirim. Foto dan dokumen Office juga dibersihkan dari data tersembunyi (penulis, lokasi). PDF dikirim apa adanya.", 12.5, color = w.mu, lineHeight = 17) }
            Switch(clean)
        }
        Btn(if (busy) "Menyiapkan…" else "Buat dan bagikan", {
            busy = true
            scope.launch {
                val f = withContext(Dispatchers.IO) { when (fmtSel) { "zip" -> Exporter.zip(ctx, list, title, clean); "xlsx" -> Exporter.xlsx(ctx, list, title, clean); else -> Exporter.csv(ctx, list, title, clean) } }
                busy = false
                Exporter.shareFiles(ctx, listOf(f), when (fmtSel) { "zip" -> "application/zip"; "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"; else -> "text/csv" })
            }
        }, Modifier.fillMaxWidth(), BtnKind.Pri, "download", enabled = !busy && list.isNotEmpty())
    }
}

// ======================================================================= PRATINJAU
@Composable
fun PreviewScreen(vm: MainViewModel, id: Long) {
    val w = Wv
    val ctx = LocalContext.current
    val all by vm.items.collectAsStateWithLifecycle()
    val it = all.firstOrNull { x -> x.id == id }
    if (it == null) { vm.preview = null; return }
    val file = remember(it.filePath) { Repo.fileOf(it) }
    val body by produceState<String?>(null, id, it.enriched) { value = withContext(Dispatchers.IO) { Repo.dao.bodyFor(id) } }
    val visual = it.sub == "pdf" || it.sub == "img"
    var mode by remember { mutableStateOf(if (visual) "view" else "text") }

    Dialog({ vm.preview = null }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(w.bg).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn("back", { vm.preview = null }, w.tx)
                T(it.title, 16, Bold, modifier = Modifier.weight(1f), maxLines = 1)
                IconBtn("open", { openItem(ctx, it) { m -> vm.toast(m) } }, w.tx)
            }
            if (visual) Box(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) { Seg(listOf("view" to "Tampilan", "text" to "Teks terbaca"), mode, { m -> mode = m }) }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (mode == "view" && file != null) { if (it.sub == "img") ImageView(file) else PdfView(file) }
                else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val b = body
                    if (b.isNullOrBlank()) T(if (it.enriched) "Tidak ada teks yang terbaca dari berkas ini." else "Teks sedang dibaca di latar belakang. Coba lagi sebentar lagi.", 14, color = w.mu)
                    else {
                        Btn("Salin semua teks", { copyText(ctx, it.title, b); vm.toast("Teks disalin") }, small = true, icon = "copy")
                        SelectionContainer { T(b, 14, lineHeight = 21) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageView(f: java.io.File) {
    val bmp by produceState<Bitmap?>(null, f) {
        value = withContext(Dispatchers.IO) {
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.absolutePath, b)
            var s = 1; while (b.outWidth / s > 2400 || b.outHeight / s > 2400) s *= 2
            BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
        }
    }
    // cubit dua jari untuk zoom (1x-6x), geser satu jari saat diperbesar (dibatasi tepi gambar), ketuk dua kali untuk zoom cepat
    var scale by remember { mutableStateOf(1f) }
    var off by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var box by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    fun clamp(o: androidx.compose.ui.geometry.Offset, sc: Float): androidx.compose.ui.geometry.Offset {
        val mx = box.width * (sc - 1f) / 2f; val my = box.height * (sc - 1f) / 2f
        return androidx.compose.ui.geometry.Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }
    Box(Modifier.fillMaxSize().onSizeChanged { box = it }
        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (scale > 1.05f) { scale = 1f; off = androidx.compose.ui.geometry.Offset.Zero } else scale = 2.5f }) }
        .pointerInput(Unit) { detectTransformGestures { _, pan, zoom, _ -> scale = (scale * zoom).coerceIn(1f, 6f); off = if (scale > 1f) clamp(off + pan, scale) else androidx.compose.ui.geometry.Offset.Zero } }, Alignment.Center) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = off.x; translationY = off.y }, contentScale = ContentScale.Fit) }
            ?: T("Memuat…", 14, color = Wv.mu)
    }
}

@Composable
private fun PdfView(f: java.io.File) {
    val density = LocalDensity.current
    val screenPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val mutex = remember { Mutex() }
    val holder = remember(f) {
        runCatching { val pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY); pfd to PdfRenderer(pfd) }.getOrNull()
    }
    DisposableEffect(f) { onDispose { runCatching { holder?.second?.close(); holder?.first?.close() } } }
    if (holder == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { T("PDF tidak bisa dibuka di pratinjau. Gunakan tombol Buka.", 14, color = Wv.mu) }; return }
    val r = holder.second
    // zoom: cubit dua jari / ketuk dua kali. Halaman melebar sesuai zoom; geser kiri-kanan untuk membaca bagian yang terpotong, gulir naik-turun antar halaman.
    var scale by remember { mutableStateOf(1f) }
    val hScroll = androidx.compose.foundation.rememberScrollState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val tier = if (scale <= 1.25f) 1 else if (scale <= 2.5f) 2 else 3        // resolusi render naik bertahap supaya tetap tajam
    val renderPx = (screenPx * tier).coerceAtMost(2400)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()
        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { scale = if (scale > 1.05f) 1f else 2.5f }) }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                do {
                    val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    if (ev.changes.size >= 2) {                      // hanya dua jari yang diambil alih; satu jari tetap menggulir
                        val z = ev.calculateZoom()
                        if (z != 1f) {
                            val old = scale; scale = (scale * z).coerceIn(1f, 4f)
                            val cx = ev.calculateCentroid().x; val ratio = scale / old
                            scope.launch { hScroll.scrollTo(((hScroll.value + cx) * ratio - cx).toInt().coerceAtLeast(0)) }
                        }
                        ev.changes.forEach { c -> if (c.positionChanged()) c.consume() }
                    }
                } while (ev.changes.any { c -> c.pressed })
            }
        }) {
        val boxW = maxWidth
        Box(Modifier.fillMaxSize().horizontalScroll(hScroll)) {
            LazyColumn(Modifier.width(boxW * scale).fillMaxHeight(), contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(r.pageCount) { i ->
                    val bmp by produceState<Bitmap?>(null, i, renderPx) {
                        value = mutex.withLock { withContext(Dispatchers.IO) {
                            runCatching { r.openPage(i).use { p ->
                                val h = (renderPx.toFloat() / p.width * p.height).toInt()
                                Bitmap.createBitmap(renderPx, h, Bitmap.Config.ARGB_8888).also { b -> b.eraseColor(AColor.WHITE); p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
                            } }.getOrNull()
                        } }
                    }
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color.White).heightIn(min = 200.dp), Alignment.Center) {
                        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) } ?: T("Halaman ${i + 1}…", 13, color = Color.Gray)
                    }
                }
            }
        }
    }
}

@Composable
fun DialogHost(vm: MainViewModel) {
    val d = vm.dialog ?: return
    val w = Wv
    val close = { vm.dialog = null }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.padding(horizontal = 24.dp).widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(w.s1).border(1.dp, w.bd2, RoundedCornerShape(22.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (d) {
                is Dlg.Confirm -> {
                    T(d.title, 17, Bold); T(d.msg, 14, color = w.mu, lineHeight = 21)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Batal", close, Modifier.weight(1f)); Btn(d.ok, { close(); d.onOk() }, Modifier.weight(1f), if (d.danger) BtnKind.Danger else BtnKind.Pri) }
                }
                is Dlg.Ask -> {
                    var v by remember { mutableStateOf(d.initial) }
                    T(d.title, 17, Bold)
                    TextBox(v, { v = it }, d.hint)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Batal", close, Modifier.weight(1f)); Btn("Simpan", { if (v.isNotBlank()) { close(); d.onOk(v.trim()) } }, Modifier.weight(1f), BtnKind.Pri, enabled = v.isNotBlank()) }
                }
                is Dlg.Folders -> {
                    val folders by vm.folders.collectAsStateWithLifecycle()
                    T(d.title, 17, Bold)
                    Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        folders.forEach { f ->
                            val c = w.folders[f.colorIdx % w.folders.size]
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(if (d.current == f.name) 2.dp else 1.dp, if (d.current == f.name) w.pr else w.bd, RoundedCornerShape(14.dp)).clickable { close(); d.onPick(f.name) }.padding(13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Ic("folder", c, 21.dp); T(f.name, 14.5, Bold)
                            }
                        }
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, w.pr.copy(alpha = .5f), RoundedCornerShape(14.dp)).clickable {
                            close(); vm.dialog = Dlg.Ask("Nama folder baru", "", "Contoh: Proyek RS Kota") { n -> vm.addFolder(n); d.onPick(n.trim()) }
                        }.padding(13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Ic("plus", w.pr, 21.dp); T("Folder baru…", 14.5, Bold, w.pr) }
                    }
                }
                is Dlg.FolderMenu -> {
                    val items by vm.items.collectAsStateWithLifecycle()
                    T(d.name, 17, Bold)
                    Btn("Ekspor folder ini (ZIP, Excel, CSV)", { close(); vm.sheet = Sheet.Export(items.filter { it.folder == d.name }.map { it.id }, d.name) }, Modifier.fillMaxWidth(), icon = "download")
                    if (d.name != "Umum") Btn("Ubah nama folder", { close(); vm.dialog = Dlg.Ask("Ubah nama folder", d.name, "Nama baru") { nn -> vm.renameFolder(d.name, nn) } }, Modifier.fillMaxWidth(), icon = "edit")
                    val n = items.count { it.folder == d.name }
                    Btn("Lihat isi folder", { close(); vm.folderFilter = d.name; vm.searchOpen = false; vm.query = ""; vm.sheet = null }, Modifier.fillMaxWidth(), BtnKind.Pri, "folder")
                    if (d.name != "Umum") Btn("Hapus folder", { close(); vm.askDeleteFolder(d.name, n) }, Modifier.fillMaxWidth(), BtnKind.Danger, "trash")
                    if (d.name == "Umum") T("Folder Umum adalah tempat bawaan, jadi tidak bisa diubah namanya atau dihapus.", 12.5, color = w.mu)
                    Btn("Tutup", close, Modifier.fillMaxWidth(), BtnKind.Ghost)
                }
                is Dlg.Unsafe -> {
                    T(d.title, 17, Bold); T(d.msg, 14, color = w.mu, lineHeight = 21)
                    Btn(d.dupLabel, { close(); d.onDup() }, Modifier.fillMaxWidth(), if (d.dupLabel.startsWith("Hapus")) BtnKind.Danger else BtnKind.Pri, if (d.dupLabel.startsWith("Hapus")) "trash" else "shield")
                    Btn(d.goLabel, { close(); d.onGo() }, Modifier.fillMaxWidth())
                    Btn("Batal", close, Modifier.fillMaxWidth(), BtnKind.Ghost)
                }
                is Dlg.Share -> ShareChoices(vm, d.ids, close)
            }
        }
    }
}

@Composable
private fun ShareChoices(vm: MainViewModel, ids: List<Long>, close: () -> Unit) {
    val w = Wv
    val ctx = LocalContext.current
    val all by vm.items.collectAsStateWithLifecycle()
    val sel = all.filter { it.id in ids }
    val single = sel.singleOrNull()
    fun go(clean: Boolean) {
        close()
        vm.viewModelScope.launch(Dispatchers.IO) {
            val links = sel.filter { it.kind == "link" }; val files = sel.filter { it.kind == "file" }
            val text = links.joinToString("\n\n") { l -> if (l.sub == "inaproc" && l.dpp > 0) priceSummary(l) else l.title + "\n" + (l.url ?: "") }
            val prepared = if (files.isEmpty()) emptyList() else Exporter.prepareShare(ctx, files, clean)
            withContext(Dispatchers.Main) {
                if (prepared.isEmpty()) { if (text.isNotBlank()) Exporter.shareText(ctx, text) else vm.toast("Tidak ada yang bisa dikirim") }
                else Exporter.shareFiles(ctx, prepared, if (prepared.size == 1) (files.first().mime ?: "*/*") else "*/*", text = text.ifBlank { null })
            }
        }
    }
    T(if (sel.size > 1) "Kirim ${sel.size} item ke…" else "Kirim ke…", 17, Bold)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(w.prbg).border(1.dp, w.pr, RoundedCornerShape(16.dp)).clickable { go(true) }.padding(13.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Ic("shield", w.pr, 22.dp)
        Column { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { T("Kirim bersih", 14.5, Bold); Badge("Disarankan", w.ok) }
            T("Tanpa nama pengirim. Foto dan dokumen Office dibersihkan dari data tersembunyi. Arsip aslinya tidak berubah.", 12.5, color = w.mu, lineHeight = 17) }
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(16.dp)).clickable { go(false) }.padding(13.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Ic("share", w.pr, 22.dp); Column { T("Kirim apa adanya", 14.5, Bold); T("Berkas dan data aslinya.", 12.5, color = w.mu) }
    }
    if (single != null && single.sub == "inaproc" && single.dpp > 0) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(16.dp)).clickable { close(); copyText(ctx, "Ringkasan harga", priceSummary(single)); vm.toast("Ringkasan harga disalin, siap ditempel ke chat") }.padding(13.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Ic("copy", w.pr, 22.dp); Column { T("Salin ringkasan harga", 14.5, Bold); T("Merek, penyedia, harga + PPN dalam satu teks.", 12.5, color = w.mu) }
    }
    Btn("Batal", close, Modifier.fillMaxWidth(), BtnKind.Ghost)
}
