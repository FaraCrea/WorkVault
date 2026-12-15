# Audit sebelum rilis final — WorkVault 1.11.0 (14 Nov 2026)

## Ditemukan dan diperbaiki (sepanjang 1.8 – 1.11)
| Temuan | Perbaikan |
|---|---|
| Pembacaan isi di latar belakang menimpa perubahan lain (salinan, sematan) — balapan data | Selalu membaca baris terbaru sebelum menyimpan (enrich, cek harga) |
| File WhatsApp baru telat tercatat saat baterai < ~15% (semua pekerjaan menunggu BatteryNotLow) | Pencatatan file baru tidak menunggu baterai; OCR dan pekerjaan berat tetap menunggu |
| Tumpukan ratusan file lama dibaca OCR sekaligus (boros baterai) | Tanpa charger: maks 12 file per giliran lalu jeda 30 menit; sedang di-charge: selesaikan semua |
| Item "Aman" padahal salinan dihapus manual (folder WorkVault dikosongkan) → tidak bisa dibuka | `reconcile` tiap aplikasi dibuka: sambung ke file asli / cocokkan isi (SHA-256); sisanya "Berkas hilang" + Rapikan |
| Pengecekan berkas (File.exists) tiap item di thread utama (bisa patah-patah) | Status simpan dihitung di latar belakang (`vm.states`) |
| Pesan "Membaca ulang…" tertutup lembar & terpotong | Toast digambar paling atas, besar, kontras; tombol punya status sibuk |
| Detail: nilai panjang (link) terpotong di kanan | Ditumpuk di bawah label, rata kiri |
| Tab Semua/Link/File bergeser mengikuti angka | Label + angka satu kelompok di tengah, lebar angka dikunci |
| Berkas tidak bisa dibuka (FileProvider tidak mencakup /WorkVault) | `external-path` ditambahkan |
| Koneksi PC gagal mendeteksi alamat | Deteksi jaringan dilonggarkan, pesan jelas |
| Salinan lama menumpuk | Hemat ruang: cocokkan dengan file asli lalu hapus salinan tidak penting |
| Unduhan pembaruan: host tidak diperiksa, APK lama menumpuk | Hanya github.com / githubusercontent.com; cache dibersihkan |

## Ditambahkan agar siap final
- Pembaruan otomatis dari GitHub (bilah kemajuan, SHA-256, cek harian).
- Sakelar Sampah (mati = hapus permanen), opsi "Sertakan file yang kukirim" (folder Sent), catatan galat di Tentang.
- Penyimpanan: Aman (salin) / Masih asli (file WA) / Berkas hilang + auto-amankan.

## Keputusan pengguna
- Foto WhatsApp TIDAK dipantau (hemat baterai); foto masuk lewat Bagikan.
- Tanpa emulator: pengujian akhir di S22.

## Batasan yang diketahui (jujur)
1. Belum teruji di HP nyata: notifikasi WhatsApp asli, sinkron Google Drive, unduh+pasang pembaruan sampai tuntas, perilaku penghemat baterai Samsung jangka panjang.
2. Tanda tangan memakai kunci debug (bisa dipasang/diperbarui; tidak untuk Play Store). Kunci harus dicadangkan: `%USERPROFILE%\.android\debug.keystore`.
3. Harga Shopee/Tokopedia tidak tersedia otomatis (dicatat manual). Link e-katalog LKPP belum punya parser (butuh contoh link).
4. File yang dihapus pengirim dari WhatsApp sebelum diamankan tidak bisa dipulihkan (ditandai "Berkas hilang").
5. Pembaruan otomatis hanya jalan bila rilis GitHub ditandatangani kunci yang sama.
