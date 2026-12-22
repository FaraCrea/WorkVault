package com.faracreative.workvault.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faracreative.workvault.BuildConfig
import com.faracreative.workvault.data.Repo
import com.faracreative.workvault.data.Source
import com.faracreative.workvault.export.Exporter
import com.faracreative.workvault.util.Fmt
import com.faracreative.workvault.data.Item
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ControlSheet(vm: MainViewModel, page: String) {
    val back: (() -> Unit)? = when {
        vm.sheetParent != null -> ({ vm.sheetBack() })
        page != "main" && vm.controlFromMain -> ({ vm.sheet = Sheet.Control("main") })
        else -> null
    }
    val title = when (page) {
        "health" -> "Cek apakah WorkVault bekerja"; "rules" -> "Aturan link"; "trash" -> "Sampah"; "theme" -> "Tema warna"; "font" -> "Ukuran huruf"
        "watch" -> "Folder pantauan"; "folders" -> "Folder proyek"; "backup" -> "Cadangan & sinkron"; "battery" -> "Hemat baterai"; "shots" -> "Tangkapan layar"
        "prices" -> "Pembaruan harga"; "ppn" -> "PPN harga INAPROC"; "update" -> "Pembaruan aplikasi"; "swipe" -> "Geser kiri / kanan"; "about" -> "Tentang WorkVault"; "remind" -> "Pengingat"; "stats" -> "Statistik & penyimpanan"; "frules" -> "Aturan folder otomatis"; "lock" -> "Kunci aplikasi"; "storage" -> "Penyimpanan berkas"; "guide" -> "Panduan pemakaian"; else -> "Pengaturan & alat"
    }
    SheetFrame(title, { vm.sheet = null }, back) {
        when (page) {
            "health" -> HealthPage(vm)
            "rules" -> RulesPage(vm)
            "trash" -> TrashPage(vm)
            "theme" -> ThemePage(vm)
            "font" -> FontPage(vm)
            "watch" -> WatchPage(vm)
            "folders" -> FoldersPage(vm)
            "backup" -> BackupPage(vm)
            "prices" -> PricesPage(vm)
            "storage" -> StoragePage(vm)
            "lock" -> LockPage(vm)
            "ppn" -> PpnPage(vm)
            "remind" -> RemindPage(vm)
            "about" -> AboutPage(vm)
            "update" -> UpdatePage(vm)
            "swipe" -> SwipePage(vm)
            "stats" -> StatsPage(vm)
            "frules" -> FolderRulesPage(vm)
            "battery" -> BatteryPage()
            "shots" -> ShotsPage(vm)
            "guide" -> GuidePage(vm)
            else -> MainPage(vm)
        }
    }
}

@Composable
private fun MainPage(vm: MainViewModel) {
    val w = Wv
    val trash by vm.trash.collectAsStateWithLifecycle()
    val theme by vm.settings.theme.collectAsStateWithLifecycle()
    val font by vm.settings.fontScale.collectAsStateWithLifecycle()
    val trees by vm.settings.trees.collectAsStateWithLifecycle()
    val n = vm.health.issues
    fun go(p: String) { vm.controlFromMain = true; vm.sheet = Sheet.Control(p) }
    val showStatus by vm.settings.showStatus.collectAsStateWithLifecycle()
    val swipeMode by vm.settings.swipeMode.collectAsStateWithLifecycle()
    val showSender by vm.settings.showSender.collectAsStateWithLifecycle()
    val clipOn by vm.settings.clipDetect.collectAsStateWithLifecycle()
    val pairOn by vm.settings.pairShots.collectAsStateWithLifecycle()
    val watchOn by vm.settings.watchShots.collectAsStateWithLifecycle()
    val autoTag by vm.settings.autoTag.collectAsStateWithLifecycle()
    val ph by vm.settings.priceHours.collectAsStateWithLifecycle()
    val lastB by vm.settings.lastBackup.collectAsStateWithLifecycle()
    val shared by vm.settings.sharedStorage.collectAsStateWithLifecycle()
    val ppn by vm.settings.ppnPct.collectAsStateWithLifecycle()
    val lockOn by vm.settings.lockOn.collectAsStateWithLifecycle()
    val trashOn by vm.settings.trashEnabled.collectAsStateWithLifecycle()
    val upd by com.faracreative.workvault.update.Updater.state.collectAsStateWithLifecycle()
    var adv by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    // Bagian atas: hanya yang biasa dicari orang awam. Sisanya ada di "Pengaturan lanjutan".
    SectionLabel("Mulai di sini")
    ListRow("book", "Panduan pemakaian", "Cara menyimpan dari WhatsApp, mencari, dan membuka dari laptop", { go("guide") })
    ListRow("shield", "Cek apakah WorkVault bekerja", "Izin, folder WhatsApp, dan hemat baterai", { go("health") }) { Badge(if (n > 0) "$n perlu dicek" else "Aman", if (n > 0) w.wa else w.ok) }
    ListRow("sparkle", "Atur izin dari awal", "Panduan 3 langkah seperti saat pertama dipasang", { vm.openSheet(Sheet.Onboard) })
    SectionLabel("Tampilan")
    ListRow("sparkle", "Tema warna", "Tema aktif: " + (if (theme == "auto") "Otomatis (ikut HP)" else WvThemes.firstOrNull { it.id == theme }?.name ?: "Zamrud Emas"), { go("theme") }) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { WvThemes.forEach { t -> Box(Modifier.size(12.dp).clip(CircleShape).background(t.pr).border(1.dp, w.bd2, CircleShape)) } }
    }
    ListRow("text", "Ukuran huruf", fontLabel(font), { go("font") })
    ListRow("eye", "Tampilkan nama pengirim", if (showSender) "Nama pengirim terlihat di setiap arsip" else "Disembunyikan, cocok saat layar dilihat orang lain", { vm.settings.setShowSender(!showSender) }) { Switch(showSender) }
    SectionLabel("Simpan dan lindungi")
    ListRow("folder", "Folder proyek", "Tambah, ganti nama, atau hapus folder", { go("folders") })
    ListRow("cloud", "Cadangan & sinkron", if (lastB > 0) "Terakhir: " + Fmt.dateTime(lastB) else "Belum pernah dicadangkan", { go("backup") })
    ListRow("lock", "Kunci aplikasi", if (lockOn) "Aktif · pakai kunci layar HP" else "Mati", { go("lock") })
    ListRow("trash", "Sampah", if (trashOn) "Dihapus permanen setelah 30 hari" else "Mati \u00B7 hapus langsung permanen", { go("trash") }) { Badge(trash.size.toString(), w.mu) }
    ListRow("download", "Pembaruan aplikasi", if (upd is com.faracreative.workvault.update.UpdateState.Available) "Versi baru tersedia" else "Versi ${BuildConfig.VERSION_NAME} \u00B7 cek otomatis dari GitHub", { go("update") }) {
        if (upd is com.faracreative.workvault.update.UpdateState.Available) Badge("Baru", w.pr) else Ic("chev", w.di, 18.dp)
    }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.soft).clickable { adv = !adv }.padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(if (adv) "Sembunyikan pengaturan lanjutan" else "Pengaturan lanjutan", 14.5, Bold)
            if (!adv) T("Penangkapan otomatis, aturan link, harga INAPROC, penyimpanan, statistik", 12, color = w.mu)
        }
        Ic(if (adv) "x" else "chev", w.di, 18.dp)
    }
    if (adv) {
        SectionLabel("Menangkap otomatis")
        ListRow("copy", "Deteksi link di clipboard", "Saat WorkVault dibuka dan ada link tersalin yang belum tersimpan, muncul tawaran Simpan. Tips: tambahkan ubin “Simpan link” di panel cepat HP untuk menyimpan tanpa membuka aplikasi.", { vm.settings.setClipDetect(!clipOn) }) { Switch(clipOn) }
        ListRow("image", "Tangkapan layar", (if (pairOn) "Dipasangkan dengan link" else "Pasangan mati") + " \u00B7 " + (if (watchOn) "semua dicatat" else "tidak dicatat"), { go("shots") })
        ListRow("star", "Tag otomatis menurut situs", "Link Instagram, TikTok, YouTube, Shopee, Maps, INAPROC, dan lainnya langsung diberi tag situsnya", { vm.settings.setAutoTag(!autoTag); if (!autoTag) vm.applySiteTags() }) { Switch(autoTag) }
        ListRow("list", "Aturan link", "Link dan file dari siapa atau grup mana yang ditangkap, plus kata kunci", { go("rules") })
        ListRow("folder", "Folder pantauan", if (trees.isEmpty()) "Belum ada. Tambahkan WhatsApp Documents" else "${trees.size} folder dipantau", { go("watch") })
        ListRow("folder", "Aturan folder otomatis", "Chat/pengirim tertentu langsung ke folder tertentu", { go("frules") })
        SectionLabel("Daftar arsip")
        ListRow("move", "Geser kiri / kanan", when (swipeMode) { "type" -> "Ganti Semua / Link / File"; "off" -> "Mati"; else -> "Ganti folder" }, { go("swipe") })
        ListRow("circle", "Status tindak lanjut", "Tampilkan Baru / Diproses / Selesai di setiap arsip", { vm.settings.setShowStatus(!showStatus) }) { Switch(showStatus) }
        SectionLabel("Harga INAPROC")
        ListRow("bolt", "PPN harga INAPROC", fmtPct(ppn) + "% · dipakai menghitung harga dasar", { go("ppn") })
        ListRow("refresh", "Pembaruan harga", if (ph == 0) "Otomatis mati · cek manual" else "Otomatis tiap " + priceLabel(ph), { go("prices") })
        SectionLabel("Penyimpanan")
        ListRow("folder", "Penyimpanan berkas", if (shared && com.faracreative.workvault.capture.AutoFolders.hasAccess(androidx.compose.ui.platform.LocalContext.current)) "Folder WorkVault (terlihat di File Manager)" else "Penyimpanan pribadi aplikasi", { go("storage") })
        ListRow("list", "Statistik & penyimpanan", "Jumlah arsip, ukuran per folder, file terbesar", { go("stats") })
        ListRow("battery", "Hemat baterai", "Cara WorkVault menjaga baterai tetap awet", { go("battery") })
        ListRow("shield", "Tentang WorkVault", "Versi ${BuildConfig.VERSION_NAME} \u00B7 dibuat oleh Fara Creative", { go("about") })
    }
    T("WorkVault ${BuildConfig.VERSION_NAME}", 12, color = w.di, modifier = Modifier.padding(top = 8.dp))
}

fun fontLabel(f: Float) = when { f < 0.95f -> "Kecil"; f < 1.05f -> "Normal"; f < 1.2f -> "Besar"; else -> "Sangat besar" }

@Composable
private fun HealthPage(vm: MainViewModel) {
    val w = Wv
    val ctx = LocalContext.current
    val h = vm.health
    val last by vm.settings.lastCapture.collectAsStateWithLifecycle()
    val askPost = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshHealth() }
    LaunchedEffect(Unit) { vm.refreshHealth() }
    @Composable fun Row2(ok: Boolean, title: String, good: String, bad: String, btn: String, act: () -> Unit) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(if (ok) w.okbg else w.wabg), Alignment.Center) { Ic(if (ok) "check" else "x", if (ok) w.ok else w.wa, 15.dp) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                T(title, 14, Bold); T(if (ok) good else bad, 13, color = w.mu, lineHeight = 19)
                if (!ok) Btn(btn, act, kind = BtnKind.Pri, small = true, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
    Row2(h.notif, "Akses notifikasi", "Link dari WhatsApp dan Outlook bisa langsung ditangkap.", "Tanpa ini link tidak bisa ditangkap otomatis. Cari WorkVault di daftar dan nyalakan.", "Buka pengaturan") {
        try { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }
    Row2(h.folder, "Folder file WhatsApp", "File baru dari folder pantauan disalin otomatis ke brankas.", "Belum ada folder yang dipantau, jadi file dari WhatsApp tidak bisa disalin otomatis.", "Pilih folder") { vm.openSheet(Sheet.Control("watch")) }
    Row2(h.battery, "Bebas dari penghematan baterai", "HP tidak mematikan WorkVault di latar belakang.", "Banyak HP (Xiaomi, Oppo, Samsung) mematikan aplikasi diam-diam, dan itu membuat link terlewat. Atur WorkVault sebagai “Tanpa batasan”.", "Atur sekarang") {
        try { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }
    Row2(h.post, "Notifikasi dari WorkVault", "Kabar harga berubah dan pengingat bisa muncul.", "Izinkan agar kabar harga berubah dan pengingat bisa muncul.", "Izinkan") { if (android.os.Build.VERSION.SDK_INT >= 33) askPost.launch(Manifest.permission.POST_NOTIFICATIONS) }
    Box2 {
        KV("Penangkapan terakhir", if (last > 0) Fmt.dateTime(last) else "Belum ada")
        KV("Ukuran file di brankas", Fmt.size(vm.vaultBytes))
        KV("Cek harga berikutnya", "Malam ini · Wi-Fi + di-charge")
    }
}

@Composable
private fun RulesPage(vm: MainViewModel) {
    val w = Wv
    val r by vm.settings.rules.collectAsStateWithLifecycle()
    @Composable fun AppRow(label: String, on: Boolean, set: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).clickable { set(!on) }.padding(14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(label, 14, Bold); Switch(on) }
    }
    SectionLabel("Tangkap dari aplikasi")
    AppRow("WhatsApp", r.wa) { v -> vm.settings.updateRules { it.copy(wa = v) } }
    AppRow("WhatsApp Business", r.wab) { v -> vm.settings.updateRules { it.copy(wab = v) } }
    AppRow("Outlook", r.outlook) { v -> vm.settings.updateRules { it.copy(outlook = v) } }
    SectionLabel("Mode penyaringan")
    Seg(listOf("izin" to "Sumber diizinkan", "kata" to "Izin + kata kunci"), if (r.keywordMode) "kata" else "izin", { k -> vm.settings.updateRules { it.copy(keywordMode = k == "kata") } })
    T(if (!r.keywordMode) "Semua link dan file dari kontak atau grup berstatus Izinkan akan ditangkap. Sumber baru otomatis diizinkan dan muncul di daftar bawah." else "Harus dari sumber yang diizinkan dan pesannya memuat salah satu kata kunci kerja.", 13, color = w.mu, lineHeight = 19)
    SectionLabel("Kontak & grup")
    if (r.sources.isEmpty()) Hint("Belum ada. Kontak dan grup muncul di sini otomatis setelah ada pesan yang masuk.")
    r.sources.forEach { s ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { T(s.name, 14, Bold, maxLines = 1); T(s.type, 12, color = w.mu) }
            Box(Modifier.width(176.dp)) { Seg(listOf("y" to "Izinkan", "n" to "Abaikan"), if (s.allowed) "y" else "n", { k -> vm.settings.updateRules { rr -> rr.copy(sources = rr.sources.map { x -> if (x.name == s.name) x.copy(allowed = k == "y") else x }) } }, mapOf("y" to w.ok, "n" to w.er)) }
        }
    }
    SectionLabel("Kata kunci kerja")
    HScroll {
        r.keywords.forEach { k -> Row(Modifier.height(36.dp).clip(CircleShape).background(w.s1).border(1.dp, w.bd, CircleShape).padding(start = 13.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            T(k, 13, Semi, w.mu); IconBtn("x", { vm.settings.updateRules { rr -> rr.copy(keywords = rr.keywords - k) } }, w.di, size = 30.dp, iconSize = 14.dp) } }
        Chip("+ Tambah", true) { vm.dialog = Dlg.Ask("Kata kunci baru", "", "Contoh: Kontrak") { k -> if (k.isNotBlank()) vm.settings.updateRules { rr -> rr.copy(keywords = (rr.keywords + k.trim()).distinct()) } } }
    }
}

@Composable
private fun TrashPage(vm: MainViewModel) {
    val w = Wv
    val trash by vm.trash.collectAsStateWithLifecycle()
    val trashOn by vm.settings.trashEnabled.collectAsStateWithLifecycle()
    ListRow("trash", "Gunakan Sampah", if (trashOn) "Hapus masuk Sampah dulu, bisa dipulihkan 30 hari" else "Mati: hapus langsung permanen, tanpa Sampah", { vm.settings.setTrashEnabled(!trashOn) }) { Switch(trashOn) }
    if (!trashOn) Note("Sampah mati. Item yang dihapus langsung hilang permanen dan tidak bisa dikembalikan. File asli di WhatsApp tidak pernah ikut terhapus.", true)
    if (trash.isEmpty()) { Column(Modifier.fillMaxWidth().padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally) { Ic("trash", w.di, 36.dp); Spacer(Modifier.height(8.dp)); T("Sampah kosong.", 14, color = w.mu) }; return }
    T("Item di sini bisa dipulihkan sampai 30 hari.", 13, color = w.mu)
    trash.forEach { it ->
        val t = tinfo(it)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(16.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(t.color.copy(alpha = .15f)), Alignment.Center) { Ic(t.icon, t.color, 20.dp) }
                Column(Modifier.weight(1f)) {
                    T(it.title, 14.5, Bold, maxLines = 2)
                    val left = 30 - ((System.currentTimeMillis() - (it.deletedAt ?: 0)) / 86_400_000L).toInt()
                    T("$left hari lagi sebelum dihapus permanen", 12.5, color = w.mu)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn("Pulihkan", { vm.restore(listOf(it.id)) }, Modifier.weight(1f), small = true, icon = "refresh")
                Btn("Hapus permanen", { vm.dialog = Dlg.Confirm("Hapus permanen?", "File ini akan hilang dari brankas dan tidak bisa dipulihkan.", "Hapus permanen", true) { vm.purge(listOf(it.id)) } }, Modifier.weight(1f), BtnKind.Danger, small = true)
            }
        }
    }
    Btn("Kosongkan sampah", { vm.dialog = Dlg.Confirm("Kosongkan sampah?", "Semua item di sampah dihapus permanen.", "Kosongkan", true) { vm.purge(trash.map { it.id }); vm.toast("Sampah dikosongkan") } }, Modifier.fillMaxWidth(), BtnKind.Danger)
}

@Composable
private fun ThemePage(vm: MainViewModel) {
    val w = Wv
    val cur by vm.settings.theme.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (cur == "auto") w.prbg else w.card).border(if (cur == "auto") 2.dp else 1.dp, if (cur == "auto") w.pr else w.bd, RoundedCornerShape(16.dp)).clickable { vm.settings.setTheme("auto") }.padding(13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(w.card2), Alignment.Center) { Ic("sparkle", w.pr, 20.dp) }
        Column(Modifier.weight(1f)) { T("Otomatis", 14.5, Bold); T("Terang atau gelap mengikuti pengaturan HP", 12.5, color = w.mu) }
        if (cur == "auto") Box(Modifier.size(24.dp).clip(CircleShape).background(w.pr), Alignment.Center) { Ic("check", w.onpr, 14.dp) }
    }
    listOf("Terang" to WvThemes.filter { !it.dark }, "Gelap" to WvThemes.filter { it.dark }).forEach { (label, list) ->
        SectionLabel(label)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            list.forEach { t -> Box(Modifier.weight(1f)) { Swatch(t, cur == t.id) { vm.settings.setTheme(t.id) } } }
        }
    }
    T("Tema terang lebih jelas di bawah matahari. Tema gelap lebih nyaman di malam hari dan menghemat baterai di layar OLED.", 12.5, color = w.mu, lineHeight = 18)
}

@Composable
private fun Swatch(t: WvColors, on: Boolean, onClick: () -> Unit) {
    val w = Wv
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(w.card).border(if (on) 2.dp else 1.dp, if (on) w.pr else w.bd, RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(12.dp)).background(t.bg).border(1.dp, Color2(.25f), RoundedCornerShape(12.dp)).padding(7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(5.dp)).background(t.card).padding(4.dp)) { Box(Modifier.size(7.dp).clip(RoundedCornerShape(2.dp)).background(t.pr)) }
            repeat(2) { i -> Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(7.dp)).background(t.card).padding(5.dp)) {
                Box(Modifier.fillMaxWidth(if (i == 0) .85f else .65f).height(4.dp).clip(CircleShape).background(t.tx.copy(alpha = .7f)))
                if (i == 1) Box(Modifier.align(Alignment.BottomEnd).width(18.dp).height(6.dp).clip(CircleShape).background(t.pr))
            } }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T(t.name, 14, Bold); T(t.desc, 11.5, color = w.mu, lineHeight = 15) }
            if (on) Box(Modifier.size(22.dp).clip(CircleShape).background(w.pr), Alignment.Center) { Ic("check", w.onpr, 13.dp) }
        }
    }
}

@Suppress("FunctionName")
private fun Color2(a: Float) = androidx.compose.ui.graphics.Color.Gray.copy(alpha = a)

@Composable
private fun FontPage(vm: MainViewModel) {
    val w = Wv
    val cur by vm.settings.fontScale.collectAsStateWithLifecycle()
    listOf(0.9f to "Kecil", 1.0f to "Normal", 1.15f to "Besar", 1.3f to "Sangat besar").forEach { (v, l) ->
        val on = Math.abs(cur - v) < 0.01f
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (on) w.prbg else w.card).border(if (on) 2.dp else 1.dp, if (on) w.pr else w.bd, RoundedCornerShape(16.dp)).clickable { vm.settings.setFontScale(v) }.padding(14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column { T(l, 15 * v, Bold); T("Contoh teks: Centrifuge Laboratorium 12 Tabung", 13 * v, color = w.mu) }
            if (on) Box(Modifier.size(24.dp).clip(CircleShape).background(w.pr), Alignment.Center) { Ic("check", w.onpr, 14.dp) }
        }
    }
    T("Ukuran huruf berlaku di seluruh aplikasi. Berguna saat dipakai satu tangan di lapangan.", 12.5, color = w.mu)
}

@Composable
private fun WatchPage(vm: MainViewModel) {
    val w = Wv
    val trees by vm.settings.trees.collectAsStateWithLifecycle()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u -> if (u != null) vm.addTree(u) }
    val hint = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents")
    Hint("File baru di folder yang dipantau disalin otomatis ke brankas. Pemicunya kejadian sistem (saat ada file baru), bukan pengecekan terus-menerus, jadi hemat baterai.")
    trees.forEach { t ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Ic("folder", w.pr, 20.dp); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) { T(t.label, 14, Bold, maxLines = 1); T("Terakhir dipindai: " + (if (t.watermark > 0) Fmt.dateTime(t.watermark) else "—"), 12, color = w.mu) }
            IconBtn("x", { vm.dialog = Dlg.Confirm("Berhenti memantau folder ini?", "File baru di \u201c${t.label}\u201d tidak akan masuk otomatis lagi. Arsip yang sudah ada tetap tersimpan.", "Berhenti memantau", true) { vm.removeTree(t) } }, w.mu, desc = "Berhenti memantau folder")
        }
    }
    Btn(if (trees.isEmpty()) "Deteksi folder WhatsApp otomatis" else "Deteksi ulang folder WhatsApp", { vm.autoSetup() }, Modifier.fillMaxWidth(), BtnKind.Pri, "sparkle")
    Btn("Pilih folder manual (mis. Downloads)", { pick.launch(hint) }, Modifier.fillMaxWidth(), icon = "folder")
    if (trees.isNotEmpty()) Btn("Pindai arsip lama sekarang", { vm.scanOld() }, Modifier.fillMaxWidth(), icon = "refresh")
    T("Deteksi otomatis meminta izin “Akses semua file” satu kali, lalu menemukan folder WhatsApp dan WhatsApp Business sendiri dan langsung menarik arsip lama. Alternatifnya pilih folder manual lewat pemilih folder.", 12.5, color = w.mu, lineHeight = 18)
}

@Composable
private fun FoldersPage(vm: MainViewModel) {
    val w = Wv
    val folders by vm.folders.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    folders.forEach { f ->
        val c = w.folders[f.colorIdx % w.folders.size]
        val n = items.count { it.folder == f.name }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Ic("folder", c, 20.dp); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { T(f.name, 14, Bold); T("$n item", 12, color = w.mu) }
            // Satu tombol berlabel membuka pilihan folder (lihat isi, ekspor, ubah nama, hapus) daripada tiga ikon tanpa tulisan.
            Box(Modifier.padding(end = 6.dp).height(38.dp).clip(RoundedCornerShape(11.dp)).background(w.soft).clickable { vm.dialog = Dlg.FolderMenu(f.name) }.padding(horizontal = 12.dp), Alignment.Center) { T("Atur", 13, Bold) }
        }
    }
    Btn("+ Folder baru", { vm.dialog = Dlg.Ask("Nama folder baru", "", "Contoh: Proyek RS Kota") { n -> vm.addFolder(n) } }, Modifier.fillMaxWidth(), icon = "folder")
}

fun priceLabel(h: Int) = when (h) { 12 -> "12 jam"; 24 -> "1 hari"; 72 -> "3 hari"; 168 -> "1 minggu"; else -> "$h jam" }

@Composable
private fun PricesPage(vm: MainViewModel) {
    val w = Wv
    val ph by vm.settings.priceHours.collectAsStateWithLifecycle()
    val wifi by vm.settings.priceWifiOnly.collectAsStateWithLifecycle()
    val charging by vm.settings.priceChargingOnly.collectAsStateWithLifecycle()
    val last by vm.settings.lastPriceRun.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    fun apply() { com.faracreative.workvault.work.Jobs.schedulePrice(ctx) }
    Hint("Harga produk INAPROC tidak berubah tiap hari, jadi pengecekan otomatis bisa dijarangkan atau dimatikan. Semakin jarang, semakin hemat baterai dan kuota.")
    Field("Cek harga otomatis") {
        HScroll { listOf(0 to "Mati", 12 to "12 jam", 24 to "1 hari", 72 to "3 hari", 168 to "1 minggu").forEach { (h, l) -> Chip(l, ph == h) { vm.settings.setPriceHours(h); apply() } } }
    }
    @Composable fun Tog(title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).clickable { set(!on) }.padding(13.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T(title, 14, Bold); T(sub, 12.5, color = w.mu, lineHeight = 17) }; Switch(on)
        }
    }
    if (ph > 0) {
        Tog("Hanya saat Wi-Fi", "Tidak memakai kuota seluler.", wifi) { vm.settings.setPriceWifiOnly(it); apply() }
        Tog("Hanya saat di-charge", "Tidak menguras baterai.", charging) { vm.settings.setPriceChargingOnly(it); apply() }
        T("Android menjalankan pengecekan pada waktu yang tepat di dalam rentang itu (bisa meleset beberapa jam), supaya hemat daya.", 12.5, color = w.mu, lineHeight = 18)
    }
    Box2 { KV("Terakhir dicek otomatis", if (last > 0) Fmt.dateTime(last) else "Belum pernah") }
    val busy = vm.priceBusy
    Btn(if (busy != null) "Mengecek ${busy.first + 1}/${busy.second}…" else "Cek semua harga sekarang", { vm.refreshAllPrices() }, Modifier.fillMaxWidth(), BtnKind.Pri, "refresh", enabled = busy == null)
    T("Cek manual juga tersedia per produk di halaman detail.", 12.5, color = w.mu)
}

@Composable
private fun PpnPage(vm: MainViewModel) {
    val w = Wv
    val ppn by vm.settings.ppnPct.collectAsStateWithLifecycle()
    Hint("Harga yang tampil di halaman INAPROC sudah termasuk PPN. WorkVault menghitung harga dasar (sebelum PPN) = harga di halaman \u00F7 (1 + PPN). Pilih tarif yang sama dengan yang dipakai INAPROC. Semua harga tersimpan ikut dihitung ulang.")
    Field("Tarif PPN") {
        Seg(listOf("11" to "11%", "12" to "12%"), if (ppn == 11.0) "11" else if (ppn == 12.0) "12" else "", { s -> vm.setPpn(s.toDouble()) })
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).clickable {
        vm.dialog = Dlg.Ask("Tarif PPN lain (%)", fmtPct(ppn), "Contoh: 12") { n -> n.replace(',', '.').trim().toDoubleOrNull()?.takeIf { it in 0.0..50.0 }?.let { vm.setPpn(it) } ?: vm.toast("Angka tidak valid") }
    }.padding(13.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T("Tarif sekarang: ${fmtPct(ppn)}%", 14, Bold); T("Ketuk untuk mengisi tarif lain", 12.5, color = w.mu) }
    }
    T("Contoh: harga di halaman Rp 1.120.000 dengan PPN 12% berarti harga dasar Rp 1.000.000. Harga lama yang belum punya angka halaman diperbarui penuh setelah \u201CCek harga sekarang\u201D.", 12.5, color = w.mu, lineHeight = 18)
    val busy = vm.priceBusy
    Btn(if (busy != null) "Mengecek ${busy.first + 1}/${busy.second}\u2026" else "Cek semua harga sekarang", { vm.refreshAllPrices() }, Modifier.fillMaxWidth(), BtnKind.Pri, "refresh", enabled = busy == null)
}

@Composable
private fun ShotsPage(vm: MainViewModel) {
    val w = Wv
    val ctx = LocalContext.current
    val pair by vm.settings.pairShots.collectAsStateWithLifecycle()
    val watch by vm.settings.watchShots.collectAsStateWithLifecycle()
    val ocr by vm.settings.shotOcr.collectAsStateWithLifecycle()
    val access = com.faracreative.workvault.capture.AutoFolders.hasAccess(ctx)
    @Composable fun Tog(title: String, desc: String, on: Boolean, act: () -> Unit) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).clickable { act() }.padding(13.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) { T(title, 14, Bold); T(desc, 12.5, color = w.mu, lineHeight = 18) }
            Switch(on)
        }
    }
    if (!access) Note("Butuh izin “Akses semua file” supaya folder Screenshot bisa dibaca. Buka “Cek apakah WorkVault bekerja” di Pengaturan untuk menyalakannya.", true)
    Tog("Pasangkan dengan link", "Simpan link (ubin “Simpan link”, Bagikan, atau tawaran clipboard) lalu tangkap layar dalam 3 menit, urutan bebas. Tangkapan layar otomatis jadi gambar pratinjau link itu. Cocok untuk Instagram yang tidak memberi pratinjau.", pair) { vm.settings.setPairShots(!pair) }
    Tog("Catat semua tangkapan layar", "Tangkapan layar baru masuk ke arsip sebagai gambar (folder Umum). Hanya dicatat, tidak disalin dan tidak dibaca teksnya, jadi hampir tidak memakai baterai.", watch) { vm.settings.setWatchShots(!watch) }
    if (watch) Tog("Baca teks otomatis saat di-charge", "Teks di tangkapan layar dibaca hanya ketika HP sedang di-charge, supaya bisa dicari. Mati: baca satu per satu lewat tombol “Baca teks di gambar” di detail.", ocr) { vm.setShotOcr(!ocr) }
    Hint("Tangkapan layar lama tidak ikut dicatat. Folder yang dibaca: DCIM/Screenshots dan Pictures/Screenshots.")
}

@Composable
private fun LockPage(vm: MainViewModel) {
    val w = Wv
    val ctx = LocalContext.current
    val on by vm.settings.lockOn.collectAsStateWithLifecycle()
    val sec by vm.settings.lockSec.collectAsStateWithLifecycle()
    val secure = (ctx.getSystemService(android.content.Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).isDeviceSecure
    Hint("WorkVault meminta PIN, pola, atau sidik jari HP-mu saat dibuka. Tidak ada kata sandi baru yang perlu diingat. Tangkapan layar boleh, kecuali kamu nyalakan “Blokir tangkapan layar” di bawah.")
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).clickable {
        if (!on && !secure) vm.toast("Atur kunci layar HP dulu (Setelan HP → Keamanan)") else vm.settings.setLockOn(!on)
    }.padding(13.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T("Kunci WorkVault", 14, Bold); T(if (!secure) "HP ini belum punya kunci layar." else if (on) "Aktif" else "Mati", 12.5, color = w.mu) }
        Switch(on && secure)
    }
    if (on) {
        Field("Kunci lagi setelah ditinggalkan") {
            Seg(listOf("30" to "30 dtk", "60" to "1 menit", "300" to "5 menit"), sec.toString(), { s -> vm.settings.setLockSec(s.toInt()) })
        }
        val shot by vm.settings.blockShot.collectAsStateWithLifecycle()
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).clickable { vm.settings.setBlockShot(!shot) }.padding(13.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T("Blokir tangkapan layar", 14, Bold); T(if (shot) "Aktif · layar hitam di daftar aplikasi terbaru & tangkapan layar" else "Mati · tangkapan layar boleh", 12.5, color = w.mu) }
            Switch(shot)
        }
        T("Memilih file atau foto dari WorkVault tidak ikut mengunci selama masih dalam batas waktu di atas.", 12.5, color = w.mu, lineHeight = 18)
    }
}

@Composable
private fun StoragePage(vm: MainViewModel) {
    val w = Wv
    val ctx = LocalContext.current
    val shared by vm.settings.sharedStorage.collectAsStateWithLifecycle()
    val has = com.faracreative.workvault.capture.AutoFolders.hasAccess(ctx)
    val active = shared && has
    val mode by vm.settings.storageMode.collectAsStateWithLifecycle()
    val autoSec by vm.settings.autoSecure.collectAsStateWithLifecycle()
    T("FILE DARI FOLDER WHATSAPP", 12, Bold, w.di, modifier = Modifier.padding(start = 2.dp))
    ListRow("chat", "Catat dulu, amankan nanti (hemat ruang)", "File dari WhatsApp dicatat dan isinya dibaca, tapi baru disalin saat kamu mengamankannya atau saat salah satu kejadian di bawah terjadi.", { vm.settings.setStorageMode("ref") }) { if (mode == "ref") Ic("check", w.pr, 22.dp) else Box(Modifier.size(22.dp)) }
    ListRow("shield", "Langsung amankan semua file", "Setiap file baru langsung disalin ke WorkVault. Paling aman, tapi memakai lebih banyak ruang.", { vm.settings.setStorageMode("copy") }) { if (mode == "copy") Ic("check", w.pr, 22.dp) else Box(Modifier.size(22.dp)) }
    ListRow("check", "Amankan otomatis saat penting", "Disalin otomatis saat dipindah ke folder proyek (bukan Umum), disematkan, diberi tag atau catatan, diberi pengingat, atau datang dari chat yang punya aturan folder.", { vm.settings.setAutoSecure(!autoSec) }) { Switch(autoSec) }
    val sent by vm.settings.watchSent.collectAsStateWithLifecycle()
    ListRow("share", "Sertakan file yang kukirim", "Ikut mencatat folder “Sent” di WhatsApp (file yang kamu kirim ke orang lain). Bawaan mati.", { vm.setWatchSent(!sent) }) { Switch(sent) }
    T("File dari Bagikan, kamera, dan Koneksi PC selalu disalin karena tidak punya file asli yang menetap. File WhatsApp asli tidak pernah dihapus atau dipindah oleh WorkVault.", 12.5, color = w.mu, lineHeight = 18)
    // ---- rapikan salinan lama: file yang dulu disalin padahal aslinya masih ada di WhatsApp
    val scope = rememberCoroutineScope()
    var reclaim by remember { mutableStateOf<com.faracreative.workvault.data.Repo.Reclaim?>(null) }
    var scanning by remember { mutableStateOf(false) }
    T("HEMAT RUANG", 12, Bold, w.di, modifier = Modifier.padding(start = 2.dp, top = 6.dp))
    Hint("Versi lama menyalin semua file. Cari file asli di folder WhatsApp yang cocok dengan salinan lama, lalu hapus salinan yang tidak penting (folder Umum, tanpa sematan, tag, catatan, atau pengingat). Item tetap ada dan membaca file asli.")
    Btn(if (scanning) "Mencari\u2026" else "Cari salinan yang bisa dihemat", {
        scanning = true; scope.launch { reclaim = withContext(Dispatchers.IO) { Repo.scanReclaim() }; scanning = false }
    }, Modifier.fillMaxWidth(), BtnKind.Pri, "refresh", enabled = !scanning)
    reclaim?.let { r ->
        Box2 {
            KV("Salinan punya file asli di WhatsApp", r.withOriginal.toString())
            KV("Bisa dihapus (tidak penting)", r.ids.size.toString() + " file \u00B7 " + Fmt.size(r.bytes), w.ok, true)
        }
        if (r.ids.isNotEmpty()) Btn("Hapus ${r.ids.size} salinan, file tetap di WhatsApp (hemat ${Fmt.size(r.bytes)})", {
            vm.dialog = Dlg.Confirm("Hapus ${r.ids.size} salinan?", "Item tetap ada di daftar dan membaca file asli di WhatsApp. Kalau pengirim menghapus file aslinya nanti, item itu bisa hilang. File WhatsApp tidak disentuh.", "Hapus salinan", true) {
                scope.launch { val n = withContext(Dispatchers.IO) { Repo.reclaim(r.ids) }; vm.toast("$n salinan dihapus, ${Fmt.size(r.bytes)} ruang kembali"); reclaim = null }
            }
        }, Modifier.fillMaxWidth(), BtnKind.Danger, "trash")
        else T("Tidak ada salinan tidak-penting yang bisa dihemat.", 12.5, color = w.mu)
    }
    T("LOKASI SALINAN", 12, Bold, w.di, modifier = Modifier.padding(start = 2.dp, top = 6.dp))
    Hint("Dengan folder terlihat, arsip tersusun rapi di penyimpanan HP: WorkVault/<nama folder proyek>/<berkas>. Memindah atau mengganti nama di WorkVault ikut mengubah berkas salinan itu. File asli di WhatsApp tidak pernah tersentuh.")
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).clickable { vm.setSharedStorage(!shared) }.padding(13.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T("Simpan di WorkVault", 14, Bold); T(if (!has) "Butuh izin “Akses semua file”. Ketuk untuk mengizinkan." else if (active) "Aktif. Berkas terlihat di File Manager." else "Mati. Berkas disimpan di penyimpanan pribadi aplikasi.", 12.5, color = w.mu, lineHeight = 17) }
        Switch(active)
    }
    if (active) {
        Box2 { KV("Lokasi", "WorkVault"); KV("Folder proyek", "WorkVault/<nama folder>"); KV("Sampah", "WorkVault/.Sampah (30 hari)") }
        Btn("Pindahkan semua berkas lama ke sini", { vm.migrateStorage() }, Modifier.fillMaxWidth(), icon = "move")
    }
    T("Jika sebuah berkas dihapus atau dipindah lewat File Manager, item di WorkVault menampilkan “Berkas tidak ditemukan”. Hapus dan pindahkan sebaiknya lewat WorkVault.", 12.5, color = w.mu, lineHeight = 18)
}

@Composable
private fun BackupPage(vm: MainViewModel) {
    val w = Wv
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val items by vm.items.collectAsStateWithLifecycle()
    val tree by vm.settings.syncTree.collectAsStateWithLifecycle()
    val auto by vm.settings.autoBackupDays.collectAsStateWithLifecycle()
    val inc by vm.settings.backupIncludeFiles.collectAsStateWithLifecycle()
    val last by vm.settings.lastBackup.collectAsStateWithLifecycle()
    val msg by vm.settings.lastBackupMsg.collectAsStateWithLifecycle()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u -> if (u != null) vm.setSyncFolder(u) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) vm.restoreFrom(u) }
    val treeLabel = tree?.let { android.net.Uri.decode(android.net.Uri.parse(it).lastPathSegment ?: "").substringAfterLast(':').ifBlank { "Folder pilihan" } }

    Box2 {
        KV("Cadangan terakhir", if (last > 0) Fmt.dateTime(last) else "Belum pernah", if (last > 0) w.ok else w.wa, true)
        if (msg.isNotBlank()) T(msg, 12, color = if (msg.startsWith("Gagal")) w.er else w.mu, lineHeight = 16)
    }
    SectionLabel("Folder tujuan (mis. Google Drive)")
    Hint("Pilih folder di Google Drive (atau folder mana pun). WorkVault menulis Daftar_WorkVault.xlsx (link, nama produk, harga, status) dan Cadangan_WorkVault.zip di sana. Dari PC, buka drive.google.com untuk memantaunya.")
    if (tree != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Ic("cloud", w.pr, 20.dp); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { T(treeLabel ?: "", 14, Bold, maxLines = 1); T("Folder tujuan", 12, color = w.mu) }
        IconBtn("x", { vm.dialog = Dlg.Confirm("Matikan cadangan otomatis?", "WorkVault berhenti menyimpan cadangan ke folder ini. Cadangan yang sudah ada tidak dihapus.", "Matikan", true) { vm.settings.setSyncTree(null); vm.settings.setAutoBackupDays(0); com.faracreative.workvault.work.Jobs.scheduleBackup(ctx) } }, w.mu, desc = "Matikan cadangan otomatis")
    }
    Btn(if (tree == null) "Pilih folder tujuan" else "Ganti folder tujuan", { pick.launch(null) }, Modifier.fillMaxWidth(), if (tree == null) BtnKind.Pri else BtnKind.Normal, "folder")
    if (tree != null) {
        Btn(if (vm.backupBusy) "Mencadangkan…" else "Cadangkan sekarang", { vm.backupNow() }, Modifier.fillMaxWidth(), BtnKind.Pri, "cloud", enabled = !vm.backupBusy)
        Field("Cadangan otomatis") {
            Seg(listOf("0" to "Mati", "1" to "Harian", "7" to "Mingguan"), auto.toString(), { k -> vm.settings.setAutoBackupDays(k.toInt()); com.faracreative.workvault.work.Jobs.scheduleBackup(ctx) })
            T(if (auto == 0) "Mati. Kamu akan diingatkan lewat notifikasi bila cadangan sudah lebih dari 7 hari." else "Berjalan hanya saat HP di-charge dan terhubung Wi-Fi. Kamu diingatkan bila gagal atau tidak berjalan.", 12.5, color = w.mu, lineHeight = 18)
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).clickable { vm.settings.setBackupIncludeFiles(!inc) }.padding(13.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T("Sertakan file di cadangan", 14, Bold); T(if (inc) "Cadangan penuh (ZIP bisa besar)." else "Hanya Excel dan data. Tanpa isi file.", 12.5, color = w.mu) }; Switch(inc)
        }
    }
    SectionLabel("Pulihkan & bagikan")
    Btn("Pulihkan dari cadangan (ZIP)", { restore.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }, Modifier.fillMaxWidth(), icon = "refresh", enabled = !vm.backupBusy)
    T("Pulihkan menggabung ke arsip yang ada. Item kembar tidak digandakan, yang belum ada ditambahkan.", 12.5, color = w.mu, lineHeight = 18)
    Btn(if (busy) "Menyiapkan…" else "Buat cadangan lalu bagikan", {
        busy = true; scope.launch { val f = withContext(Dispatchers.IO) { com.faracreative.workvault.export.BackupManager.buildZip(ctx, true) }; busy = false; Exporter.shareFiles(ctx, listOf(f), "application/zip") }
    }, Modifier.fillMaxWidth(), icon = "download", enabled = !busy)
    Btn("Ekspor semua arsip ke Excel", { vm.openSheet(Sheet.Export(items.map { it.id }, "Semua arsip")) }, Modifier.fillMaxWidth(), icon = "file")
}

@Composable
private fun BatteryPage() {
    val w = Wv
    @Composable fun Pt(title: String, text: String) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.padding(top = 2.dp).size(22.dp).clip(CircleShape).background(w.okbg), Alignment.Center) { Ic("check", w.ok, 13.dp) }
            Column(Modifier.weight(1f)) { T(title, 14, Bold); T(text, 13, color = w.mu, lineHeight = 19) }
        }
    }
    Hint("WorkVault dirancang tanpa layanan yang berjalan terus. Semua pekerjaan digerakkan kejadian dan ditunda bila baterai lemah.")
    Pt("Tidak ada bot 24 jam", "Notifikasi dibaca sistem hanya saat pesan masuk. Aplikasi bangun sekejap, menyimpan link, lalu tidur lagi.")
    Pt("File baru memicu sendiri", "Pemindaian folder dijalankan Android hanya saat ada file baru. Tidak ada pengecekan berkala yang boros.")
    Pt("Pekerjaan berat menunggu baterai cukup", "Membaca isi halaman, OCR, dan cek harga hanya jalan bila baterai tidak lemah. Cek harga harian hanya saat Wi-Fi dan di-charge.")
    Pt("Halaman web dibaca teks saja", "Tanpa gambar dan video, ukuran dibatasi, jadi hemat kuota dan daya.")
    Pt("Koneksi PC mati sendiri", "Server hanya menyala saat sakelar dihidupkan dan berhenti otomatis setelah 10 menit.")
    Pt("Tanpa animasi dan tanpa polling di layar", "Tampilan diam saat tidak disentuh. Tema gelap menghemat lagi di layar OLED.")
}

// ============================================================ Pengingat
@Composable
private fun RemindPage(vm: MainViewModel) {
    val w = Wv
    val list by vm.items.collectAsStateWithLifecycle()
    val rem = list.filter { it.remindAt != null }.sortedBy { it.remindAt }
    val now = System.currentTimeMillis()
    if (rem.isEmpty()) { Hint("Belum ada pengingat. Buka sebuah arsip lalu pilih Pengingat (besok, 3 hari lagi, atau pilih waktu)."); return }
    @Composable fun group(title: String, items: List<Item>, color: androidx.compose.ui.graphics.Color) {
        if (items.isEmpty()) return
        T(title.uppercase(), 12, Bold, color, modifier = Modifier.padding(start = 2.dp, top = 4.dp))
        items.forEach { it ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).clickable { vm.openSheet(Sheet.Detail(it.id)) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Ic("bell", color, 20.dp)
                Column(Modifier.weight(1f)) { T(it.title, 14, Bold, maxLines = 2); T(Fmt.remind(it.remindAt!!) + " \u00B7 " + it.folder, 12.5, color = w.mu, maxLines = 1) }
                Box(Modifier.clip(RoundedCornerShape(9.dp)).background(w.soft).clickable { vm.setRemind(it.id, null) }.padding(horizontal = 10.dp, vertical = 7.dp)) { T("Selesai", 12.5, Bold, w.mu) }
            }
        }
    }
    group("Terlewat", rem.filter { it.remindAt!! < now }, w.er)
    group("Akan datang", rem.filter { it.remindAt!! >= now }, w.wa)
}

// ============================================================ Aturan folder otomatis
@Composable
private fun FolderRulesPage(vm: MainViewModel) {
    val w = Wv
    val rules by vm.settings.folderRules.collectAsStateWithLifecycle()
    Hint("Arsip baru dari chat atau pengirim di bawah otomatis masuk ke folder yang dipilih. Buat aturan dari halaman detail arsip: bagian Folder \u2192 \u201cSelalu simpan dari \u2026 ke folder ini\u201d.")
    if (rules.isEmpty()) T("Belum ada aturan.", 13.5, color = w.mu)
    rules.entries.sortedBy { it.key.lowercase() }.forEach { (k, f) ->
        ListRow("folder", k, "\u2192 $f", { }) { Box(Modifier.clip(RoundedCornerShape(9.dp)).background(w.soft).clickable { vm.settings.removeRule(k) }.padding(horizontal = 10.dp, vertical = 7.dp)) { T("Hapus", 12.5, Bold, w.er) } }
    }
    if (rules.isNotEmpty()) Btn("Terapkan ke arsip yang sudah ada", { vm.applyRules() }, Modifier.fillMaxWidth(), BtnKind.Pri, "move")
}

// ============================================================ Statistik & penyimpanan
@Composable
private fun BarRow(label: String, value: String, frac: Float, color: androidx.compose.ui.graphics.Color) {
    val w = Wv
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { T(label, 13.5, Semi, maxLines = 1, modifier = Modifier.weight(1f)); T(value, 12.5, color = w.mu) }
        Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(w.soft)) { Box(Modifier.fillMaxWidth(frac.coerceIn(0.02f, 1f)).height(7.dp).clip(CircleShape).background(color)) }
    }
}

@Composable
private fun StatsPage(vm: MainViewModel) {
    val w = Wv
    var tick by remember { mutableStateOf(0) }
    val items by produceState<List<Item>>(emptyList(), tick) { value = withContext(Dispatchers.IO) { Repo.dao.activeAll() } }
    val senders by vm.senders.collectAsStateWithLifecycle()
    if (items.isEmpty()) { Hint("Belum ada arsip untuk dihitung."); return }
    val files = items.filter { it.kind == "file" }
    Box2 {
        KV("Total arsip", items.size.toString()); KV("Link", items.count { it.kind == "link" }.toString())
        KV("File", files.size.toString() + " \u00B7 " + Fmt.size(files.sumOf { it.size }))
        KV("Pengingat aktif", items.count { it.remindAt != null }.toString())
    }
    Field("Per folder") {
        val g = items.groupBy { it.folder }.map { (k, v) -> Triple(k, v.size, v.sumOf { it.size }) }.sortedByDescending { it.second }
        val mx = (g.maxOfOrNull { it.second } ?: 1).toFloat()
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) { g.forEach { (k, n, sz) -> BarRow(k, "$n arsip" + if (sz > 0) " \u00B7 " + Fmt.size(sz) else "", n / mx, w.pr) } }
    }
    val ids = items.map { it.id }.toSet()
    val top = senders.filterKeys { it in ids }.values.mapNotNull { l -> l.firstOrNull { s -> s.source != "Folder" }?.name }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(5)
    if (top.isNotEmpty()) Field("Pengirim teratas") {
        val mx = top.first().value.toFloat()
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) { top.forEach { (k, n) -> BarRow(k, "$n arsip", n / mx, w.pu) } }
    }
    Field("6 bulan terakhir") {
        val cal = java.util.Calendar.getInstance()
        val keys = (0 until 6).map { i -> val c = java.util.Calendar.getInstance().apply { add(java.util.Calendar.MONTH, -(5 - i)) }; c.get(java.util.Calendar.YEAR) * 12 + c.get(java.util.Calendar.MONTH) to java.text.SimpleDateFormat("MMM", java.util.Locale("id", "ID")).format(c.time) }
        val cnt = keys.map { (k, l) -> l to items.count { it0 -> cal.timeInMillis = it0.createdAt; cal.get(java.util.Calendar.YEAR) * 12 + cal.get(java.util.Calendar.MONTH) == k } }
        val mx = (cnt.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1).toFloat()
        Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            cnt.forEach { (l, n) -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                T(n.toString(), 11.5, Bold, w.mu)
                Box(Modifier.fillMaxWidth().height((8 + 56 * n / mx).dp).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)).background(if (n > 0) w.pr else w.soft))
                T(l, 11.5, color = w.di)
            } }
        }
    }
    val ctx = LocalContext.current
    var cacheTick by remember { mutableStateOf(0) }
    val cacheSize = remember(cacheTick) { ctx.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }
    Field("Cache sementara") {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(14.dp)).padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) { T(Fmt.size(cacheSize), 15, Bold); T("Sisa berkas ekspor, bagikan, dan pemulihan. Arsipmu tidak terhapus.", 12, color = w.mu, lineHeight = 16) }
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(w.prbg).clickable { ctx.cacheDir.listFiles()?.forEach { it.deleteRecursively() }; cacheTick++; vm.toast("Cache dibersihkan") }.padding(horizontal = 12.dp, vertical = 8.dp)) { T("Bersihkan", 13, Bold, w.pr) }
        }
    }
    val big = files.sortedByDescending { it.size }.take(8)
    if (big.isNotEmpty()) Field("File terbesar") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            big.forEach { f ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(12.dp)).padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { T(f.title, 13.5, Semi, maxLines = 1); T(Fmt.size(f.size) + " \u00B7 " + f.folder, 12, color = w.mu) }
                    Box(Modifier.clip(RoundedCornerShape(9.dp)).background(w.erbg).clickable { vm.trashIds(listOf(f.id)); tick++ }.padding(horizontal = 10.dp, vertical = 7.dp)) { T("Hapus", 12.5, Bold, w.er) }
                }
            }
        }
        T("Hapus memindahkan file ke Sampah (30 hari, bisa dikembalikan).", 12, color = w.mu)
    }
}

// ============================================================ Tentang
@Composable
private fun AboutPage(vm: MainViewModel) {
    val w = Wv
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(76.dp).clip(RoundedCornerShape(24.dp)).background(w.grad), Alignment.Center) { T("W", 40, FontWeight.ExtraBold, w.onpr) }
        T("WorkVault", 22, FontWeight.ExtraBold)
        T("Brankas arsip kerja di HP", 13.5, color = w.mu)
    }
    Box2 {
        KV("Versi", BuildConfig.VERSION_NAME)
        KV("Nomor versi (build)", BuildConfig.VERSION_CODE.toString())
        KV("Paket", BuildConfig.APPLICATION_ID)
        KV("Dibuat oleh", "Fara Creative", w.pr, true)
    }
    ListRow("refresh", "Periksa pembaruan", "Versi sekarang ${BuildConfig.VERSION_NAME}", { vm.openSheet(Sheet.Control("update")) })
    Hint("WorkVault menangkap link dan file kerja dari WhatsApp dan Outlook, menyalinnya ke penyimpanan HP agar tidak hilang saat pesan dihapus, membaca isinya (parser dan OCR di perangkat) supaya bisa dicari, lalu menatanya per folder proyek. Semua data tersimpan di HP-mu. Internet hanya dipakai untuk membaca halaman link yang kamu simpan.")
    val ctx = LocalContext.current
    var crash by remember { mutableStateOf(java.io.File(ctx.filesDir, "crash.txt").takeIf { it.exists() }?.readText()) }
    if (crash != null) {
        Box2 {
            T("Galat terakhir", 13.5, Bold, w.er)
            T(crash!!.take(400), 11.5, color = w.mu, lineHeight = 16)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn("Salin laporan", { copyText(ctx, "Laporan galat WorkVault", crash!!); vm.toast("Laporan disalin") }, Modifier.weight(1f), small = true, icon = "copy")
                Btn("Hapus", { java.io.File(ctx.filesDir, "crash.txt").delete(); crash = null }, Modifier.weight(1f), small = true)
            }
        }
    }
    Hint("Informasi lokasi dan gambar peta: \u00A9 kontributor OpenStreetMap (openstreetmap.org/copyright). Pembacaan teks dari foto memakai ML Kit di perangkat.")
    T("\u00A9 Fara Creative", 12, color = w.di, modifier = Modifier.padding(top = 4.dp))
}

// ============================================================ Geser kiri / kanan
@Composable
private fun SwipePage(vm: MainViewModel) {
    val w = Wv
    val mode by vm.settings.swipeMode.collectAsStateWithLifecycle()
    Hint("Atur apa yang terjadi saat daftar arsip digeser ke kiri atau kanan di Beranda. Pilihan di dropdown dan tab tetap bisa dipakai kapan saja.")
    @Composable fun opt(key: String, icon: String, title: String, sub: String) {
        ListRow(icon, title, sub, { vm.settings.setSwipeMode(key) }) { if (mode == key) Ic("check", w.pr, 22.dp) else Box(Modifier.size(22.dp)) }
    }
    opt("folder", "folder", "Ganti folder", "Geser untuk pindah Semua folder \u2192 folder 1 \u2192 folder 2 \u2026 (bawaan)")
    opt("type", "link", "Ganti Semua / Link / File", "Geser untuk pindah antar tab jenis; folder dipilih lewat dropdown")
    opt("off", "x", "Mati", "Tidak ada geser; daftar hanya bisa digulir naik-turun")
}

// ============================================================ Pembaruan aplikasi
@Composable
private fun UpdatePage(vm: MainViewModel) {
    val w = Wv
    val ctx = LocalContext.current
    val st by com.faracreative.workvault.update.Updater.state.collectAsStateWithLifecycle()
    val auto by vm.settings.autoUpdate.collectAsStateWithLifecycle()
    var installOk by remember { mutableStateOf(com.faracreative.workvault.update.Updater.canInstall(ctx)) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) installOk = com.faracreative.workvault.update.Updater.canInstall(ctx) }
        lifecycle.addObserver(obs); onDispose { lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(Unit) { if (st is com.faracreative.workvault.update.UpdateState.Idle || st is com.faracreative.workvault.update.UpdateState.UpToDate || st is com.faracreative.workvault.update.UpdateState.Error) com.faracreative.workvault.update.Updater.checkAsync(ctx) }
    fun mb(b: Long) = String.format(java.util.Locale("id", "ID"), "%.1f MB", b / 1048576.0)

    Box2 { KV("Versi terpasang", BuildConfig.VERSION_NAME + " (build " + BuildConfig.VERSION_CODE + ")"); KV("Sumber", "github.com/FaraCrea/WorkVault_Release") }
    when (val s = st) {
        is com.faracreative.workvault.update.UpdateState.Checking, is com.faracreative.workvault.update.UpdateState.Idle -> Note("Memeriksa versi terbaru\u2026")
        is com.faracreative.workvault.update.UpdateState.UpToDate -> Note("WorkVault sudah versi terbaru.")
        is com.faracreative.workvault.update.UpdateState.Error -> { Note(s.msg, true); Btn("Coba lagi", { com.faracreative.workvault.update.Updater.checkAsync(ctx) }, Modifier.fillMaxWidth(), icon = "refresh") }
        is com.faracreative.workvault.update.UpdateState.Available -> {
            Box2 {
                T("Versi ${s.info.version} tersedia", 16, FontWeight.ExtraBold, w.pr)
                if (s.info.size > 0) T("Ukuran unduhan ${mb(s.info.size)}", 12.5, color = w.mu)
                if (s.info.notes.isNotBlank()) T(s.info.notes, 13.5, lineHeight = 20)
            }
            Btn("Unduh pembaruan", { com.faracreative.workvault.update.Updater.download(ctx, s.info) }, Modifier.fillMaxWidth(), BtnKind.Pri, "download")
        }
        is com.faracreative.workvault.update.UpdateState.Downloading -> {
            val frac = if (s.total > 0) (s.read.toFloat() / s.total).coerceIn(0f, 1f) else 0f
            Box2 {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { T("Mengunduh versi ${s.info.version}", 14.5, Bold); T((frac * 100).toInt().toString() + "%", 14.5, FontWeight.ExtraBold, w.pr) }
                Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(w.soft)) { Box(Modifier.fillMaxWidth(frac.coerceAtLeast(0.01f)).height(12.dp).clip(CircleShape).background(w.grad)) }
                T(mb(s.read) + if (s.total > 0) " dari " + mb(s.total) else "", 12.5, color = w.mu)
            }
            Btn("Batal", { com.faracreative.workvault.update.Updater.cancel(s.info) }, Modifier.fillMaxWidth(), small = true)
        }
        is com.faracreative.workvault.update.UpdateState.Ready -> {
            Note("Unduhan selesai dan sidik jari berkas cocok. Ketuk Pasang, lalu setujui di layar Android.")
            if (!installOk) Hint("Android meminta izin sekali: izinkan WorkVault memasang aplikasi. Setelah itu kembali ke sini dan ketuk Pasang.")
            Btn(if (installOk) "Pasang versi ${s.info.version}" else "Izinkan pemasangan", {
                if (installOk) try { ctx.startActivity(com.faracreative.workvault.update.Updater.installIntent(ctx, s.file)) } catch (e: Exception) { vm.toast("Tidak bisa membuka pemasang: " + e.message) }
                else try { ctx.startActivity(com.faracreative.workvault.update.Updater.permissionIntent(ctx)) } catch (_: Exception) {}
            }, Modifier.fillMaxWidth(), BtnKind.Pri, "download")
        }
    }
    ListRow("refresh", "Cek otomatis", "Memeriksa 1x sehari lewat Wi-Fi dan memberi tahu bila ada versi baru", { vm.settings.setAutoUpdate(!auto) }) { Switch(auto) }
    if (st !is com.faracreative.workvault.update.UpdateState.Downloading) Btn("Periksa sekarang", { com.faracreative.workvault.update.Updater.checkAsync(ctx) }, Modifier.fillMaxWidth(), small = true, icon = "refresh")
    T("Pembaruan memakai tanda tangan yang sama, jadi arsip dan pengaturanmu tetap ada. Android selalu meminta persetujuanmu sebelum memasang.", 12.5, color = w.mu, lineHeight = 18)
}
