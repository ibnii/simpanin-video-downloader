# B3: Status WhatsApp

Hanya boleh membuat file di `ui/status/` dan `app/src/test/java/com/downloader/app/ui/status/`.

`@Composable fun StatusScreen(container: AppContainer, showMessage: (String) -> Unit, modifier: Modifier)`

- Judul "Status WhatsApp". Jika WhatsApp dan WA Business sama-sama terpasang, tampilkan `SingleChoiceSegmentedButtonRow` "WhatsApp" / "WA Business". Jika hanya satu, langsung pakai yang itu. Jika tidak ada, `EmptyState` yang menjelaskannya.
- Belum ada izin: `EmptyState` dengan ikon status, judul "Izinkan akses ke folder status", isi "Di layar berikutnya, tekan **Gunakan folder ini** lalu **Izinkan**. Cukup sekali." (tanpa tanda bintang), tombol "Buka folder". Pakai `container.statuses.accessIntent(account)` lewat `ActivityResultContracts.StartActivityForResult`, lalu `grantAccess`. Hasil false memunculkan pesan "Folder yang dipilih bukan folder status. Coba lagi tanpa pindah folder.". `ActivityNotFoundException` ditangani.
- Izin dan daftar diperiksa ulang tiap kali layar kembali aktif (`LifecycleResumeEffect`), dan lewat tarik untuk memuat ulang (`PullToRefreshBox`).
- Daftar kosong: jelaskan bahwa hanya status yang sudah dibuka di WhatsApp yang muncul.
- Filter `FilterChip`: Semua, Foto, Video.
- Grid 3 kolom persegi dengan `MediaThumbnail` (URI konten; frame video didukung Coil), tanda putar pada video. Tekan membuka pratinjau; tekan lama masuk mode pilih. Dalam mode pilih, tekan memilih atau melepas, dan kembali keluar dari mode pilih.
- Mode pilih: baris atas berisi jumlah terpilih, "Pilih semua", dan tombol tutup; bawah menempel tombol "Simpan 4 status".
- Pratinjau: dialog layar penuh. Foto dengan `ContentScale.Fit`. Video diputar dengan `android.widget.VideoView` lewat `AndroidView` dan `MediaController`, dilepas saat ditutup. Ada tombol "Simpan" dan tutup.
- Menyimpan: `container.manager.enqueue(items.map { DownloadSpecs.status(it, toGallery) })`, `toGallery` dari `settings.galleryPlatforms`. Lalu `showMessage("Menyimpan 4 status")` dan keluar dari mode pilih.
- Tes JVM untuk logika filter dan pilihan di ViewModel dengan palsuan sederhana.
