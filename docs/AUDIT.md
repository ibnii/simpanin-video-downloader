# Hasil audit 29 Desember 2026

Audit seluruh kode di versi 1.6.6 (commit `09da93f`). Ada **14 temuan: 1 tinggi, 4 sedang, 9 rendah**. Semuanya diperbaiki di versi 1.6.7, kecuali satu branch lama di GitHub (nomor 14) yang menunggu keputusan pemilik.

Bagian "Perbaikan di 1.6.7" menulis apa yang diubah dan buktinya. Penjelasan tiap temuan di bawahnya dibiarkan seperti saat audit.

Audit sebelumnya (versi 1.6.4, 14 temuan, semuanya sudah diperbaiki) bisa dibaca dengan `git show 09da93f:docs/AUDIT.md`.

## Perbaikan di 1.6.7

"Emulator" berarti dicoba di `Simpanin_32GB` (Android 16) lewat layar atau tes instrumentasi. Tidak ada yang dicoba di HP.

| No | Yang diubah | Bukti |
|---|---|---|
| 1 | Jika Android menolak memberi nomor, aplikasi memberi nomor sendiri mulai `(32)`, juga di folder pilihan | Emulator: 40 file bernama sama di `Download/Simpanin` dan 36 di folder pilihan yang asli, termasuk yang bersamaan |
| 2 | Berkas pengaturan yang rusak diganti yang kosong, dan pertanyaan folder bisa ditutup walaupun jawabannya gagal disimpan | Emulator: kedua berkas diisi data acak |
| 3 | File yang dihapus dari luar dihitung belum diunduh di Koleksi, pemilih, pemutar, dan unduh otomatis (`download/Library.kt`) | Emulator: hapus lewat path, sampah galeri lalu dikembalikan, dan menghapus episode yang sedang dibuka |
| 4 | Link yang sudah menunggu pilihan langsung membuka pemilihnya, juga untuk alamat lengkap dari link pendek | Emulator dan tes unit |
| 5 | Kedua letak folder status diterima, dan pemilih dibuka di letak lama untuk Android 10 | Emulator Android 16 dengan pemilih folder asli; di Android 10 belum dicoba |
| 6 | Nomor versi mesin dihapus jika programnya hilang atau ternyata versi bawaan, dan data aplikasi tidak ikut pindah HP | Emulator: program dihapus, dan program bawaan dipasang di bawah nomor versi baru |
| 7 | Video PineDrama dan foto dicoba ulang setelah 2 dan 5 detik dengan alamat baru, dan akses episode dicek lagi tiap kali | Tes unit |
| 8 | Status yang sudah tersimpan diberi tanda dan dilewati "Pilih semua"; pilihan yang tersembunyi oleh filter dilepas | Emulator dan tes unit |
| 9 | Pemutar menolak alamat selain `content://` dengan pesan | Emulator |
| 10 | Sisa `.part` dihapus saat aplikasi dimulai, hanya di folder platform dan drama | Emulator (folder pribadi dan folder pilihan) dan tes unit |
| 11 | Jackson 2.23.1, commons-compress 1.28.0, commons-io 2.22.0, dan Guava 33.8.0 lewat `constraints` | OSV mencatat 0 celah; pemasangan baru versi rilis di emulator berhasil mengunduh video dan MP3 |
| 12 | Tes untuk `HomeFolder`, `PickedFolder`, `PineDramaExtractor`, `LinkExpander`, `DownloadWorker`, dan `PlayerViewModel` | 404 tes unit, sebelumnya 299 |
| 13 | CI ikut menjalankan `assembleRelease` | Aturan R8 yang kurang untuk nomor 11 langsung ketahuan dengan cara ini di mesin pemilik |
| 14 | Label sampul satu baris, "Anda", dan `lockedControl` dihapus | Emulator dengan huruf 200% |

Setelah itu semua perubahan diaudit ulang. Yang ditemukan dan ikut diperbaiki:

- Dua catatan dari 1.6.6 bisa menunjuk ke satu file yang sama, sehingga menghapus satu ikut menghapus file yang lain. Catatan yang lebih lama sekarang dihapus saat aplikasi dimulai.
- Pemutar yang dibuka lagi setelah prosesnya dimatikan Android bisa salah episode jika ada episode yang filenya hilang.
- Di Android 11 ke atas, folder status lama yang kosong tidak lagi dianggap sebagai izin yang cukup.
- Video yang dipindah ke folder lain saat sedang diputar dilanjutkan dari tempat barunya.

## Keadaan saat audit

| Pemeriksaan | Hasil |
|---|---|
| Tes unit | 299 lolos |
| Lint | 0 error, 23 peringatan, 2 petunjuk |
| Build debug dan rilis (R8) | Lolos |
| Tes instrumentasi di emulator Android 16 | 23 lolos |
| Uji link asli di emulator (`EndToEndTest`, 11 langkah) | 11 lolos |
| CI GitHub untuk commit ini | Hijau |
| APK di GitHub Releases | SHA-256 sama dengan hasil build dari commit ini |

Semua percobaan dilakukan di emulator `Simpanin_32GB`. Tidak ada yang dicoba di HP.

## Daftar temuan

"Terbukti" berarti masalahnya muncul saat dicoba di emulator atau lewat tes sementara. "Dari kode" berarti hanya terbaca dari kode.

| No | Prioritas | Temuan | Bukti |
|---|---|---|---|
| 1 | Tinggi | File ke-33 dengan nama yang sama selalu gagal disimpan | Terbukti di emulator |
| 2 | Sedang | File pengaturan yang rusak mengunci aplikasi | Terbukti di emulator |
| 3 | Sedang | File yang dihapus dari luar aplikasi tetap dianggap ada | Terbukti di emulator |
| 4 | Sedang | "Tambah" yang kedua tidak membuka pemilih episode | Terbukti di emulator dan tes |
| 5 | Sedang | Tab Status tidak bisa dipakai di Android 10 | Dari kode dan sumber luar |
| 6 | Rendah | Mesin unduh lama bisa dianggap versi terbaru | Terbukti di simulasi |
| 7 | Rendah | Video PineDrama dan foto tidak dicoba ulang saat server menolak | Terbukti lewat tes untuk PineDrama |
| 8 | Rendah | Status WhatsApp yang sama bisa tersimpan berkali-kali | Terbukti di emulator |
| 9 | Rendah | Aplikasi tertutup saat meneruskan video `file://` | Terbukti di emulator |
| 10 | Rendah | Sisa file `.part` tidak pernah dibersihkan | Dari kode |
| 11 | Rendah | Pustaka bawaan `youtubedl-android` sudah tua | Terbukti di basis data OSV |
| 12 | Rendah | Bagian paling rumit tidak punya tes otomatis | Dicek |
| 13 | Rendah | CI tidak membangun versi rilis | Dicek |
| 14 | Rendah | Hal kecil di tampilan, dokumen, dan repo | Dicek |

Nomor baris di bawah berlaku untuk commit di atas. Jalur file dihitung dari `app/src/main/java/com/downloader/app/`.

## Tinggi

### 1. File ke-33 dengan nama yang sama selalu gagal disimpan

- **Lokasi:** `storage/MediaStoreGallery.kt:39`.
- **Sebab:** Android hanya mau menambah nomor sampai `(31)`. Setelah ada 32 file bernama sama, `resolver.insert` melempar `IllegalStateException: Failed to build unique file`.
- **Kapan terjadi:** nama file diambil dari baris pertama judul atau caption. Caption pendek seperti `#fyp` mudah berulang, dan semua video TikTok masuk ke satu folder.
- **Dampak:** videonya sudah selesai diunduh, lalu gagal saat disimpan. Pesannya "Terjadi kesalahan. Coba lagi, atau perbarui mesin unduh", padahal mencoba lagi selalu gagal dan kuotanya terpakai lagi.
- **Bukti:** 40 kali `AndroidMediaStorage.save` dengan nama yang sama. 32 berhasil, yang ke-33 gagal.
- **Cakupan:** `Download/Simpanin`, yaitu folder bawaan. Folder pilihan sendiri kemungkinan punya batas yang sama (belum dicoba). Folder `Simpanin` di memori utama tidak kena, karena `FileFolder.kt` memberi nomor sendiri tanpa batas.
- **Arah perbaikan:** beri nomor sendiri jika Android menolak, dan terapkan juga di `PickedFolder`.
- **Tes:** simpan 40 file bernama sama di `AndroidMediaStorageTest`, semuanya harus berhasil dan berbeda URI.

## Sedang

### 2. File pengaturan yang rusak mengunci aplikasi

- **Lokasi:** `data/DataStoreSettingsRepository.kt:25`, `data/DataStorePlaybackStore.kt:22`, `ui/folder/DownloadFolder.kt:163`.
- **Sebab:** DataStore dibuat tanpa `corruptionHandler`. Saat filenya rusak, pengaturan bawaan dipakai dan setiap penyimpanan gagal dengan `CorruptionException`. Pertanyaan "Simpan di satu folder" muncul lagi dan tidak bisa ditutup, karena jawabannya tidak pernah tersimpan.
- **Dampak:** aplikasi tidak bisa dipakai sama sekali. Satu-satunya jalan adalah menghapus data aplikasi, yang juga menghapus riwayat. Kerusakan seperti ini jarang terjadi.
- **Bukti:** isi `settings.preferences_pb` diganti data acak. "Pakai Download" dan tombol Kembali tidak menutup dialognya.
- **Arah perbaikan:** pasang `ReplaceFileCorruptionHandler { emptyPreferences() }` di kedua DataStore.
- **Tes:** mulai dengan file rusak, simpan satu pengaturan, lalu pastikan nilainya terbaca lagi.

### 3. File yang dihapus dari luar aplikasi tetap dianggap ada

- **Lokasi:** `ui/player/PlayerParts.kt:326`, `ui/episodes/EpisodeSelection.kt:103`, `ui/player/EpisodesAhead.kt:11`.
- **Sebab:** keberadaan file hanya dicek saat ditekan dari Koleksi atau Riwayat. Bagian lain percaya pada catatan di database.
- **Dampak**, setelah satu episode dihapus lewat galeri atau file manager:
  - Pemutar menulis "Video ini tidak bisa diputar di sini. Format videonya mungkin tidak didukung HP ini", dan tidak menawarkan unduh ulang.
  - Pemilih episode tetap memberi tanda "sudah diunduh", jadi "Semua", "6 berikutnya", dan "Rentang" melewatinya. Unduh otomatis juga menganggapnya sudah ada (dari kode).
  - Koleksi tetap menghitung jumlah dan ukurannya.
- **Jalan keluar sekarang:** hapus episode itu dari Koleksi, lalu unduh lagi. Ini sudah dicoba dan berhasil.
- **Arah perbaikan:** saat halaman drama atau pemutar dibuka, cek `storage.exists`. File yang benar-benar hilang ditampilkan sebagai "belum diunduh". File yang hanya tidak terjangkau (izin dicabut, kartu SD dilepas) harus tetap dibiarkan, sesuai keputusan di HANDOFF.

### 4. "Tambah" yang kedua tidak membuka pemilih episode

- **Lokasi:** `download/LinkQueue.kt:77`, `ui/home/HomeViewModel.kt:107`, `ui/MainScreen.kt:134`.
- **Sebab:** menutup pemilih membiarkan linknya di antrean. Saat link yang sama dikirim lagi, `LinkQueue.add` menolaknya.
- **Dampak:** tombol "Tambah" dan "Unduh" di halaman drama hanya memindahkan pengguna ke tab Unduh dengan pesan "Link ini sudah ada di antrean". Pengguna harus menekan "Pilih" sendiri. Membagikan link drama atau album yang sama dari aplikasi lain juga begitu.
- **Arah perbaikan:** jika link itu sudah berstatus `Choosing`, langsung buka pemilihnya.
- **Tes:** kirim link drama, tutup pemilih, kirim lagi, lalu pastikan `choice` terisi.

### 5. Tab Status tidak bisa dipakai di Android 10

- **Lokasi:** `core/WhatsApp.kt:6`, `whatsapp/WhatsAppHelpers.kt:16`.
- **Sebab:** hanya `Android/media/com.whatsapp/WhatsApp/Media/.Statuses` yang diterima. Menurut beberapa sumber ([contoh](https://getstatussaver.com/blog/find-statuses-folder-file-manager)), di Android 10 ke bawah foldernya `WhatsApp/Media/.Statuses`.
- **Dampak:** folder yang benar ditolak dengan pesan "Folder yang dipilih bukan folder status", padahal README menjanjikan Android 10 ke atas. Belum dicoba di Android 10.
- **Arah perbaikan:** terima kedua letak dan buka pemilih di letak lama untuk Android 10. Pilihan lain adalah menulis batasannya di README.

## Rendah

### 6. Mesin unduh lama bisa dianggap versi terbaru

- **Lokasi:** `extractor/ytdlp/YtDlpEngine.kt:75` dan `:83`.
- **Sebab:** programnya disimpan di `no_backup`, sedangkan nomor versinya di `shared_prefs`. Jika hanya `shared_prefs` yang ikut pindah, pustaka memasang lagi versi bawaan 2025.11.12, tetapi versinya tetap tercatat 2026.12.12.
- **Bukti:** folder `no_backup` digeser, lalu "Perbarui" ditekan. Layar menulis "Mesin unduh sudah versi terbaru" dan programnya tetap 2025.11.12.
- **Kapan terjadi:** kemungkinan setelah pindah HP dengan alat pemindah data. `allowBackup="false"` tidak selalu mencegahnya di Android 12 ke atas, dan lint memberi peringatan `DataExtractionRules`. Pemicu ini belum dicoba.
- **Arah perbaikan:** simpan nomor versi di sebelah programnya, atau hapus nomor itu jika programnya baru dipasang ulang. Tambahkan juga `dataExtractionRules`.

### 7. Video PineDrama dan foto tidak dicoba ulang saat server menolak

- **Lokasi:** `extractor/pinedrama/PineDramaExtractor.kt:52`, `extractor/ytdlp/YtDlpExtractor.kt:36`.
- **Sebab:** `retryWhenRefused` hanya membungkus permintaan data dan unduhan lewat yt-dlp, tidak termasuk unduhan langsung.
- **Dampak:** jika semua alamat videonya menjawab 403, 429, atau 5xx, unduhannya langsung "Gagal", tanpa jeda dan percobaan ulang seperti di platform lain. Pengguna masih bisa menekan "Coba lagi".
- **Arah perbaikan:** bungkus kedua unduhan itu dengan `retryWhenRefused`, dan minta alamat video yang baru di setiap percobaan.

### 8. Status WhatsApp yang sama bisa tersimpan berkali-kali

- **Lokasi:** `ui/status/StatusViewModel.kt:239`.
- **Dampak:** menyimpan status yang sama dua kali menghasilkan `status1.mp4` dan `status1 (1).mp4`. Tidak ada tanda bahwa status sudah tersimpan. Pilihan yang tersembunyi oleh filter Foto atau Video juga ikut tersimpan (dari kode).
- **Arah perbaikan:** tandai status yang sudah ada di riwayat dari `sourceUrl`, dan lewati saat memilih semua.

### 9. Aplikasi tertutup saat meneruskan video `file://`

- **Lokasi:** `ui/downloads/DownloadsScreen.kt:304`, `ui/player/PlayerActivity.kt:33`.
- **Sebab:** `FileUriExposedException` dari "Buka di aplikasi lain" tidak ditangkap.
- **Kapan terjadi:** hanya jika aplikasi lain memanggil `PlayerActivity` langsung dengan `file://`. Jalur biasa hanya menerima `content://`.
- **Arah perbaikan:** tolak alamat selain `content://` di `PlayerActivity`.

### 10. Sisa file `.part` tidak pernah dibersihkan

- **Lokasi:** `storage/FileFolder.kt:68`, `storage/PickedFolder.kt:77`.
- **Dampak:** jika proses mati saat menyalin, file tersembunyi sebesar videonya tertinggal selamanya. HANDOFF sudah mencatatnya untuk folder pilihan, dan folder `Simpanin` serta folder pribadi juga kena.
- **Arah perbaikan:** hapus `.<uuid>.part` saat aplikasi dimulai, bersama `deleteLeftovers`, sebelum pekerja berjalan.

### 11. Pustaka bawaan `youtubedl-android` sudah tua

- `youtubedl-android` 0.18.1 membawa Jackson 2.11.1, commons-compress 1.12, dan commons-io 2.5. Bersama Guava 33.3.1 dari pustaka lain, OSV mencatat 29 celah.
- **Risikonya kecil:** kode Simpanin tidak memakai bagian pustaka yang membaca JSON dari internet, dan commons-compress hanya membuka zip dari dalam APK.
- **Arah perbaikan:** naikkan versinya lewat `constraints` di Gradle, lalu uji pemasangan pertama dan build R8. Bisa juga menunggu rilis pustaka berikutnya.

### 12. Bagian paling rumit tidak punya tes otomatis

- Tidak ada tes untuk `PlayerViewModel` (572 baris), `HomeFolder`, `PickedFolder`, `LinkExpander`, `DownloadWorker`, dan `PineDramaExtractor`.
- HANDOFF sering menyebut percobaan lewat Robolectric, tetapi tesnya tidak ada di repo, jadi tidak bisa diulang.
- **Arah perbaikan:** mulai dari `HomeFolder` dan `PickedFolder`, karena salah di sana bisa menghilangkan file.

### 13. CI tidak membangun versi rilis

- **Lokasi:** `.github/workflows/ci.yml`.
- **Dampak:** aturan R8 yang kurang baru ketahuan saat rilis dibuat di mesin pemilik.
- **Arah perbaikan:** tambahkan `assembleRelease`. Build ini tetap jalan tanpa kunci, hanya tidak ditandatangani.

### 14. Hal kecil di tampilan, dokumen, dan repo

- Label "4 episode" di sampul Koleksi terpotong menjadi dua baris saat huruf HP 200%.
- `ui/settings/SettingsScreen.kt:385` memakai "kamu", sedangkan teks lain memakai "Anda".
- `lockedControl` di `ui/common/Theme.kt` tidak dipakai.
- `HANDOFF.md:31` menulis bahwa semua temuan di AUDIT.md sudah diperbaiki. Itu berlaku untuk audit lama, bukan dokumen ini.
- Branch `claude/gallant-einstein-fuo4sy` di GitHub adalah sisa rilis 1.4.0. Commit-nya belum masuk `main` dan memuat baris `Co-Authored-By`. Hapus jika memang tidak dipakai.

## Sudah diperiksa dan baik

- **Rahasia:** kunci FreeReels dan sandi keystore tidak ada di riwayat git. Keystore dan `local.properties` tidak pernah masuk git.
- **Pengenal link:** alamat tiruan, port aneh, dan alamat dengan nama pengguna ditolak.
- **Akses episode:** dicek ulang tepat sebelum diunduh, di PineDrama dan FreeReels.
- **Pembaruan mesin:** wajib cocok dengan SHA-256.
- **Pembatalan:** tidak ada sisa file di folder kerja.
- **Pindah galeri/pribadi:** salinan dibuat dulu, catatan diperbarui, baru file asli dihapus, jadi file tidak hilang jika gagal di tengah.
- **Tampilan:** tab utama rapi di mode terang, gelap dengan huruf 200%, dan layar mendatar, kecuali label di nomor 14.

## Sekarang sudah dicoba di emulator

Hal berikut masih tertulis "Belum diuji" di [HANDOFF.md](HANDOFF.md). Di emulator semuanya lolos, di HP belum:

- Tombol "Layar penuh": layar berputar, video tetap berjalan, dan Kembali menegakkan layar dulu.
- Membuka video `content://` dari luar aplikasi, dan Kembali menutup pemutar.
- Status WhatsApp lewat pemilih folder Android yang asli, dengan isi folder tiruan.
- Versi rilis dengan R8: MP3 dari TikTok, 3 video carousel Instagram, dan satu episode PineDrama.

## Belum diperiksa

- HP asli, terutama MIUI.
- APK 32-bit, kartu SD, izin akses semua file, dan folder pilihan sendiri.
- "Hanya lewat Wi-Fi" dengan data seluler.
- Memasang pembaruan dari dalam aplikasi, karena belum ada rilis yang lebih baru.
- TalkBack.

## Yang masih terbuka

- Branch `claude/gallant-einstein-fuo4sy` di GitHub: hapus jika memang tidak dipakai.
- File yang sama bisa punya dua alamat jika folder `Simpanin` pernah dipilih lewat pemilih folder, lalu dipakai lagi lewat izin akses semua file. Jika filenya dihapus dari luar dan diunduh ulang, Koleksi menampilkan dua catatan, dan menghapus satu menghapus file keduanya. Sangat jarang, jadi dibiarkan.
- Riwayat tetap menulis file yang hilang sebagai selesai. Menekannya memunculkan "File sudah tidak ada di HP ini".
- Daftar "Belum diperiksa" di atas, kecuali izin akses semua file dan folder pilihan sendiri, yang sekarang sudah dicoba di emulator.

Di luar kode, pastikan ada cadangan `downloader-release.keystore`, `keystore.properties`, dan `freereels.signKey` di luar mesin pemilik.
