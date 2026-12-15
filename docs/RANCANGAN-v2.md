# WorkVault — Rancangan v2

Mockup interaktif: `workvault-mockup-v2.html` (1 file, tanpa CDN, tanpa localStorage, data di memori).
Menu **Lainnya → Panel demo** mensimulasikan pesan masuk, pesan dihapus pengirim, dan harga naik.

## Prinsip desain
1. **Tangkap otomatis, rapikan sekali ketuk.** Pengguna tidak disuruh mengurus apa-apa di depan; hasil tangkapan menunggu di Kotak Masuk.
2. **Tidak ada aksi yang tak bisa dibatalkan tanpa peringatan.** Hapus = Sampah 30 hari + Batalkan. Hapus jejak pengirim = konfirmasi.
3. **Jujur soal data.** Harga hasil hitung ditandai "Estimasi"; hasil baca halaman ditandai "Dibaca dari halaman". PPN tidak di-hardcode.
4. **Satu tangan.** Aksi utama di bawah, target sentuh >= 44px, teks >= 12px.
5. **Jalan walau tangkapan otomatis meleset.** Share Target jadi jalur utama yang andal.

## Perubahan dari prototipe awal

| # | Awal | v2 | Alasan |
|---|---|---|---|
| 1 | 3 tombol nav, Pindai di tengah | 5 slot: Beranda, Arsip, **+**, Cari, Lainnya | Cari jadi layar sendiri; PC & pengaturan tidak menumpuk |
| 2 | Semua langsung masuk daftar | **Kotak Masuk** + saran folder + "Simpan semua sesuai saran" | Folder rapi tanpa kerja manual |
| 3 | 2 baris filter di atas | Arsip = grid folder, lalu filter tipe di dalam folder | Layar tidak penuh |
| 4 | "Jadikan File Mandiri" permanen | **Kirim bersih** (tidak mengubah arsip) + hapus jejak permanen hanya dengan konfirmasi | Hindari salah pencet |
| 5 | Tombol mata teks panjang | Mata di bar atas, selalu terlihat di semua layar | Aman saat layar dilihat orang |
| 6 | Pencarian satu kolom di header | Layar Cari: riwayat, saran, **"cocok di: isi halaman/OCR/pengirim"** + potongan teks | Pengguna paham kenapa hasil muncul |
| 7 | Harga 11% tetap | Sumber angka diberi label, tarif dari halaman, grafik riwayat harga, **Salin ringkasan** untuk chat | Akurat, dan hemat waktu lapor |
| 8 | Kartu berisi 3 tombol | Kartu bersih: ketuk = detail, ikon kirim saja | Kurang ramai |
| 9 | Tidak ada status | Baru / Diproses / Selesai + pengingat 1 ketukan; Beranda menampilkan "Perlu ditindaklanjuti" | Arsip jadi alat kerja |
| 10 | Tidak ada layar Sampah | Layar Sampah (pulihkan / hapus permanen) | Janji 30 hari terpenuhi |
| 11 | Tidak ada kontrol sumber | **Aturan sumber**: izin/abaikan per kontak & grup, kata kunci, mode penyaringan | Tidak menangkap sampah grup |
| 12 | Tidak ada kesehatan sistem | **Kesehatan penangkapan** + panduan awal 3 langkah (izin notifikasi, folder, baterai) | Penangkapan sering mati diam-diam di HP Xiaomi/Oppo/Samsung |
| 13 | Server PC tanpa pengaman | Kode sekali pakai + QR + hitung mundur 10 menit + mati otomatis | Aman di Wi-Fi kantor |
| 14 | Tambah = 3 tab | Lembar Tambah: deteksi link di clipboard, tip Share Target, 4 pilihan besar | Lebih cepat |
| 15 | Deteksi file kembar tidak terlihat | Detail menampilkan "dikirim 2x, fisik hanya sekali" + riwayat semua pengirim | Nilai fitur dedup terlihat |
| 16 | Bug tanda petik di nama folder; highlight rusak oleh `&` | Event delegation + highlight dari teks mentah | Diperbaiki |

## Alur utama

**A. Penangkapan** — Share Target (utama) / notifikasi WA & Outlook / pantau folder file / impor chat .txt / input manual
→ lolos **Aturan sumber** → salin fisik + SHA-256 (kembar = tautkan riwayat) → **Kotak Masuk** → ketuk "Simpan ke <saran>" → Arsip.
Pengindeksan teks (OCR, isi halaman) berjalan terpisah di WorkManager, tidak menghalangi tampilnya item.

**B. Dipakai kerja** — Cari (sampai isi) → Detail → Kirim bersih / Salin ringkasan harga → atur status + pengingat.

**C. Perawatan** — Cek harga harian (Wi-Fi + charge), Kesehatan penangkapan, Sampah, cadangan Drive (opsional).

## Rekomendasi teknis (untuk versi asli)
- Kotlin + Jetpack Compose; Room + SQLite FTS (FTS4 di Room, FTS5 lewat SQLite requery bila perlu).
- File WhatsApp: SAF (pilih folder sekali) + trigger konten lewat JobScheduler/WorkManager, bukan observer yang hidup terus.
- INAPROC: cari JSON/meta dulu, WebView hanya cadangan. Baca tarif PPN dari halaman.
- Server PC: server HTTP ringan (mis. NanoHTTPD), token sekali pakai, otomatis berhenti.
- Onboarding wajib mengarahkan pengecualian baterai; deteksi `requestRebind` untuk NotificationListener.

## Urutan pembangunan
1. Share Target + notifikasi + Room/FTS + Beranda/Kotak Masuk/Cari
2. Klon file + SHA-256 + Sampah + status/pengingat + folder
3. Parser INAPROC & Maps + cek harga berkala
4. OCR + ekstraksi dokumen + impor chat
5. Koneksi PC + cadangan Drive

## Belum diputuskan
- Mode terang (sekarang gelap saja, sesuai permintaan awal).
- Nama pengirim pada "Kirim bersih" untuk link: hanya link, tanpa teks tambahan.
