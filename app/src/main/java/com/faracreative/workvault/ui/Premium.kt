package com.faracreative.workvault.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.faracreative.workvault.data.Item
import java.util.Calendar

/*
 * Tampilan premium 1.15: kartu ringkasan brankas di Beranda, sambutan untuk pengguna baru,
 * tombol Simpan di tengah navigasi bawah, dan halaman Panduan berbahasa awam.
 * Semua komponen di sini hanya membaca data yang sudah ada dan memanggil fungsi yang sudah ada.
 */

fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 4..10 -> "Selamat pagi"
    in 11..14 -> "Selamat siang"
    in 15..17 -> "Selamat sore"
    else -> "Selamat malam"
}

/** Kartu ringkasan di atas daftar: berapa yang tersimpan, berapa yang sudah aman, dan satu tombol untuk mengamankan sisanya. */
@Composable
fun VaultHero(vm: MainViewModel, all: List<Item>, states: Map<Long, String>) {
    val w = Wv
    val links = remember(all) { all.count { it.kind == "link" } }
    val files = all.size - links
    val safe = remember(states) { states.values.count { it == "safe" } }
    val wa = remember(states) { states.values.count { it == "wa" } }
    val lost = remember(states) { states.values.count { it == "lost" } }
    val fileTotal = safe + wa + lost
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(w.card).background(w.sheen).border(1.dp, w.gold.copy(alpha = .35f), shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(w.grad), Alignment.Center) { Ic("shield", w.onpr, 22.dp) }
            Column(Modifier.weight(1f)) {
                T(greeting(), 12.5, Semi, w.mu)
                T("Brankas kamu", 19, FontWeight.ExtraBold, maxLines = 1)
            }
            Box(Modifier.clip(CircleShape).background(w.gold.copy(alpha = .14f)).padding(horizontal = 10.dp, vertical = 4.dp)) { T("${all.size} arsip", 12, Bold, w.gold) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroStat("link", "Link", links.toString(), w.pr, Modifier.weight(1f)) { vm.clearFilters(); vm.typeFilter = "link" }
            HeroStat("file", "File", files.toString(), w.pr, Modifier.weight(1f)) { vm.clearFilters(); vm.typeFilter = "file" }
            HeroStat("check", "Aman", safe.toString(), w.ok, Modifier.weight(1f)) { vm.clearFilters(); vm.typeFilter = "file"; vm.stateFilter = "safe" }
        }
        if (fileTotal > 0) {
            // Bilah kemajuan: bagian file yang sudah punya salinan sendiri (tidak hilang bila chat WhatsApp dihapus).
            val frac = safe.toFloat() / fileTotal
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(w.soft2)) {
                    if (frac > 0f) Box(Modifier.fillMaxWidth(frac).height(8.dp).clip(CircleShape).background(w.grad))
                }
                T(
                    when {
                        wa == 0 && lost == 0 -> "Semua file sudah punya salinan sendiri. Aman walau chat WhatsApp dihapus."
                        wa > 0 -> "$wa file masih hanya ada di folder WhatsApp. Kalau chat atau medianya dihapus, file ikut hilang."
                        else -> "$lost file sudah tidak ada di HP. Catatannya masih tersimpan."
                    }, 12.5, color = w.mu, lineHeight = 18,
                )
            }
        }
        if (wa > 0) {
            Btn("Amankan $wa file sekarang", { vm.secureAll(states.filterValues { it == "wa" }.keys) }, Modifier.fillMaxWidth(), BtnKind.Pri, icon = "shield", small = true)
        }
    }
}

@Composable
private fun HeroStat(icon: String, label: String, value: String, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    val w = Wv
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(w.s1.copy(alpha = if (w.dark) .55f else .85f)).border(1.dp, w.bd, RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Ic(icon, tint, 14.dp); T(label, 11.5, Semi, w.mu, maxLines = 1) }
        T(value, 18, FontWeight.ExtraBold, w.tx, maxLines = 1)
    }
}

/** Sambutan saat brankas masih kosong: tiga cara menyimpan dari WhatsApp, dijelaskan dengan bahasa sehari-hari. */
@Composable
fun WelcomeEmpty(vm: MainViewModel) {
    val w = Wv
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val shape = RoundedCornerShape(22.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(w.card).background(w.sheen).border(1.dp, w.gold.copy(alpha = .35f), shape).padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(62.dp).clip(RoundedCornerShape(20.dp)).background(w.grad), Alignment.Center) { Ic("shield", w.onpr, 30.dp) }
            T("Selamat datang di WorkVault", 19, FontWeight.ExtraBold, align = TextAlign.Center)
            T("Tempat aman untuk semua link dan file kerja dari WhatsApp. Sekali simpan, mudah dicari, tidak hilang walau chat dihapus.", 13.5, color = w.mu, align = TextAlign.Center, lineHeight = 20)
        }
        SectionLabel("3 cara menyimpan")
        WayRow("1", "share", "Bagikan dari WhatsApp", "Tekan lama pesan, file, atau link, pilih Bagikan, lalu pilih WorkVault.") { vm.openSheet(Sheet.Control("guide")) }
        WayRow("2", "bell", "Tangkap otomatis", "Izinkan WorkVault membaca notifikasi WhatsApp. Link yang masuk langsung tercatat.") { vm.openSheet(Sheet.Onboard) }
        WayRow("3", "chat", "Impor chat lama", "Ekspor chat grup dari WhatsApp, lalu impor di sini. Semua link lama ikut masuk.") { vm.addTab = "folder"; vm.sheet = Sheet.Add }
        Btn("Atur dalam 3 langkah", { vm.openSheet(Sheet.Onboard) }, Modifier.fillMaxWidth(), BtnKind.Pri, icon = "sparkle")
    }
}

@Composable
private fun WayRow(num: String, icon: String, title: String, sub: String, onClick: () -> Unit) {
    val w = Wv
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(w.prbg), Alignment.Center) { Ic(icon, w.pr, 20.dp) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                T(num, 11, Bold, w.gold); T(title, 14.5, Bold)
            }
            T(sub, 12.5, color = w.mu, lineHeight = 18)
        }
        Ic("chev", w.di, 18.dp)
    }
}

/** Tombol Simpan di tengah navigasi bawah: bulat, gradasi, paling mudah dijangkau jempol. */
@Composable
fun SaveFab(on: Boolean, onClick: () -> Unit) {
    val w = Wv
    Column(Modifier.width(76.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(w.grad).border(2.dp, w.gold.copy(alpha = if (on) .9f else .45f), CircleShape), Alignment.Center) { Ic("plus", w.onpr, 24.dp) }
        T("Simpan", 11.5, Bold, if (on) w.pr else w.mu, maxLines = 1)
    }
}

/** Panduan berbahasa awam: setiap cara pakai dijelaskan langkah demi langkah, dengan tombol langsung ke tempatnya. */
@Composable
fun GuidePage(vm: MainViewModel) {
    val w = Wv
    Note("WorkVault menyimpan link dan file kerja dari WhatsApp ke satu tempat yang rapi. Yang tersimpan bisa dicari, diberi folder, dan tetap ada walau chat atau media WhatsApp dihapus.")
    GuideBlock("share", "Simpan dari WhatsApp (paling mudah)", listOf(
        "Di WhatsApp, tekan lama pesan, link, atau file.",
        "Ketuk ikon Bagikan (panah), lalu pilih WorkVault.",
        "Selesai. Muncul tulisan Tersimpan, dan arsipnya ada di Beranda.",
    ))
    GuideBlock("bell", "Tangkap link otomatis dari notifikasi", listOf(
        "Buka Panduan awal, lalu izinkan akses notifikasi.",
        "Setiap link yang masuk lewat WhatsApp, WhatsApp Business, atau Outlook langsung tercatat beserta pengirimnya.",
        "Atur siapa saja yang ditangkap di Aturan link.",
    ), "Buka Panduan awal") { vm.openSheet(Sheet.Onboard) }
    GuideBlock("folder", "Ambil file dari folder WhatsApp", listOf(
        "Tambahkan folder WhatsApp Documents di Folder pantauan.",
        "File PDF, Word, Excel, dan lainnya yang kamu terima otomatis masuk ke daftar.",
        "Tombol Amankan membuat salinan sendiri supaya file tidak ikut hilang saat chat dihapus.",
    ), "Atur folder pantauan") { vm.sheet = Sheet.Control("watch") }
    GuideBlock("chat", "Impor link dari chat lama", listOf(
        "Di WhatsApp, buka grup, ketuk nama grup, pilih Ekspor chat, tanpa media.",
        "Pilih WorkVault sebagai tujuan, atau buka Simpan lalu tab Folder.",
        "Semua link lama di grup itu masuk sekaligus.",
    ), "Buka Impor") { vm.addTab = "folder"; vm.sheet = Sheet.Add }
    GuideBlock("search", "Mencari lagi", listOf(
        "Ketuk Cari, ketik kata apa saja: nama file, isi PDF, nama pengirim, atau nama grup.",
        "Pakai filter Tanggal, Pengirim, Jenis, dan Folder untuk mempersempit.",
        "Geser kiri atau kanan di Beranda untuk berpindah folder.",
    ))
    GuideBlock("pc", "Buka dari laptop", listOf(
        "Ketuk Koneksi PC, lalu Nyalakan. HP dan laptop harus di Wi-Fi yang sama.",
        "Ketik alamat yang tampil di browser laptop, masukkan PIN 6 angka.",
        "Dari laptop kamu bisa cari, unduh, unggah, dan rapikan arsip.",
    ), "Buka Koneksi PC") { vm.sheet = Sheet.Pc }
    GuideBlock("cloud", "Jaga data tetap aman", listOf(
        "Buat cadangan berkala di Cadangan & sinkron, sertakan file.",
        "Simpan file cadangan di Google Drive atau laptop.",
        "Barang yang dihapus masuk Sampah dulu selama 30 hari.",
    ), "Buka Cadangan") { vm.sheet = Sheet.Control("backup") }
    T("Butuh bantuan lain? Ketuk logo W di kiri atas untuk melihat kesehatan penangkapan.", 12.5, color = w.di, lineHeight = 18)
}

@Composable
private fun GuideBlock(icon: String, title: String, steps: List<String>, action: String? = null, onAction: (() -> Unit)? = null) {
    val w = Wv
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(w.card).border(1.dp, w.bd, RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(w.prbg), Alignment.Center) { Ic(icon, w.pr, 19.dp) }
            T(title, 14.5, Bold, modifier = Modifier.weight(1f))
        }
        steps.forEachIndexed { i, s ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(w.gold.copy(alpha = .16f)), Alignment.Center) { T("${i + 1}", 11, Bold, w.gold) }
                T(s, 13, color = w.tx, modifier = Modifier.weight(1f), lineHeight = 19)
            }
        }
        if (action != null && onAction != null) Btn(action, onAction, Modifier.fillMaxWidth(), small = true)
    }
}
