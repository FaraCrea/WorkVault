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
val STATE_LABELS = listOf("wa" to "Masih asli (file WA)", "safe" to "Aman (salin)", "lost" to "Berkas hilang")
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
    val visFolders = remember(folders, folderCounts) { folders.filter { (folderCounts[it.name] ?: 0) > 0 } }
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
        Column(Modifier.statusBarsPadding().background(w.bg).androidx_typeSwipe(vm, selecting)) {
            if (selecting) SelectionBar(vm, currentVisible, actions) else TopBar(vm, actions, showSender)
            TypeTabs(vm, counts, liveType)
            FilterRow(vm, all, senders, visFolders.map { it.name to w.folders[it.colorIdx % w.folders.size] }, liveFolder)
            ActiveChips(vm)
            SavedSearches(vm)
            if (swipe != "off") PagerDots(pages.size, pager.currentPage, if (swipe == "folder") ({ vm.folderMenuOpen = true }) else null)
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
                    if (page == 0 && all.isNotEmpty() && vm.dateFilter == "all" && vm.senderFilter == "all" && vm.tagFilter == "all" && vm.extFilter == "all" && vm.stateFilter == "all") item(key = "hero") { VaultHero(vm, all, states) }
                    if (vm.health.issues > 0) item(key = "health") { Strip("warn", "warn", "Penangkapan otomatis bisa terlewat: ${vm.health.issues} pengaturan perlu diperbaiki.", "Perbaiki") { vm.sheet = Sheet.Control("health") } }
                    if (all.none { it.kind == "link" } && vm.linkTip && all.isNotEmpty()) item(key = "linktip") {
                        Strip("price", "chat", "Link lama di WhatsApp belum masuk. Ekspor chat per grup lalu impor di sini.", "Impor") { vm.linkTip = false; vm.settings.linkTipDismissed = true; vm.addTab = "folder"; vm.sheet = Sheet.Add }
                    }
                    vm.clipUrl?.let { cu -> item(key = "clip") { ClipStrip(cu, { vm.saveClip() }, { vm.dismissClip() }) } }
                    if (upd is com.faracreative.workvault.update.UpdateState.Available) item(key = "update") { Strip("price", "download", "WorkVault ${(upd as com.faracreative.workvault.update.UpdateState.Available).info.version} tersedia", "Perbarui") { vm.sheet = Sheet.Control("update") } }
                    if (lostCount > 0 && vm.stateFilter == "all") item(key = "loststrip") { Strip("warn", "warn", "$lostCount item berkasnya sudah tidak ada di HP (tidak bisa dibuka).", "Rapikan") {
                        val lostIds = states.filterValues { v -> v == "lost" }.keys.toList()
                        vm.dialog = Dlg.Unsafe("Rapikan $lostCount item?", "Berkas $lostCount item ini sudah tidak ada di HP (salinan dan file aslinya tidak ditemukan), jadi tidak bisa dibuka. Yang tersisa hanya catatannya. Menghapus dari daftar tidak bisa dikembalikan dan tidak menyentuh file WhatsApp.",
                            "Hapus semua dari daftar", "Lihat daftarnya dulu", { vm.purgeNow(lostIds) }, { vm.clearFilters(); vm.stateFilter = "lost" })
                    } }
                    val chg = all.count { it.priceChanged }
                    if (chg > 0 && vm.typeFilter != "price") item(key = "price") { Strip("price", "bolt", "$chg harga INAPROC berubah", "Lihat") { vm.typeFilter = "price" } }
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
            IconBtn(if (showSender) "eye" else "eyeoff", { vm.settings.setShowSender(!showSender); vm.toast(if (showSender) "Pengirim disembunyikan" else "Pengirim ditampilkan") }, if (showSender) w.tx else w.wa, if (showSender) null else w.wabg)
            IconBtn("gear", { vm.sheet = Sheet.Control("main") }, w.tx)
        } else {
            IconBtn("back", { vm.searchOpen = false; vm.query = "" }, w.tx)
            Row(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(13.dp)).background(w.inp).border(1.dp, w.bd2, RoundedCornerShape(13.dp)).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (vm.query.isEmpty()) T("Cari nama file, isi PDF, pengirim…", 14, color = w.di, maxLines = 1)
                    BasicTextField(vm.query, { vm.query = it }, Modifier.fillMaxWidth().focusRequester(fr), singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = w.tx, fontSize = 15.sp),
                        cursorBrush = SolidColor(w.pr), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }))
                }
                if (vm.query.isNotEmpty()) IconBtn("x", { vm.query = "" }, w.mu, size = 40.dp, iconSize = 18.dp)
            }
            if (vm.query.isNotBlank()) IconBtn("star", { vm.settings.saveSearch(vm.query); vm.toast("Pencarian disimpan") }, w.wa)
            androidx.compose.runtime.LaunchedEffect(Unit) { fr.requestFocus() }
        }
    }
}

@Composable
fun SelectionBar(vm: MainViewModel, visible: List<Item>, actions: HomeActions) {
    val w = Wv
    val sel = vm.selectedItems()
    val allPinned = sel.isNotEmpty() && sel.all { it.pinned }
    Row(Modifier.fillMaxWidth().height(56.dp).background(w.prbg).padding(start = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn("x", { vm.clearSelection() }, w.pr)
        T("${vm.selection.size} dipilih", 17, Bold, w.pr, modifier = Modifier.weight(1f))
        val allSel = visible.isNotEmpty() && vm.selection.size >= visible.size
        Box(Modifier.height(40.dp).clip(RoundedCornerShape(12.dp)).clickable { vm.selection = if (allSel) emptySet() else visible.map { it.id }.toSet() }.padding(horizontal = 12.dp), Alignment.Center) { T(if (allSel) "Batal semua" else "Pilih semua", 13, Bold, w.pr) }
        IconBtn("star", { vm.pin(vm.selection, !allPinned); vm.clearSelection() }, if (allPinned) w.wa else w.pr)
    }
}

// ============================================================ tab jenis, filter, indikator folder
@Composable
fun TypeTabs(vm: MainViewModel, c: Triple<Int, Int, Int>, live: String = vm.typeFilter) {
    val w = Wv
    val tabs = listOf(Triple("file", "File", c.third), Triple("link", "Link", c.second), Triple("all", "Semua", c.first))
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 8.dp).clip(RoundedCornerShape(13.dp)).background(w.soft).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        tabs.forEach { (k, l, n) ->
            val on = live == k
            // tulisan selalu di tengah; angka ditempel di kanan sehingga jumlah digit tidak menggeser tulisan
            // label + angka satu kelompok yang diletakkan tepat di tengah; lebar angka dikunci minimal supaya 1-2 digit tidak menggeser kelompok
            Row(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(10.dp)).background(if (on) w.card else Color.Transparent).clickable { vm.typeFilter = k }, Arrangement.Center, Alignment.CenterVertically) {
                T(l, 14, Bold, if (on) w.pr else w.mu, maxLines = 1)
                Spacer(Modifier.width(6.dp))
                Box(Modifier.widthIn(min = 26.dp).clip(CircleShape).background(if (on) w.prbg else w.soft).padding(horizontal = 5.dp, vertical = 1.dp), Alignment.Center) { T(if (n > 999) "999+" else n.toString(), 11, Bold, if (on) w.pr else w.mu, maxLines = 1) }
            }
        }
    }
}

private val DATE_LABELS = listOf("all" to "Semua tanggal", "today" to "Hari ini", "7d" to "7 hari terakhir", "30d" to "30 hari terakhir", "month" to "Bulan ini", "year" to "Tahun ini")

/** Satu baris: Tanggal · Pengirim · Folder (paling kanan). Semuanya dropdown. */
@Composable
fun FilterRow(vm: MainViewModel, all: List<Item>, senders: Map<Long, List<Sender>>, folders: List<Pair<String, Color>>, shown: String) {
    val w = Wv
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var dateMenu by remember { mutableStateOf(false) }
    var senderMenu by remember { mutableStateOf(false) }
    var folderMenu by remember { mutableStateOf(false) }
    var extMenu by remember { mutableStateOf(false) }
    val fmt = remember { java.text.SimpleDateFormat("d MMM", java.util.Locale("id", "ID")) }
    val dateLabel = when (vm.dateFilter) {
        "all" -> "Tanggal"
        "custom" -> fmt.format(vm.dateFrom) + "–" + fmt.format(vm.dateTo.coerceAtMost(System.currentTimeMillis()))
        else -> DATE_LABELS.first { it.first == vm.dateFilter }.second
    }
    val names = remember(all, senders) {
        val ids = all.map { it.id }.toSet()
        senders.filterKeys { it in ids }.values.flatten().filter { it.source != "Folder" }.map { it.name }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value }
    }
    fun pick(from: Boolean, then: (Long) -> Unit) {
        val c = java.util.Calendar.getInstance()
        android.app.DatePickerDialog(ctx, { _, y, m, d ->
            val k = java.util.Calendar.getInstance().apply { set(y, m, d, if (from) 0 else 23, if (from) 0 else 59, if (from) 0 else 59); set(java.util.Calendar.MILLISECOND, if (from) 0 else 999) }
            then(k.timeInMillis)
        }, c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH)).apply { setTitle(if (from) "Dari tanggal" else "Sampai tanggal") }.show()
    }
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.weight(1f)) {
            DropChip(dateLabel, vm.dateFilter != "all") { dateMenu = true }
            DropdownMenu(dateMenu, { dateMenu = false }, modifier = Modifier.background(w.card)) {
                DATE_LABELS.forEach { (k, l) -> DropdownMenuItem(text = { T(l, 14, if (vm.dateFilter == k) Bold else Semi) }, onClick = { dateMenu = false; vm.dateFilter = k }) }
                DropdownMenuItem(text = { T("Pilih rentang\u2026", 14, Semi) }, onClick = { dateMenu = false; pick(true) { f -> pick(false) { t -> vm.dateFrom = f; vm.dateTo = maxOf(t, f); vm.dateFilter = "custom" } } })
            }
        }
        Box(Modifier.weight(1f)) {
            DropChip(if (vm.senderFilter == "all") "Pengirim" else vm.senderFilter, vm.senderFilter != "all") { senderMenu = true }
            DropdownMenu(senderMenu, { senderMenu = false }, modifier = Modifier.background(w.card).heightIn(max = 360.dp)) {
                DropdownMenuItem(text = { T("Semua pengirim", 14, if (vm.senderFilter == "all") Bold else Semi) }, onClick = { senderMenu = false; vm.senderFilter = "all" })
                if (names.isEmpty()) DropdownMenuItem(text = { T("Belum ada pengirim tercatat", 13, color = w.mu) }, onClick = { senderMenu = false })
                names.forEach { (n, c) -> DropdownMenuItem(text = { T("$n · $c", 14, if (vm.senderFilter == n) Bold else Semi, maxLines = 1) }, onClick = { senderMenu = false; vm.senderFilter = n }) }
            }
        }
        Box(Modifier.weight(0.95f)) {
            val extLabel = EXT_LABELS.firstOrNull { it.first == vm.extFilter }?.second ?: STATE_LABELS.firstOrNull { it.first == vm.stateFilter }?.second
            DropChip(extLabel ?: "Jenis", vm.extFilter != "all" || vm.stateFilter != "all") { extMenu = true }
            DropdownMenu(extMenu, { extMenu = false }, modifier = Modifier.background(w.card).heightIn(max = 380.dp)) {
                DropdownMenuItem(text = { T("Semua jenis", 14, if (vm.extFilter == "all") Bold else Semi) }, onClick = { extMenu = false; vm.extFilter = "all" })
                val cnt = all.mapNotNull { extGroup(it) }.groupingBy { it }.eachCount()
                EXT_LABELS.filter { (k, _) -> (cnt[k] ?: 0) > 0 || vm.extFilter == k }.forEach { (k, l) ->
                    DropdownMenuItem(text = { T(l, 14, if (vm.extFilter == k) Bold else Semi) }, trailingIcon = { T((cnt[k] ?: 0).toString(), 12, color = w.di) }, onClick = { extMenu = false; vm.extFilter = k })
                }
                if (cnt.isEmpty()) DropdownMenuItem(text = { T("Belum ada file", 13, color = w.mu) }, onClick = { extMenu = false })
                Box(Modifier.fillMaxWidth().height(1.dp).background(w.bd))
                T("STATUS SIMPAN", 11, Bold, w.di, modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 2.dp))
                STATE_LABELS.forEach { (k, l) -> DropdownMenuItem(text = { T(l, 14, if (vm.stateFilter == k) Bold else Semi) }, onClick = { extMenu = false; vm.stateFilter = if (vm.stateFilter == k) "all" else k }) }
            }
        }
        Box(Modifier.weight(1.15f)) {
            DropChip(if (shown == "all") "Folder" else shown, shown != "all") { folderMenu = true }
            DropdownMenu(folderMenu, { folderMenu = false }, modifier = Modifier.background(w.card).heightIn(max = 380.dp)) {
                DropdownMenuItem(text = { T("Semua folder", 14, if (shown == "all") Bold else Semi) }, trailingIcon = { T(all.size.toString(), 12, color = w.di) }, onClick = { folderMenu = false; vm.folderFilter = "all" })
                folders.forEach { (n, c) ->
                    DropdownMenuItem(
                        text = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(c)); T(n, 14, if (shown == n) Bold else Semi, maxLines = 1) } },
                        trailingIcon = { T(all.count { it.folder == n }.toString(), 12, color = w.di) },
                        onClick = { folderMenu = false; vm.folderFilter = n })
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(w.bd))
                DropdownMenuItem(text = { T("+ Folder baru", 14, Semi, w.pr) }, onClick = { folderMenu = false; vm.dialog = Dlg.Ask("Nama folder proyek baru", "", "Contoh: Proyek RS Kota") { n -> vm.addFolder(n) } })
                DropdownMenuItem(text = { T("Kelola folder\u2026", 14, Semi) }, onClick = { folderMenu = false; vm.sheet = Sheet.Control("folders") })
            }
        }
    }
}

@Composable
fun DropChip(label: String, on: Boolean, onClick: () -> Unit) {
    val w = Wv
    Row(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(11.dp)).background(if (on) w.prbg else w.inp).border(1.dp, if (on) w.pr else w.bd, RoundedCornerShape(11.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        T(label, 13, Semi, if (on) w.pr else w.mu, maxLines = 1, modifier = Modifier.weight(1f))
        T("\u25BE", 11, color = if (on) w.pr else w.mu)
    }
}

/** Chip kecil bisa-dihapus untuk filter yang tidak punya dropdown (tag, harga berubah, dll). */
@Composable
fun ActiveChips(vm: MainViewModel) {
    val w = Wv
    val special = when (vm.typeFilter) { "price" -> "Harga berubah"; "pin" -> "Disematkan"; "todo" -> "Perlu tindak"; "clean" -> "Mandiri"; else -> null }
    if (special == null && vm.tagFilter == "all" && vm.stateFilter == "all") return
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        if (special != null) Chip("$special  \u2715", true) { vm.typeFilter = "link" }
        if (vm.tagFilter != "all") Chip("#${vm.tagFilter}  \u2715", true) { vm.tagFilter = "all" }
        if (vm.stateFilter != "all") {
            val items = vm.items.collectAsStateWithLifecycle().value
            Chip((STATE_LABELS.firstOrNull { it.first == vm.stateFilter }?.second ?: "") + "  \u2715", true) { vm.stateFilter = "all" }
            if (vm.stateFilter == "lost") Chip("Hapus semua dari daftar", false, icon = "trash") {
                val ids = items.filter { it.kind == "file" && vm.states.value[it.id] == "lost" }.map { it.id }
                vm.dialog = Dlg.Confirm("Hapus ${ids.size} item dari daftar?", "Berkasnya sudah tidak ada di HP, jadi yang dihapus hanya catatannya. Tidak bisa dikembalikan.", "Hapus dari daftar", true) { vm.purgeNow(ids); vm.stateFilter = "all" }
            }
            if (vm.stateFilter == "wa") Chip("Amankan semua", false, icon = "shield") {
                val ids = items.filter { it.kind == "file" && vm.states.value[it.id] == "wa" }.map { it.id }
                vm.dialog = Dlg.Confirm("Salin ${ids.size} file ke WorkVault?", "File asli di WhatsApp tidak diubah. Salinannya memakan ruang penyimpanan HP.", "Salin semua", false) { vm.secureAll(ids) }
            }
        }
    }
}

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
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ItemCard(vm: MainViewModel, it: Item, senders: List<Sender>, showSender: Boolean, q: String, actions: HomeActions, saveSt: String?) {
    val w = Wv
    val showStatus by vm.settings.showStatus.collectAsStateWithLifecycle()
    val fresh = it.isNew   // "BARU" hilang saat item dibuka
    val stateBar = when (saveSt) { "wa" -> w.wa; "lost" -> w.er; "safe" -> if (it.kind == "file") w.ok else null; else -> null }
    val t = tinfo(it)
    val sel = it.id in vm.selection
    val selecting = vm.selection.isNotEmpty()
    val pinColor = if (w.dark) Color(0xFFFFD54A) else Color(0xFFF2A900)
    val shape = RoundedCornerShape(18.dp)
    val body by produceState<String?>(null, it.id, it.enriched, q) { value = if (it.kind == "file" || it.sub == "web" || q.isNotBlank()) withContext(Dispatchers.IO) { Repo.dao.bodyFor(it.id) } else null }
    val why = whyField(it, senders, showSender, q)

    Column(
        Modifier.fillMaxWidth().clip(shape).background(w.card).background(if (it.pinned) pinColor.copy(alpha = if (w.dark) .07f else .09f) else Color.Transparent)
            .drawBehind { stateBar?.let { c -> drawRect(c, size = androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height)) } }
            .border(if (sel || fresh || it.pinned) 1.5.dp else 1.dp, if (sel) w.pr else if (it.pinned) pinColor.copy(alpha = .7f) else if (fresh) w.pr.copy(alpha = .55f) else w.bd, shape)
            .combinedClickable(onClick = { if (selecting) vm.toggleSelect(it.id) else vm.openDetail(it.id) }, onLongClick = { vm.toggleSelect(it.id) })
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (selecting) Ic(if (sel) "select" else "circle", if (sel) w.pr else w.di, 22.dp)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.clip(RoundedCornerShape(8.dp)).background(t.color.copy(alpha = .15f)).padding(horizontal = 9.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Ic(t.icon, t.color, 14.dp); T(t.label, 12, FontWeight.ExtraBold, t.color, maxLines = 1)
                }
                if (it.pinned) Ic("star", pinColor, 22.dp, filled = true)
                if (fresh) Box(Modifier.clip(RoundedCornerShape(6.dp)).background(w.pr).padding(horizontal = 7.dp, vertical = 2.dp)) { T("BARU", 11, FontWeight.ExtraBold, w.onpr) }
            }
            if (showStatus) {
                val sc = statusColor(it.status)
                Row(Modifier.height(26.dp).clip(CircleShape).background(sc.copy(alpha = .15f)).clickable { vm.cycleStatus(it) }.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(sc)); T(statusLabel(it.status), 11.5, Bold, sc)
                }
            }
            T(Fmt.dayShort(it.createdAt), 12.5, color = w.di, maxLines = 1)
        }

        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (saveSt != null) SaveChip(it, saveSt)
            if (senders.size > 1 && showSender && !it.clean) Row(Modifier.height(26.dp).clip(CircleShape).background(w.prbg).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) { T("Dikirim ${senders.size} orang", 12, Bold, w.pr, maxLines = 1) }
        }

        if (it.priceChanged && it.prevTotal != null) {
            val up = it.total > it.prevTotal
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(w.wabg).border(1.dp, w.wa.copy(alpha = .4f), RoundedCornerShape(11.dp)).padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ic("bolt", w.wa, 17.dp); T("Harga ${if (up) "naik" else "turun"} ${Fmt.rupiah(Math.abs(it.total - it.prevTotal))}", 13, FontWeight.ExtraBold, w.wa, modifier = Modifier.weight(1f)); T("sebelumnya ${Fmt.rupiah(it.prevTotal)}", 12, color = w.mu)
            }
        }

        Text(highlight(it.title, q, w.hl), color = w.tx, fontSize = 16.sp, fontWeight = Bold, lineHeight = 22.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)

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
                } else if (!b.isNullOrBlank()) Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp)).background(w.soft)) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(w.pr))
                    Text(highlight(snippet(b, q), q, w.hl), Modifier.padding(horizontal = 10.dp, vertical = 7.dp), color = w.mu, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                } else T(if (it.kind == "file") Fmt.size(it.size) + if (!it.enriched) " · membaca isi…" else "" else Urls2.host(it.url), 13, color = w.mu)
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

        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            val s0 = senders.firstOrNull()
            val who = if (showSender && !it.clean && s0 != null && s0.source != "Folder") s0.name + (if (senders.size > 1) " +${senders.size - 1}" else "") else null
            Text(buildAnnotatedString {
                if (who != null) { withStyle(SpanStyle(color = w.mu, fontWeight = Semi)) { append(highlight(who, q, w.hl)) }; append("  \u00B7  ") }
                append(it.folder)
            }, color = w.di, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (!selecting && saveSt == "wa") Row(Modifier.height(32.dp).clip(RoundedCornerShape(10.dp)).background(w.prbg).clickable { vm.secure(it.id) }.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Ic("shield", w.pr, 15.dp); T("Amankan", 12, FontWeight.ExtraBold, w.pr) }
            if (!selecting) {
                SmallAct("share", "Kirim") { actions.share(listOf(it.id)) }
                SmallAct("pen", "Catatan") { vm.dialog = Dlg.Ask("Catatan untuk arsip ini", it.note ?: "", "Tulis catatan\u2026") { n -> vm.setNote(it.id, n) } }
                SmallAct("edit", "Ubah nama") { vm.dialog = Dlg.Ask("Ubah nama", it.title, "Nama baru") { n -> vm.rename(it.id, n) } }
            }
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
        NavItem("home", "Beranda", !vm.searchOpen, false) { vm.clearFilters(); vm.query = ""; vm.searchOpen = false }
        NavItem("search", "Cari", vm.searchOpen, false) { vm.searchOpen = true }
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

@Composable
fun ActionBar(vm: MainViewModel, actions: HomeActions) {
    val w = Wv
    val sel = vm.selectedItems()
    val canCompare = sel.count { it.sub == "inaproc" && it.dpp > 0 } >= 2
    var statusMenu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().background(w.s1).border(1.dp, w.bd).navigationBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp), Arrangement.SpaceAround) {
        ActItem("move", "Pindah", true, modifier = Modifier.weight(1f)) { vm.dialog = Dlg.Folders("Pindahkan ke folder", null) { f -> vm.move(vm.selection, f); vm.clearSelection() } }
        if (vm.settings.showStatus.collectAsStateWithLifecycle().value) Box(Modifier.weight(1f), Alignment.Center) { ActItem("circle", "Status", true) { statusMenu = true }
            DropdownMenu(statusMenu, { statusMenu = false }, modifier = Modifier.background(w.card)) {
                listOf("baru" to "Baru", "proses" to "Diproses", "selesai" to "Selesai").forEach { (k, l) -> DropdownMenuItem(text = { T(l, 14, Semi) }, onClick = { statusMenu = false; vm.setStatus(vm.selection, k); vm.clearSelection() }) }
            }
        }
        ActItem("pen", "Tag", true, modifier = Modifier.weight(1f)) { vm.dialog = Dlg.Ask("Tambah tag ke ${vm.selection.size} arsip", "", "Contoh: urgent") { n -> n.split(',', ' ').filter { x -> x.isNotBlank() }.forEach { t -> vm.addTagBulk(vm.selection.toList(), t) }; vm.clearSelection() } }
        ActItem("copy", "Salin", true, modifier = Modifier.weight(1f)) { vm.dialog = Dlg.Folders("Salin ke folder", null) { f -> vm.copyToFolder(vm.selection.toList(), f); vm.clearSelection() } }
        ActItem("share", "Kirim", true, modifier = Modifier.weight(1f)) { actions.share(vm.selection.toList()) }
        if (com.faracreative.workvault.pc.PcState.state.collectAsStateWithLifecycle().value.on) ActItem("pc", "Ke PC", true, modifier = Modifier.weight(1f)) { val n = vm.selection.size; vm.toast(if (com.faracreative.workvault.pc.PcState.push(vm.selection.toList())) "$n arsip dikirim ke PC" else "Koneksi PC sedang mati"); vm.clearSelection() }
        ActItem("compare", "Banding", canCompare, modifier = Modifier.weight(1f)) { actions.compare(sel.filter { it.sub == "inaproc" && it.dpp > 0 }.map { it.id }) }
        ActItem("download", "Ekspor", true, modifier = Modifier.weight(1f)) { actions.export(vm.selection.toList(), "Pilihan") }
        ActItem("trash", "Hapus", true, w.er, Modifier.weight(1f)) { vm.trashIds(vm.selection) }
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
        if (saved.isEmpty()) T("Ketik pencarian lalu ketuk \u2605 untuk menyimpannya di sini.", 12.5, color = w.di)
        else { T("Tersimpan:", 12.5, Bold, w.di); saved.forEach { q -> Chip(q, false, icon = "search", onLong = { vm.settings.removeSearch(q); vm.toast("Pencarian dihapus") }) { vm.query = q } } }
    }
}

/** Penanda status simpan: Aman (salin) / Masih asli (file WA) / Asli hilang; link: Aman (tersimpan) / Baru dicatat. */
@Composable
fun SaveChip(it: Item, st: String) {
    val w = Wv
    val file = it.kind == "file"
    val (label, color, icon) = when (st) {
        "wa" -> Triple("Masih asli (file WA)", w.wa, "chat")
        "lost" -> Triple("Berkas hilang", w.er, "warn")
        "new" -> Triple("Baru dicatat", w.wa, "chat")
        else -> Triple(if (file) "Aman (salin)" else "Aman (tersimpan)", w.ok, "shield")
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
