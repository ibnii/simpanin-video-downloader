<p align="center">
  <img src="docs/images/icon.svg" width="96" alt="Ikon Simpanin">
</p>

<h1 align="center">Simpanin</h1>

<p align="center">
  Simpan video, foto, drama pendek satu judul penuh, dan status WhatsApp ke HP Android Anda.<br>
  Tanpa server, tanpa akun, tanpa iklan.
</p>

<p align="center"><a href="README.md">English</a> · <b>Bahasa Indonesia</b></p>

<p align="center">
  <img src="docs/images/episodes.png" width="270" alt="Pemilih episode dengan episode 1 dan 2 dari 48 terpilih">
  &nbsp;&nbsp;
  <img src="docs/images/quality.png" width="270" alt="Video YouTube dengan pilihan kualitas 144p sampai 2160p dan audio">
</p>

## Yang bisa disimpan

| Sumber | Isi |
|---|---|
| **YouTube** | Video dan Shorts sampai kualitas terbaik yang tersedia, atau audio M4A dan MP3 |
| **TikTok** | Video dan postingan foto |
| **PineDrama** | Drama pendek: semua episode, rentang, atau pilih sendiri |
| **FreeReels** | Drama pendek dengan dubbing Indonesia, atau dengan subtitle Indonesia di dalam videonya |
| **Instagram** | Reels, foto, dan carousel campuran dari postingan publik |
| **WhatsApp** | Status foto dan video yang sudah Anda lihat, termasuk WA Business |

## Fitur

- **Anda yang menentukan apa yang masuk galeri.** Ada satu tombol untuk tiap platform. Jika dimatikan, file tidak muncul di galeri, dan bisa dipindah kapan saja.
- **Unduh lewat tombol Bagikan** dari aplikasi lain, atau salin link lalu tekan *Tempel link*.
- **Lanjutkan drama dengan mudah.** Episode yang sudah diunduh diberi tanda, dan enam berikutnya bisa dipilih sekali tekan.
- **Koleksi per platform.** Semua yang tersimpan terbagi menurut asalnya, dan drama dikelompokkan per judul.
- **Tonton langsung di aplikasi.** Geser untuk pindah episode drama. Di video lain, ketuk dua kali untuk lompat 5 detik. Subtitle bisa disembunyikan, digeser, dan diubah ukuran, warna, serta fontnya.
- **Unduhan tetap jalan di latar belakang**, juga saat layar mati. Dua berjalan sekaligus, sisanya antre.
- **Satu episode gagal tidak menghentikan yang lain.** Cukup ulangi yang gagal.
- **Mesin unduh memperbarui dirinya sendiri**, jadi banyak perubahan situs tidak butuh APK baru.
- **Sedikit izin.** Akses semua file tidak wajib dan hanya dipakai untuk membuat folder Simpanin di memori utama; tanpa itu, unduhan masuk ke Download/Simpanin. Untuk WhatsApp, cukup izinkan satu folder, sekali saja.

## Pasang

Butuh Android 10 ke atas. Aplikasi ini tidak ada di Play Store.

1. Buka [rilis terbaru](https://github.com/ibnii/simpanin-video-downloader/releases/latest) di HP.
2. Unduh APK `arm64-v8a` untuk hampir semua HP sekarang, atau `armeabi-v7a` untuk HP lama.
3. Buka filenya, lalu izinkan pemasangan dari sumber itu jika diminta Android.

Mulai versi 1.2.0, pembaruan bisa dicek dan dipasang dari **Pengaturan > Pembaruan Simpanin**. Pengecekan berjalan saat halaman itu dibuka, tanpa pemberitahuan otomatis. Dari versi yang lebih lama, pasang APK baru langsung di atasnya. Jangan uninstall dulu, karena riwayat dan file yang disimpan di dalam aplikasi ikut terhapus.

Ukuran APK hampir 60 MB karena membawa Python dan FFmpeg sendiri.

## Cara pakai

1. Salin link, atau tekan **Bagikan** di aplikasi lain dan pilih Simpanin.
2. Pilih resolusi atau audio saja. Untuk album dan drama, pilih foto atau episodenya. Supaya video langsung diunduh tanpa ditanya, matikan **Pengaturan > Tanya setiap kali unduh**.
3. Pantau unduhannya di **Unduh** atau **Riwayat**.

Untuk WhatsApp, buka tab **Status**, tekan **Buka folder**, lalu *Gunakan folder ini* dan *Izinkan*.

## Perlu diketahui

- Link YouTube pertama bisa butuh sekitar 30 detik untuk dibaca. Berikutnya sekitar 10 detik.
- YouTube dan Instagram kadang menolak sesaat. Aplikasi mencoba ulang sendiri.
- Postingan privat tidak didukung, dan episode PineDrama dan FreeReels yang terkunci tidak bisa diunduh.
- Dengan folder Simpanin di memori utama, file di luar galeri disimpan di `Simpanin/Pribadi` dan tetap ada setelah uninstall. Tanpa folder itu, file tersebut ada di dalam aplikasi dan ikut terhapus saat uninstall.
- Subtitle FreeReels adalah trek terpisah di dalam file, jadi belum tentu tampil di galeri atau pemutar lain.
- Dukungan PineDrama dan FreeReels memakai API tidak resmi dan bisa berhenti berfungsi kapan saja.

## Build

Butuh JDK 21 dan Android SDK dengan platform 37.2 serta build-tools 36.1.0.

```bash
git clone https://github.com/ibnii/simpanin-video-downloader.git
cd simpanin-video-downloader
echo "sdk.dir=/path/ke/Android/sdk" > local.properties
./gradlew :app:assembleDebug
```

APK-nya ada di `app/build/outputs/apk/debug/`. Jalankan tes dengan `./gradlew :app:testDebugUnitTest`.

Link FreeReels hanya berfungsi jika `local.properties` berisi `freereels.signKey` saat build. Tanpa itu, fitur lain tetap berjalan.

Build rilis hanya ditandatangani jika ada `keystore.properties` di folder utama, berisi `storeFile`, `storePassword`, `keyAlias`, dan `keyPassword`.

Detail teknis, keputusan, dan jebakan yang sudah ditemukan ada di [docs/HANDOFF.md](docs/HANDOFF.md).

## Gunakan dengan bijak

Simpan hanya konten milik Anda atau yang memang boleh Anda simpan. Mengunduh bisa melanggar ketentuan platform atau hak cipta di tempat Anda. Simpanin tidak berafiliasi dengan YouTube, TikTok, PineDrama, FreeReels, Instagram, atau WhatsApp.

## Lisensi

Simpanin adalah perangkat lunak bebas berlisensi [GNU General Public License v3.0](LICENSE). Jika Anda membagikan versi yang diubah, kode sumbernya harus ikut dibagikan dengan lisensi yang sama. Di dalamnya ada youtubedl-android yang juga berlisensi GPL-3.0.
