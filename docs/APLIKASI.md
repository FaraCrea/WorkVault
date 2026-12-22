# WorkVault — Aplikasi Android (Kotlin + Jetpack Compose)

Brankas arsip kerja di HP: menangkap link & file dari WhatsApp/Outlook, menyalinnya ke penyimpanan sendiri,
membaca isinya (OCR & parser) supaya bisa dicari offline, dan mengelolanya per folder proyek.

- Paket: `com.faracreative.workvault` · minSdk 26 (Android 8) · targetSdk 34
- Build: `./gradlew assembleDebug` (APK di `app/build/outputs/apk/debug/`). Rilis: `assembleRelease` (R8 aktif).
  Env: `GRADLE_USER_HOME=D:\Claude\gradle_home`, `ANDROID_HOME=D:\Android\Sdk`, JDK 21.
- Data tidak keluar dari HP. Satu-satunya akses internet: membaca halaman link yang disimpan (teks saja).

## Alur

```
Share (jalur utama) ─┐
Notifikasi WA/Outlook ┼─► Aturan sumber ─► salin fisik + SHA-256 (kembar = tautkan pengirim) ─► Room (SQLite)
Folder pantauan (SAF) ┤                                                                          │
Impor chat .txt       ┘                                                       WorkManager (baterai tidak lemah)
                                                                              ├ parser INAPROC / Maps / Web
                                                                              ├ OCR ML Kit (foto, PDF) & ekstraksi docx/xlsx/pptx
                                                                              └ indeks FTS4 (pencarian offline, awalan kata)
```

## Fitur
- **Penangkapan**: Share Target (teks/link/file/banyak file), `NotificationListenerService` (WA, WA Business, Outlook),
  pemantau folder lewat izin folder SAF dengan pemicu kejadian MediaStore (bukan polling), impor Ekspor Chat WhatsApp,
  input manual (tempel link, kamera/galeri → OCR, pilih file).
- **Aturan sumber**: aplikasi on/off, izinkan/abaikan per kontak & grup (sumber baru tercatat otomatis), mode kata kunci.
- **Anti-hapus & anti-kembar**: file disalin ke `filesDir/vault`; hash SHA-256; link dinormalisasi (utm/fbclid dibuang).
- **Parser**: INAPROC (DPP, tarif PPN dihitung dari data halaman — bukan di-hardcode, TKDN, merek, penyedia),
  Google Maps (nama, koordinat, alamat/rating bila terbaca), web umum (judul + teks halaman → indeks).
- **Cek harga INAPROC**: harian (hanya Wi-Fi + di-charge + baterai tidak lemah) atau tombol manual; lencana & notifikasi
  "Harga berubah", riwayat harga + grafik.
- **Organisasi**: folder proyek, status Baru/Diproses/Selesai (ketuk chip), pengingat (notifikasi sungguhan),
  sematkan, mandiri, Sampah 30 hari + Batalkan.
- **Pilih banyak item**: tekan lama → pindah, status, kirim, bandingkan, ekspor, hapus, sematkan.
- **Bandingkan harga INAPROC** (2–4 produk): sebelum PPN, PPN, total, selisih, termurah; bagikan ringkasan / ekspor Excel.
- **Ekspor**: ZIP per folder/pilihan (+daftar.csv, daftar-link.txt), Excel `.xlsx`, CSV, cadangan lengkap ZIP.
- **Kirim bersih**: tanpa nama pengirim; foto JPEG tanpa EXIF/GPS, dokumen Office tanpa nama penulis. (PDF apa adanya.)
- **Pratinjau**: PDF (PdfRenderer), foto (zoom), teks hasil OCR yang bisa disalin.
- **Koneksi PC**: server HTTP lokal, PIN 6 digit, mati otomatis 15 menit tanpa aktivitas (diperpanjang saat dipakai); "Ingat PC ini" opsional, kedaluwarsa 30 hari; unggah file dari PC / unduh dari HP.
- **Tampilan**: 6 tema (Segar hijau terang = bawaan, Langit, Kertas, Malam, Hutan, Senja) + Otomatis; ukuran huruf 4 tingkat.

## Hemat baterai (desain, bukan sekadar niat)
| Hal | Cara |
|---|---|
| Tidak ada bot/layanan 24 jam | Listener notifikasi dikelola sistem; tidak ada foreground service kecuali Koneksi PC |
| File baru | `WorkManager` + content-URI trigger MediaStore (jeda 20 dtk, batas 3 mnt) — Android yang membangunkan |
| Cadangan pemicu | Pemindaian periodik hanya tiap 6 jam, syarat baterai tidak lemah |
| Pekerjaan berat (OCR, parser) | Syarat `BatteryNotLow`; link butuh jaringan; satu worker berurutan + jeda 400 ms |
| Cek harga | Harian, syarat Wi-Fi tak berbayar + di-charge + baterai tidak lemah |
| Halaman web | Teks saja, maksimal 1,5 MB, tanpa gambar/video, tanpa WebView |
| Koneksi PC | Foreground service sementara, berhenti otomatis 15 menit tanpa aktivitas, wake lock parsial selama server menyala (maks 4 jam) |
| UI | Tidak ada animasi/polling saat diam; tema gelap hemat di OLED |

## Penyimpanan data
Room `workvault.db`: `item`, `item_body` (teks isi), `sender`, `price_point`, `folder`, `item_fts` (FTS4 unicode61).
Berkas: `filesDir/vault/<yyyyMM>/<sha8>_<nama>`. Pengaturan: SharedPreferences `wv`.

## Batasan yang perlu diketahui (jujur)
- **Akses folder WhatsApp**: Android 11+ hanya mengizinkan lewat izin folder (SAF). Pengguna memilih folder
  `Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents` sekali. Sebagian HP (OEM) membatasi folder ini.
- **Notifikasi tidak lengkap**: link panjang bisa terpotong, pesan terhapus berubah jadi "pesan ini dihapus".
  Karena itu ada jalur Share. File yang belum terunduh di WhatsApp saat pengirim menghapus tidak bisa diselamatkan.
- **HP agresif menghemat baterai** (Xiaomi/Oppo/Samsung) bisa mematikan listener. Layar Kesehatan memandu mengatasinya.
- **Parser INAPROC** membaca data tertanam di halaman katalog (diuji 12 Nov 2026). Bila INAPROC mengubah struktur halaman,
  parser perlu disesuaikan; aplikasi tetap menyimpan link dan menampilkan "Harga tidak terbaca".
  Nama penyedia diambil dari alamat toko (bukan nama resmi perusahaan).
- **Google Maps**: nama dan koordinat andal; alamat/rating/jam hanya bila tersedia di halaman.
- **Koneksi PC**: HTTP biasa (tanpa TLS) di jaringan lokal, dilindungi PIN; jangan dipakai di Wi-Fi publik.
- **Cadangan**: bisa dibuat (ZIP) tapi belum ada fitur pulihkan di HP baru.
- **Kirim bersih**: PDF belum dibersihkan metadatanya.
- **Pengingat** memakai WorkManager (waktu bisa bergeser beberapa menit demi hemat baterai).
- Belum dibuat (tidak dipilih): kunci aplikasi (PIN/sidik jari), catatan & tag, peringatan harga sesuai batas.
- Ditandatangani dengan kunci debug. Untuk dipublikasikan, buat keystore sendiri.

## Hasil uji (emulator Android 14, 12–13 Nov 2026)
Lolos: bagikan link (INAPROC/Maps/web) → tersimpan + parser; harga INAPROC cocok dengan data halaman asli
(DPP + PPN 11% = total, TKDN, merek); bandingkan 2 produk (termurah, selisih %); OCR foto dan PDF offline lalu dicari lewat FTS;
tangkapan notifikasi bergaya pesan grup (pengirim, grup, sumber baru tercatat di Aturan sumber); pilih banyak item;
ekspor Excel (valid, terbaca openpyxl) dan ZIP; pratinjau foto; koneksi PC (tanpa login 401, PIN salah ditolak, daftar,
unggah, unduh, mati dari sakelar); pemantau folder SAF + pindai arsip lama + file baru masuk otomatis; 6 tema + ukuran huruf;
build rilis R8 berjalan (antrean pekerja terverifikasi).
**Belum teruji di HP nyata**: notifikasi WhatsApp sungguhan (diuji dengan notifikasi bergaya sama), kamera, pengingat yang
benar-benar berbunyi, perilaku penghemat baterai tiap merek HP, folder `Android/media/com.whatsapp` pada HP sungguhan.

## Instalasi
`release/WorkVault-1.0.0-arm64.apk` (HP modern). Izinkan "pasang dari sumber tidak dikenal", buka WorkVault, ikuti panduan 3 langkah.
Versi `armeabi-v7a` (HP lama) ada di `app/build/outputs/apk/release/`.

## Versi 1.1.0 (13 Nov 2026) — perubahan
- **Folder induk fisik** `Documents/WorkVault/<folder proyek>/<berkas>` (terlihat di File Manager). Pindah folder dan ganti nama di aplikasi
  ikut memindah/mengganti nama salinan; hapus → `.Sampah` (30 hari). Berkas lama dimigrasi otomatis. Butuh izin "Akses semua file";
  tanpa izin, berkas disimpan di penyimpanan pribadi aplikasi.
- **Impor chat WhatsApp**: `.txt` dan `.zip` (ekspor dengan media), banyak berkas sekaligus. ZIP chat tidak disimpan sebagai berkas;
  ZIP biasa disimpan sebagai item "ZIP" dan daftar isinya diindeks. Item ZIP/TXT chat yang sudah tersimpan punya tombol "Ambil link dari chat ini".
- **Cadangan v2** (`backup.json` + `files/`): bisa dipulihkan dan digabung tanpa duplikat. Sinkron ke folder pilihan (mis. Google Drive via pemilih folder):
  `Daftar_WorkVault.xlsx` + `Cadangan_WorkVault.zip`. Otomatis harian/mingguan (hanya di-charge + Wi-Fi) + pengingat bila lama tidak dicadangkan atau gagal.
- **Pembaruan harga** bisa diatur: mati / 12 jam / 1 hari / 3 hari / 1 minggu, syarat Wi-Fi dan di-charge bisa dimatikan, tombol "Cek semua harga sekarang".
- **Tema gelap baru**: Arang (netral, hijau lembut), Mocha (biru pastel), Hitam (OLED). Tema lama dipetakan otomatis.
- **Footer**: Beranda · + (bulat) · Cari · Koneksi PC. Header satu baris: logo, mata, pengaturan.
- **Kembali** bertingkat: sub-halaman → Pengaturan → Beranda; di Beranda tekan 2x untuk keluar. Lembar bawah dibuat sendiri (tanpa animasi).
- **Sematan**: bintang kuning penuh + kartu bertepi dan berlatar kuning, bagian "Disematkan" di atas.
- **Pengirim** untuk file dari folder: "Pengirim tidak diketahui · dari folder …".
- **Koneksi PC** memilih alamat Wi-Fi, hotspot HP, atau tethering USB.
- Belum: parser situs selain INAPROC/Maps (butuh contoh link), kunci aplikasi, catatan/tag, peringatan harga batas.

## Versi 1.2.0 – 1.3.0 (13 Nov 2026)
- **1.1.1**: folder pindah ke `/WorkVault` (akar penyimpanan; berkas dari Documents/WorkVault dimigrasi otomatis); tombol "+" jadi item footer biasa "Tambah"; deteksi alamat Koneksi PC dilonggarkan.
- **1.2.0**: filter tanggal (preset + rentang kalender) dan pengirim di Beranda.
- **1.3.0**: fitur "Mandiri" dihapus dari UI (salinan ke HP sudah otomatis; "Kirim bersih" tetap ada). Baru: **tag** (filter per tag, dicari), **catatan** per arsip (dicari), **peringatan harga** (notifikasi saat total INAPROC turun melewati batas), **kunci aplikasi** (memakai kunci layar HP, kunci ulang 30 dtk/1 mnt/5 mnt, FLAG_SECURE saat aktif). Database v2 (migrasi kolom tags/note/priceTarget; data lama aman). Cadangan menyertakan tag/catatan/batas harga.

## Versi 1.3.1 – 1.4.0 (14 Nov 2026)
- **1.3.1**: perbaikan buka file (FileProvider belum mencakup folder /WorkVault).
- **1.4.0 — Beranda baru** (sesuai mockup v5): tab tetap Semua/Link/File; satu baris dropdown Tanggal · Pengirim · Folder; geser kiri/kanan area utama = pindah folder (HorizontalPager, label & titik indikator ikut berganti, dropdown folder ikut menggulir); kartu ringkas (tanggal di pojok kanan atas, bawah "pengirim · folder" + ikon kirim/catatan/nama). Status tindak lanjut jadi pengaturan global (bawaan mati). Tag aktif / "Harga berubah" tampil sebagai chip bisa-dihapus. Pencarian selalu di Semua folder dan mematikan geser.

## Versi 1.5.0 (14 Nov 2026)
- **Google Maps**: halaman Google Maps tidak memuat nama/alamat tanpa JavaScript, jadi nama (dari URL bila ada), alamat, dan gambar peta kecil (2x2 tile) diambil dari OpenStreetMap berdasarkan koordinat (Nominatim + tile.openstreetmap.org; hanya koordinat yang dikirim). Rating/jam buka tidak tersedia dari OSM sehingga disembunyikan. Item lokasi lama otomatis dibaca ulang; ada tombol "Baca ulang info lokasi". Database v3 (kolom gross, thumb).
- **PPN INAPROC**: Pengaturan -> "PPN harga INAPROC" (11% / 12% / lainnya, bawaan 12%). Harga di halaman dianggap sudah termasuk PPN: harga dasar = harga halaman / (1 + PPN). Mengubah tarif menghitung ulang semua harga tersimpan; item lama tanpa harga halaman dibaca ulang dari INAPROC.
- **Tema**: palet terang diperbarui (Segar, Langit, Kertas lebih hidup) + tema baru Lavender; Arang sedikit lebih dalam; warna lembut ("soft") kini mengikuti warna teks tema.

## Versi 1.6.0 (14 Nov 2026)
- **Parser Shopee/Tokopedia** (#18): link pendek `shp.ee` mengalihkan lewat JavaScript; alamat tujuan dibaca dari `CONFIG.httpUrl`, lalu judul, penjual, harga (bila ada di meta/JSON-LD), dan gambar utama (disimpan sebagai thumbnail) diambil dari tag Open Graph. Link Shopee/Tokopedia lama yang tersimpan sebagai "web" dibaca ulang otomatis (DB v4). Batasan: halaman produk Shopee/Tokopedia biasanya menyembunyikan harga dari HTML; link Shopee Video tidak punya harga.
- **Aturan folder otomatis**: dari detail arsip -> Folder -> "Selalu simpan dari <chat> ke folder ini". Dikelola di Pengaturan -> Aturan folder otomatis (+ tombol terapkan ke arsip lama).
- **Pengingat**: ikon lonceng di header (lencana jumlah) membuka daftar Terlewat / Akan datang.
- **Tag massal**: mode pilih -> tombol Tag.
- **Statistik & penyimpanan**: total, per folder (jumlah + ukuran), pengirim teratas, 6 bulan terakhir, 8 file terbesar dengan tombol hapus ke Sampah.
- **Pencarian tersimpan**: ketuk bintang di kolom cari; chip muncul saat kolom cari kosong, tekan lama untuk menghapus.

## Versi 1.6.1 – 1.7.0 (14 Nov 2026)
- **Produk Shopee** (link `shp.ee` -> halaman produk): nama, gambar, lokasi toko, dan daftar varian dibaca dari data tertanam. Harga di HTML publik Shopee selalu `null` (hanya dimuat lewat API ber-proteksi yang sengaja tidak ditembus), jadi disediakan **catat harga manual** per item (riwayat + tanda naik/turun).
- **Detail**: nilai panjang (link, nama, alamat) ditampilkan penuh di bawah labelnya, tidak lagi terpotong di kanan.
- **Filter jenis file** (ekstensi: PDF, Excel/CSV, Word, PowerPoint, Gambar, ZIP, Teks, Lainnya) — dropdown "Jenis" di sebelah kiri Folder pada baris filter.
- **Pengaturan**: "Status tindak lanjut" kini punya ikon; halaman **Tentang WorkVault** (versi 1.7.0, build 14, dibuat oleh Fara Creative, atribusi OpenStreetMap).

## Versi 1.8.0 – 1.8.1 (14 Nov 2026)
- **Baca ulang** halaman/lokasi kini langsung dijalankan (tidak lewat antrean WorkManager yang menunggu baterai >= ~15%); galat ditampilkan di toast.
- **Tab Semua/Link/File**: angka jumlah ditempel di kanan sehingga tulisan tab tidak bergeser.
- **Geser kiri/kanan** bisa diatur (Pengaturan -> Geser kiri / kanan): ganti folder (bawaan) / ganti Semua-Link-File / mati.
- **Penampil PDF & foto**: zoom cubit dua jari + ketuk dua kali; PDF bisa digeser kiri-kanan saat diperbesar, resolusi naik bertahap; foto dengan batas geser.
- **"Aturan sumber" diganti nama "Aturan link"**.
- **Excel**: header tebal berwarna, baris judul dibekukan, filter otomatis, lebar kolom, angka berformat ribuan, link bisa diklik (HYPERLINK), kolom Tag & Catatan, harga Shopee manual.

## Versi 1.9.0 (14 Nov 2026) — pembaruan otomatis (siap, rilis GitHub menunggu izin terbit)
- Sumber: rilis GitHub di repo publik `FaraCrea/WorkVault_Release` (API publik, **tanpa token di aplikasi**). Token hanya untuk menerbitkan, disimpan lokal di `tools/.github_token`.
- Pengaturan -> Pembaruan aplikasi: cek rilis terbaru, unduh dengan bilah kemajuan (persen + MB), cocokkan SHA-256 (dari catatan rilis), lalu pasang lewat pemasang Android (butuh izin "pasang dari sumber ini" sekali). Cek otomatis 1x/hari (Wi-Fi) + notifikasi sekali per versi; strip "Perbarui" di Beranda.
- Terbitkan: `python tools/publish_release.py <versi> tools/notes-<versi>.txt` (butuh WorkVault-<versi>-arm64.apk dan -universal.apk di folder release). Pembaruan harus ditandatangani kunci yang sama (kunci debug mesin ini).

## Versi 1.10.0 (14 Nov 2026) — "Aman (salin)" vs "Masih asli (file WA)"
- Mode bawaan "Asli WhatsApp dulu": file di folder pantauan (jalur file langsung) hanya dicatat (`origPath`), tidak disalin. `filePath` = salinan WorkVault (null bila belum). Kembar (SHA-256 sama) = satu arsip + pengirim bertambah ("Dikirim N orang").
- Status per item (`Repo.saveState`): safe (ada salinan / link terbaca), wa (asli ada, belum disalin), lost (asli hilang), new (link baru). Penanda di kartu, panel di detail, strip + filter "Status simpan" di dropdown Jenis, "Amankan semua".
- `Repo.secure/unsecure`: salin ke WorkVault / hapus salinan lalu kembali membaca asli. Auto-amankan: pindah ke folder proyek (bukan Umum), sematkan, tag/catatan, pengingat, chat beraturan folder. Bagikan/kamera/PC/SAF tetap selalu disalin.
- Hapus file yang belum disalin: dialog "salin ke Sampah dulu / hapus dari daftar saja". File WhatsApp tidak pernah dihapus/dipindah. DB v5 (origPath).
- Perbaikan balapan: pembacaan isi (OCR/parser) memakai baris terbaru sebelum menyimpan, tidak menimpa salinan/sematan.

## Versi 1.10.1 (14 Nov 2026) — dibangun, BELUM diterbitkan (menunggu izin)
- **Hemat ruang**: `Repo.scanReclaim` mencocokkan salinan lama (tanpa origPath) dengan file di folder pantauan (ukuran lalu SHA-256), mengisi `origPath`, dan menghitung salinan tidak penting yang aman dihapus; `Repo.reclaim` menghapus salinan (item kembali membaca asli).
- Catatan: pemantau folder hanya mengenali dokumen (pdf/doc/xls/ppt/txt/csv/zip), BUKAN foto (WhatsApp Images). Foto hanya masuk lewat Bagikan/kamera/galeri.

## Versi 1.10.3 – 1.10.4 (14 Nov 2026) — dibangun, menunggu izin pasang/terbit
- 1.10.3: pekerjaan pemicu/scan file baru tidak lagi memakai syarat BatteryNotLow (akar masalah file WA telat: baterai S22 13%).
- 1.10.4: `Repo.reconcile` (jalan tiap aplikasi dibuka) menyambungkan item yang salinannya terhapus manual ke file asli / menemukannya lewat SHA-256; sisanya status "Berkas hilang" + strip Rapikan + hapus massal. Sakelar Sampah (Pengaturan -> Sampah): off = purge langsung.


## 1.15.0: tampilan premium dan perbaikan

- Tema bawaan baru **Zamrud Emas** (terang) dan **Obsidian** (gelap); mode Otomatis memakai keduanya. Tema lama tetap tersedia.
- Beranda (`ui/Home.kt`, `ui/Simple.kt`): `SearchEntry` (kotak Cari selalu tampil), `QuickChips` (Semua/File/Link + Saring), `ActiveFilters` (chip saringan aktif yang bisa dihapus). Filter tanggal, folder, pengirim, jenis, keamanan, dan khusus ada di `Sheet.Filter` (`FilterSheet`). `typeFilter` bawaan `all`.
- Strip-strip pemberitahuan (kesehatan, tips impor, pembaruan, file hilang, harga) digabung di `AttentionCard`. `VaultHero` ringkas, hanya tampil bila ada file belum diamankan.
- Kartu arsip: ikon jenis, judul 2 baris, 2 baris info, tombol berlabel Buka/Kirim/Amankan + menu ⋯ (`CardMenu`). Label status: Belum diamankan / Sudah aman / File hilang dari HP.
- Navigasi bawah: Beranda, **Folder** (`Sheet.Folders`), **Simpan** (tengah), **Panduan**, Ke PC. Simpan (`AddSheet`) dibuka sebagai daftar pilihan (`addTab` bawaan `menu`).
- Bilah pilih banyak: Kirim, Pindah, Hapus, Lainnya (tag, salin ke folder, ekspor, bandingkan harga, kirim ke PC, status).
- Detail: tag, status, asal pesan, teks yang bisa dicari, dan kode unik file dilipat di "Pilihan lain".
- Audit 22 Des: file belum diamankan masuk `AttentionCard` (VaultHero tidak dipakai di Beranda); `Dlg.FolderMenu` dibuka dari ⋯ di `FoldersSheet` dan tombol Atur di `FoldersPage`; `vm.askDeleteFolder`; `vm.addStep` (Kembali di lembar Simpan); `withScheme()` melengkapi https://; `vm.controlFromMain` mengatur panah Kembali halaman Pengaturan; `IconBtn(desc)` + label TalkBack; konfirmasi untuk purge/unsecure/removeTree/matikan sinkron; `Watcher.scanTree` tidak memotong batch di tengah mtime yang sama.
- Pengaturan: bagian umum di atas, sisanya di "Pengaturan lanjutan"; tombol mata pindah ke baris "Tampilkan nama pengirim". `swipeMode` bawaan `off`. Tidak ada baris yang dihapus.
- Perbaikan: item di Sampah yang masuk lagi dipulihkan (`Repo.addLink/addFile/addFileRef`); pengirim semu (Folder, Screenshot, Clipboard, PC) tidak lagi memakai "folder terakhir pengirim"; cadangan menyimpan `origPath`/`ref` dan pemulihan mendaftarkan ulang file WA sebagai rujukan; token "Ingat PC ini" berformat `acak.kedaluwarsa`, kotak centang mati secara bawaan.
