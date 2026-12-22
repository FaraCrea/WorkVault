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

/**
 * Kartu keamanan di atas daftar (1.15): hanya muncul bila ada file yang belum diamankan.
 * Satu kalimat masalah, satu kalimat akibat, satu tombol. Tidak ada angka statistik yang membingungkan.
 */
@Composable
fun VaultHero(vm: MainViewModel, all: List<Item>, states: Map<Long, String>) {
    val w = Wv
    val wa = remember(states) { states.values.count { it == "wa" } }
    if (wa == 0) return
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(w.card).background(w.sheen).border(1.dp, w.gold.copy(alpha = .35f), shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(w.grad), Alignment.Center) { Ic("shield", w.onpr, 21.dp) }
            Column(Modifier.weight(1f)) {
                T("$wa file belum diamankan", 16.5, FontWeight.ExtraBold, maxLines = 1)
                T("Masih hanya ada di WhatsApp", 12.5, Semi, w.gold, maxLines = 1)
            }
        }
        T("Kalau chat atau medianya dihapus, file ikut hilang. Amankan supaya WorkVault menyimpan salinannya sendiri.", 13, color = w.mu, lineHeight = 19)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Amankan sekarang", { vm.secureAll(states.filterValues { it == "wa" }.keys) }, Modifier.weight(1f), BtnKind.Pri, icon = "shield", small = true)
            Btn("Lihat dulu", { vm.clearFilters(); vm.stateFilter = "wa" }, Modifier.weight(1f), small = true)
        }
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
        WayRow("3", "chat", "Impor chat lama", "Ekspor chat grup dari WhatsApp, lalu impor di sini. Semua link lama ikut masuk.") { vm.addTab = "chat"; vm.sheet = Sheet.Add }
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
        "Ketuk tombol di bawah, lalu izinkan akses notifikasi.",
        "Setiap link yang masuk lewat WhatsApp, WhatsApp Business, atau Outlook langsung tercatat beserta pengirimnya.",
        "Mau memilih grup atau orang tertentu saja? Buka Pengaturan › Pengaturan lanjutan › Aturan link.",
    ), "Atur izin sekarang") { vm.openSheet(Sheet.Onboard) }
    GuideBlock("folder", "Ambil file dari folder WhatsApp", listOf(
        "Ketuk tombol di bawah, lalu Deteksi folder WhatsApp otomatis.",
        "File PDF, Word, Excel, dan lainnya yang kamu terima otomatis masuk ke daftar.",
        "Tombol Amankan menyimpan salinan sendiri supaya file tidak ikut hilang saat chat dihapus.",
    ), "Atur folder WhatsApp") { vm.openSheet(Sheet.Control("watch")) }
    GuideBlock("chat", "Impor link dari chat lama", listOf(
        "Di WhatsApp, buka grup, ketuk nama grup, pilih Ekspor chat, tanpa media.",
        "Pilih WorkVault sebagai tujuan, atau ketuk Simpan lalu Impor link dari chat lama.",
        "Semua link lama di grup itu masuk sekaligus.",
    ), "Buka Impor") { vm.addTab = "chat"; vm.openSheet(Sheet.Add) }
    GuideBlock("search", "Mencari lagi", listOf(
        "Ketuk kotak Cari di atas Beranda, lalu ketik kata apa saja: nama file, isi PDF, nama pengirim, atau nama grup.",
        "Pilih Semua, File, atau Link. Ketuk Saring untuk memilih tanggal, pengirim, jenis file, atau folder.",
        "Ketuk Folder di bawah untuk melihat isi satu folder saja. Ketuk ⋯ di samping folder untuk mengekspor, mengganti nama, atau menghapusnya.",
    ))
    GuideBlock("open", "Membuka, mengirim, dan merapikan", listOf(
        "Di setiap kartu ada tombol Buka dan Kirim.",
        "Ketuk titik tiga di kanan kartu untuk catatan, ubah nama, pindah folder, sematkan, atau hapus.",
        "Ketuk kartunya untuk melihat semua keterangan, pengingat, dan harga.",
    ))
    GuideBlock("select", "Memilih banyak sekaligus", listOf(
        "Tekan lama satu kartu sampai muncul tanda centang.",
        "Ketuk kartu lain untuk ikut memilih.",
        "Di bawah muncul Kirim, Pindah, Hapus, dan Lainnya (sematkan, tag, ekspor, bandingkan harga, kirim ke PC).",
    ))
    GuideBlock("pc", "Buka dari laptop", listOf(
        "Ketuk Ke PC di bawah, lalu Nyalakan. HP dan laptop harus di Wi-Fi yang sama.",
        "Ketik alamat yang tampil di browser laptop, masukkan PIN 6 angka.",
        "Dari laptop kamu bisa cari, unduh, unggah, dan rapikan arsip.",
    ), "Buka Koneksi PC") { vm.openSheet(Sheet.Pc) }
    GuideBlock("cloud", "Jaga data tetap aman", listOf(
        "Buat cadangan berkala di Cadangan & sinkron, sertakan file.",
        "Simpan file cadangan di Google Drive atau laptop.",
        "Barang yang dihapus masuk Sampah dulu selama 30 hari.",
    ), "Buka Cadangan") { vm.openSheet(Sheet.Control("backup")) }
    T("Ada link atau file yang tidak masuk? Buka Pengaturan (ikon roda gigi di kanan atas), lalu Cek apakah WorkVault bekerja.", 12.5, color = w.di, lineHeight = 18)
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
