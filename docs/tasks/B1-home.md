# B1: Beranda dan Pengaturan

Hanya boleh membuat file di `ui/home/`, `ui/settings/`, dan `app/src/test/java/com/downloader/app/ui/home/`.

## `HomeScreen(container: AppContainer, sharedText: String?, onSharedTextUsed: () -> Unit, onOpenDownloads: () -> Unit, showMessage: (String) -> Unit, modifier: Modifier)`

- Kosong: judul "Unduh", kolom link satu baris (keyboard URI, tombol hapus di dalam kolom), tombol utama "Tempel link" selebar layar yang membaca clipboard dan **langsung memproses**, lalu satu baris keterangan platform yang didukung: YouTube, TikTok, PineDrama, Instagram. Jika kolom berisi teks yang diketik, tombolnya menjadi "Cari". Aksi Done di keyboard juga memproses.
- Clipboard hanya dibaca saat tombol ditekan. Clipboard kosong atau tanpa link yang didukung (`parseLink` null) memunculkan pesan di bawah kolom, bukan snackbar.
- `sharedText` yang tidak null langsung diproses sekali, lalu `onSharedTextUsed()` dipanggil.
- Memproses: `container.resolve(link)`. Tampilkan indikator dengan nama platform, tombol "Batal", dan setelah 6 detik keterangan "YouTube bisa butuh sampai 30 detik saat pertama kali." khusus YouTube. Selama memproses, layar dijaga tetap menyala (`LocalView.current.keepScreenOn`, dilepas lewat `DisposableEffect`). Permintaan baru membatalkan yang lama.
- Gagal: pesan di tempat dengan tombol "Coba lagi".
- Hasil `Single`: thumbnail 16:9, judul maksimal 2 baris, pembuat dan durasi, pilihan kualitas berupa `FilterChip` dalam `FlowRow` (kelompok "Video" dan "Audio"), default `options.preferred(settings.preferredHeight)`.
- Hasil `Gallery`: grid 3 kolom yang bisa dipilih, semua terpilih di awal, tanda video pada item video, tombol "Pilih semua"/"Kosongkan". Jika hanya satu item, tampilkan besar tanpa pilihan.
- Hasil `Series`: tampilkan `com.downloader.app.ui.episodes.EpisodePicker(series, saveToGallery, onSaveToGalleryChange, onDownload, onClose, modifier)` memenuhi layar. Dibuat agen lain; jangan dibuat sendiri.
- Untuk Single dan Gallery ada baris Switch "Simpan ke galeri" yang nilai awalnya dari `settings.galleryPlatforms`. Perubahan di sini hanya berlaku untuk unduhan ini, tidak mengubah pengaturan.
- Tombol unduh menempel di bawah layar: "Unduh 1080p", "Unduh audio MP3", "Unduh 5 item". Setelah `container.manager.enqueue(DownloadSpecs...)`: kembali ke keadaan kosong, `showMessage("Ditambahkan ke unduhan")`, lalu `onOpenDownloads()`.
- Android 13+: izin `POST_NOTIFICATIONS` diminta sekali saat unduhan pertama ditekan. Unduhan tetap berjalan apa pun jawabannya.
- Tombol kembali sistem dan tombol tutup dari hasil kembali ke keadaan kosong (`BackHandler`). Keadaan bertahan saat pindah tab dan rotasi karena ada di ViewModel.

## `SettingsScreen(container: AppContainer, showMessage: (String) -> Unit, modifier: Modifier)`

Satu halaman gulir, dengan judul kelompok `titleSmall` berwarna primary:
1. **Simpan ke galeri**: satu Switch untuk tiap `Platform`. Keterangan di bawah: "Jika dimatikan, file hanya terlihat di Riwayat dan ikut terhapus saat aplikasi dihapus. Berlaku untuk unduhan berikutnya."
2. **Unduhan**: kualitas video utama (dialog radio: 2160p, 1440p, 1080p, 720p, 480p, 360p), Switch "Hanya lewat Wi-Fi". Setelah diubah, panggil `container.manager.applyNetworkSetting()`.
3. **Tampilan**: tema (Ikuti sistem, Terang, Gelap) dengan `SingleChoiceSegmentedButtonRow`.
4. **Mesin unduh**: versi `container.engine.installedVersion()` (dibaca di `Dispatchers.IO`, bisa null), tombol "Perbarui" memanggil `container.engine.update()` dengan indikator; hasilnya: UPDATED "Mesin unduh sudah diperbarui", ALREADY_LATEST "Mesin unduh sudah versi terbaru", BUSY "Tunggu unduhan selesai dulu", FAILED "Gagal memperbarui. Periksa internet, lalu coba lagi". Untuk kelas `YtDlpEngine`, ViewModel menerima fungsi suspend, bukan kelasnya.

Tes JVM untuk logika ViewModel Beranda dengan palsuan sederhana (`Dispatchers.setMain`): link tidak didukung, sukses, gagal lalu coba lagi, permintaan baru membatalkan yang lama.
