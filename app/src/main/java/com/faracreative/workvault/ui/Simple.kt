package com.faracreative.workvault.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faracreative.workvault.data.Item
import com.faracreative.workvault.data.Sender

/*
 * 1.15 "mudah dipahami": Beranda yang lebih tenang untuk pengguna awam.
 * - Kotak Cari selalu terlihat di atas, bukan tersembunyi di tombol bawah.
 * - Satu baris pilihan sederhana (Semua / File / Link) + satu tombol Saring.
 *   Tanggal, pengirim, jenis, folder, dan keamanan file pindah ke lembar Saring.
 * - Pemberitahuan digabung dalam satu kartu "Perlu perhatianmu".
 * - Kartu arsip memakai tombol berlabel (Buka, Kirim) dan menu ⋯ untuk sisanya.
 * Tidak ada fitur yang dibuang: semua filter dan aksi lama tetap bisa dijangkau.
 */

internal val DATE_LABELS = listOf("all" to "Semua tanggal", "today" to "Hari ini", "7d" to "7 hari terakhir", "30d" to "30 hari terakhir", "month" to "Bulan ini", "year" to "Tahun ini")

private val SPECIAL_LABELS = listOf("pin" to "Disematkan", "todo" to "Perlu tindak lanjut", "price" to "Harga berubah", "clean" to "Tanpa pengirim")

/** Kotak cari besar yang selalu terlihat di Beranda. Ketuk = mulai mengetik. */
@Composable
fun SearchEntry(vm: MainViewModel) {
    val w = Wv
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 8.dp).height(48.dp)
            .clip(RoundedCornerShape(14.dp)).background(w.inp).border(1.dp, w.bd2, RoundedCornerShape(14.dp))
            .clickable { vm.searchOpen = true }.padding(horizontal = 14.dp).semantics { contentDescription = "Cari arsip" },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Ic("search", w.mu, 20.dp)
        T("Cari file, link, atau nama pengirim", 14.5, color = w.mu, maxLines = 1)
    }
}

/** Jumlah saringan lanjutan yang sedang aktif (di luar Semua/File/Link). */
fun MainViewModel.advancedFilterCount(): Int =
    listOf(folderFilter != "all", dateFilter != "all", senderFilter != "all", tagFilter != "all", extFilter != "all", stateFilter != "all",
        typeFilter in SPECIAL_LABELS.map { it.first }).count { it }

/** Satu baris: Semua · File · Link · Saring. */
@Composable
fun QuickChips(vm: MainViewModel, counts: Triple<Int, Int, Int>, live: String) {
    val w = Wv
    val adv = vm.advancedFilterCount()
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Chip("Semua", live == "all", counts.first) { vm.typeFilter = "all" }
        Chip("File", live == "file", counts.third, icon = "file") { vm.typeFilter = "file" }
        Chip("Link", live == "link", counts.second, icon = "link") { vm.typeFilter = "link" }
        Box(Modifier.width(1.dp).height(24.dp).background(w.bd2))
        Chip("Saring", adv > 0, if (adv > 0) adv else null, icon = "sliders") { vm.sheet = Sheet.Filter }
    }
}

/** Saringan yang sedang aktif, masing-masing bisa dilepas dengan satu ketukan. */
@Composable
fun ActiveFilters(vm: MainViewModel) {
    val w = Wv
    val chips = ArrayList<Pair<String, () -> Unit>>()
    if (vm.folderFilter != "all") chips += ("Folder: ${vm.folderFilter}") to { vm.folderFilter = "all" }
    if (vm.dateFilter != "all") chips += (if (vm.dateFilter == "custom") "Rentang tanggal" else DATE_LABELS.firstOrNull { it.first == vm.dateFilter }?.second ?: "Tanggal") to { vm.dateFilter = "all" }
    if (vm.senderFilter != "all") chips += ("Dari ${vm.senderFilter}") to { vm.senderFilter = "all" }
    if (vm.extFilter != "all") chips += (EXT_LABELS.firstOrNull { it.first == vm.extFilter }?.second ?: vm.extFilter) to { vm.extFilter = "all" }
    if (vm.stateFilter != "all") chips += (STATE_LABELS.firstOrNull { it.first == vm.stateFilter }?.second ?: vm.stateFilter) to { vm.stateFilter = "all" }
    if (vm.tagFilter != "all") chips += ("#${vm.tagFilter}") to { vm.tagFilter = "all" }
    SPECIAL_LABELS.firstOrNull { it.first == vm.typeFilter }?.let { (_, l) -> chips += l to { vm.typeFilter = "all" } }
    if (chips.isEmpty()) return
    val items by vm.items.collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        chips.forEach { (l, off) -> Chip("$l  ✕", true) { off() } }
        if (vm.stateFilter == "lost") Chip("Hapus semua dari daftar", false, icon = "trash") {
            val ids = items.filter { it.kind == "file" && vm.states.value[it.id] == "lost" }.map { it.id }
            vm.dialog = Dlg.Confirm("Hapus ${ids.size} item dari daftar?", "Berkasnya sudah tidak ada di HP, jadi yang dihapus hanya catatannya. Tidak bisa dikembalikan.", "Hapus dari daftar", true) { vm.purgeNow(ids); vm.stateFilter = "all" }
        }
        if (vm.stateFilter == "wa") Chip("Amankan semua", false, icon = "shield") {
            val ids = items.filter { it.kind == "file" && vm.states.value[it.id] == "wa" }.map { it.id }
            vm.dialog = Dlg.Confirm("Simpan salinan ${ids.size} file?", "File asli di WhatsApp tidak diubah. Salinannya memakan ruang penyimpanan HP.", "Simpan salinan", false) { vm.secureAll(ids) }
        }
        if (chips.size > 1) T("Hapus semua", 13, FontWeight.ExtraBold, w.pr, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { vm.clearFilters(); vm.typeFilter = "all" }.padding(horizontal = 8.dp, vertical = 8.dp))
    }
}

/** Lembar Saring: semua saringan lama (tanggal, folder, pengirim, jenis, keamanan, lainnya) dalam bahasa sehari-hari. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterSheet(vm: MainViewModel) {
    val w = Wv
    val ctx = LocalContext.current
    val all by vm.items.collectAsStateWithLifecycle()
    val senders by vm.senders.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val names = remember(all, senders) { senderNames(all, senders) }
    val ext = remember(all) { all.mapNotNull { extGroup(it) }.groupingBy { it }.eachCount() }
    var allSenders by remember { mutableStateOf(false) }
    fun pick(from: Boolean, then: (Long) -> Unit) {
        val c = java.util.Calendar.getInstance()
        android.app.DatePickerDialog(ctx, { _, y, m, d ->
            val k = java.util.Calendar.getInstance().apply { set(y, m, d, if (from) 0 else 23, if (from) 0 else 59, if (from) 0 else 59); set(java.util.Calendar.MILLISECOND, if (from) 0 else 999) }
            then(k.timeInMillis)
        }, c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH)).apply { setTitle(if (from) "Dari tanggal" else "Sampai tanggal") }.show()
    }
    SheetFrame("Saring arsip", { vm.sheet = null }) {
        Field("Kapan disimpan") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                DATE_LABELS.forEach { (k, l) -> Chip(l, vm.dateFilter == k) { vm.dateFilter = k } }
                Chip("Pilih tanggal…", vm.dateFilter == "custom", icon = "clock") { pick(true) { f -> pick(false) { t -> vm.dateFrom = f; vm.dateTo = maxOf(t, f); vm.dateFilter = "custom" } } }
            }
        }
        Field("Folder") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Chip("Semua folder", vm.folderFilter == "all") { vm.folderFilter = "all" }
                folders.forEach { f -> Chip(f.name, vm.folderFilter == f.name, all.count { it.folder == f.name }, icon = "folder") { vm.folderFilter = f.name } }
            }
        }
        Field("Dikirim oleh") {
            if (names.isEmpty()) T("Belum ada nama pengirim yang tercatat.", 13, color = w.mu)
            else FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Chip("Siapa saja", vm.senderFilter == "all") { vm.senderFilter = "all" }
                (if (allSenders) names else names.take(8)).forEach { (n, c) -> Chip(n, vm.senderFilter == n, c) { vm.senderFilter = n } }
                if (!allSenders && names.size > 8) Chip("+${names.size - 8} lainnya", false) { allSenders = true }
            }
        }
        Field("Jenis file") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Chip("Semua jenis", vm.extFilter == "all") { vm.extFilter = "all" }
                EXT_LABELS.filter { (k, _) -> (ext[k] ?: 0) > 0 || vm.extFilter == k }.forEach { (k, l) -> Chip(l, vm.extFilter == k, ext[k] ?: 0) { vm.extFilter = k } }
            }
        }
        Field("Keamanan file") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Chip("Semua", vm.stateFilter == "all") { vm.stateFilter = "all" }
                STATE_LABELS.forEach { (k, l) -> Chip(l, vm.stateFilter == k) { vm.stateFilter = k } }
            }
        }
        Field("Lainnya") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                SPECIAL_LABELS.forEach { (k, l) -> Chip(l, vm.typeFilter == k) { vm.typeFilter = if (vm.typeFilter == k) "all" else k } }
            }
            if (vm.tagFilter != "all") Chip("#${vm.tagFilter}  ✕", true) { vm.tagFilter = "all" }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Hapus saringan", { vm.clearFilters(); vm.typeFilter = "all" }, Modifier.weight(1f))
            Btn("Tampilkan", { vm.sheet = null }, Modifier.weight(1f), BtnKind.Pri, "check")
        }
    }
}

/** Nama pengirim terbanyak (tanpa sumber semu seperti Folder). */
fun senderNames(all: List<Item>, senders: Map<Long, List<Sender>>): List<Pair<String, Int>> {
    val ids = all.map { it.id }.toSet()
    return senders.filterKeys { it in ids }.values.flatten().filter { it.source != "Folder" }.map { it.name }.filter { it.isNotBlank() }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value }
}

/** Lembar Folder dari tombol bawah: daftar folder besar-besar, ketuk untuk membuka isinya. */
@Composable
fun FoldersSheet(vm: MainViewModel) {
    val w = Wv
    val all by vm.items.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    fun open(name: String) { vm.folderFilter = name; vm.searchOpen = false; vm.query = ""; vm.sheet = null }
    SheetFrame("Folder", { vm.sheet = null }) {
        T("Ketuk folder untuk melihat isinya.", 13, color = w.mu)
        FolderRow("Semua arsip", all.size, w.pr, vm.folderFilter == "all", null) { open("all") }
        folders.forEach { f -> FolderRow(f.name, all.count { it.folder == f.name }, w.folders[f.colorIdx % w.folders.size], vm.folderFilter == f.name, { vm.dialog = Dlg.FolderMenu(f.name) }) { open(f.name) } }
        T("Ketuk ⋯ untuk mengekspor, mengganti nama, atau menghapus folder.", 12.5, color = w.mu)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Folder baru", { vm.dialog = Dlg.Ask("Nama folder baru", "", "Contoh: Proyek RS Kota") { n -> vm.addFolder(n) } }, Modifier.weight(1f), BtnKind.Pri, "plus")
            Btn("Atur folder", { vm.openSheet(Sheet.Control("folders")) }, Modifier.weight(1f), icon = "gear")
        }
    }
}

@Composable
private fun FolderRow(name: String, count: Int, color: androidx.compose.ui.graphics.Color, on: Boolean, onMore: (() -> Unit)?, onClick: () -> Unit) {
    val w = Wv
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (on) w.prbg else w.card).border(1.dp, if (on) w.pr else w.bd, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = .16f)), Alignment.Center) { Ic("folder", color, 21.dp) }
        T(name, 15, FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
        T("$count arsip", 13, color = w.mu)
        if (onMore != null) IconBtn("more", onMore, w.mu, size = 40.dp, iconSize = 20.dp, desc = "Pilihan folder $name") else Ic("chev", w.di, 18.dp)
    }
}

/** Satu pemberitahuan di Beranda. */
class Notice(val icon: String, val text: String, val action: String, val warn: Boolean, val onClick: () -> Unit)

/** Satu pemberitahuan tampil sebagai baris tipis; dua atau lebih digabung dalam satu kartu supaya Beranda tidak penuh spanduk. */
@Composable
fun AttentionCard(notices: List<Notice>) {
    val w = Wv
    if (notices.isEmpty()) return
    if (notices.size == 1) { val n = notices[0]; Strip(if (n.warn) "warn" else "price", n.icon, n.text, n.action, n.onClick); return }
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(w.card).border(1.dp, w.wa.copy(alpha = .45f), shape).padding(vertical = 6.dp)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Ic("bell", w.wa, 18.dp); T("Perlu perhatianmu", 14.5, FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Box(Modifier.clip(CircleShape).background(w.wabg).padding(horizontal = 8.dp, vertical = 2.dp)) { T(notices.size.toString(), 12, FontWeight.ExtraBold, w.wa) }
        }
        notices.forEach { n ->
            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(w.bd))
            Row(Modifier.fillMaxWidth().clickable(onClick = n.onClick).padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Ic(n.icon, if (n.warn) w.wa else w.pr, 18.dp)
                T(n.text, 13.5, color = w.tx, modifier = Modifier.weight(1f), lineHeight = 19)
                T(n.action, 13, FontWeight.ExtraBold, w.pr)
            }
        }
    }
}

/** Tombol berlabel kecil di kartu arsip (Buka, Kirim, Amankan). */
@Composable
fun CardAction(icon: String, label: String, primary: Boolean = false, onClick: () -> Unit) {
    val w = Wv
    Row(
        Modifier.height(38.dp).clip(RoundedCornerShape(11.dp)).background(if (primary) w.prbg else w.soft).clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) { Ic(icon, if (primary) w.pr else w.tx, 17.dp); T(label, 13, FontWeight.Bold, if (primary) w.pr else w.tx, maxLines = 1) }
}

/** Menu ⋯ di kartu arsip: semua aksi yang dulu berupa ikon tanpa tulisan, kini bernama jelas. */
@Composable
fun CardMenu(vm: MainViewModel, it: Item) {
    val w = Wv
    var open by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).clickable { open = true }.semantics { contentDescription = "Pilihan lain" }, Alignment.Center) { Ic("more", w.mu, 20.dp) }
        DropdownMenu(open, { open = false }, modifier = Modifier.background(w.card)) {
            fun go(f: () -> Unit) { open = false; f() }
            MenuRow("pen", if (it.note.isNullOrBlank()) "Tulis catatan" else "Ubah catatan") { go { vm.dialog = Dlg.Ask("Catatan untuk arsip ini", it.note ?: "", "Tulis catatan…") { n -> vm.setNote(it.id, n) } } }
            MenuRow("edit", "Ubah nama") { go { vm.dialog = Dlg.Ask("Ubah nama", it.title, "Nama baru") { n -> vm.rename(it.id, n) } } }
            MenuRow("move", "Pindah ke folder") { go { vm.dialog = Dlg.Folders("Pindahkan ke folder", it.folder) { f -> vm.move(listOf(it.id), f) } } }
            MenuRow("star", if (it.pinned) "Lepas dari atas" else "Sematkan di atas") { go { vm.pin(listOf(it.id), !it.pinned) } }
            MenuRow("bell", "Pengingat & detail") { go { vm.openDetail(it.id) } }
            MenuRow("select", "Pilih beberapa") { go { vm.toggleSelect(it.id) } }
            Box(Modifier.fillMaxWidth().height(1.dp).background(w.bd))
            MenuRow("trash", "Hapus ke Sampah", w.er) { go { vm.trashIds(listOf(it.id)) } }
        }
    }
}

@Composable
fun MenuRow(icon: String, label: String, tint: androidx.compose.ui.graphics.Color = Wv.tx, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Ic(icon, tint, 18.dp); T(label, 14, FontWeight.SemiBold, tint) } },
        onClick = onClick,
    )
}

/** Baris keterangan kartu: jenis · ukuran/situs · tanggal, lalu pengirim · folder. */
fun metaLines(it: Item, typeLabel: String, senders: List<Sender>, showSender: Boolean): Pair<String, String> {
    val what = if (it.kind == "file") com.faracreative.workvault.util.Fmt.size(it.size) else Urls2.host(it.url)
    val l1 = listOf(typeLabel, what, com.faracreative.workvault.util.Fmt.dayShort(it.createdAt)).filter { s -> s.isNotBlank() }.joinToString(" · ")
    val s0 = senders.firstOrNull { s -> s.source != "Folder" }
    val who = if (showSender && !it.clean && s0 != null) "Dari " + s0.name + (if (senders.size > 1) " +${senders.size - 1}" else "") else null
    val l2 = listOfNotNull(who, "Folder " + it.folder).joinToString(" · ")
    return l1 to l2
}

