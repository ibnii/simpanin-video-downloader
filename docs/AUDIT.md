# Hasil audit 28 Desember 2026

Audit seluruh kode di versi 1.6.4 (commit `7bf22ed`). **Semua 14 temuan sudah diperbaiki** pada hari yang sama, setelah 1.6.4.

Keadaan saat audit: 234 tes unit lolos, lint tanpa error (26 peringatan dan petunjuk), CI terakhir hijau. Tidak ada yang diuji di HP atau emulator.

Rincian di bawah menjelaskan keadaan **sebelum** diperbaiki. Nomor baris berlaku untuk commit di atas.

## Ringkasan

Kolom "Bukti" adalah bukti masalahnya saat audit. Kolom "Sesudah diperbaiki" adalah cara perbaikannya dicek. "Tes unit" berarti ada tes yang gagal di kode lama dan lolos di kode baru (untuk nomor 9 dan 11 tesnya memakai fungsi baru, jadi tidak bisa dijalankan di kode lama). "Emulator" berarti dicoba di Android 16 dengan link asli. Belum ada yang dicoba di HP.

| No | Prioritas | Temuan | Bukti | Sesudah diperbaiki |
|---|---|---|---|---|
| 1 | Tinggi | Video YouTube yang tidak bisa diunduh tersimpan sebagai foto sampul | Terbukti | Tes unit, emulator: keempat video ditolak dengan pesan yang benar |
| 2 | Tinggi | Unduhan kedua menunggu yang pertama selesai | Terbukti | Tes unit, emulator |
| 3 | Tinggi | Mengubah "Hanya lewat Wi-Fi" bisa membuat unduhan macet | Terbukti di simulasi | Tes unit, emulator |
| 4 | Sedang | Notifikasi "Mengunduh" bisa tertinggal | Dari kode | Emulator: layanan latar depan ditolak Android, notifikasinya hilang setelah selesai |
| 5 | Sedang | Koneksi putus di PineDrama tidak dikenali | Terbukti | Tes unit |
| 6 | Sedang | Siaran langsung YouTube tidak ditolak | Dari kode | Tes unit, emulator: dua siaran yang sedang berjalan ditolak |
| 7 | Sedang | Unduhan yang terputus mulai dari nol | Dari kode | Tes unit, emulator: internet putus dan proses dimatikan paksa, lanjut dari titik terakhir |
| 8 | Rendah | Batal lalu cepat "Coba lagi" saling mengganggu | Terbukti di simulasi | Tes unit, emulator |
| 9 | Rendah | Link dari Bagikan bisa terbaca lagi | Dari kode | Tes unit, emulator (dari `adb`, bukan dari daftar aplikasi terbaru yang asli) |
| 10 | Rendah | File bisa hilang saat dipindah | Dari kode | Tes unit |
| 11 | Rendah | Sisa file di cache | Dari kode | Tes unit, emulator (folder kerja) |
| 12 | Rendah | Seluruh riwayat dibaca ulang setiap persen | Dari kode, belum diukur | Diukur di emulator dengan 500 catatan: 3.030 ms CPU menjadi 178 ms per 100 persen |
| 13 | Rendah | "Bersihkan" tidak muncul di bagian Gagal | Dari kode | Emulator: 360 dp, huruf 100% dan 200% |
| 14 | Rendah | Dokumen tertinggal | Dicek | Dicek |

## Tinggi

### 1. Video YouTube yang tidak bisa diunduh tersimpan sebagai foto sampul

- **Lokasi:** `extractor/ytdlp/YtDlpParser.kt:54-75`, `extractor/ytdlp/YtDlpExtractor.kt:95`.
- **Sebab:** `--ignore-no-formats-error` membuat yt-dlp selesai dengan kode 0 dan hanya memberi peringatan. `parseMedia` tidak menemukan format video, lalu memakai thumbnail terakhir sebagai foto. Galeri berisi satu item langsung diunduh oleh `LinkQueue`.
- **Bukti:** yt-dlp 2026.12.12 di Mac dengan opsi yang sama memberi 0 format video dan 38 sampai 46 thumbnail untuk ID yang tidak ada (`aaaaaaaaaaa`), video yang datanya kosong (`yZIXLfi8CZQ`), video yang butuh login (`Tq92D6wQ1mg`), dan siaran yang sudah selesai (`jfKfPfyJRdk`).
- **Dugaan lanjutan:** penolakan "not a bot" ikut menjadi peringatan, jadi `retryWhenRefused` tidak pernah jalan. Belum dicoba.
- **Arah perbaikan:** untuk YouTube, tanpa format video berarti gagal, bukan foto. Opsi itu tetap dibutuhkan TikTok dan Instagram untuk postingan foto. Jika opsinya tidak dipakai untuk YouTube, pesan asli yt-dlp bisa dibaca `classifyYtDlpError`.
- **Tes:** `parseMedia` dengan `Platform.YOUTUBE`, `formats` kosong, dan satu thumbnail tidak boleh menghasilkan `Gallery`. Pastikan tes carousel Instagram dan foto TikTok tetap lolos.

### 2. Unduhan kedua menunggu yang pertama selesai

- **Lokasi:** `download/DownloadRunner.kt:39`.
- **Sebab:** `runQueue` membuka dua putaran, tetapi putaran yang mendapat antrean kosong langsung berhenti (`?: break`). Link yang ditambahkan kemudian hanya punya satu putaran, dan pekerjaan WorkManager yang baru menunggu yang lama selesai (`APPEND_OR_REPLACE`).
- **Dampak:** README menjanjikan dua unduhan sekaligus. Itu hanya terjadi jika keduanya sudah ada di antrean saat pekerjaan dimulai.
- **Arah perbaikan:** selama masih ada unduhan yang berjalan, putaran yang kosong menunggu antrean baru dan baru selesai saat semuanya selesai.
- **Tes:** mulai `runQueue` dengan satu unduhan panjang, tambahkan unduhan kedua, lalu pastikan keduanya `RUNNING`.

### 3. Mengubah "Hanya lewat Wi-Fi" bisa membuat unduhan macet di "Menunggu"

- **Lokasi:** `download/DownloadManager.kt:64`, `download/DownloadRunner.kt:72`.
- **Sebab:** `ExistingWorkPolicy.REPLACE` membatalkan pekerja lama dan memulai yang baru hampir bersamaan. Jika yang baru melihat antrean sebelum yang lama mengembalikan unduhannya ke `QUEUED`, ia selesai tanpa mengerjakan apa pun.
- **Dampak:** unduhan diam sampai aplikasi dibuka ulang atau ada unduhan lain. Seberapa sering terjadi di HP belum diketahui.
- **Arah perbaikan:** pekerja baru menunggu sampai pekerja lama benar-benar berhenti, misalnya dengan satu kunci di `DownloadRunner` per kelompok platform.
- **Tes:** batalkan `runQueue` yang pembersihannya lambat, langsung mulai yang baru, lalu pastikan unduhannya `RUNNING`.

## Sedang

### 4. Notifikasi "Mengunduh" bisa tertinggal

- **Lokasi:** `download/DownloadWorker.kt:55` dan `:71`.
- **Sebab:** saat Android menolak layanan latar depan, pekerjaan tetap jalan dan tetap memanggil `notify` dengan `setOngoing(true)`. Tidak ada `cancel` di kode, dan WorkManager hanya menghapus notifikasi miliknya sendiri.
- **Arah perbaikan:** batalkan notifikasinya saat pekerjaan selesai atau dihentikan.
- **Pastikan di HP:** unduhan yang lanjut sendiri setelah internet kembali, dengan aplikasi tertutup.

### 5. Koneksi putus di PineDrama tidak dikenali

- **Lokasi:** `extractor/pinedrama/PineDramaApi.kt:89`.
- **Sebab:** `IOException` dari `response.body.string()` tidak diubah menjadi `NO_INTERNET`. `FreeReelsApi.text` dan `AppUpdater.latest` sudah melakukannya.
- **Dampak:** pesannya "Terjadi kesalahan", dan `retryWhenOffline` tidak mencoba ulang.
- **Tes:** `OkHttpClient` dengan interceptor yang memberi isi jawaban rusak; `video("1")` harus melempar `DownloadException` dengan `NO_INTERNET`.

### 6. Siaran langsung YouTube tidak ditolak

- **Lokasi:** `core/link/LinkParser.kt:83` menerima `/live/<id>`, dan tidak ada kode yang membaca `is_live` atau `live_status`.
- **Dampak:** unduhan siaran yang masih berjalan bisa berlangsung sampai siarannya selesai dan menahan satu slot. Belum dicoba dengan siaran asli.
- **Arah perbaikan:** tolak `live_status` bernilai `is_live` atau `is_upcoming` dengan pesan yang jelas. Siaran yang sudah menjadi video biasa (`was_live`) tetap boleh.

### 7. Unduhan yang terputus mulai dari nol

- **Lokasi:** `download/DownloadRunner.kt:58` dan `:83`, serta `YtDlpExtractor.fetch` dan `FreeReelsExtractor.download` yang mengosongkan folder kerja.
- **Dampak:** video besar boros kuota di jaringan yang tidak stabil. Jika berjalan tanpa layanan latar depan, Android membatasi waktu kerjanya, jadi unduhan panjang bisa berulang terus.
- **Arah perbaikan:** simpan file `.part` antar percobaan supaya yt-dlp melanjutkannya. Ini mengubah perilaku yang dijaga tes "each attempt starts in an empty folder", jadi bicarakan dulu dengan pemilik.

## Rendah

### 8. Batal lalu cepat "Coba lagi" saling mengganggu

- **Lokasi:** `download/DownloadRunner.kt:66-83`.
- **Sebab:** percobaan lama dan baru memakai ID dan folder kerja yang sama. Pembersihan yang lama bisa menghapus folder yang baru atau mengembalikan catatannya ke antrean.
- **Dampak:** di simulasi, unduhan terulang sekali lagi (3 kali jalan, seharusnya 2) dan akhirnya selesai.
- **Arah perbaikan:** folder kerja unik per percobaan, dan percobaan baru menunggu yang lama. Kerjakan bersama nomor 3.

### 9. Link dari Bagikan bisa terbaca lagi

- **Lokasi:** `MainActivity.kt:58`.
- **Sebab:** jika activity sudah selesai lalu dibuka dari daftar aplikasi terbaru, Android bisa mengirim intent `SEND` yang sama dengan `savedInstanceState` kosong.
- **Arah perbaikan:** abaikan intent dengan `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY`.

### 10. File bisa hilang saat dipindah

- **Lokasi:** `download/SwapFile.kt:31`, `storage/MediaStoreGallery.kt:85`, dan `PickedFolder.delete`.
- **Sebab:** jika file asli sudah terhapus tetapi pengecekan sesudahnya gagal, `delete` melempar error, lalu `swapFile` menghapus salinannya juga. Sangat jarang.
- **Arah perbaikan:** sebelum menghapus salinan, pastikan file asli masih ada. Jika tidak bisa dipastikan, simpan salinannya.

### 11. Sisa file di cache

- **Lokasi:** `update/AppUpdater.kt:48`, `AppContainer.kt:78-80`.
- **Sebab:** APK pembaruan (sekitar 58 MB) hanya dihapus saat unduhan pembaruan berikutnya. Folder `cache/work/<id>` tertinggal jika prosesnya mati lalu unduhannya dibatalkan sebelum sempat jalan lagi.
- **Arah perbaikan:** bersihkan keduanya saat aplikasi dibuka, sebelum pekerja mulai.

### 12. Seluruh riwayat dibaca ulang setiap persen unduhan

- **Lokasi:** `data/DownloadDao.kt:11`, yang diamati beberapa layar dan pekerja sekaligus.
- **Sebab:** progres disimpan di tabel yang sama, jadi setiap perubahan memuat ulang semua baris.
- **Arah perbaikan:** ukur dulu dengan ratusan catatan. Jika terasa berat, simpan progres di memori atau kurangi frekuensi penulisannya.

### 13. "Bersihkan" tidak muncul di bagian Gagal

- **Lokasi:** `ui/downloads/DownloadsRows.kt:93`.
- **Sebab:** judul bagian hanya memuat satu tombol, dan "Coba lagi semua" selalu didahulukan.
- **Perlu keputusan pemilik:** bisa jadi disengaja. HANDOFF menyebut kedua tombol itu tanpa menjelaskan urutannya.

### 14. Dokumen tertinggal

- `README.md:53` dan `README.id.md:51` menyebut "Pembaruan Simpanin"; nama menunya sekarang "Pembaruan".
- `HANDOFF.md` menulis 225 tes unit; hasil audit 234.
- `PLAN.md` masih menulis versi 1.0.0.

## Ditemukan saat memperbaiki

Sudah diperbaiki juga:

- Unduhan yang dihentikan sistem dan menjawab dengan error (bukan pembatalan) tetap berstatus berjalan sampai aplikasi dibuka ulang.
- Jika penyimpanan penuh membuat Room gagal menulis, seluruh antrean berhenti dan unduhannya diam di "Menunggu". Sekarang file sementaranya dihapus sebelum error dicatat, dan pekerjanya mencoba lagi.
- ffmpeg tetap menulis setelah yt-dlp dihentikan. Sekarang `YtDlpEngine.run` menunggu sampai keduanya berhenti.
- Episode FreeReels bisa tersimpan terpotong jika internet putus, karena yt-dlp melewati potongan yang gagal diambil. Sekarang unduhannya dihentikan dan dicoba lagi. Di emulator, hasil yang diputus di tiga titik sama besar dan sama panjang dengan yang tidak diputus.
- Pesan koneksi putus khas Android ("Software caused connection abort") terbaca sebagai "Terjadi kesalahan", jadi tidak dicoba ulang.
- Link Instagram dari pengguna yang namanya memuat `youtube.com` dianggap link YouTube.
- File yang sudah tersimpan tetapi gagal dicatat sekarang dihapus lagi, supaya tidak tersimpan dua kali.

Dibiarkan, karena jarang dan tidak menghilangkan file:

- Video TikTok yang sudah tidak ada kadang tampil sebagai "tidak tersedia di wilayah Anda", karena TikTok sendiri menjawab begitu.
- Menghapus catatan tepat saat filenya sedang dipindah bisa meninggalkan salinannya tanpa catatan.

## Sudah diperiksa dan baik

- Keystore, `keystore.properties`, dan kunci FreeReels tidak ditemukan di riwayat git.
- Pembaruan mesin unduh wajib cocok dengan SHA-256.
- Pengenal link menolak alamat tiruan, port aneh, dan alamat dengan nama pengguna.
- Akses episode dicek ulang tepat sebelum diunduh.
- FileProvider hanya membuka folder milik Simpanin.

## Di luar kode

- Daftar "Belum diuji" di [HANDOFF.md](HANDOFF.md) masih panjang, terutama pemutar, folder, dan pembaruan di HP asli.
- Pastikan pemilik punya cadangan `downloader-release.keystore`, `keystore.properties`, dan `freereels.signKey` di luar mesinnya.
