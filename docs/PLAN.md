# Rencana: aplikasi Android Simpanin (dulu Downloader)

Status: **semua fase selesai, versi pertama (1.0.0) sudah dirilis**. APK rilis ada di `dist/`.

Yang belum diuji di HP: menyimpan status WhatsApp dengan folder asli (izin harus ditekan pengguna), TikTok slideshow banyak foto, mode "Hanya lewat Wi-Fi", APK 32-bit, dan pemakaian lewat layar pada versi rilis.

Kunci rilis: `downloader-release.keystore` dan `keystore.properties` tidak masuk git. Tanpa keduanya, versi berikutnya tidak bisa dipasang sebagai pembaruan.
Tanggal: 27 Desember 2026

## 1. Tujuan

Satu aplikasi Android (Kotlin) untuk menyimpan media dari YouTube, TikTok, PineDrama, Instagram, dan status WhatsApp. Untuk tiap platform, pengguna mengatur sendiri apakah hasil unduhan masuk ke galeri HP.

**Asumsi saya (koreksi kalau salah):** aplikasi dipakai pribadi dan dipasang lewat APK. Kebijakan Google Play melarang aplikasi pengunduh YouTube, jadi rilis di Play Store tidak termasuk rencana ini.

### Yang dibuat di versi 1

| Platform | Yang bisa diunduh | Cara pakai |
|---|---|---|
| YouTube | Video dan Shorts (pilih resolusi), atau audio saja | Tempel link atau tombol Bagikan |
| TikTok | Video, slideshow foto | Tempel link atau tombol Bagikan |
| PineDrama | Semua episode, atau pilih manual | Tempel link satu episode, daftar episode muncul |
| Instagram | Reels, video, foto, carousel dari postingan publik | Tempel link atau tombol Bagikan |
| WhatsApp | Status foto/video yang sudah dilihat, termasuk WA Business | Tab khusus, izin folder sekali saja |

### Yang tidak dibuat di versi 1

- Playlist/channel YouTube, live streaming, unduh massal satu profil.
- Membuka episode PineDrama yang terkunci atau berbayar. Episode itu tampil dengan ikon gembok dan tidak bisa dipilih.
- Konten akun privat. Login Instagram hanya ditambahkan jika uji Fase 0 menunjukkan postingan publik pun membutuhkannya.
- iOS, server backend, iklan, analitik.

## 2. Hasil pengecekan

### Platform

| Temuan | Status | Dampak |
|---|---|---|
| YouTube terbaca oleh yt-dlp 2026.12.12 di Mac ini | Teruji di Mac, belum di Android | Di Android perlu runtime JavaScript. `youtubedl-android` 0.18.1 sudah membawa QuickJS |
| Paket FFmpeg 0.18.1 dilaporkan gagal jalan karena `libc++_shared.so` tidak ikut ([issue 369](https://github.com/yausername/youtubedl-android/issues/369)) | Laporan pengguna, belum saya uji | Tanpa FFmpeg, video dan audio YouTube resolusi tinggi tidak bisa digabung. Kandidat perbaikan: sertakan file itu dari NDK yang sudah terpasang |
| Daftar episode PineDrama bisa diambil tanpa login | **Teruji**: satu drama mengembalikan 58 episode | Fitur "semua / pilih manual" bisa dibuat |
| URL video PineDrama | **Belum berhasil**: server menjawab 503, lalu "Invalid parameters". yt-dlp juga gagal | Risiko terbesar proyek, harus dibuktikan di Fase 0 |
| Pada drama itu, 52 dari 58 episode bertanda berbayar sekaligus "gratis terbatas" | **Teruji** | Status bisa berubah, jadi dicek ulang tepat sebelum tiap unduhan |
| Status WhatsApp dibaca lewat pemilih folder Android | Dari beberapa sumber, belum diuji di perangkat | Tidak perlu izin akses semua file |
| yt-dlp berfokus pada video, bukan postingan foto | Perlu diuji di Fase 0 | Foto Instagram dan slideshow TikTok kemungkinan butuh extractor sendiri |

### Mesin ini

- Ada: Android SDK 36, build-tools 36.1, NDK 27, emulator dan system image Android 36.1, `adb`, `agy` 1.6.4 dengan `gemini-helium-high` (kuota 100%).
- Perangkat emulator (AVD) tersimpan di SSD eksternal: `~/.android/avd` → `/Volumes/Ibennn APFS/VM`. SSD perlu tersambung; saat dicek 27 Desember 2026 belum tersambung.
- Tidak ditemukan: Gradle dan Android Studio (di folder Applications). Belum ada HP yang tersambung.
- JDK yang terpasang adalah versi 27. Saya memilih JDK 21 untuk build karena lebih aman untuk plugin Android.

### Hasil Fase 0 (27 Desember 2026, Xiaomi 23049PCD8G, Android 15, lewat Wi-Fi)

Tabel di atas adalah kondisi sebelum Fase 0. Hasil ini menggantikannya.

| Uji di HP | Hasil |
|---|---|
| yt-dlp diperbarui dari dalam aplikasi (2025.11.12 → 2026.12.12) | Lolos |
| YouTube 1080p, gambar dan suara digabung | Lolos pada percobaan kedua; pertama ditolak "confirm you're not a bot" |
| YouTube audio ke MP3 | Lolos |
| TikTok video | Lolos |
| TikTok foto (1 foto) | Lolos dengan plugin kecil `tiktokphoto.py` |
| Instagram Reel | Lolos pada percobaan kedua; pertama dijawab kosong |
| Instagram carousel foto (2 foto) | Lolos |
| PineDrama: daftar 58 episode dan satu episode gratis | Lolos |

Hasil Fase 2: link Bagikan PineDrama asli (48 episode), YouTube, audio, TikTok, dan Instagram lolos lewat antrean sebenarnya: unduh, simpan, pindah galeri ↔ pribadi, hapus, dan batal. Analisis link YouTube di HP sekitar 30 detik pada pemakaian pertama dan 11 detik setelahnya (`ytplayercache.py`).

Kontrak yang berlaku adalah kode di `core/`, bukan cuplikan di bagian 5.

Belum diuji: TikTok slideshow berisi banyak foto, folder status WhatsApp, APK `armeabi-v7a`.

Keputusan dari hasil ini:

- `extractor/photo/` tidak diperlukan. Foto Instagram dan TikTok diambil lewat yt-dlp (`thumbnails`), TikTok memakai plugin.
- yt-dlp wajib diperbarui saat aplikasi pertama dibuka karena versi bawaannya terlalu tua.
- Kegagalan sementara dari YouTube dan Instagram dicoba ulang otomatis dengan jeda, maksimal 3 kali.
- PineDrama memakai identitas `aid=845221`. Episode hanya bisa diunduh jika bertanda gratis terbatas, sudah dibeli, atau jelas tidak berbayar. Tanda yang tidak lengkap dianggap terkunci.
- Untuk 1080p ke bawah, pilih H.264 lebih dulu supaya videonya terbaca di lebih banyak HP dan aplikasi.
- APK debug `arm64-v8a` berukuran 92 MB.

## 3. Pilihan pendekatan

| | A. yt-dlp di dalam aplikasi + extractor kecil **(pilihan saya)** | B. Semua extractor ditulis sendiri di Kotlin | C. Server sendiri |
|---|---|---|---|
| Kelebihan | Mesin yt-dlp bisa diperbarui dari dalam aplikasi tanpa APK baru; tanpa biaya server | APK kecil | Perbaikan cukup di server |
| Kekurangan | APK besar (pustaka mentah 59 MB + 139 MB untuk 4 jenis prosesor; dipecah per prosesor) | Mudah rusak, YouTube sangat sulit dirawat | Biaya bulanan, IP server gampang diblokir |

Pilihan A dipakai untuk YouTube, TikTok, dan video Instagram. PineDrama memakai extractor Kotlin sendiri; postingan foto lewat yt-dlp. WhatsApp hanya menyalin file lokal.

## 4. Perilaku aplikasi

### Layar

1. **Beranda**: kolom link dengan tombol Tempel, platform dikenali otomatis, lalu pratinjau dan pilihan kualitas.
2. **Episode** (PineDrama): sampul dan judul, grid nomor episode, tombol Pilih semua, pilih rentang (misalnya 10–25), ikon gembok, tombol "Unduh N episode".
3. **Status**: pilihan WhatsApp / WA Business, grid foto dan video, pilih banyak, Simpan.
4. **Unduhan**: antrean dengan progres, batal, dan coba lagi; riwayat dengan putar, bagikan, hapus, pindah ke galeri.
5. **Pengaturan**: tombol galeri per platform, kualitas default, Wi-Fi saja, perbarui mesin yt-dlp, tema.

### Aturan galeri

| Tombol per platform | Video dan foto | Audio |
|---|---|---|
| Nyala (default) | `Movies/Downloader/<Platform>` atau `Pictures/Downloader/<Platform>`, terlihat di galeri | `Music/Downloader`, terlihat di pemutar musik |
| Mati | Folder pribadi aplikasi, hanya terlihat di tab Unduhan | Sama |

- Perubahan tombol berlaku untuk unduhan berikutnya. File lama dipindah lewat "Pindah ke galeri" / "Keluarkan dari galeri".
- File di folder pribadi **ikut terhapus saat aplikasi di-uninstall**. Peringatan ini tampil di Pengaturan.
- PineDrama disimpan per folder judul: `Judul/Judul - E001.mp4`.

### Aturan unduhan

- Berjalan di latar belakang dengan notifikasi. Maksimal 2 unduhan sekaligus, sisanya antre.
- Satu episode gagal tidak menghentikan episode lain. "Coba lagi yang gagal" hanya mengulang yang gagal.
- URL video diambil tepat sebelum diunduh karena bisa kedaluwarsa.
- File ditulis ke folder sementara, lalu dipindah setelah lengkap. Galeri tidak pernah berisi file setengah jadi.
- Ruang penyimpanan dicek sebelum mulai jika ukurannya diketahui.
- Pesan gagal harus jelas: link tidak dikenali, konten privat, perlu login, wilayah dibatasi, episode terkunci, tidak ada internet, penyimpanan penuh.

## 5. Teknis

- Kotlin, Jetpack Compose, Material 3, satu modul `app`, paket `com.downloader.app`.
- Android 10 ke atas (`minSdk 29`), `compileSdk 36`. APK terpisah untuk `arm64-v8a` dan `armeabi-v7a`.
- Room (antrean dan riwayat), DataStore (pengaturan), WorkManager dengan foreground service, OkHttp, kotlinx.serialization, Coil.
- Dependensi dirangkai manual lewat `AppContainer`, tanpa Hilt.
- Versi pasti dikunci di `gradle/libs.versions.toml` pada Fase 0 setelah terbukti bisa di-build bersama.

### Struktur dan pemilik file

| Folder di `com/downloader/app/` | Isi |
|---|---|
| `core/` | Kontrak bersama: `Platform`, model, interface, jenis error |
| `data/` | Room dan DataStore |
| `storage/` | Penyimpanan galeri dan folder pribadi |
| `download/` | Antrean, worker, notifikasi |
| `extractor/ytdlp/`, `extractor/pinedrama/` | Pengambil media per sumber |
| `whatsapp/` | Pembaca folder status |
| `ui/home`, `ui/episodes`, `ui/status`, `ui/downloads`, `ui/settings` | Satu folder per layar |

### Kontrak inti (dibekukan sebelum agy mulai)

```kotlin
enum class Platform { YOUTUBE, TIKTOK, PINEDRAMA, INSTAGRAM, WHATSAPP }
enum class MediaKind { VIDEO, IMAGE, AUDIO }

interface MediaExtractor {
    fun canHandle(url: String): Boolean
    suspend fun resolve(url: String): ResolvedMedia
    suspend fun download(request: DownloadRequest, target: File, onProgress: (Progress) -> Unit)
}

sealed interface ResolvedMedia {
    data class Single(val item: MediaItem, val qualities: List<Quality>) : ResolvedMedia
    data class Gallery(val title: String, val items: List<MediaItem>) : ResolvedMedia
    data class Series(val id: String, val title: String, val coverUrl: String?, val episodes: List<Episode>) : ResolvedMedia
}

data class Episode(val videoId: String, val number: Int, val access: EpisodeAccess)
enum class EpisodeAccess { FREE, LIMITED_FREE, PURCHASED, LOCKED }

interface MediaStorage {
    suspend fun save(temp: File, meta: MediaMeta, toGallery: Boolean): StoredMedia
    suspend fun move(media: StoredMedia, toGallery: Boolean): StoredMedia
    suspend fun delete(media: StoredMedia)
}

interface SettingsRepository {
    fun saveToGallery(platform: Platform): Flow<Boolean>
    suspend fun setSaveToGallery(platform: Platform, enabled: Boolean)
}
```

## 6. Pembagian kerja

**Claude:** bagian berisiko, kontrak, integrasi, review, build, dan pengujian.
**agy (`gemini-helium-high`):** tugas dengan batas jelas, maksimal 4 agen sekaligus.

### Fase 0: pembuktian (Claude)

1. Siapkan JDK 21, Gradle wrapper, dan proyek kosong yang bisa di-build. Pengujian memakai HP Android lewat Wi-Fi.
2. Buktikan di HP: YouTube di atas 720p menghasilkan satu file yang punya gambar dan suara.
3. Buktikan PineDrama: link Bagikan → ID drama → daftar episode → satu episode gratis terunduh dan bisa diputar.
4. Uji satu link untuk TikTok video, TikTok slideshow, Instagram Reel, dan Instagram foto.

**Titik keputusan:** hasilnya saya laporkan sebelum lanjut. Kalau PineDrama tidak bisa dibuktikan, Anda memilih: tunda fitur itu atau coba cara lain. Platform lain tetap jalan.

### Fase 1: fondasi (Claude)

Kontrak `core/`, `AppContainer`, navigasi, tema, implementasi palsu untuk tiap interface, serta aturan kerja di `AGENTS.md`.

### Fase 2: gelombang agy pertama (paralel)

| Agen | Tugas | Hanya boleh mengubah |
|---|---|---|
| A1 | Room dan DataStore beserta tes | `data/` |
| A2 | Penyimpanan galeri/pribadi beserta tes | `storage/` |
| A3 | Pembaca status WhatsApp | `whatsapp/` |
| A4 | Pengenal link dan nama file aman beserta tes | `core/link/` |

Pada saat yang sama Claude mengerjakan `extractor/` dan `download/`.

### Fase 3: gelombang agy kedua (paralel)

| Agen | Tugas | Hanya boleh mengubah |
|---|---|---|
| B1 | Beranda dan Pengaturan | `ui/home/`, `ui/settings/` |
| B2 | Pemilih episode | `ui/episodes/` |
| B3 | Status WhatsApp | `ui/status/` |
| B4 | Unduhan dan riwayat | `ui/downloads/` |

### Fase 4: integrasi dan pengujian (Claude)

Sambungkan semua bagian, uji di HP, perbaiki, lalu hasilkan APK.

### Aturan untuk agy

```bash
agy -p "<isi tugas>" --model gemini-helium-high --mode accept-edits --output-format json
```

- Tiap tugas memuat kontrak, daftar file yang boleh diubah, dan kriteria selesai.
- agy tidak menjalankan Gradle, tidak menambah dependensi, dan tidak menyentuh git. Build dijalankan Claude satu per satu supaya tidak bentrok.
- Tanpa `--dangerously-skip-permissions`.
- Setelah tiap gelombang: cek file di luar batas, baca seluruh kodenya, build, dan jalankan tes. Kesalahan kecil saya perbaiki sendiri; kesalahan besar dikembalikan ke agen yang sama.
- Isi tugas dan kode proyek dikirim ke layanan Gemini lewat akun agy Anda.

## 7. Kriteria selesai

- [ ] YouTube: video di atas 720p dan audio saja bisa diputar.
- [ ] TikTok dan Instagram: video dan foto terunduh dari link publik.
- [ ] PineDrama: Pilih semua, rentang, dan manual berfungsi; episode terkunci tidak bisa dipilih; gagal satu tidak menghentikan yang lain.
- [ ] WhatsApp: izin folder tetap berlaku setelah aplikasi dibuka ulang.
- [ ] Untuk kelima platform: tombol galeri nyala membuat file muncul di galeri, tombol mati membuatnya tidak muncul.
- [ ] Unduhan tetap berjalan saat aplikasi di latar belakang; batal tidak meninggalkan file sisa.
- [ ] Tes unit lulus dan APK rilis bisa dipasang.

Izin folder WhatsApp harus Anda setujui sendiri di HP saat pengujian.

## 8. Risiko

| Risiko | Penanganan |
|---|---|
| PineDrama mengubah atau menutup endpoint tidak resminya | Kode terisolasi di satu folder; perbaikannya butuh APK baru |
| YouTube mengubah sistemnya | Tombol perbarui yt-dlp. Jika kelak wajib token tambahan, QuickJS mungkin tidak cukup |
| Instagram membatasi akses tanpa login | Diuji di Fase 0; login di dalam aplikasi jadi opsi |
| Android membatasi lama kerja di latar belakang | Antrean tersimpan dan dilanjutkan otomatis |
| `youtubedl-android` berlisensi GPL-3.0 | Aman untuk pemakaian pribadi; jika APK dibagikan, kode sumber juga harus disediakan |

Mengunduh konten bisa melanggar ketentuan platform atau hak cipta. Aplikasi ini ditujukan untuk konten milik sendiri atau yang memang boleh disimpan.

## 9. Yang perlu diunduh saat mulai

| Item | Sumber | Ukuran |
|---|---|---|
| JDK 21 (`openjdk@21`) | Homebrew | Belum diketahui; JDK 27 yang terpasang memakai 391 MB |
| Gradle 9.x | services.gradle.org | Belum diketahui |
| `youtubedl-android` + FFmpeg 0.18.1 | Maven Central | 59 MB + 139 MB |
| Plugin Android, Kotlin, dan pustaka AndroidX | Google Maven dan Maven Central | Belum diketahui |

Ruang kosong saat ini 22 GB. Tidak ada commit atau push tanpa izin terpisah.
