# B4: Riwayat unduhan

Hanya boleh membuat file di `ui/downloads/` dan `app/src/test/java/com/downloader/app/ui/downloads/`.

`@Composable fun DownloadsScreen(container: AppContainer, showMessage: (String) -> Unit, modifier: Modifier)`

- Judul "Riwayat". Kosong: `EmptyState` "Belum ada unduhan".
- Bagian "Berjalan" (RUNNING lalu QUEUED, terlama di atas) dan "Selesai" (DONE, FAILED, CANCELED, terbaru di atas).
- Filter platform berupa `FilterChip` yang bisa digulir mendatar, hanya untuk platform yang ada datanya, muncul jika ada lebih dari satu.
- Drama: record dengan `spec.folder` yang sama digabung menjadi satu kelompok yang bisa dibuka/tutup dengan judul drama, "12 dari 48 selesai", progres kelompok, dan tindakan "Batalkan semua" atau "Coba lagi yang gagal". Kelompok berada di "Berjalan" selama ada yang aktif. Saat dibuka, episode urut nomor. Item kelompok dan episode sama-sama item `LazyColumn` (bukan Column di dalam item) supaya ringan.
- Baris: `MediaThumbnail` 56 dp bersudut kecil (untuk DONE pakai `media.uri`, selain itu `spec.thumbnailUrl`), judul maksimal 2 baris, lalu keterangan: platform dan salah satu dari: "Menunggu", "Mengunduh 45%", ukuran dan "Galeri"/"Pribadi", pesan error, atau "Dibatalkan". RUNNING memakai `LinearProgressIndicator` (tak tentu jika progress null).
- Tindakan: aktif → tombol batal (Close). FAILED/CANCELED → tombol coba lagi (Refresh). DONE → tekan baris untuk membuka. Menu MoreVert: Bagikan, "Pindah ke galeri" atau "Keluarkan dari galeri", Hapus. Record gagal/batal punya "Hapus dari riwayat".
- Buka: `Intent.ACTION_VIEW` dengan URI dan `mimeType`, `FLAG_GRANT_READ_URI_PERMISSION`. Bagikan: `ACTION_SEND` dengan `EXTRA_STREAM`, `ClipData`, dan izin baca, dalam `Intent.createChooser`. Tangani `ActivityNotFoundException`. Sebelum membuka atau berbagi, cek `container.storage.exists(media)`; jika hilang, tampilkan "File sudah tidak ada di HP ini".
- Hapus meminta konfirmasi `AlertDialog` "Hapus file ini?" yang menjelaskan bahwa file di HP ikut terhapus. Kelompok drama punya "Hapus semua" dengan jumlah file di konfirmasinya. Hapus dan pindah berjalan di `container.scope` supaya tidak terputus saat layar ditutup, dan kegagalannya memunculkan pesan.
- Pindah: selama proses, tampilkan indikator di baris itu dan nonaktifkan menunya.
- Pengelompokan dan pengurutan adalah fungsi murni di file terpisah, dihitung di ViewModel dengan `flowOn(Dispatchers.Default)`, dan dites di JVM. `LazyColumn` memakai `key` dan `contentType`.
