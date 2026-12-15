# WorkVault — Revisi tertunda

Status: **dicatat, belum dikerjakan.** Tunggu pesan "kerjakan" dari user.
Dicatat: 2026-11-12. Basis: `workvault-mockup-v4.html` (tampilan v3 + sistem tema).

## Disetujui user

| # | Fitur | Gambaran singkat |
|---|---|---|
| 1 | **Bandingkan harga INAPROC** | Pilih 2–4 produk, tampil berdampingan: harga sebelum PPN, PPN, total, TKDN, penyedia, selisih. Tandai yang termurah. |
| 3 | **Pilih banyak item** | Tekan lama untuk masuk mode pilih. Aksi massal: pindah folder, kirim bersih, ubah status, hapus ke Sampah. Tombol Bandingkan (#1) muncul di bar ini. |
| 4 | **Ekspor per folder** | Folder proyek jadi ZIP; daftar harga INAPROC jadi Excel/CSV. Pilihan "kirim bersih" (tanpa pengirim dan metadata). |
| 6 | **Pin / favorit** | Item yang di-pin tampil di bagian atas Beranda dan bisa difilter. |
| 9 | **Pratinjau PDF dan foto** | Lihat isi di dalam aplikasi tanpa pindah ke aplikasi lain; teks hasil OCR bisa disalin. |
| 10 | **Ukuran huruf** | Kecil / Normal / Besar di Pengaturan, ikut mengubah semua teks. |

## Tidak diambil (belum, bisa diminta lagi)
- #2 Kunci aplikasi (sidik jari/PIN)
- #5 Catatan dan tag per item
- #7 Peringatan harga sesuai batas
- #8 Pengingat jadi notifikasi sungguhan

## Catatan desain
- Mode pilih (#3) jadi pintu masuk untuk #1 dan #4, jadi urutan kerja: #3 → #1 → #4.
- #10 cukup satu variabel skala huruf di CSS; mudah.
- Tema tetap 6 pilihan + Otomatis; Segar (terang, hijau) bawaan.
- Aturan prototipe: 1 file HTML mandiri, tanpa CDN, tanpa localStorage.

## Revisi baru — SELESAI di v1.1.0 (13 Nov 2026)
| # | Permintaan | Catatan rancangan |
|---|---|---|
| 11 | **Folder induk fisik** `WorkVault/<folder proyek>/<file>` yang kelihatan di File Manager | Pindahkan penyimpanan dari `filesDir/vault` (tersembunyi) ke `Documents/WorkVault/` (butuh izin Akses semua file, sudah dipakai). Pindah folder di aplikasi = pindah berkas fisik. Perlu migrasi file lama + hash tetap untuk dedup. Risiko: file bisa dihapus/diubah pengguna lewat File Manager → perlu cek berkas hilang. |
| 12 | Label pengirim file dari folder: jangan tampil nama folder sebagai "pengirim" | Ganti jadi "Pengirim tidak diketahui · dari folder WhatsApp Documents" bila tidak ada petunjuk dari notifikasi. |
| 13 | Link lama di WhatsApp kosong di aplikasi | WhatsApp tidak membuka riwayat chat. Link lama hanya bisa lewat Ekspor Chat (.txt). Tambah panduan "Impor semua grup" + pengingat di Beranda saat belum ada link. |

## Revisi tambahan — SELESAI kecuali #18 (butuh contoh link)
| # | Permintaan | Rancangan |
|---|---|---|
| 14 | **Pulihkan cadangan** ZIP (HP baru / pasang ulang) | Tombol Pulihkan di Cadangan & ekspor; gabung tanpa menimpa (dedup hash + normUrl). |
| 15 | **Sinkron ke Drive lewat folder pilihan (SAF)** | Pilih folder Google Drive sekali; tulis `Daftar_WorkVault.xlsx` (link, nama produk, merek, penyedia, DPP, PPN, total, status, folder, tanggal) + `Cadangan.zip`. Tanpa OAuth. Hanya saat di-charge + Wi-Fi. |
| 16 | **Cadangan otomatis + pengingat** | Pilihan: Mati / harian / mingguan. Pengingat notifikasi bila cadangan terakhir lebih lama dari N hari atau gagal. Tampilkan "Cadangan terakhir". |
| 17 | **Cek harga otomatis bisa diatur** | Pilihan: Mati / 12 jam / 1 hari / 3 hari / 1 minggu (+ "sekitar jam X"). Syarat Wi-Fi saja dan hanya di-charge bisa dimatikan. Tombol "Cek semua harga sekarang" (manual) dengan hasil "N berubah". Bawaan: 3 hari. |
| 18 | Parser tambahan untuk situs lain | Per situs, butuh contoh link. Situs JS berat / anti-bot (Tokopedia, Shopee) belum tentu bisa. |
| 19 | Impor banyak chat `.txt` sekaligus dari dalam aplikasi | Pemilih berkas ganda. |

## Desain Beranda v5 (13 Nov 2026) — mockup `workvault-mockup-v5.html`, tunggu persetujuan
- Tab tetap 3 (Semua · Link · File), tanpa geser; hapus "Perlu Tindak"/Disematkan/Harga Berubah dari tab.
- Satu baris filter: Tanggal ▾ · Pengirim ▾ · Folder ▾ (kanan). Folder = dropdown (+ Folder baru, Kelola folder).
- Geser kiri/kanan area utama = pindah folder (Semua → tiap folder), label folder ikut berganti, transisi mulus.
- Kartu ringkas: tanggal di pojok kanan atas, tanpa status; bawah: pengirim · folder + ikon kirim/catatan/nama.
- Status tindak lanjut: pengaturan global on/off (bawaan mati).

## Desain "Asli WA vs Aman" (14 Nov 2026) — mockup `workvault-mockup-v6.html`, TUNGGU PERSETUJUAN, belum dibangun
Usul pengguna: semua file/link dibaca dari WhatsApp dulu (tanpa duplikat). Duplikat hanya bila diamankan -> salinan di /WorkVault (bebas dipindah/dihapus). Hapus salinan saat file WA masih ada -> kembali membaca asli WA. Item yang belum diamankan lalu dihapus/dipindah -> dialog "duplikat dulu / lanjut tanpa duplikat". Berlaku juga untuk link. Penanda: "Asli WhatsApp" (kuning putus-putus) / "Aman" (hijau) / "Asli hilang" (merah). File sama dari banyak pengirim = satu arsip + "Dikirim N orang" + daftar pengirim.
Usul tambahan saya: pemicu auto-amankan (pindah ke folder proyek, sematkan, tag/catatan, pengingat, grup bertanda), file dari Bagikan/kamera/PC selalu disalin, peringatan merah bila asli hilang, strip "N item masih asli WhatsApp".
Teknis: kolom origPath + status per item; hanya file dari folder pantauan yang bisa 'referensi saja'.
