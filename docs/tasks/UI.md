# Aturan bersama semua layar

Baca dulu: `AppContainer.kt`, `core/*.kt`, `download/DownloadManager.kt`, `ui/MainScreen.kt`, `ui/common/*.kt`. Semua itu hanya boleh dibaca.

**Karakter:** alat yang cepat dan tenang. Satu tindakan utama per layar, sedikit teks, tanpa hiasan. Bukan kumpulan kartu.

- Compose Material 3. Warna, tipografi, dan bentuk hanya dari `MaterialTheme`; jangan menulis kode warna. Tidak ada gradien atau bayangan buatan.
- Judul layar: `headlineSmall` rata kiri dengan padding 16 dp, bukan TopAppBar. Jarak memakai kelipatan 4 dp, tepi layar 16 dp.
- Daftar memakai baris polos dengan jarak, bukan kartu di dalam kartu.
- Ikon dari `androidx.compose.material.icons.Icons.Default` / `Icons.AutoMirrored.Filled` paket **core** (Close, Check, CheckCircle, Lock, MoreVert, PlayArrow, Refresh, Share, Delete, Warning, Info, ArrowBack, KeyboardArrowDown, KeyboardArrowUp) atau `R.drawable.ic_download, ic_paste, ic_photo, ic_music, ic_history, ic_status, ic_folder_private, ic_settings`. Ikon lain tidak tersedia.
- Pakai `MediaThumbnail`, `EmptyState`, `DownloadError.message()`, `formatSize`, `formatDuration`, `preferred` yang sudah ada.
- Area sentuh minimal 48 dp. Tombol ikon punya `contentDescription`. Item yang bisa dipilih memakai `selectable`/`toggleable` dengan `Role`. Status tidak boleh hanya dibedakan lewat warna. Tata letak tetap benar pada ukuran huruf 200% dan lebar 320 dp.
- Status UI di `ViewModel` dengan satu `StateFlow` berisi data class/sealed interface, dibaca dengan `collectAsStateWithLifecycle`. ViewModel menerima interface yang diperlukan (bukan Context atau AppContainer) dan dibuat di fungsi layar dengan `viewModel(factory = viewModelFactory { initializer { ... } })`.
- Fungsi layar publik hanya menghubungkan ViewModel; isinya composable privat tanpa ViewModel, dengan minimal satu `@Preview` (dependensi preview tersedia: `androidx.compose.ui.tooling.preview.Preview`).
- `modifier` dari parameter sudah berisi padding scaffold. Jangan membuat `Scaffold` baru.
- Pesan singkat lewat `showMessage`. Kalimat Indonesia sehari-hari, huruf kapital hanya di awal kalimat, tanpa tanda seru. Nama tombol sama dengan tindakannya.
- Error dari `DownloadException` ditampilkan lewat `error.message()`. Exception lain dianggap `DownloadError.UNKNOWN`. `CancellationException` diteruskan.
