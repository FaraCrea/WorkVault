package com.faracreative.workvault.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.faracreative.workvault.data.Item
import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.data.Sender
import com.faracreative.workvault.pc.PcInfo
import com.faracreative.workvault.util.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext

data class TInfo(val label: String, val color: Color, val icon: String)

@Composable
fun tinfo(it: Item): TInfo {
    val w = Wv
    return when (it.sub) {
        "inaproc" -> TInfo("INAPROC", w.tInaproc, "link")
        "maps" -> TInfo("Google Maps", w.tMaps, "pin")
        "web" -> TInfo("Link Web", w.tWeb, "link")
        "shopee" -> TInfo("Shopee", w.tOcr, "link")
        "tokopedia" -> TInfo("Tokopedia", w.tMaps, "link")
        "pdf" -> TInfo("PDF", w.tPdf, "file")
        "xlsx" -> TInfo("Excel", w.tXlsx, "file")
        "doc" -> TInfo("Dokumen", w.tPdf, "file")
        "img" -> TInfo("Foto", w.tOcr, "image")
        "zip" -> TInfo("ZIP", w.tXlsx, "file")
        else -> TInfo("Berkas", w.mu, "file")
    }
}

@Composable
fun statusColor(s: String): Color = when (s) { "proses" -> Wv.cProses; "selesai" -> Wv.cSelesai; else -> Wv.cBaru }
fun statusLabel(s: String) = when (s) { "proses" -> "Diproses"; "selesai" -> "Selesai"; else -> "Baru" }

fun highlight(text: String, q: String, hl: Color): AnnotatedString {
    val t = q.trim()
    if (t.isBlank()) return AnnotatedString(text)
    return buildAnnotatedString {
        var i = 0
        val low = text.lowercase(); val ql = t.lowercase()
        while (i < text.length) {
            val k = low.indexOf(ql, i)
            if (k < 0) { append(text.substring(i)); break }
            append(text.substring(i, k))
            withStyle(SpanStyle(background = hl, color = Color(0xFF0A0D16), fontWeight = FontWeight.Bold)) { append(text.substring(k, k + ql.length)) }
            i = k + ql.length
        }
    }
}

fun whyField(it: Item, senders: List<Sender>, showSender: Boolean, q: String): String? {
    val ql = q.trim().lowercase()
    if (ql.isBlank()) return null
    fun has(s: String?) = s != null && s.lowercase().contains(ql)
    return when {
        has(it.title) -> "judul"
        has(it.brand) -> "merek"
        has(it.vendor) -> "penyedia"
        has(it.address) -> "alamat"
        has(it.url) -> "alamat link"
        showSender && !it.clean && senders.any { s -> has(s.name) || has(s.chat) } -> "pengirim"
        has(it.folder) -> "folder"
        else -> null
    }
}

/** Kelompok jenis file dari ekstensi nama berkas; null untuk link. */
fun extGroup(it: Item): String? {
    if (it.kind != "file") return null
    return when (it.title.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "pdf"; "xls", "xlsx", "csv" -> "excel"; "doc", "docx" -> "word"; "ppt", "pptx" -> "ppt"
        "jpg", "jpeg", "png", "webp", "heic", "gif" -> "gambar"; "zip" -> "zip"; "txt" -> "teks"
        else -> if (it.sub == "img") "gambar" else "lain"
    }
}
val STATE_LABELS = listOf("wa" to "Belum diamankan", "safe" to "Sudah aman", "lost" to "File hilang dari HP")
val EXT_LABELS = listOf("pdf" to "PDF", "excel" to "Excel / CSV", "word" to "Word", "ppt" to "PowerPoint", "gambar" to "Gambar / Foto", "zip" to "ZIP", "teks" to "Teks (.txt)", "lain" to "Lainnya")

fun matchesFilter(it: Item, type: String, folder: String): Boolean {
    if (folder != "all" && it.folder != folder) return false
    return when (type) {
        "link" -> it.kind == "link"
        "file" -> it.kind == "file"
        "clean" -> it.clean
        "pin" -> it.pinned
        "todo" -> it.status != "selesai" && (it.status == "proses" || it.remindAt != null)
        "price" -> it.priceChanged
        else -> true
    }
}

sealed interface Row2 {
    data class Header(val text: String) : Row2
    data class Card(val item: Item) : Row2
}

fun buildRows(list: List<Item>, searching: Boolean): List<Row2> {
    if (searching) return list.map { Row2.Card(it) }
    val out = ArrayList<Row2>()
    val pinned = list.filter { it.pinned }
    if (pinned.isNotEmpty()) { out += Row2.Header("Disematkan"); pinned.forEach { out += Row2.Card(it) } }
    list.filter { !it.pinned }.forEach { out += Row2.Card(it) }
    return out
}

// ============================================================ layar utama
@Composable
fun HomeScreen(vm: MainViewModel, pc: PcInfo, actions: HomeActions) {
    val swipe by vm.settings.swipeMode.collectAsStateWithLifecycle()
    androidx.compose.runtime.key(swipe) { HomeScreenInner(vm, pc, actions, swipe) }
}

private val TYPE_PAGES = listOf("file", "link", "all")

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeScreenInner(vm: MainViewModel, pc: PcInfo, actions: HomeActions, swipe: String) {
    val w = Wv
    val all by vm.items.collectAsStateWithLifecycle()
    val senders by vm.senders.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val showSender by vm.settings.showSender.collectAsStateWithLifecycle()
    val q = vm.query
    val ids = vm.searchIds
    val selecting = vm.selection.isNotEmpty()
    val upd by com.faracreative.workvault.update.Updater.state.collectAsStateWithLifecycle()
    val states by vm.states.collectAsStateWithLifecycle()
    val waCount = remember(states) { states.values.count { it == "wa" } }
    val lostCount = remember(states) { states.values.count { it == "lost" } }

    // semua filter kecuali jenis & folder
    val base = remember(all, senders, vm.dateFilter, vm.dateFrom, vm.dateTo, vm.senderFilter, vm.tagFilter, vm.extFilter, vm.stateFilter, states, ids, q) {
        val range = vm.dateRange(); val sf = vm.senderFilter
        all.filter {
            (q.isBlank() || ids == null || it.id in ids) && (range == null || it.createdAt in range) &&
                (sf == "all" || senders[it.id].orEmpty().any { s -> s.name == sf }) &&
                (vm.tagFilter == "all" || it.tagList.any { t -> t.equals(vm.tagFilter, true) }) &&
                (vm.extFilter == "all" || extGroup(it) == vm.extFilter) &&
                (vm.stateFilter == "all" || states[it.id] == vm.stateFilter)
        }
    }
    // folder yang tampil mengikuti jenis (Link/File): folder tanpa item jenis itu disembunyikan supaya pencarian lebih mudah
    val folderCounts = remember(base, vm.typeFilter) { base.filter { matchesFilter(it, vm.typeFilter, "all") }.groupingBy { it.folder }.eachCount() }
    // folder yang sedang dibuka tetap ikut walau kosong; kalau tidak, saringan di-reset ke "Semua" dan "Lihat isi folder" menampilkan semua arsip
    val visFolders = remember(folders, folderCounts, vm.folderFilter) { folders.filter { (folderCounts[it.name] ?: 0) > 0 || it.name == vm.folderFilter } }
    // Halaman pager menurut mode geser: "folder" = Semua folder + tiap folder; "type" = Semua / Link / File; "off" = satu halaman.
    val names = remember(visFolders) { listOf("all") + visFolders.map { it.name } }
    val pages: List<String> = when (swipe) { "type" -> TYPE_PAGES; "off" -> listOf("all"); else -> names }
    val pager = rememberPagerState(initialPage = (if (swipe == "type") TYPE_PAGES.indexOf(vm.typeFilter) else if (swipe == "folder") names.indexOf(vm.folderFilter) else 0).coerceAtLeast(0), pageCount = { pages.size })
    if (swipe == "folder") {
        LaunchedEffect(pager, names) { snapshotFlow { pager.settledPage }.collect { p -> names.getOrNull(p)?.let { n -> if (vm.folderFilter != n) vm.folderFilter = n } } }
        LaunchedEffect(vm.folderFilter, names) {
            val t = names.indexOf(vm.folderFilter)
            if (t < 0) vm.folderFilter = "all" else if (t != pager.currentPage) pager.animateScrollToPage(t)
        }
    } else {
        LaunchedEffect(vm.folderFilter, names) { if (names.indexOf(vm.folderFilter) < 0) vm.folderFilter = "all" }
    }
    if (swipe == "type") {
        LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.drop(1).collect { p -> vm.typeFilter = TYPE_PAGES[p] } }
        LaunchedEffect(vm.typeFilter) {
            val t = TYPE_PAGES.indexOf(vm.typeFilter)
            if (t >= 0 && t != pager.currentPage) pager.animateScrollToPage(t)
        }
    }
    LaunchedEffect(q.isNotBlank()) { if (q.isNotBlank()) vm.folderFilter = "all" }
    val liveFolder = if (swipe == "folder") names.getOrElse(pager.currentPage) { "all" } else vm.folderFilter
    val liveType = if (swipe == "type") TYPE_PAGES.getOrElse(pager.currentPage) { "all" } else vm.typeFilter

    val counts = remember(base, liveFolder) {
        val b = base.filter { liveFolder == "all" || it.folder == liveFolder }
        Triple(b.size, b.count { it.kind == "link" }, b.count { it.kind == "file" })
    }
    val currentVisible = remember(base, liveFolder, liveType) { base.filter { matchesFilter(it, liveType, liveFolder) } }

    Column(Modifier.fillMaxSize().background(w.bg)) {
        Column(Modifier.statusBarsPadding().background(w.bg).androidx_typeSwipe(vm, selecting || swipe != "type")) {
            if (selecting) SelectionBar(vm, currentVisible, actions) else TopBar(vm, actions, showSender)
            if (!selecting && !vm.searchOpen) SearchEntry(vm)
            QuickChips(vm, counts, liveType)
            ActiveFilters(vm)
            SavedSearches(vm)
            if (swipe != "off") PagerDots(pages.size, pager.currentPage, if (swipe == "folder") ({ vm.sheet = Sheet.Folders }) else null)
            Box(Modifier.fillMaxWidth().height(1.dp).background(w.bd))
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), userScrollEnabled = swipe != "off" && !selecting && q.isBlank(), key = { pages.getOrElse(it) { "x$it" } }) { page ->
            val pageName = pages.getOrElse(page) { "all" }
            val fName = if (swipe == "folder") pageName else vm.folderFilter
            val tName = if (swipe == "type") pageName else vm.typeFilter
            val visible = remember(base, tName, fName) { base.filter { matchesFilter(it, tName, fName) } }
            val rows = remember(visible, q) { buildRows(visible, q.isNotBlank()) }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                if (!selecting && q.isBlank()) {
                    vm.clipUrl?.let { cu -> item(key = "clip") { ClipStrip(cu, { vm.saveClip() }, { vm.dismissClip() }) } }
                    val notices = ArrayList<Notice>()
                    // File yang belum diamankan masuk ke kartu yang sama, bukan kartu besar terpisah, supaya Beranda tidak bertumpuk.
                    if (page == 0 && waCount > 0 && vm.stateFilter == "all") notices += Notice("shield", "$waCount file belum diamankan. Kalau chat WhatsApp dihapus, file ikut hilang.", "Amankan", true) {
                        val waIds = states.filterValues { v -> v == "wa" }.keys.toList()
                        vm.dialog = Dlg.Unsafe("Amankan $waCount file?", "WorkVault menyimpan salinannya sendiri, jadi file tetap ada walau chat atau media WhatsApp dihapus. Salinan memakai ruang penyimpanan HP. File di WhatsApp tidak diubah.",
                            "Amankan semua", "Lihat daftarnya dulu", { vm.secureAll(waIds) }, { vm.clearFilters(); vm.stateFilter = "wa" })
                    }
                    if (vm.health.issues > 0) notices += Notice("warn", "Ada ${vm.health.issues} izin yang mati, jadi link dari WhatsApp bisa terlewat.", "Perbaiki", true) { vm.sheet = Sheet.Control("health") }
                    if (all.none { it.kind == "link" } && vm.linkTip && all.isNotEmpty()) notices += Notice("chat", "Link lama di grup WhatsApp belum masuk. Bisa diambil dari ekspor chat.", "Impor", false) { vm.linkTip = false; vm.settings.linkTipDismissed = true; vm.addTab = "chat"; vm.sheet = Sheet.Add }
                    if (upd is com.faracreative.workvault.update.UpdateState.Available) notices += Notice("download", "WorkVault ${(upd as com.faracreative.workvault.update.UpdateState.Available).info.version} sudah tersedia.", "Perbarui", false) { vm.sheet = Sheet.Control("update") }
                    if (lostCount > 0 && vm.stateFilter == "all") notices += Notice("warn", "$lostCount file sudah hilang dari HP dan tidak bisa dibuka lagi.", "Rapikan", true) {
                        val lostIds = states.filterValues { v -> v == "lost" }.keys.toList()
                        vm.dialog = Dlg.Unsafe("Rapikan $lostCount item?", "File $lostCount item ini sudah tidak ada di HP (salinan dan file aslinya tidak ditemukan), jadi tidak bisa dibuka. Yang tersisa hanya catatannya. Menghapus dari daftar tidak bisa dikembalikan dan tidak menyentuh file WhatsApp.",
                            "Hapus semua dari daftar", "Lihat daftarnya dulu", { vm.purgeNow(lostIds) }, { vm.clearFilters(); vm.stateFilter = "lost" })
                    }
                    val chg = all.count { it.priceChanged }
                    if (chg > 0 && vm.typeFilter != "price") notices += Notice("bolt", "$chg harga INAPROC berubah sejak terakhir dicek.", "Lihat", false) { vm.typeFilter = "price" }
                    if (notices.isNotEmpty()) item(key = "notices") { AttentionCard(notices) }
                }
                if (q.isNotBlank() && ids != null) item(key = "count") { T("${visible.size} hasil untuk \u201c$q\u201d", 13, color = w.mu, modifier = Modifier.padding(start = 2.dp, top = 2.dp)) }
                if (rows.isEmpty()) item(key = "empty") { if (all.isEmpty() && q.isBlank()) WelcomeEmpty(vm) else EmptyState(q.isNotBlank(), vm) }
                items(rows, key = { r -> when (r) { is Row2.Header -> "h_" + r.text; is Row2.Card -> "c_" + r.item.id } }) { r ->
                    when (r) {
                        is Row2.Header -> T(r.text.uppercase(), 12, Bold, w.di, modifier = Modifier.padding(start = 2.dp, top = 2.dp))
                        is Row2.Card -> ItemCard(vm, r.item, senders[r.item.id].orEmpty(), showSender, q, actions, states[r.item.id])
                    }
                }
            }
        }
        if (selecting) ActionBar(vm, actions) else BottomNav(vm, pc, actions)
    }
}

class HomeActions(
    val share: (List<Long>) -> Unit,
    val compare: (List<Long>) -> Unit,
    val export: (List<Long>, String) -> Unit,
)

// ============================================================ top bar 1 baris
@Composable
fun TopBar(vm: MainViewModel, actions: HomeActions, showSender: Boolean) {
    val w = Wv
    val fr = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!vm.searchOpen) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(w.grad).clickable { vm.sheet = Sheet.Control(if (vm.health.issues > 0) "health" else "main") }, Alignment.Center) {
                T("W", 19, FontWeight.ExtraBold, w.onpr)
                if (vm.health.issues > 0) Box(Modifier.align(Alignment.TopEnd).size(11.dp).clip(CircleShape).background(w.wa).border(2.dp, w.bg, CircleShape))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                T("WorkVault", 18, FontWeight.ExtraBold, maxLines = 1, lineHeight = 22)
                T("Brankas kerja dari WhatsApp", 11.5, Semi, w.gold, maxLines = 1, lineHeight = 14)
            }
            val remindN = vm.items.collectAsStateWithLifecycle().value.count { it.remindAt != null }
            Box { IconBtn("bell", { vm.sheet = Sheet.Control("remind") }, w.tx)
                if (remindN > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 3.dp).clip(CircleShape).background(w.wa).padding(horizontal = 5.dp, vertical = 1.dp)) { T(remindN.toString(), 10, FontWeight.ExtraBold, w.onwa) } }
            IconBtn("gear", { vm.sheet = Sheet.Control("main") }, w.tx)
        } else {
            IconBtn("back", { vm.searchOpen = false; vm.query = "" }, w.tx)
            Row(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(13.dp)).background(w.inp).border(1.dp, w.bd2, RoundedCornerShape(13.dp)).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (vm.query.isEmpty()) T("Cari file, link, atau nama pengirim", 14, color = w.di, maxLines = 1)
                    BasicTextField(vm.query, { vm.query = it }, Modifier.fillMaxWidth().focusRequester(fr), singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = w.tx, fontSize = 15.sp),
                        cursorBrush = SolidColor(w.pr), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }))
                }
                if (vm.query.isNotEmpty()) IconBtn("x", { vm.query = "" }, w.mu, size = 40.dp, iconSize = 18.dp)
            }
            if (vm.query.isNotBlank()) Box(Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).clickable { vm.settings.saveSearch(vm.query); vm.toast("Pencarian disimpan. Muncul lagi saat kotak Cari dibuka") }.padding(horizontal = 10.dp), Alignment.Center) { T("Simpan", 13.5, Bold, w.pr) }
            androidx.compose.runtime.LaunchedEffect(Unit) { fr.requestFocus() }
        }
    }
}

@Composable
fun SelectionBar(vm: MainViewModel, visible: List<Item>, actions: HomeActions) {
    val w = Wv
    Row(Modifier.fillMaxWidth().height(56.dp).background(w.prbg).padding(start = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn("x", { vm.clearSelection() }, w.pr)
        T("${vm.selection.size} dipilih", 17, Bold, w.pr, modifier = Modifier.weight(1f))
        val allSel = visible.isNotEmpty() && vm.selection.size >= visible.size
        Box(Modifier.height(40.dp).clip(RoundedCornerShape(12.dp)).clickable { vm.selection = if (allSel) emptySet() else visible.map { it.id }.toSet() }.padding(horizontal = 12.dp), Alignment.Center) { T(if (allSel) "Batal semua" else "Pilih semua", 13, Bold, w.pr) }
    }
}

// ============================================================ indikator halaman (saringan pindah ke Simple.kt)
@Composable
fun PagerDots(n: Int, cur: Int, onClick: (() -> Unit)? = null) {
    val w = Wv
    if (n <= 1) return
    Row(Modifier.fillMaxWidth().height(if (onClick != null) 24.dp else 14.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(bottom = 3.dp), Arrangement.Center, Alignment.CenterVertically) {
        for (i in 0 until n) {
            val on = i == cur
            Box(Modifier.padding(horizontal = 3.dp).height(5.dp).width(if (on) 18.dp else 5.dp).clip(CircleShape).background(if (on) w.pr else w.bd2))
        }
    }
}

@Composable
fun Strip(kind: String, icon: String, text: String, go: String, onClick: () -> Unit) {
    val w = Wv
    val c = if (kind == "warn") w.wa else w.pr
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.copy(alpha = .13f)).border(1.dp, c.copy(alpha = .4f), RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Ic(icon, c, 20.dp); T(text, 13, Semi, c, modifier = Modifier.weight(1f), lineHeight = 18); T(go, 13, FontWeight.ExtraBold, c)
    }
}

@Composable
fun EmptyState(searching: Boolean, vm: MainViewModel) {
    val w = Wv
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(60.dp).clip(CircleShape).background(w.prbg), Alignment.Center) { Ic(if (searching) "search" else "folder", w.pr, 28.dp) }
        if (searching) {
            T("Tidak ada hasil untuk “${vm.query}”", 15, Bold, align = androidx.compose.ui.text.style.TextAlign.Center)
            T("Coba kata lain, atau ubah filter di atas.", 13, color = w.mu, align = androidx.compose.ui.text.style.TextAlign.Center)
        } else {
            T("Belum ada arsip di sini", 15, Bold)
            T("Bagikan link atau file dari WhatsApp ke WorkVault, atau ketuk tombol Simpan di bawah.", 13, color = w.mu, align = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 19)
        }
        if (vm.filtersActive || vm.query.isNotBlank()) Btn("Hapus pencarian & filter", { vm.clearFilters(); vm.query = ""; vm.searchOpen = false }, small = true)
    }
}

// ============================================================ kartu
/*
 * Kartu 1.15: judul dulu, lalu dua baris keterangan biasa (jenis, ukuran, tanggal; pengirim, folder),
 * lalu tombol berlabel Buka / Kirim (+ Amankan bila perlu) dan menu ⋯ untuk aksi lain.
 * Penanda keamanan hanya muncul bila ada yang perlu dilakukan, supaya kartu tidak ramai.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ItemCard(vm: MainViewModel, it: Item, senders: List<Sender>, showSender: Boolean, q: String, actions: HomeActions, saveSt: String?) {
    val w = Wv
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val showStatus by vm.settings.showStatus.collectAsStateWithLifecycle()
    val fresh = it.isNew   // "BARU" hilang saat item dibuka
    val t = tinfo(it)
    val sel = it.id in vm.selection
    val selecting = vm.selection.isNotEmpty()
    val pinColor = if (w.dark) Color(0xFFFFD54A) else Color(0xFFB07D00)
    val shape = RoundedCornerShape(18.dp)
    val body by produceState<String?>(null, it.id, it.enriched, q) { value = if (it.sub == "web" || q.isNotBlank()) withContext(Dispatchers.IO) { Repo.dao.bodyFor(it.id) } else null }
    val why = whyField(it, senders, showSender, q)
    val (meta1, meta2) = metaLines(it, t.label, senders, showSender)

    Column(
        Modifier.fillMaxWidth().clip(shape).background(w.card)
            .border(if (sel) 2.dp else 1.dp, if (sel) w.pr else if (fresh) w.pr.copy(alpha = .45f) else w.bd, shape)
            .combinedClickable(onClick = { if (selecting) vm.toggleSelect(it.id) else vm.openDetail(it.id) }, onLongClick = { vm.toggleSelect(it.id) })
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(t.color.copy(alpha = .15f)), Alignment.Center) {
                if (selecting) Ic(if (sel) "select" else "circle", if (sel) w.pr else w.di, 22.dp) else Ic(t.icon, t.color, 21.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(highlight(it.title, q, w.hl), color = w.tx, fontSize = 15.5.sp, fontWeight = Bold, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                T(meta1, 12.5, color = w.mu, maxLines = 1)
                if (meta2.isNotBlank()) Text(highlight(meta2, q, w.hl), color = w.mu, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (fresh) Box(Modifier.clip(RoundedCornerShape(6.dp)).background(w.pr).padding(horizontal = 7.dp, vertical = 2.dp)) { T("BARU", 10.5, FontWeight.ExtraBold, w.onpr) }
                if (it.pinned) Ic("star", pinColor, 20.dp, filled = true)
            }
        }

        if (saveSt == "wa" || saveSt == "lost" || (showStatus && it.status != "baru")) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (saveSt == "wa" || saveSt == "lost") SaveChip(it, saveSt)
            if (showStatus) {
                val sc = statusColor(it.status)
                Row(Modifier.height(26.dp).clip(CircleShape).background(sc.copy(alpha = .15f)).clickable { vm.cycleStatus(it) }.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(sc)); T(statusLabel(it.status), 11.5, Bold, sc)
                }
            }
        }

        if (it.priceChanged && it.prevTotal != null) {
            val up = it.total > it.prevTotal
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(w.wabg).border(1.dp, w.wa.copy(alpha = .4f), RoundedCornerShape(11.dp)).padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ic("bolt", w.wa, 17.dp); T("Harga ${if (up) "naik" else "turun"} ${Fmt.rupiah(Math.abs(it.total - it.prevTotal))}", 13, FontWeight.ExtraBold, w.wa, modifier = Modifier.weight(1f)); T("sebelumnya ${Fmt.rupiah(it.prevTotal)}", 12, color = w.mu)
            }
        }

        when (it.sub) {
            "inaproc" -> {
                if (it.dpp > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (it.brand != null) Text(buildAnnotatedString { append("Merek: "); withStyle(SpanStyle(color = w.tx, fontWeight = Semi)) { append(highlight(it.brand, q, w.hl)) }; if (it.tkdn != null) { append(" · TKDN: "); withStyle(SpanStyle(color = w.tx, fontWeight = Semi)) { append(it.tkdn) } } }, color = w.mu, fontSize = 13.5.sp)
                        if (it.vendor != null) Text(buildAnnotatedString { append("Penyedia: "); append(highlight(it.vendor, q, w.hl)) }, color = w.mu, fontSize = 13.5.sp)
                    }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(w.inp).border(1.dp, w.bd, RoundedCornerShape(13.dp)).padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        PriceLine("Harga sebelum PPN", Fmt.rupiah(it.dpp)); PriceLine("PPN (${Math.round(it.rate * 100)}%)", Fmt.rupiah(Math.round(it.dpp * it.rate)))
                        Box(Modifier.fillMaxWidth().height(1.dp).background(w.bd2)); Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { T("TOTAL + PPN", 15, FontWeight.ExtraBold, w.ok); T(Fmt.rupiah(it.total), 15, FontWeight.ExtraBold, w.ok) }
                        if (it.priceSrc == "calc") T("≈ Estimasi, dihitung otomatis", 12, Bold, w.wa)
                    }
                } else T(if (it.enriched) "Harga tidak terbaca dari halaman ini. Buka detail untuk cek ulang." else "Membaca halaman katalog…", 13, color = w.mu)
            }
            "shopee", "tokopedia" -> {
                val line = listOfNotNull(it.vendor?.let { v -> "Penjual: $v" }, it.address).joinToString(" \u00B7 ")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (it.thumb != null) MapThumb(it, 84, 84)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (line.isNotBlank()) T(line, 13, color = w.mu, maxLines = 2)
                        if (it.brand != null) T(it.brand.substringBefore(":"), 12.5, color = w.di, maxLines = 1)
                        if (it.gross > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { T(Fmt.rupiah(it.gross), 16, FontWeight.ExtraBold, w.ok); if (it.priceSrc == "manual") T("dicatat manual", 12, color = w.di) }
                        else T("Harga belum dicatat \u2014 ketuk untuk mengisi", 12.5, color = w.di)
                    }
                }
            }
            "maps" -> {
                val sub = listOfNotNull(it.rating?.let { r -> "⭐ $r" }, it.hours).joinToString(" · ")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (it.thumb != null) MapThumb(it, 84, 112)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (it.address != null) T(it.address, 13, color = w.mu, maxLines = 4)
                        if (sub.isNotBlank()) T(sub, 13, color = w.mu)
                        if (it.address == null && sub.isBlank()) T(if (it.enriched) "Titik lokasi tersimpan" else "Membaca lokasi…", 13, color = w.mu)
                    }
                }
            }
            else -> {
                val b = body
                if (it.kind == "link" && it.thumb != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MapThumb(it, 72, 72)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        T(Urls2.host(it.url), 12.5, color = w.di, maxLines = 1)
                        if (!b.isNullOrBlank()) Text(highlight(snippet(b, q), q, w.hl), color = w.mu, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                } else if (!b.isNullOrBlank() && q.isNotBlank()) Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp)).background(w.soft)) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(w.pr))
                    Text(highlight(snippet(b, q), q, w.hl), Modifier.padding(horizontal = 10.dp, vertical = 7.dp), color = w.mu, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                } else if (it.kind == "file" && !it.enriched) T("Sedang membaca isi file…", 12.5, color = w.di)
            }
        }

        if (q.isNotBlank()) {
            val why2 = why ?: "isi halaman / dokumen"
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(w.inp).padding(horizontal = 10.dp, vertical = 7.dp)) {
                Text(buildAnnotatedString { withStyle(SpanStyle(color = w.pr, fontWeight = Bold, fontSize = 12.sp)) { append("Cocok di $why2") } }, fontSize = 12.5.sp)
            }
        }
        if (it.tagList.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            it.tagList.forEach { tg -> Box(Modifier.clip(RoundedCornerShape(8.dp)).background(w.prbg).clickable { vm.tagFilter = tg }.padding(horizontal = 8.dp, vertical = 3.dp)) { T("#$tg", 12, Bold, w.pr, maxLines = 1) } }
        }
        if (!it.note.isNullOrBlank()) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(w.wabg).padding(horizontal = 10.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Ic("pen", w.wa, 14.dp); Text(highlight(it.note, q, w.hl), color = w.tx, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (it.remindAt != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Ic("bell", w.wa, 15.dp); T("Pengingat: ${Fmt.remind(it.remindAt)}", 12.5, Bold, w.wa) }

        if (!selecting) Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CardAction("open", "Buka", primary = true) { openItem(ctx, it) { m -> vm.toast(m) } }
            CardAction("share", "Kirim") { actions.share(listOf(it.id)) }
            if (saveSt == "wa") CardAction("shield", "Amankan") { vm.secure(it.id) }
            Spacer(Modifier.weight(1f))
            CardMenu(vm, it)
        }
    }
}

@Composable
fun SmallAct(icon: String, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).semantics { contentDescription = desc }, Alignment.Center) { Ic(icon, Wv.mu, 18.dp) }
}

object Urls2 { fun host(u: String?) = u?.let { com.faracreative.workvault.util.Urls.host(it) } ?: "" }

fun snippet(raw: String, q: String): String {
    val body = raw.replace(Regex("""\s+"""), " ").trim()
    val t = q.trim().lowercase()
    if (t.isBlank()) return body.take(160)
    val k = body.lowercase().indexOf(t)
    if (k < 0) return body.take(160)
    val s = (k - 40).coerceAtLeast(0); val e = (k + 100).coerceAtMost(body.length)
    return (if (s > 0) "…" else "") + body.substring(s, e) + (if (e < body.length) "…" else "")
}

@Composable
fun PriceLine(k: String, v: String) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { T(k, 13, color = Wv.mu); T(v, 13, color = Wv.mu) } }

@Composable
fun CardBtn(label: String, icon: String, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val w = Wv
    val shape = RoundedCornerShape(12.dp)
    Row(modifier.height(44.dp).clip(shape).background(if (primary) w.prbg else w.s1).border(1.dp, if (primary) w.pr.copy(alpha = .45f) else w.bd2, shape).clickable(onClick = onClick),
        Arrangement.Center, Alignment.CenterVertically) { Ic(icon, if (primary) w.pr else w.tx, 16.dp); Spacer(Modifier.width(6.dp)); T(label, 13, Bold, if (primary) w.pr else w.tx, maxLines = 1) }
}

// ============================================================ nav bawah & bar aksi
@Composable
fun BottomNav(vm: MainViewModel, pc: PcInfo, actions: HomeActions) {
    val w = Wv
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(w.s1).border(1.dp, w.bd, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).navigationBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp), Arrangement.SpaceAround, Alignment.CenterVertically) {
        NavItem("home", "Beranda", vm.sheet == null && !vm.searchOpen, false) { vm.clearFilters(); vm.query = ""; vm.searchOpen = false; vm.sheet = null }
        NavItem("folder", "Folder", vm.sheet == Sheet.Folders, false) { vm.sheet = Sheet.Folders }
        SaveFab(vm.sheet == Sheet.Add) { vm.sheet = Sheet.Add }
        NavItem("book", "Panduan", vm.sheet == Sheet.Control("guide"), false) { vm.sheet = Sheet.Control("guide") }
        NavItem("pc", if (pc.on) "PC aktif" else "Ke PC", false, pc.on) { vm.sheet = Sheet.Pc }
    }
}

@Composable
fun NavItem(icon: String, label: String, on: Boolean, dot: Boolean, onClick: () -> Unit) {
    val w = Wv
    Column(Modifier.width(66.dp).height(54.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick), Arrangement.Center, Alignment.CenterHorizontally) {
        Box { Ic(icon, if (on) w.pr else w.mu, 22.dp); if (dot) Box(Modifier.align(Alignment.TopEnd).size(9.dp).clip(CircleShape).background(w.ok)) }
        T(label, 12, Bold, if (on) w.pr else w.mu, maxLines = 1)
    }
}

/** Bar aksi saat memilih beberapa arsip: 3 aksi utama berlabel jelas + "Lainnya" untuk sisanya. */
@Composable
fun ActionBar(vm: MainViewModel, actions: HomeActions) {
    val w = Wv
    val sel = vm.selectedItems()
    val canCompare = sel.count { it.sub == "inaproc" && it.dpp > 0 } >= 2
    val statusOn = vm.settings.showStatus.collectAsStateWithLifecycle().value
    val pcOn = com.faracreative.workvault.pc.PcState.state.collectAsStateWithLifecycle().value.on
    var more by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().background(w.s1).border(1.dp, w.bd).navigationBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp), Arrangement.SpaceAround) {
        ActItem("share", "Kirim", true, modifier = Modifier.weight(1f)) { actions.share(vm.selection.toList()) }
        ActItem("move", "Pindah", true, modifier = Modifier.weight(1f)) { vm.dialog = Dlg.Folders("Pindahkan ke folder", null) { f -> vm.move(vm.selection, f); vm.clearSelection() } }
        ActItem("trash", "Hapus", true, w.er, Modifier.weight(1f)) { vm.trashIds(vm.selection) }
        Box(Modifier.weight(1f), Alignment.Center) {
            ActItem("more", "Lainnya", true, modifier = Modifier.fillMaxWidth()) { more = true }
            DropdownMenu(more, { more = false }, modifier = Modifier.background(w.card)) {
                fun go(f: () -> Unit) { more = false; f() }
                val allPinned = sel.isNotEmpty() && sel.all { it.pinned }
                MenuRow("star", if (allPinned) "Lepas dari atas" else "Sematkan di atas") { go { vm.pin(vm.selection, !allPinned); vm.clearSelection() } }
                MenuRow("pen", "Tambah tag") { go { vm.dialog = Dlg.Ask("Tambah tag ke ${vm.selection.size} arsip", "", "Contoh: urgent") { n -> n.split(',', ' ').filter { x -> x.isNotBlank() }.forEach { t -> vm.addTagBulk(vm.selection.toList(), t) }; vm.clearSelection() } } }
                MenuRow("copy", "Salin ke folder lain") { go { vm.dialog = Dlg.Folders("Salin ke folder", null) { f -> vm.copyToFolder(vm.selection.toList(), f); vm.clearSelection() } } }
                MenuRow("download", "Ekspor (ZIP, Excel, CSV)") { go { actions.export(vm.selection.toList(), "Pilihan") } }
                if (canCompare) MenuRow("compare", "Bandingkan harga") { go { actions.compare(sel.filter { it.sub == "inaproc" && it.dpp > 0 }.map { it.id }) } }
                if (pcOn) MenuRow("pc", "Kirim ke PC") { go { val n = vm.selection.size; vm.toast(if (com.faracreative.workvault.pc.PcState.push(vm.selection.toList())) "$n arsip dikirim ke PC" else "Koneksi PC sedang mati"); vm.clearSelection() } }
                if (statusOn) listOf("baru" to "Tandai Baru", "proses" to "Tandai Diproses", "selesai" to "Tandai Selesai").forEach { (k, l) -> MenuRow("circle", l) { go { vm.setStatus(vm.selection, k); vm.clearSelection() } } }
            }
        }
    }
}

@Composable
fun ActItem(icon: String, label: String, enabled: Boolean, tint: Color = Wv.tx, modifier: Modifier = Modifier.width(50.dp), onClick: () -> Unit) {
    val a = if (enabled) 1f else .35f
    Column(modifier.height(52.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, onClick = onClick), Arrangement.Center, Alignment.CenterHorizontally) {
        Ic(icon, tint.copy(alpha = a), 21.dp); T(label, 11, Bold, tint.copy(alpha = a), maxLines = 1)
    }
}

/** Gambar peta kecil untuk item Google Maps (diambil dari OpenStreetMap saat item dibaca). */
@Composable
fun MapThumb(it: Item, h: Int, w: Int? = null) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val bmp by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, it.thumb) {
        value = withContext(Dispatchers.IO) {
            it.thumb?.let { n -> java.io.File(ctx.filesDir, "thumbs/$n").takeIf { f -> f.exists() }?.let { f -> android.graphics.BitmapFactory.decodeFile(f.path)?.asImageBitmap() } }
        }
    }
    bmp?.let { b -> androidx.compose.foundation.Image(b, null, (if (w != null) Modifier.size(w.dp, h.dp) else Modifier.fillMaxWidth().height(h.dp)).clip(RoundedCornerShape(12.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
}

/** Pencarian tersimpan: muncul saat kolom cari kosong. Tekan lama untuk menghapus. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SavedSearches(vm: MainViewModel) {
    if (!vm.searchOpen || vm.query.isNotBlank()) return
    val w = Wv
    val saved by vm.settings.savedSearches.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (saved.isEmpty()) T("Ketik pencarian lalu ketuk Simpan supaya bisa dipakai lagi dari sini.", 12.5, color = w.di)
        else { T("Tersimpan:", 12.5, Bold, w.di); saved.forEach { q -> Chip(q, false, icon = "search", onLong = { vm.settings.removeSearch(q); vm.toast("Pencarian dihapus") }) { vm.query = q } } }
    }
}

/** Penanda status simpan: Aman (salin) / Masih asli (file WA) / Asli hilang; link: Aman (tersimpan) / Baru dicatat. */
@Composable
fun SaveChip(it: Item, st: String) {
    val w = Wv
    val file = it.kind == "file"
    val (label, color, icon) = when (st) {
        "wa" -> Triple("Belum diamankan", w.wa, "chat")
        "lost" -> Triple("File hilang dari HP", w.er, "warn")
        "new" -> Triple("Baru dicatat", w.wa, "chat")
        else -> Triple(if (file) "Sudah aman" else "Tersimpan", w.ok, "shield")
    }
    val dashed = st == "wa" || st == "new"
    Row(Modifier.height(26.dp).clip(CircleShape).background(color.copy(alpha = .13f))
        .then(if (dashed) Modifier.drawBehind { drawRoundRect(color.copy(alpha = .65f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(1.2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(9f, 7f)))) } else Modifier.border(1.dp, color.copy(alpha = .35f), CircleShape))
        .padding(start = 8.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Ic(icon, color, 14.dp); T(label, 12, FontWeight.ExtraBold, color, maxLines = 1)
    }
}

/** Gestur kedua: geser kiri/kanan di area tab & filter = pindah Link / File / Semua (geser di daftar = pindah folder). */
fun Modifier.androidx_typeSwipe(vm: MainViewModel, disabled: Boolean): Modifier = this.then(
    if (disabled) Modifier else Modifier.androidx_pointer(vm)
)
private fun Modifier.androidx_pointer(vm: MainViewModel): Modifier = this.androidx_input { dxTotal ->
    val order = TYPE_PAGES
    val cur = order.indexOf(vm.typeFilter).let { if (it < 0) order.lastIndex else it }
    val next = if (dxTotal < 0) cur + 1 else cur - 1
    if (next in order.indices) vm.typeFilter = order[next]
}
private fun Modifier.androidx_input(onSwipe: (Float) -> Unit): Modifier = this.then(
    Modifier.pointerInput(Unit) {
        var dx = 0f
        detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (kotlin.math.abs(dx) > 90.dp.toPx()) onSwipe(dx) }, onHorizontalDrag = { _, d -> dx += d })
    }
)

/** Tawaran menyimpan link yang baru disalin. */
@Composable
fun ClipStrip(url: String, onSave: () -> Unit, onDismiss: () -> Unit) {
    val w = Wv
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.prbg).border(1.dp, w.pr.copy(alpha = .4f), RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Ic("copy", w.pr, 18.dp); T("Link di clipboard belum tersimpan", 13.5, Bold, w.pr) }
        T(url, 12.5, color = w.mu, maxLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Simpan", onSave, Modifier.weight(1f), BtnKind.Pri, "check", small = true)
            Btn("Abaikan", onDismiss, Modifier.weight(1f), small = true)
        }
    }
}
