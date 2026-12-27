# Hasil audit

Tanggal: 27 Desember 2026, pada commit `e954a70` (setelah 1.4.3). Temuan 1–12 dan 15–19 sudah selesai. Tersisa 13 (uji di HP) dan 14 (cadangan kunci), yang hanya bisa dikerjakan bersama pemilik.

- Temuan perilaku berasal dari pembacaan kode, belum direproduksi di HP. Buktikan dulu dengan tes yang gagal sebelum memperbaiki.
- `:app:testDebugUnitTest`: 150 tes lulus. `:app:lintDebug`: gagal, 1 error dan 25 peringatan.
- Nomor baris mengikuti commit di atas dan bisa bergeser. Path kode dihitung dari `app/src/main/java/com/downloader/app/`.
- Setelah sebuah temuan selesai, ubah `[ ]` menjadi `[x]` dan tulis commit-nya. Nomornya jangan diubah.

Urutan yang disarankan: 1–5 beserta tesnya, lalu yang cepat (7, 9, 10, 11), lalu sisanya. Pemilik proyek belum memilih urutannya.

## Prioritas tinggi

### [x] 1. Hapus bisa gagal diam-diam
- **Di mana:** `download/DownloadManager.kt:53` (`delete`), `storage/FileFolder.kt:32`, `storage/PickedFolder.kt:83`, `storage/MediaStoreGallery.kt:81`.
- **Masalah:** `delete` di semua tempat penyimpanan mengabaikan kegagalan, lalu catatannya tetap dihapus. Jika izin folder dicabut, file tertinggal di HP tanpa jejak di aplikasi. Pesan "file gagal dihapus" di `DownloadsViewModel.deleteAll` hampir tidak pernah muncul karena sebab yang sama.
- **Arah perbaikan:** catatan hanya dihapus jika filenya benar-benar hilang. `exists` bernilai false saat izin dicabut, jadi "sudah tidak ada" dan "tidak bisa diakses" harus dibedakan. File yang memang sudah hilang tetap bukan error.
- **Selesai** (commit "fix: perbaiki lima temuan audit prioritas tinggi", belum dicoba di HP): `delete` di semua tempat melempar error jika file masih ada atau tidak bisa dijangkau (izin mati, kartu SD dilepas), dan catatannya tetap ada. File yang memang sudah hilang tetap bukan error. File milik pemasangan lama yang tidak terlihat lagi oleh aplikasi tetap dianggap hilang.

### [x] 2. Beberapa link yt-dlp sekaligus menjadi lambat
- **Di mana:** `extractor/ytdlp/YtDlpExtractor.kt:23` (`metadataLock`, `cached`), `:62` (`fetch`), `:85` (`metadata`).
- **Masalah:** kunci metadata ditahan selama yt-dlp membaca satu link, termasuk jeda coba ulang. Akibatnya `PARALLEL = 2` di `LinkQueue` tidak berpengaruh untuk YouTube, TikTok, dan Instagram, dan unduhan yang mau mulai ikut menunggu. Cache hanya memuat satu link: saat link B menunggu di belakang A, unduhan A baru mendapat kunci setelah cache berisi B, jadi A dibaca ulang.
- **Arah perbaikan:** cache kecil per URL dan kunci per URL, bukan satu untuk semuanya.
- **Selesai** (commit "fix: perbaiki lima temuan audit prioritas tinggi", belum dicoba di HP): `MetadataCache` menyimpan 8 link terakhir dengan kunci per link.

### [x] 3. Koneksi putus membuat unduhan gagal permanen
- **Di mana:** `download/DownloadRunner.kt:73`, `extractor/HttpFiles.kt:64`, `extractor/Retry.kt`.
- **Masalah:** `NO_INTERNET` langsung menjadi `FAILED`. Unduhan hanya kembali ke antrean jika WorkManager sempat menghentikan pekerjaannya lebih dulu. Antrean berikutnya bisa ikut gagal sebelum itu terjadi.
- **Arah perbaikan:** kembalikan ke antrean dan tunggu jaringan, dengan batas percobaan supaya tidak berulang tanpa akhir.
- **Selesai** (commit "fix: perbaiki lima temuan audit prioritas tinggi", belum dicoba di HP): `retryWhenOffline` di `DownloadRunner` mencoba 5 kali dalam sekitar 2 menit. Jika jaringan benar-benar mati, WorkManager menghentikan pekerjaannya di sela itu dan unduhan kembali ke antrean.

### [x] 4. Aplikasi bisa crash saat penyimpanan penuh
- **Di mana:** `AppContainer.kt:73` (`prepareEngine`), `AppContainer.kt:69` (`ready`), `extractor/ytdlp/YtDlpEngine.kt:100` (`copyAssets`), serta `container.scope.launch` di `ui/home/HomeScreen.kt` dan `ui/folder/DownloadFolder.kt`.
- **Masalah:** `prepareEngine` hanya menangkap `YoutubeDLException`, sedangkan `copyAssets` bisa melempar `IOException`. `AppContainer.scope` tidak punya penangan error, jadi error dari DataStore atau Room di sana juga menghentikan aplikasi.
- **Arah perbaikan:** tangkap `IOException` di `prepareEngine` dan lindungi penulisan pengaturan serta database. Jangan menelan `CancellationException`.
- **Selesai** (commit "fix: perbaiki lima temuan audit prioritas tinggi", belum dicoba di HP): `prepareEngine` menangkap `IOException`. `AppScope.kt` dan `SettingsViewModel` mengubah gagal tulis menjadi pesan; error lain tetap menghentikan aplikasi.

### [x] 5. Pindah galeri/pribadi menghapus asli sebelum catatan diperbarui
- **Di mana:** `storage/AndroidMediaStorage.kt:46` (`move`), `download/DownloadManager.kt:59`.
- **Masalah:** jika proses mati setelah file asli dihapus dan sebelum `updateMedia`, catatan menunjuk ke file yang hilang dan salinan barunya tidak dikenali.
- **Arah perbaikan:** pakai urutan `LibraryMover.bring`: salin, perbarui catatan, baru hapus asli.
- **Selesai** (commit "fix: perbaiki lima temuan audit prioritas tinggi", belum dicoba di HP): `swapFile` dipakai bersama oleh `DownloadManager.move` dan `LibraryMover`: salin, perbarui catatan, baru hapus asli.

## Prioritas sedang

### [x] 6. Kualitas bawaan tidak berlaku untuk PineDrama dan carousel
- **Di mana:** `extractor/pinedrama/PineDramaApi.kt:116` (selalu resolusi tertinggi), `extractor/ytdlp/YtDlpExtractor.kt:40` (`videoOptions(null)`).
- **Masalah:** pilihan 360p atau 480p tidak menghemat kuota untuk episode drama dan video di postingan Instagram.
- **Perlu keputusan pemilik:** apakah kualitas terbaik di sini memang disengaja.
- **Selesai** (commit "fix: selesaikan sisa temuan audit", belum dicoba di HP): pemilik memilih mengikuti kualitas bawaan. Nilainya dibaca saat unduhan dimulai, jadi unduhan yang masih antre ikut berubah jika pengaturannya diganti.

### [x] 7. "Coba lagi" untuk drama di tab Unduh ikut mengulang yang terkunci
- **Di mana:** `ui/home/HomeRows.kt:222` memakai `item.failedIds`.
- **Arah perbaikan:** pakai `item.retryIds` dan sembunyikan tombolnya jika kosong, seperti di `ui/downloads/DownloadsRows.kt:199`.
- **Selesai** (commit "fix: selesaikan sisa temuan audit", belum dicoba di HP): tombol memakai `retryIds` dan hilang jika kosong.

### [x] 8. Pembaruan yt-dlp tanpa checksum dan tanpa batas waktu
- **Di mana:** `extractor/ytdlp/YtDlpEngine.kt:89`. Penyebabnya di `YoutubeDLUpdater` milik `youtubedl-android` 0.18.1, sudah dicek lewat `javap`.
- **Masalah:** berkas dari GitHub Releases dijalankan tanpa pemeriksaan SHA-256. Pengecekan versinya memakai `ObjectMapper.readTree(URL)` tanpa batas waktu sambil menahan `lock`, jadi jaringan macet bisa menahan semua link.
- **Arah perbaikan:** unduh sendiri dengan OkHttp dan cocokkan checksum rilisnya, atau minimal jangan menahan `lock` selama pengecekan.
- **Selesai** (commit "fix: selesaikan sisa temuan audit", belum dicoba di HP): `YtDlpUpdater` menggantikan pembaru bawaan pustaka: ada batas waktu, dan berkas tanpa SHA-256 yang cocok ditolak. Jaringan tidak lagi dipakai sambil menahan `lock`. Berkas baru dipasang saat tidak ada unduhan berjalan. Unduhan dari GitHub yang asli sudah dicoba di Mac.

### [x] 9. Lint gagal
- **Di mana:** `ui/player/PlayerViewModel.kt:90`, `UnsafeOptInUsageError`.
- **Arah perbaikan:** tambahkan `@OptIn(UnstableApi::class)` dari Media3. Sebagian besar dari 25 peringatan hanya soal gaya (`UseKtx`).
- **Selesai** (commit "fix: selesaikan sisa temuan audit"): tidak ada error lagi. Peringatan gaya dibiarkan.

### [x] 10. README tidak sesuai aplikasi
- `README.id.md` menulis "Tanpa akses penyimpanan", padahal aplikasi menawarkan izin akses semua file. `README.md` sudah benar di bagian ini.
- Kedua README menyebut file di luar galeri hanya ada di dalam aplikasi dan hilang saat uninstall. Itu tidak berlaku untuk `Simpanin/Pribadi`.
- **Selesai** (commit "fix: selesaikan sisa temuan audit"): kedua README disamakan dengan aplikasinya.

### [x] 11. `docs/desain/` ada di repo publik
- Folder contoh desain masih terlacak git, dirujuk `HANDOFF.md`, dan dijalankan `.claude/launch.json`. Ini bertentangan dengan aturan file contoh di `CLAUDE.md`.
- **Perlu keputusan pemilik:** hapus dari repo, atau jadikan pengecualian.
- **Selesai** (commit "fix: selesaikan sisa temuan audit"): pemilik memilih menghapus. `.claude/launch.json` ikut dihapus.

### [x] 12. Bagian paling rawan belum punya tes
- `DownloadRunner` dan cache metadata sudah punya tes sejak temuan 1–5 diperbaiki. Tidak ada tes unit untuk `DownloadManager`, `YtDlpEngine`, dan `HttpFiles`. CI juga belum ada.
- **Selesai** (commit "fix: selesaikan sisa temuan audit"): ada tes untuk `DownloadManager`, `HttpFiles`, `YtDlpUpdater`, dan penyimpanan yang dibatalkan, serta CI di `.github/workflows/ci.yml` (tes, lint, build). `YtDlpEngine` tetap tanpa tes unit karena butuh Python dan FFmpeg di Android.

### [ ] 13. Banyak fitur sudah dirilis tetapi belum dicoba di HP
- Daftarnya ada di "Belum diuji" di [HANDOFF.md](HANDOFF.md). HP dipakai pemilik sehari-hari, jadi tanya dulu.

### [ ] 14. Cadangan kunci rilis belum dipastikan
- Menurut HANDOFF, `downloader-release.keystore` dan `keystore.properties` hanya ada di mesin pemilik. Hanya pemilik yang bisa memastikan cadangannya. Keduanya tidak pernah masuk riwayat git.

## Prioritas rendah

- [x] **15. Batal tepat saat file selesai disimpan** bisa meninggalkan file tanpa catatan: `withContext` di `AndroidMediaStorage.save` membuang hasilnya jika pekerjaannya sudah dibatalkan. Lihat `download/DownloadRunner.kt:60`. Selesai: `ioOrDiscard` menghapus file yang selesai tepat saat dibatalkan.
- [x] **16. Pembatalan unduhan langsung (PineDrama dan foto) bisa tertahan sampai 30 detik** saat jaringan macet, karena `read` tidak bisa dihentikan. Lihat `extractor/HttpFiles.kt:56`. Selesai: panggilan jaringannya ikut diputus saat dibatalkan.
- [x] **17. "Hanya lewat Wi-Fi" hanya membatasi unduhan media.** Pembacaan link, pembaruan yt-dlp, dan APK pembaruan tetap bisa memakai data seluler. Selesai: APK pembaruan dan pembaruan yt-dlp otomatis menunggu Wi-Fi. Membaca link, pembaruan yt-dlp yang pertama, dan tombol pembaruan mesin tetap boleh memakai data seluler; layar Pengaturan menyebut soal membaca link.
- [x] **18. `dist/` berukuran 1,2 GB**, sebagian besar APK lama. Tidak masuk git. Tanya pemilik sebelum menghapus; `riwayat-lama.bundle` di sana bukan APK. Selesai: pemilik menyetujui penghapusan APK selain 1.4.3. Catatan rilis dan `riwayat-lama.bundle` tetap ada; ukurannya sekarang 109 MB.
- [x] **19. Link uji `1080` di `SelfTest.kt:39` sudah privat**, jadi perlu diganti. Selesai: diganti Shorts NASA `VV_JW4iCni0` (32 detik, ada 1080p saat dicek pada 27 Desember 2026).

## Bukan masalah

Sudah diperiksa, jadi tidak perlu diaudit ulang: episode PineDrama yang terkunci tetap tertutup dan dicek ulang sebelum diunduh, path dari FileProvider dibatasi ke foldernya, dan APK pembaruan dicocokkan dengan SHA-256 jika GitHub memberikannya.
