# Catatan serah terima

Terakhir diperbarui: 2 Januari 2027, setelah versi 1.9.1.

Versi 1.1.0 hanya mengganti nama aplikasi dari Downloader menjadi **Simpanin**. ID paket, kode, dan kunci rilis tetap sama, jadi bisa dipasang sebagai pembaruan. Folder galeri baru adalah `Movies/Simpanin`, `Pictures/Simpanin`, dan `Music/Simpanin`; file lama tetap di folder `Downloader` dan masih terbaca di Riwayat.

Versi 1.2.0: tampilan memakai arah "Rapi", dengan mode gelap berpalet GitHub, tab Koleksi per platform, dan layar Pembaruan di Pengaturan.

Versi 1.3.0: desain ulang Unduh, Koleksi, Riwayat, Pengaturan, Pembaruan, dan pemilih episode, navbar kapsul, logo "Saku" dengan splash screen, dan APK yang dikecilkan dengan R8. Sebagian besar layar barunya belum dicoba di HP; lihat "Belum diuji".

Versi 1.4.0: pemutar video di dalam aplikasi (`ui/player/`), dan semua unduhan yang masuk galeri ada di satu folder: folder pilihan pengguna, atau `Download/Simpanin`. Keduanya belum dicoba di HP; lihat "Belum diuji".

Versi 1.4.1: halaman drama baru di Koleksi, folder `Simpanin` otomatis di memori utama, mode fokus di pemutar drama, dan pemberitahuan saat kualitas unduhan lebih rendah dari setelan. Semuanya belum dicoba di HP; lihat "Belum diuji".

Versi 1.4.2: volume otomatis untuk video pelan di pemutar (terbukti di HP dengan versi debug), dan membuka video dari file manager dengan pemutar Simpanin.

Versi 1.4.3: file yang tidak disimpan ke galeri ikut masuk ke folder `Simpanin` di memori utama, di subfolder `Pribadi`. Belum dicoba di HP; lihat "Belum diuji".

Versi 1.5.0: perbaikan hasil audit (hapus, pindah, koneksi putus, beberapa link sekaligus, pembaruan mesin unduh, kualitas drama dan carousel) dan halaman "Platform yang didukung". Belum dicoba di HP; lihat "Belum diuji".

Versi 1.6.0: platform FreeReels, popup bahasa sebelum mengunduh, subtitle di pemutar, halaman Subtitle di Pengaturan (posisi, ukuran, warna, latar, font), poster asli sebagai sampul drama, dan halaman drama yang dirapikan. Lolos di emulator, belum dicoba di HP; lihat "Belum diuji".

Versi 1.6.1: halaman Subtitle dirombak (contoh layar tegak yang teksnya bisa digeser, serta tab Teks, Warna, dan Posisi), ditambah pemilih warna bebas (`ui/settings/ColorSheet.kt`). Baris subtitle di Pengaturan menyebut FreeReels, karena hanya platform itu yang menyediakannya. Dicoba di emulator Android 16, termasuk mode gelap, layar mendatar, dan huruf 200%; belum di HP, dengan TalkBack, atau pada video yang sedang diputar.

Versi 1.6.2: subtitle tetap di posisi dari Pengaturan, dengan atau tanpa mode fokus, dan ada di belakang judul serta kontrol. Halaman "Platform yang didukung" tidak lagi menampilkan alamat link. Lolos tes unit, lint, dan build rilis; belum dilihat di emulator atau HP.

Versi 1.6.3: jarak subtitle dihitung dari tepi bawah gambar video dan contoh di Pengaturan diberi bilah hitam; halaman unduh di pemutar drama menampilkan poster yang terisi (`ui/player/DownloadWait.kt`); episode di halaman drama bisa dipilih dengan tahan lalu geser atau diketuk satu per satu, lalu dihapus sekaligus (`ui/collection/DragToSelect.kt`). Dicoba di emulator Android 16 dengan drama FreeReels asli: subtitle di mode biasa dan fokus, unduh, batalkan, pilih, gulir otomatis, dan hapus. Belum di HP atau dengan TalkBack.

Versi 1.6.4: popup resolusi setelah link video dibaca, saklar "Tanya setiap kali unduh" di Pengaturan, kualitas per platform, bagian Drama dengan halaman FreeReels, dan tombol kualitas di samping "Tempel link" dihapus. Dicoba di emulator Android 16 dengan video YouTube asli: popup, unduh 144p, dua link sekaligus, dan saklar mati, serta popup di mode gelap, layar mendatar, dan huruf 200%. Belum di HP, dengan TalkBack, atau dengan link TikTok dan Instagram.

Versi 1.6.5: tombol "Layar penuh" di bawah video mendatar, yang sekarang dibuka tegak (belum dicoba di emulator atau HP), dan semua temuan audit 1.6.4 diperbaiki (`git show 09da93f:docs/AUDIT.md`). Yang terasa oleh pengguna: unduhan yang terputus dilanjutkan, dua unduhan benar-benar berjalan bersamaan, siaran langsung YouTube ditolak dengan pesan yang jelas, dan "Bersihkan" muncul juga di bagian Gagal. Perbaikan audit itu dicoba di emulator Android 16 dengan link asli dari semua platform kecuali WhatsApp, belum di HP. Dirilis ulang di hari yang sama dengan aturan ketuk baru dan geser untuk maju atau mundur di pemutar; nomor versinya tetap, dan tag `v1.6.5` dipindah ke commit barunya.

Versi 1.6.6: unduh otomatis episode drama berikutnya saat menonton (Pengaturan > Drama, bawaannya mati), dan tahan lalu geser untuk memilih episode yang akan diunduh. Keduanya dicoba di emulator Android 16, belum di HP; lihat "Belum diuji".

Versi 1.6.7: semua temuan audit 1.6.6 di [AUDIT.md](AUDIT.md) diperbaiki. Yang terasa oleh pengguna: file bernama sama tidak lagi gagal disimpan setelah 32 kali, file yang dihapus lewat galeri dihitung belum diunduh, link drama yang dikirim lagi langsung membuka pemilihnya, status WhatsApp yang sudah tersimpan diberi tanda, dan pengaturan yang rusak tidak lagi mengunci aplikasi. Dicoba di emulator Android 16, belum di HP; lihat "Belum diuji".

Versi 1.6.8: tepi kiri dan kanan pemutar dikhususkan untuk gestur Kembali, yang sekarang cukup sekali usap. Dicoba di emulator Android 16 dengan video biasa tegak, belum di HP; lihat "Belum diuji".

Versi 1.6.9: ketuk dua kali untuk lompat 5 detik berlaku lagi di seluruh sisi kiri dan kanan video biasa, dan sekarang juga ada di drama. Tampilan lompat dan tombol putar/jeda dibuat seperti YouTube. Riwayat sekarang ikut menandai episode yang sudah ditonton, dan tontonan dicatat per episode. Episode yang filenya dihapus dari luar tidak lagi tampil selesai di Riwayat. Semuanya dicoba di emulator Android 16, belum di HP; lihat "Belum diuji".

Versi 1.6.9 juga memuat perbaikan performa, yang diukur di emulator Android 16 dengan versi lama dan baru bergantian:

| Yang diukur | Sebelum | Sesudah |
|---|---|---|
| Geser episode sampai video disiapkan (median 6 geseran) | 1,0 detik | 0,55–0,58 detik |
| Uji dua episode FreeReels (baca, unduh, pindah, hapus) | 20 detik | 14–17 detik |
| Gambar yang diambil lagi dari video saat membuka drama 21 episode setelah aplikasi dimulai ulang | 18 | 0 |
| Pembacaan seluruh tabel untuk satu perubahan, dengan beberapa layar memantau | satu per pemantau | 1 |

Waktu start aplikasi tidak berubah berarti. Belum ada yang diukur di HP.

Versi 1.7.0: semua temuan audit pemutar video diperbaiki, popup versi baru saat aplikasi dibuka, peringatan ruang kosong sebelum mengunduh, "Salin laporan" untuk unduhan dan link yang gagal, playlist YouTube, pemutar audio dengan pemutar mini, subtitle YouTube, dan halaman Penyimpanan di Pengaturan. Semuanya dicoba di emulator Android 16, belum di HP; lihat "Belum diuji".

Versi 1.8.0: APK turun dari 60,8 MB ke 17,0 MB, kecepatan putar sampai 3x di video, drama, dan audio, serta perbaikan bug hasil pembacaan ulang seluruh kode. Dicoba di emulator Android 16, belum di HP; lihat "Belum diuji".

**Pekerjaan berikutnya:** mencoba daftar "Belum diuji" di HP (tanya pemilik dulu), merilis versi berikutnya, dan memastikan pemilik punya cadangan `downloader-release.keystore` dan `keystore.properties` di luar mesinnya.

Versi 1.9.0: perbaikan hasil audit UI dan UX.
- **Unduh:** notifikasi hasil dan "Pilih kualitas", tombol batal di notifikasi, lencana link yang menunggu, alasan "Menunggu", tanda "Sudah ada di Koleksi", dan "Unduh lagi" setelah batal.
- **Koleksi dan Penyimpanan:** pilih banyak (bagikan, pindahkan, hapus), pencarian dan urutan per platform, dan rak "Lanjutkan menonton".
- **Pemutar:** timer tidur, petunjuk gestur, posisi audio panjang, dan lompat 10 detik di audio.
- **Status:** geser antar status di pratinjau.
- **Tampilan:** rel navigasi di layar mendatar, dan navbar yang mengikuti huruf besar.

Dicoba di emulator Android 16, belum di HP; lihat "Belum diuji".

Versi 1.9.1: link YouTube dibaca tanpa QuickJS jika semua kualitas tetap tersedia (`ytjslessfirst.py`). Di HP pemilik, yt-dlp yang dijalankan langsung (bukan lewat aplikasi) turun dari 4,3–4,7 detik ke 1,5–2 detik, dan dari sekitar 20 detik ke 1,7 detik saat pemutar YouTube belum ada di cache.

## Keadaan sekarang

Semua fase di `PLAN.md` selesai. APK rilis dibuat di `dist/` (tidak masuk git). HP uji pemilik adalah Xiaomi 23049PCD8G dengan Android 15; versi rilis dengan R8 (dari sebelum 1.3.0, masih bernomor 1.2.0) terpasang di sana sejak 27 Desember 2026.

Lolos: 687 tes unit dan lint tanpa error. 32 tes instrumentasi (Room, DataStore, penyimpanan, folder pilihan, `SubtitleTrackTest`) dan `EndToEndTest` dengan semua link lolos di emulator Android 16. Sebagian tes unit memakai Robolectric (`src/test/resources/robolectric.properties`), jadi bisa diulang di Mac dan CI. Di HP, tes itu lolos sebelum layar dibuat dan belum diulang sejak paket debug menjadi `com.downloader.app.debug`.

### Terbukti di HP

| Bagian | Bukti |
|---|---|
| PineDrama | Link Bagikan asli → 48 episode → unduh → simpan → pindah galeri/pribadi → hapus. Sampai 1080p |
| YouTube | 480p utuh dan audio MP3 lewat antrean; potongan 1080p tergabung di Fase 0 |
| TikTok | Video, dan postingan 1 foto |
| Instagram | Reel, 7 foto carousel, 3 video carousel |
| Batal | Tanpa sisa file maupun proses |
| Latar belakang | Unduhan tetap berjalan dengan aplikasi ditutup dan layar mati |
| Layar | Beranda, pemilih episode, Riwayat, Status (belum berizin), Pengaturan |

Untuk tampilan baru, yang sudah dicoba di HP dengan versi debug: Beranda, Koleksi, Riwayat dan pencariannya, Pengaturan, cek pembaruan, kualitas dengan perkiraan ukuran, serta unduh dua episode sampai episodenya bertanda sudah ada.

Warna gelap baru (latar GitHub, satu aksen biru `#79B8FF`, kolom dan chip berupa isian tanpa garis) dan navbar "Kapsul" sudah dilihat di HP pada 27 Desember 2026: Beranda, kualitas, episode, Koleksi, Status, Riwayat kosong, Pengaturan, Pembaruan, dan mode terang. Belum dilihat: baris unduhan berjalan atau gagal, episode terkunci atau sudah diunduh, pencarian Riwayat, dan pemilih akun WhatsApp.

### Belum diuji

- Pembacaan link YouTube yang lebih cepat di 1.9.1. Di emulator Android 16, unduhan 1080p lolos lewat aplikasi; membaca link lain di sana ditolak YouTube ("not a bot"), juga dengan cara lama. Di HP, membaca link, MP3, dan video gabungan lolos dengan yt-dlp yang dijalankan langsung. Yang perlu dicoba di HP: semuanya lewat aplikasi, termasuk video anak-anak dan video dengan audio surround, yang masih memakai cara lama.
- Perbaikan UI dan UX di 1.9.0. Dicoba di emulator Android 16: notifikasi pilihan dan hasil (YouTube dibaca di latar sambil aplikasi lain terbuka), batal di notifikasi hanya dilihat tampil, unduhan tanpa internet, video yang sudah ada, pilih banyak lalu hapus, pencarian, rak "Lanjutkan menonton", petunjuk gestur, panel timer audio, rel mendatar, dan huruf 200%. Yang perlu dicoba di HP: semua perubahan di tab Status (emulator tidak punya WhatsApp), membagikan beberapa file sekaligus, timer tidur dan posisi audio panjang dengan layar mati lama, notifikasi di MIUI, "Menunggu Wi-Fi" dengan data seluler, dan TalkBack.
- APK yang dikecilkan, kecepatan sampai 3x, dan perbaikan bug di 1.8.0. Dicoba di emulator Android 16: pembaruan dari 1.6.9 dan pemasangan baru versi rilis, TikTok, Instagram, PineDrama, FreeReels dengan subtitle, MP3, M4A, serta panel kecepatan di ketiga pemutar. YouTube lolos untuk MP3 dan video 480p yang gambar dan suaranya digabung; 1080p belum bisa diuji karena IP penguji sering ditolak. Yang perlu dicoba di HP: video YouTube 1080p, kelancaran gambar di 3x, lama pembukaan pertama setelah pembaruan, dan APK 32-bit (FFmpeg dan Python-nya belum pernah dijalankan).
- Fitur baru di 1.7.0. Yang perlu dicoba di HP: audio dengan layar mati lama (MIUI suka mematikan aplikasi), telepon masuk dan earphone saat audio diputar, playlist panjang yang diunduh sampai selesai, popup pembaruan pada rilis berikutnya, dan TalkBack. Di emulator, subtitle YouTube dan peringatan ruang diuji dengan hasil baca link yang disuntikkan, karena YouTube sedang menolak IP penguji. Subtitle otomatis baru diambil di Mac, belum lewat aplikasi.
- Perbaikan audit di 1.6.7, yang semuanya baru dicoba di emulator Android 16. Yang perlu dicoba di HP: menghapus episode lewat Galeri Xiaomi lalu melihat Koleksi, pemilih, dan pemutar; menyimpan status WhatsApp dari folder asli beserta tandanya; dan pembaruan mesin unduh. Yang belum pernah dicoba di mana pun: Android 10 (letak lama folder status, dan file yang dihapus file manager), serta pindah HP dengan alat pemindah data.
- Tahan lalu geser di pemilih episode (`ui/episodes/EpisodePicker.kt`, gesturnya di `ui/common/DragToSelect.kt`, dipakai juga oleh halaman drama di Koleksi), di 1.6.6. Lolos tes unit dan dicoba di emulator Android 16 dengan drama FreeReels asli: geser maju dan balik, gulir otomatis ke bawah, tekan lama tanpa geser, serta usapan biasa. Yang perlu dicoba di HP: rasa getarannya, gulir otomatis ke atas, layar mendatar, dan TalkBack.
- Unduh otomatis saat menonton (`ui/player/EpisodesAhead.kt`, `downloadAhead` di `PlayerViewModel`), di 1.6.6. Lolos tes unit dan dicoba di emulator Android 16 dengan FreeReels dan PineDrama asli, setelan 3 episode: jeda 10 detik, geser cepat tanpa unduhan ganda, berhenti di episode yang dibatalkan, dan akhir drama. Yang perlu dicoba di HP: kelancaran video selama unduhan berjalan, dan "Hanya lewat Wi-Fi" dengan data seluler.
- Perbaikan audit setelah 1.6.4. Yang perlu dicoba di HP: unduhan besar yang internetnya putus di tengah jalan (harus lanjut, bukan dari nol), notifikasi "Mengunduh" yang hilang setelah unduhan selesai di latar, membuka lagi aplikasi dari daftar aplikasi terbaru setelah berbagi link (link lama tidak boleh terbaca lagi), dan memasang pembaruan setelah izin "pasang aplikasi tidak dikenal" diberikan.
- FreeReels (`extractor/freereels/`) di 1.6.0. Terbukti di emulator Android 16: link pendek dan panjang, dubbing (suaranya sama persis dengan trek `id-ID` di server), subtitle di dalam MP4, semua popup bahasa kecuali "Tidak ada bahasa Indonesia", antrean dengan aplikasi ditutup, internet putus di tengah jalan, pembatalan, saklar subtitle, dan satu unduhan lewat versi rilis R8. Yang perlu dicoba di HP: berbagi langsung dari aplikasi FreeReels, galeri MIUI, dan kelancaran video. Yang belum pernah ditemui: episode terkunci, drama tanpa suara dan subtitle Indonesia, dan link yang dibagikan dari episode selain yang pertama.
- Pembaruan mesin, kualitas, pembatalan, dan Wi-Fi di 1.5.0. Yang perlu dicoba di HP: pembaruan mesin unduh (dari Pengaturan, dan otomatis di pemasangan baru), episode drama dan carousel dengan kualitas 480p, membatalkan episode drama saat jaringan macet, serta "Hanya lewat Wi-Fi" dengan data seluler untuk unduhan dan APK pembaruan.
- Hapus, pindah, dan koneksi putus di 1.5.0. Lolos tes unit, dan penghapusan yang gagal dicoba lewat Robolectric di Mac. Yang perlu dicoba di HP: menghapus file setelah izin folder dicabut (harus muncul pesan dan catatannya tetap ada), mematikan internet di tengah unduhan lalu menyalakannya lagi (harus lanjut sendiri), beberapa link YouTube sekaligus, dan pindah galeri/pribadi.
- File di luar galeri ikut masuk ke folder `Simpanin` di memori utama, di `Simpanin/Pribadi` dengan `.nomedia` (`storage/HomeFolder.kt`), setelah 1.4.2. Menyimpan, memindah dua arah, dan membawa file lama lolos lewat Robolectric di Mac, belum di HP. Yang perlu dicoba di HP: videonya tidak muncul di galeri Xiaomi, "Pindah ke galeri" memunculkannya, dan "Pindahkan ke folder ini" membawa file lama dari folder pribadi aplikasi.
- Folder `Simpanin` otomatis di memori utama (`storage/HomeFolder.kt`), setelah 1.4.0. Menyimpan, membaca, memindahkan, menghapus, dan izin yang dicabut lolos lewat Robolectric di Mac, dan sejak 1.6.7 juga di emulator Android 16 lewat layar izin yang asli (tombol "Buka izin", lalu mengunduh video dan MP3 ke sana). Yang perlu dicoba di HP: tombol "Buka izin" di pertanyaan awal dan "Buat Simpanin di memori HP" di Pengaturan, kembali tanpa menyalakan izin (harus ke `Download/Simpanin`), hasilnya muncul di galeri, memutar dan membagikan file, serta mencabut izinnya lagi.
- Satu folder unduhan (`storage/PickedFolder.kt`, `download/LibraryMover.kt`, `ui/folder/`). Logikanya lolos di Mac dengan penyedia dokumen tiruan, dan sejak 1.6.7 di emulator Android 16 dengan folder yang dipilih lewat pemilih Android (`PickedFolderOnPhoneTest`). Yang perlu dicoba di HP: pertanyaan saat pertama dibuka, membuat dan memilih folder `Simpanin`, menolaknya (harus ke `Download/Simpanin`), hasilnya muncul di galeri, memutar dan membagikan file, menghapus foldernya, dan tombol "Pindahkan ke folder ini".
- Pemutar video (`ui/player/`): PineDrama digeser per episode seperti TikTok, video lain memakai ketuk dua kali untuk lompat 5 detik seperti YouTube. Lolos tes unit, dan geseran, ketukan, serta tampilannya dicoba lewat Robolectric di Mac. **Video sungguhan belum pernah diputar**, karena Robolectric tidak punya dekoder. Yang perlu dicoba di HP: gambar dan suara, kelancaran saat geser, lanjut dari posisi terakhir, putar layar, mode fokus di drama (ketuk di luar tengah layar, belum dicoba sama sekali di layar), unduh episode dari halaman "belum diunduh", dan TalkBack.
- Tombol "Layar penuh" di bawah video mendatar (`FullScreenButton` di `ui/player/PlayerParts.kt`), setelah 1.6.4. Lolos tes unit dan lint; letak tombol serta alur putar dan Kembali dicoba lewat Robolectric di Mac (juga huruf 200%), belum di emulator atau HP. Yang perlu dicoba di HP: layar benar-benar berputar tanpa video berhenti, geser antar episode drama saat mendatar, dan TalkBack.
- Aturan ketuk baru dan geser untuk maju atau mundur di kedua pemutar, di rilis ulang 1.6.5. Lolos tes unit dan lint, dan dicoba di emulator Android 16 dengan video sungguhan (drama hanya dalam layar tegak). Yang perlu dicoba di HP: kelancaran gambar saat digeser, drama dalam layar mendatar, gestur Kembali dari tepi layar, dan TalkBack.
- Tepi pemutar untuk gestur Kembali, di 1.6.8. Lolos tes unit dan lint, dan dicoba di emulator Android 16 di video biasa tegak: Kembali sekali usap dari kiri dan kanan, dan geser dari dalam. Yang perlu dicoba di HP: lebar tepinya, drama, dan layar mendatar.
- Perbaikan hasil audit pemutar, setelah 1.6.9. Lolos tes unit dan lint. Dicoba di emulator Android 16: ikon aplikasi dan berbagi link saat pemutar terbuka, garis waktu dan mode fokus di drama tegak, menu yang dibiarkan terbuka, file rusak, kontrol mendatar video biasa, tombol keyboard, dan tombol media. Yang perlu dicoba di HP: telepon masuk, earphone (tombolnya, dan dicabut saat aplikasi di latar), TalkBack, drama dalam layar mendatar termasuk halaman unduhnya, video yang codec gambarnya tidak didukung, rasa geser antar episode, dan ikon aplikasi di MIUI.
- Ketukan dan layar mendatar gaya TikTok serta tombol mata untuk mode fokus di drama, setelah 1.6.8. Lolos tes unit dan lint, dan dicoba di emulator Android 16 di kedua pemutar, tegak dan mendatar. Yang perlu dicoba di HP: ketukan jari sungguhan, letak kontrol di dekat kamera, dan TalkBack.
- Unduhan YouTube dalam potongan paralel dan yt-dlp yang dibongkar, setelah 1.6.8. Lolos di emulator Android 16 lewat aplikasi: MP3 dari link asli, serta 1080p dan dua unduhan sekaligus (720p dan 480p) yang internetnya diputus di tengah, dengan hasil baca link yang disuntikkan karena YouTube sedang menolak IP penguji. Video 720p yang dilanjutkan identik dengan unduhan tanpa gangguan. Belum dicoba di HP.
- Perbaikan performa setelah 1.6.8. Lolos tes unit dan lint, dan dicoba di emulator Android 16: geser episode, Koleksi, Riwayat, dan Beranda selama unduhan berjalan, internet diputus di tengah unduhan PineDrama dan FreeReels, serta pemasangan baru versi rilis dengan link yang dikirim saat mesin sedang dipanaskan. YouTube tidak bisa diuji karena sedang menolak IP penguji. Yang perlu dicoba di HP: kelancaran geser dan gulir, video yang tidak tersendat saat volume episode berikutnya diukur, dan membaca link YouTube.
- Lompat 5 detik dan tombol putar gaya YouTube (`DoubleTaps.kt`, `PlayButton.kt`), setelah 1.6.8. Lolos tes unit dan lint, dan dicoba di emulator Android 16 (video biasa tegak dan mendatar, drama tegak). Yang perlu dicoba di HP: kelancaran animasinya, ketukan jari sungguhan, drama mendatar, dan TalkBack.
- Tanda ditonton per episode di Riwayat dan Koleksi, setelah 1.6.8. Lolos tes unit dan lint, dan dicoba di emulator Android 16 dengan drama FreeReels: tanda lama terbawa, loncat episode, tonton sampai hampir habis, dan kembali ke episode awal. Yang perlu dicoba di HP: tanda lama setelah pembaruan, dan TalkBack.
- Volume otomatis di pemutar (`Loudness.kt`, `VolumeBoost.kt`, `LoudnessReader.kt`), setelah 1.4.1. Lolos tes unit, cocok dengan `ebur128` FFmpeg, dan terbukti di HP (27 Desember 2026) lewat `dumpsys media.audio_flinger`: klip -31 LUFS keluar sekeras klip -14 LUFS sejak awal. Yang belum dicoba di HP: geser cepat antar episode drama, video panjang, video selain AAC, dan versi rilis.
- Membuka video dari file manager dengan pemutar Simpanin (`PlayerActivity`, `VideoSource.Outside`), setelah 1.4.1. Yang perlu dicoba di HP: Simpanin muncul di "Buka dengan" dan bisa dijadikan bawaan, nama file tampil, Kembali pulang ke file manager, membuka video kedua saat yang pertama masih terbuka, dan "Buka di aplikasi lain" tidak menawarkan Simpanin.
- Halaman Unduh yang baru (`ui/home/`, `download/LinkQueue.kt`): tombol "Tempel link" di atas navbar membaca link lalu menanyakan resolusinya (atau langsung mengunduh jika "Tanya setiap kali unduh" dimatikan), dan kualitas unduhan yang berjalan bisa diganti dari barisnya. Video yang tidak tersedia dalam kualitas setelan memunculkan pesan singkat berisi kualitas yang dipakai (hanya lolos tes unit, belum dilihat di layar). Lolos tes unit serta dilihat dan ditekan lewat Robolectric di Mac (terang, gelap, lanskap, huruf 200%), belum di HP. Yang perlu dicoba di HP: tempel beberapa link berturut-turut, ganti kualitas saat berjalan, Bagikan dari aplikasi lain, album, dan PineDrama.
- Riwayat yang dirapikan (`ui/downloads/`): bagian Berjalan, Gagal, Dibatalkan, dan Selesai (tiga teratas), tombol "Coba lagi semua" dan "Bersihkan" di judul bagian, serta episode drama sebagai kisi angka yang membuka lembar pilihan. Lolos tes unit serta dilihat dan ditekan lewat Robolectric di Mac (terang, gelap, lanskap, huruf 200%), belum di HP dan belum dicoba dengan TalkBack.
- Pemilih episode arah "Poster" (`ui/episodes/`): sampul 156 dp di atas latar sampul yang diburamkan sampai ke belakang bilah status, episode berbentuk lingkaran, pintasan "6 berikutnya", "Rentang", dan "Semua", serta tombol Galeri/Pribadi di samping tombol unduh. Lanskap, layar terbagi, dan tablet memakai bagian atas yang ringkas tanpa sampul. Lolos tes unit serta dilihat dan ditekan lewat Robolectric di Mac (terang, gelap, lanskap, huruf 200%), belum di HP. Yang perlu dilihat di HP: warna ikon bilah status di mode terang (saat dibuka dan setelah ditutup), jarak atas pemilih album, sampul asli PineDrama, dialog "Rentang" (Robolectric tidak bisa menguji kolom teks di dalam dialog), dan TalkBack.
- Halaman drama di Koleksi (`ui/collection/DramaScreen.kt`, `DramaList.kt`), setelah 1.4.0: sampul di atas seperti pemilih episode, tanda sudah ditonton, sisa waktu episode terakhir, episode yang belum diunduh, tombol putar dan "Tambah" di bawah sampul (sejak 1.6.0, tampilannya sudah dilihat di emulator), serta "Pindahkan semua ke galeri" dan "Hapus yang sudah ditonton" di menu. Lolos tes unit serta dilihat dan ditekan lewat Robolectric di Mac (terang, gelap, lanskap, huruf 200%), belum di HP. Yang perlu dicoba di HP: warna ikon bilah status saat sampul tergulir, sisa waktu setelah menonton sebagian, "Lihat episode" sampai pemilihnya terbuka, memindahkan banyak episode, dan TalkBack.
- Koleksi berbentuk rak (`ui/collection/CollectionScreen.kt`): isi tiap platform bisa dibuka langsung, ada pencarian, hapus satu drama, tanda gembok untuk file pribadi, dan gambar memakai bentuk aslinya. Sudah dilihat dan dicoba lewat Robolectric di Mac (terang, gelap, huruf 200%), belum di HP.
- Logo "Saku" (`res/drawable/ic_launcher_*.xml`) dan splash screen biru (`Theme.Downloader.Splash`, pustaka `core-splashscreen`). Splash ditahan sampai pengaturan terbaca supaya tema pilihan tidak berkedip. Lolos build debug, rilis, dan tes unit; gambarnya dilihat lewat render Robolectric, belum di HP.
- Pengaturan yang diringkas (`ui/settings/SettingsScreen.kt`): satu baris per pengaturan, rincian di lembar bawah, dan "Mesin unduh" pindah ke layar Pembaruan. Sudah dilihat lewat render Robolectric di Mac (terang, gelap, lanskap, huruf 200%), belum di HP.
- Halaman "Platform yang didukung" di Pengaturan (`ui/settings/PlatformsScreen.kt`), setelah 1.4.3: logo dan isi yang bisa disimpan dari tiap platform (alamat linknya dihapus setelah 1.6.1). Dilihat lewat render Robolectric di Mac (terang, gelap, huruf 200%), belum di HP.
- Versi rilis dengan R8: MP3, TikTok, Instagram, PineDrama, dan APK 32-bit. Yang sudah lolos di HP (27 Desember 2026): pemasangan di atas 1.2.0, unduhan YouTube 480p utuh dengan gambar dan suara tergabung FFmpeg, serta membuka semua tab.
- Mengunduh, membatalkan, dan memasang pembaruan dari layar Pembaruan, karena belum ada rilis yang lebih baru. Desain barunya (`ui/update/UpdatePanel.kt`: angka versi bergulir, panel terisi mengikuti unduhan) baru dilihat lewat render Robolectric di Mac, belum di HP.
- Menyimpan status WhatsApp dari folder asli. Pemilih folder sudah terbuka di `.Statuses`, tetapi izinnya harus ditekan pemilik HP.
- Video YouTube 1080p utuh lewat aplikasi di HP. Di emulator lolos (313 MB, diputus dua kali di tengah jalan).
- `EndToEndTest` di HP (pemasangan APK tesnya ditolak di sana). Di emulator lolos.
- TikTok slideshow berisi banyak foto, mode "Hanya lewat Wi-Fi", APK 32-bit, versi rilis lewat layar.

## Cara kerja

```
link → parseLink → LinkQueue → AppContainer.resolve (LinkExpander → extractor) → ResolvedMedia
     → video: langsung, album dan drama: layar memilih → DownloadSpecs → DownloadManager.enqueue → Room (antrean)
     → DownloadWorker → DownloadRunner → extractor.download → MediaStorage.save
```

| Folder di `app/src/main/java/com/downloader/app/` | Isi | Dibuat oleh |
|---|---|---|
| `core/` | Kontrak, model, `DownloadSpecs` | Claude |
| `core/link/` | Pengenal link, pembersih nama file | agy A4 |
| `data/` | Room dan DataStore | agy A1 |
| `storage/` | MediaStore, folder pilihan, `Simpanin` di memori utama, dan folder pribadi | agy A2 |
| `whatsapp/` | Folder status lewat SAF | agy A3 |
| `extractor/` | yt-dlp, PineDrama, dan FreeReels | Claude |
| `download/` | Antrean, worker, notifikasi | Claude |
| `ui/home`, `ui/settings` | Beranda dan Pengaturan | agy B1 |
| `ui/episodes` | Pemilih episode | agy B2 |
| `ui/status` | Status WhatsApp | agy B3 |
| `ui/downloads` | Riwayat | agy B4 |
| `update/`, `ui/update` | Cek dan unduh rilis dari GitHub | Claude |
| `ui/collection` | Koleksi per platform | Claude |
| `ui/player` | Pemutar drama dan video | Claude |
| `ui/audio` | Pemutar audio, pemutar mini, dan service-nya | Claude |
| `ui/playlist` | Pemilih video playlist | Claude |
| `ui/report` | Laporan kegagalan | Claude |
| `ui/common`, `ui/MainScreen.kt` | Tema, komponen, navigasi | Claude |

Semua kode agy sudah dibaca, dan yang perlu sudah diperbaiki. Tugas aslinya ada di `docs/tasks/`.

## Keputusan

- Android saja. KMP dan Flutter sudah dibahas dan ditolak untuk versi 1. `core/link` dan logika PineDrama sengaja tanpa ketergantungan Android supaya bisa dipindah.
- Dependensi dirangkai manual di `AppContainer`, tanpa Hilt dan tanpa pustaka navigasi.
- Galeri mati berarti file di `Simpanin/Pribadi` jika folder `Simpanin` di memori utama dipakai: tidak muncul di galeri, tetapi terlihat di file manager dan tetap ada setelah uninstall. Ini permintaan pemilik proyek. Tanpa folder itu (Download, folder pilihan, atau izinnya mati), filenya di folder pribadi aplikasi, yang ikut terhapus saat uninstall. Perubahan tombol hanya berlaku untuk unduhan berikutnya.
- Episode PineDrama hanya bisa diunduh jika `is_limited_free`, sudah dibeli, atau `is_paid` jelas false. Tanda yang tidak lengkap dianggap terkunci, dan aksesnya dicek ulang tepat sebelum diunduh, juga di setiap percobaan ulang. Jangan dilonggarkan untuk membuka episode berbayar.
- Episode FreeReels hanya bisa diunduh jika `unlock` bernilai true **dan** ada URL videonya. `episode_price` tidak dipakai, karena terisi walaupun episodenya gratis. Jangan pernah memanggil endpoint pembuka episode, iklan, hadiah, atau dompet.
- Kunci login FreeReels tidak masuk git. Kunci dibaca dari `freereels.signKey` di `local.properties` saat build, dan tidak boleh muncul di kode, tes, dokumen, atau log. Kunci itu tetap ada di dalam APK dan bisa dibongkar dari sana.
- Bahasa FreeReels: dubbing Indonesia dulu, lalu subtitle Indonesia. Pilihan "tanpa subtitle" disimpan sebagai akhiran `:nosub` di `selector`, supaya Room tidak perlu migrasi. Episode yang ternyata tanpa dubbing tetap diberi subtitle.
- Subtitle yang gagal diambil menggagalkan unduhannya, supaya bisa dicoba lagi dan tidak diam-diam tanpa teks.
- Drama dibedakan dari platform dan judulnya (`dramaKey`), juga untuk tontonannya (sejak setelah 1.6.8).
- Tontonan drama (`WatchHistory` di `core/Playback.kt`) disimpan di DataStore `playback` per drama dan nomor episode, bukan per unduhan, jadi tandanya tetap ada setelah file dihapus dan diunduh lagi. Episode dihitung ditonton setelah diputar sampai 90%; menggeser untuk mengintip akhirnya tidak dihitung. Data lama (`episode:<judul>`, semua episode sebelum yang terakhir) disalin saat drama itu dibuka lagi, dan kunci lamanya sengaja dibiarkan karena bisa dipakai drama berjudul sama di platform lain.
- Gaya subtitle (`core/Subtitles.kt`) hanya memengaruhi cara pemutar menggambar teks, bukan filenya. Posisi dihitung dari tepi bawah gambar video, bukan bilah hitamnya (setelah 1.6.2); di layar mendatar dipakai setengahnya. Contoh di Pengaturan memakai gambar 9:16 dengan bilah hitam, supaya sama dengan pemutar. Kontrol pemutar tidak menggeser subtitle (setelah 1.6.1, permintaan pemilik): posisinya selalu persis seperti di Pengaturan, dan jika bertumpuk, subtitle ada di belakang judul dan kontrol. Fontnya bawaan Android, jadi di HP yang tidak punya font itu tampil font standar.
- Warna subtitle bawaan disimpan dengan namanya, seperti sejak 1.6.0; warna bebas disimpan sebagai `#RRGGBB`. Nama itu ada di `COLOR_NAMES` dan jangan diganti.
- Sampul drama di Koleksi, halaman drama, dan Unduh adalah poster dari `thumbnailUrl`. Jika tidak bisa dimuat, misalnya tanpa internet, dipakai gambar dari videonya.
- Status WhatsApp memakai pekerjaan WorkManager terpisah (`downloads-local`) yang tidak menunggu internet.
- Layar Pembaruan membaca `releases/latest` dan memilih APK dari akhiran nama `<abi>.apk`. Pertahankan tag `v<versionName>` dan nama APK itu. Jika GitHub memberi SHA-256, file yang tidak cocok dibuang.
- Cek ulang yang gagal tidak membuang pembaruan yang sudah ditemukan: statusnya tetap `AVAILABLE` dan pesannya tampil di panel.
- Isi "Yang baru" diambil dari daftar berpoin pertama di catatan rilis.
- R8 dan pemangkas resource menyala untuk rilis: APK arm64 turun dari 88,7 MB ke 58,1 MB, arm32 dari 82,0 MB ke 51,4 MB. Nama kelas tidak diacak (`-dontobfuscate`). Aturan di `app/proguard-rules.pro` menjaga `youtubedl-android` dan pembuka zip yang memakai refleksi. Setelah 1.7.0 turun lagi dari 60,8 MB ke 17,0 MB (arm32: 54,1 MB ke 16,1 MB) lewat tiga hal di bawah.
- FFmpeg dibuat sendiri dengan `scripts/build-ffmpeg.sh` (setelah 1.7.0) dan hasilnya disimpan di `app/src/main/jniLibs`, 2,5 MB dibanding 35 MB. Isinya hanya format yang bisa ditemui aplikasi, dan tanpa jaringan, karena yt-dlp yang mengunduh. Menambah platform atau format berarti mengecek daftar di skrip itu. Dekoder video harus tetap ada walaupun tidak ada yang dikonversi: tanpa itu FFmpeg menulis MP4 VP9 yang rusak tanpa error, dan HLS gagal digabung.
- Python dari `youtubedl-android` dipangkas saat build oleh task `trimPython` (`buildSrc/src/main/kotlin/TrimPython.kt`), dari 14 MB ke 7,5 MB: bagian yang tidak dipakai yt-dlp dibuang dan sisanya dikompresi dengan XZ. Pustaka membongkarnya lagi setelah pembaruan karena ukuran arsipnya berubah.
- DEX dikompresi di dalam APK. Unduhannya lebih kecil, tetapi setelah dipasang Android menyimpan salinan yang sudah dibuka.
- yt-dlp bawaan (3 MB) sengaja dipertahankan, karena itu satu-satunya cadangan jika pembaruan mesin yang pertama gagal.
- Navbar melayang di atas isi layar. Layar tab baru harus menambahkan `LocalBottomBarSpace` ke jarak bawahnya supaya item terakhir tidak tertutup; `BottomActions` dan `EmptyState` sudah melakukannya sendiri.
- Bentuk file di Koleksi tidak disimpan. Lebarnya dibaca dari gambar yang sudah dimuat (`onAspectRatio` di `MediaThumbnail`), dan sebelum itu memakai tebakan per platform.
- Tahan lalu geser di pemilih episode memilih dari episode yang ditahan sampai yang disentuh, menurut urutan nomor, dan pilihan sebelumnya tetap. Ditahan tanpa digeser berarti memilih semua sejak episode yang terakhir ditekan; itu baru berlaku saat jari diangkat.
- "Rentang", tekan lama, dan tahan-geser di pemilih episode melewati episode yang sudah ada atau sedang diunduh, karena antrean tidak menyaring duplikat. Menekan episode itu langsung tetap memilihnya, untuk mengunduh ulang.
- Pemilih di Unduh (episode dan album) mengatur sendiri jarak bilah statusnya; `MainScreen` tidak menambahkannya saat `homeFocused`.
- Folder `Simpanin` di memori utama dibuat aplikasi sendiri dengan izin akses semua file (`MANAGE_EXTERNAL_STORAGE`), atas permintaan pemilik proyek. Kode hanya boleh menyentuh folder itu. Izinnya tidak wajib: tanpa izin, unduhan masuk ke `Download/Simpanin`. Folder lain, dan Android 10 yang tidak punya izin ini, tetap lewat pemilih folder Android (SAF). Izin folder lama tidak pernah dilepas, karena file di dalamnya masih ada di Koleksi.
- `StoredMedia.inGallery` bernilai true untuk file di folder bersama yang terlihat galeri: MediaStore (`Download/Simpanin`, atau `Movies`/`Pictures`/`Music` untuk file dari 1.3.0 ke bawah), folder pilihan, atau `Simpanin` di memori utama (lewat FileProvider `home_folder`). Tempatnya dibedakan dari URI-nya, bukan dari `inGallery`, karena `home_folder` juga berisi `Pribadi`.
- File ditulis ke folder pilihan dengan nama tersembunyi `.<uuid>.part`, lalu diganti namanya di bawah kunci, karena Android tidak menjaga nama yang sama dari dua unduhan bersamaan. Jika proses mati di tengah, file `.part` itu dihapus saat aplikasi dimulai lagi (`Leftovers.kt`). Yang dibuka hanya folder platform dan drama, dan hanya nama `.<uuid>.part` yang bukan dari proses ini, karena pengguna bisa memilih folder yang berisi hal lain dan bisa memindahkan file selagi pembersihan berjalan.
- Pemindahan file lama dan pindah galeri/pribadi (`download/SwapFile.kt`) menyalin dulu, memperbarui catatan, baru menghapus aslinya. Folder lama yang kosong tidak ikut dihapus.
- "Bersihkan" di Riwayat hanya menghapus catatan yang gagal atau dibatalkan. Episode selesai dari drama di bagian yang sama tidak ikut terhapus.
- "Coba lagi" di Riwayat hanya muncul jika `canRetry()`, jadi konten privat atau terkunci hanya bisa dihapus dari daftar.
- "Hapus semua episode" di Koleksi hanya menghapus yang sudah selesai. Episode yang menunggu atau gagal tetap di Riwayat.
- Pemutar memakai Media3 ExoPlayer dalam activity sendiri (`PlayerActivity`), supaya arah layar dan bilah sistem tidak mengganggu tab di belakangnya. Hanya video yang dibuka di sini. Audio dibuka di `AudioActivity` (setelah 1.6.9); foto tetap ke aplikasi lain.
- File TikTok memang pelan: 6 video dari 3 akun terukur -20 sampai -33 LUFS, sama dengan `volumeInfo` di halaman webnya. Pemutar menaikkannya ke -14 LUFS (paling banyak 20 dB, dengan pembatas supaya tidak pecah) dan berlaku untuk semua platform. Video yang sudah keras tidak dikecilkan, dan filenya tidak diubah, jadi di aplikasi lain tetap pelan.
- Kenyaringan diukur saat video dibuka: utuh sampai 4,8 detik, selebihnya 8 potongan 0,6 detik, karena dekoder audio HP hanya sekitar 10 kali waktu putar. Selisihnya dengan ukuran penuh paling besar 2,3 dB pada 9 video TikTok. Pemutar menunggu paling lama 1,5 detik (biasanya 0,6–0,9) sebelum `prepare()`, karena ExoPlayer langsung mengolah detik pertama audio. Kalau belum selesai, volumenya menyusul. Hasilnya disimpan sebagai LUFS per unduhan di DataStore `playback` (setelah 1.6.8), dan episode sesudah serta sebelum yang sedang diputar diukur lebih dulu setelah gambar pertamanya tampil (`LoudnessKeeper.kt`), supaya geser episode tidak menunggu.
- Video dari aplikasi lain hanya diterima lewat URI `content://` dengan tipe `video/*`, selalu dibuka sebagai video biasa (bukan drama), dan posisinya tidak diingat. `PlayerActivity` memakai `taskAffinity` kosong supaya Kembali tidak masuk ke tab Simpanin. "Buka di aplikasi lain" untuk video selalu lewat pemilih tanpa Simpanin, karena Simpanin bisa jadi pemutar bawaan.
- Semua video dibuka tegak, termasuk yang mendatar (setelah 1.6.4, permintaan pemilik, seperti TikTok). Video mendatar punya tombol "Layar penuh" di bawah gambarnya, dan Kembali dari layar penuh menegakkan layar dulu sebelum menutup pemutar. Di drama, layar penuh terbawa ke episode mendatar berikutnya dan berakhir di episode tegak; dalam mode fokus tombolnya tetap ada tetapi diredupkan (setelah 1.6.8, permintaan pemilik).
- `MainActivity` memakai `singleTop`, bukan `singleTask` (setelah 1.6.9), karena dengan `singleTask` ikon aplikasi menutup pemutar yang sedang terbuka. Link yang dibagikan masuk lewat `ShareActivity`. Semua yang membuka `MainActivity` harus memakai `MainActivity.openIntent`: Android membandingkannya dengan intent ikon, dan jika berbeda, salinan kedua ditumpuk di atas pemutar.
- Garis waktu memakai mode scrubbing seperti geser di gambar, menahan video selama diseret, dan dikecualikan dari gestur Kembali (`systemGestureExclusion`), karena di drama pegangannya mulai 26 dp dari tepi (setelah 1.6.9).
- `MediaSession` pemutar hanya hidup selama pemutar tampil, tanpa service dan notifikasi, supaya tombol earphone tidak pernah memutar di latar. Posisi video dari aplikasi lain disimpan di `SavedStateHandle`, jadi hanya bertahan selama pemutarnya belum ditutup.
- Halaman drama berpindah setelah digeser 20% layar. Bawaan Compose 50% jika kecepatan jari tidak terbaca, sehingga geseran pelan mental balik.
- Pemutar drama memakai satu ExoPlayer yang berganti file saat halaman berhenti bergeser. Sebelum gambar pertama siap, yang terlihat adalah sampul videonya.
- Ketukan di kedua pemutar mengikuti TikTok (setelah 1.6.8, permintaan pemilik, diamati langsung di HP pemilik pada 1 Januari 2027). **Tegak:** ketuk sekali di mana saja menjeda atau memutar. **Mendatar:** ketuk sekali hanya menampilkan atau menyembunyikan kontrol, dan yang menjeda hanya tombol di tengah; kontrolnya hilang sendiri setelah 3 detik walaupun video dijeda, kecuali di akhir video. Ketuk dua kali melompat 5 detik di kedua arah (di TikTok itu memberi suka). Karena menunggu ketukan kedua, ketuk sekali baru berlaku setelah 0,3 detik, kecuali di layar tegak dalam lingkaran 48 dp di tengah (`PLAY_BUTTON_REACH`).
- Tampilan layar mendatar (`LandscapeControls.kt`) dipakai kedua pemutar, dan ukurannya disalin dari tangkapan layar TikTok. Yang sengaja tidak ikut: jam dan baterai, suka, komentar, serta tombol CC (subtitle ada di menu). Keluar lewat tombol Kembali.
- Kecepatan (`ui/common/SpeedMenu.kt`, setelah 1.7.0) memakai satu panel untuk video, drama, dan audio: 1x sampai 3x, tiap 0,1 sampai 2x dan tiap 0,2 sesudahnya, ditambah 0,5x dan 0,75x sebagai pilihan cepat. Di drama tegak tombolnya ada di kiri tombol mata, dan kecepatannya terbawa ke episode berikutnya. Menahan gambar memutar 2x, atau 3x jika kecepatan yang dipilih sudah 2x ke atas.
- Di drama tegak, mode fokus diatur lewat tombol mata di kanan atas; tombol itu tetap terlihat redup karena satu-satunya jalan keluar, dan mode fokus terbawa ke episode berikutnya. Halaman tanpa gambar selalu menampilkan kontrolnya.
- Geser mendatar memajukan atau memundurkan video di kedua pemutar, juga saat mode fokus (`Slide.kt`, `playerGestures`). Selebar layar = 90 detik, atau seluruh durasi untuk video yang lebih pendek. Gambar ikut bergerak lewat mode scrubbing ExoPlayer, yang menahan video tanpa menjedanya. Geseran berhenti 0,5 detik sebelum akhir, supaya episode berikutnya tidak terbuka selama jari masih menempel. Jika sistem mengambil alih geseran (misalnya gestur Kembali), video balik ke posisi semula.
- 40 dp dari tepi kiri dan kanan pemutar dikosongkan untuk gestur Kembali (sejak 1.6.8, permintaan pemilik): geser mendatar dari sana tidak memajukan video, tetapi ketuk, tahan, dan geser atas-bawah tetap jalan. Bilah sistem memakai `BEHAVIOR_DEFAULT`, karena dengan bilah sementara usapan tepi yang pertama hanya memunculkan bilah. Bilah yang dimunculkan disembunyikan lagi setelah 3 detik (`PlayerActivity`).
- Tombol putar di halaman drama melanjutkan episode terakhir, atau episode berikutnya yang ada di HP jika episode terakhir itu belum diunduh. Jika semua sudah ditonton, tombolnya menjadi "Dari awal". Tombol ini hanya melihat episode terakhir yang dibuka, bukan tanda ditonton.
- "Lihat episode" dan "Unduh" di halaman drama membaca ulang link dramanya lewat tab Unduh (`openedLink` di `MainScreen`).
- Koleksi mengatur sendiri jarak bilah statusnya, karena sampul drama digambar di belakangnya.
- Persen di halaman unduh pemutar bukan persen unduhan mentah: tahap persiapan tidak melaporkan apa pun, padahal untuk FreeReels sering lebih lama dari unduhannya. Karena itu 30% pertama diisi menurut waktu, dan sisanya mengikuti unduhan (`overallProgress`).
- Durasi video disimpan bersama posisinya. Posisi dari versi lama tidak punya durasi, jadi sisa waktunya baru muncul setelah video itu diputar lagi.
- Posisi tonton ada di DataStore `playback`, bukan di Room, supaya database tidak perlu migrasi. Posisi milik unduhan yang sudah dihapus dibuang saat pemutar dibuka.
- Unduh otomatis saat menonton (`episodesAhead`, bawaannya mati) memakai satu angka N: jika episode berurutan setelah yang ditonton kurang dari N, N episode berikutnya yang belum ada ditambahkan. Dicek setelah sebuah episode terbuka 10 detik di pemutar, supaya episode yang tidak sengaja dibuka atau digeser lewat tidak mengunduh apa pun. Berhenti di episode terkunci dan di episode yang dibatalkan pengguna; yang gagal dicoba lagi jika `canRetry()`. Kegagalannya tidak menampilkan pesan.
- Episode yang belum ada di HP digabung menjadi satu halaman. Jumlah episode drama tidak disimpan, jadi halaman terakhir membaca ulang link dramanya untuk tahu apakah sudah tamat.
- Catatan hanya dihapus jika filenya benar-benar hilang. Jika izin folder dicabut atau kartu SD dilepas, catatannya tetap ada sampai file bisa dijangkau lagi.
- File yang dihapus dari luar aplikasi dihitung belum diunduh (sejak 1.6.7). Daftarnya ada di `Library.records`, yang dipakai Koleksi, Unduh, pemilih episode, tab Status, dan pemutar. Riwayat memakai `Library.history`: semuanya tetap tampil, tetapi yang filenya hilang ditulis "File sudah tidak ada" dan tidak dihitung selesai (setelah 1.6.8). Catatannya tidak dihapus, karena file di sampah galeri bisa dikembalikan. File dicek setiap kali layar utama atau pemutar tampil lagi. `isGone` hanya benar jika filenya pasti hilang, bukan jika izinnya dicabut atau kartu SD dilepas.
- Unduh otomatis mengunduh lagi episode di depan yang sengaja dihapus pengguna, sama seperti episode yang dihapus dari Koleksi.
- Satu alamat file hanya dimiliki satu catatan. Unduhan baru yang mendapat alamat yang sama dengan catatan lama berarti file lamanya sudah hilang, jadi catatan lama itu dihapus (`deleteOthersAt`). Tanpa itu, menghapus catatan lama ikut menghapus file barunya. Sisa dari versi sebelum 1.6.7 dirapikan saat aplikasi dimulai (`deleteOlderOfSameFile`).
- Android berhenti memberi nomor setelah `(31)`. Baru setelah itu aplikasi memilih nomor sendiri, mulai dari 32.
- Status WhatsApp yang sudah tersimpan ditandai dari alamatnya. "Pilih semua" melewatinya, tetapi menekannya langsung tetap bisa menyimpannya lagi, sama seperti di pemilih episode. Pilihan yang tidak terlihat setelah filter diganti dilepas, supaya jumlah yang tampil sama dengan yang disimpan.
- Folder status diterima di kedua letak pada semua versi Android. Jika keduanya diizinkan, isinya digabung dan nama yang sama hanya tampil sekali.
- Data aplikasi tidak ikut cadangan maupun pindah HP (`data_extraction_rules.xml`), karena alamat file dan versi mesin yang tercatat tidak cocok lagi di HP baru.
- Koneksi putus dicoba ulang di dalam unduhan yang sama (5 kali, sekitar 2 menit) sambil menahan satu slot unduhan, supaya antrean berikutnya tidak ikut gagal.
- Unduhan yang terputus dilanjutkan, tidak mulai dari nol (setelah 1.6.4). Folder kerjanya (`cache/work/<id>`) tetap ada selama unduhan masih akan berjalan lagi: koneksi putus, dihentikan Android, proses mati, atau gagal karena `NO_INTERNET`. Folder itu dihapus jika unduhannya selesai, dibatalkan, dihapus, atau gagal karena hal lain. Yang dilanjutkan hanya unduhan lewat yt-dlp dan FreeReels; PineDrama (sejak setelah 1.6.8) dilanjutkan dengan `Range` hanya jika server membuktikan filenya sama (`continueDownloadTo`); foto tetap diulang dari awal. Untuk video yang datang dalam potongan (HLS: semua FreeReels, sebagian YouTube), gambar atau suara yang sudah utuh dipakai lagi dan yang belum utuh diulang.
- `DownloadRunner` memakai satu kunci per kelompok platform, jadi pekerja baru menunggu yang lama benar-benar berhenti. "Coba lagi" setelah batal juga menunggu percobaan lama selesai dibersihkan, lalu mulai dari nol.
- Semua layar memantau satu pembacaan Room yang sama (setelah 1.6.8), jadi nilai pertama dari `observeAll()` bisa terlambat sesaat. Untuk mengambil keputusan, misalnya episode mana yang ditambahkan ke antrean, pakai `getAll()` atau `Library.current()`.
- Gambar yang diambil dari video disimpan di cache gambar Coil (`ui/common/VideoFrames.kt`), karena Coil sendiri mengambilnya lagi setiap aplikasi dimulai. Kuncinya memuat ukuran dan waktu ubah file, karena alamat yang sama bisa dipakai file baru.
- Persen unduhan hanya disimpan di memori (`RunningProgress`), karena menulisnya ke Room membuat semua layar membaca ulang seluruh riwayat. Kolom `progress` di tabel dibiarkan supaya tidak perlu migrasi.
- Siaran YouTube yang masih berlangsung atau belum mulai ditolak (`LIVE_STREAM`). Yang sudah selesai (`was_live`, `post_live`) boleh.
- Saat aplikasi dimulai, folder kerja yang tidak akan dilanjutkan dan APK pembaruan yang lebih tua dari satu jam dihapus. APK yang lebih baru dibiarkan, karena pemasang Android bisa masih membacanya.
- Jika file asli gagal dihapus saat dipindah dan tidak bisa dipastikan masih ada, salinannya disimpan dan pemindahannya dianggap berhasil. Paling buruk ada dua file, tidak pernah nol.
- Judul bagian "Gagal" di Riwayat menampilkan "Coba lagi semua" dan "Bersihkan" sekaligus.
- Kualitas disimpan per platform (`preferredHeights`). Kunci lama `preferred_height` tetap dibaca untuk platform yang belum punya nilai sendiri, jadi jangan dihapus. Untuk episode drama dan video di carousel, nilainya dibaca saat unduhan dimulai.
- Popup resolusi (`askQuality`, bawaannya menyala) hanya untuk satu video. Drama dan album memakai pemilihnya sendiri, jadi kualitas drama selalu tampil di Pengaturan. Popup terbuka sendiri hanya jika tidak ada link lain yang menunggu; selain itu link menunggu dengan tombol "Pilih".
- Resolusi yang dipilih di popup disimpan sebagai kualitas platformnya, kecuali jika itu usulan awalnya. Tanpa pengecualian itu, satu video yang mentok di 480p akan menurunkan kualitas video berikutnya.
- "Hanya lewat Wi-Fi" menahan unduhan, APK pembaruan, dan pembaruan mesin otomatis. Membaca link tetap lewat data seluler, dan pembaruan mesin yang pertama juga, karena versi bawaannya terlalu tua.
- CI (`.github/workflows/ci.yml`) menjalankan tes unit, lint, build debug, dan build rilis tanpa tanda tangan di setiap push ke `main`. Rilis tetap dibuat di mesin pemilik, karena kuncinya hanya ada di sana.
- Build debug memakai akhiran paket `.debug`, jadi bisa berdampingan dengan versi rilis.

- Logo di halaman "Platform yang didukung": YouTube, TikTok, Instagram, dan WhatsApp memakai bentuk dari Simple Icons (CC0); logo PineDrama digambar ulang dari ikon aplikasinya karena tidak ada versi vektornya.
- Popup versi baru muncul setiap aplikasi dibuka, tanpa jadwal harian (permintaan pemilik). Kembali dalam waktu kurang dari satu jam tidak dihitung sebagai membuka. Popup menunggu pertanyaan folder dan link yang belum dipilih.
- Unduhan butuh ruang dua kali ukurannya (`core/FreeSpace.kt`), karena gambar dan suara digabung ke file baru lalu disalin. Ukurannya hanya perkiraan, jadi pengguna tetap boleh melanjutkan. Jika "Tanya setiap kali unduh" mati dan ruangnya kurang, popup resolusi tetap dibuka. Di bawah 50 MB, unduhan lewat yt-dlp ditolak sebelum mulai.
- Pesan kesalahan asli disimpan di `files/failures/<id>.txt` (`FailureLog`), bukan di Room, supaya tidak perlu migrasi. Laporan tidak memuat link, judul, atau ID kecuali pengguna menyalakannya, dan tidak pernah dikirim otomatis.
- Playlist hanya dibaca daftarnya (`--flat-playlist`, paling banyak 200), lalu tiap video menjadi unduhan biasa tanpa folder. Folder akan membuatnya dianggap drama di Koleksi dan Riwayat. Sekali unduh paling banyak 50, supaya YouTube tidak menolak. Link `watch?v=...&list=...` tetap berarti satu video.
- Subtitle YouTube disimpan di akhir `selector` (`video:720:sub:id`, atau `:auto:` untuk yang otomatis). Yang ditawarkan hanya buatan manusia dan yang otomatis dalam bahasa yang diucapkan. Karena pengguna sudah memilihnya, pemutar menampilkan subtitle bahasa apa pun di unduhan sendiri; video dari aplikasi lain tetap seperti dulu.
- Tampilan pemutar audio mengikuti YT Music (permintaan pemilik), selalu gelap dengan warna dari sampulnya. `AudioService` tetap memutar setelah layarnya ditutup. Pemutar mini membaca keadaannya langsung dari service, karena prosesnya sama. Sesi medianya ber-id `audio`, karena dua sesi dengan id yang sama membuat aplikasi berhenti.
- `LinkQueue` hidup selama proses aplikasi, bukan di Room: link yang masih dibaca hilang jika prosesnya mati. Daftar kualitas video juga hanya diingat selama itu, jadi tombol ganti kualitas tidak muncul lagi setelah aplikasi dimulai ulang.
- Mengganti kualitas membuat unduhan baru dan menghapus yang lama. Jika yang lama terlanjur selesai, keduanya disimpan.
- Pemilih album atau episode hanya terbuka sendiri jika tidak ada link lain di antrean. Selain itu pengguna menekan "Pilih" di barisnya.
- Android membekukan aplikasi yang ditinggalkan, padahal membaca link YouTube bisa 30 detik. `ReadingWorker` tidak mengerjakan apa pun, tetapi menjaga proses tetap hidup selama ada link yang dibaca (setelah 1.8.0).
- Notifikasi hasil (`DownloadRound.kt`, `Notices.kt`) hanya muncul jika tidak ada layar Simpanin yang terbuka, dan hilang saat aplikasi dibuka. Notifikasi pilihan untuk satu link membawa linknya, jadi tetap berguna setelah proses mati.
- Jika "Tanya setiap kali unduh" mati tetapi filenya sudah ada atau sedang diunduh, popup tetap dibuka (`isKnown` di `LinkQueue`). Yang dicocokkan adalah link dan jenisnya, bukan kualitasnya; link Instagram dicocokkan dari kode postingnya (`sameSource`).
- Posisi audio hanya diingat untuk audio 10 menit ke atas, supaya lagu selalu mulai dari awal. Pemutar berhenti sesaat sebelum audio yang punya posisi (`AudioTurns.kt`), supaya awalnya tidak terdengar.
- Di layar setinggi kurang dari 480 dp, navigasi ada di rel kiri dan tetap tampil selama memilih, supaya kolom kisi tidak bergeser. Di layar tegak, navbar disembunyikan selama memilih.
- Centang berarti "ada di HP", ikon mata berarti "sudah ditonton", dan aksi yang menghapus file berwarna merah (`ui/common/Selecting.kt`). Teks aplikasi memakai "kualitas", bukan "resolusi".
- Status baru ditandai "Tersimpan" setelah filenya tersalin.
- Tombol Tempel di Unduh menggambar sendiri latar di belakang navbar (`hasDock` di `NavBar`).

## Jebakan yang sudah ditemukan

**yt-dlp di Android**
- `youtubedl-android` 0.18.1 membawa Python 3.12, QuickJS, dan yt-dlp 2025.11.12 yang terlalu tua. `YtDlpEngine` memperbaruinya saat aplikasi dibuka, lalu mengecek tiap 2 hari lewat `YtDlpUpdater`. Jangan kembali ke `updateYoutubeDL` milik pustaka: tanpa batas waktu dan tanpa checksum. Versi terpasang dicatat di preferensi `youtubedl-android` (`dlpVersion`), yang juga dibaca pustaka.
- Versi mesin ada di `shared_prefs`, programnya di `no_backup`. Jika programnya hilang, pustaka memasang lagi yang bawaan tanpa mengubah nomor versinya. `forgetLostUpdate` menghapus nomor itu jika programnya tidak ada atau seukuran bawaannya.
- Versi Jackson, commons-compress, dan commons-io dinaikkan lewat `constraints` di `app/build.gradle.kts`. Setelah mengubahnya, uji pemasangan baru dengan versi rilis, karena Python dibongkar dengan commons-compress dan `xz`.
- yt-dlp memberi judul `youtube video #<id>` tanpa format untuk video YouTube yang privat.
- `curl_cffi` tidak ada di Android. Uji link di Mac harus tanpa pustaka itu supaya mewakili HP.
- FFmpeg bawaan `youtubedl-android` butuh `libc++_shared.so` dari paket Python (issue 369), dan `trimPython` membuang file itu. Jadi jika FFmpeg bawaan dipakai lagi, hapus polanya dari `TrimPython.kt`.
- Jangan memasang `$ORIGIN` pada pustaka FFmpeg, hanya pada programnya. Aturan build pustakanya mengekspansi tanda dolar dua kali, lalu linker Android mencetak peringatan di setiap proses.
- Membaca link YouTube lama karena QuickJS harus mengolah pemutar YouTube: 17 detik di HP pemilik setiap kali YouTube mengganti pemutarnya, 1,5 detik jika hasilnya sudah disimpan `ytplayercache.py`. Plugin itu juga menyimpan `sts`, supaya pemutarnya (3 MB) tidak diunduh lagi hanya untuk satu angka.
- `ytjslessfirst.py` (setelah 1.9.0) bertanya dulu ke klien yang tidak butuh QuickJS (`_DEFAULT_JSLESS_CLIENTS` milik yt-dlp, sekarang `visionos`). Jawabannya dipakai hanya jika memuat semua tinggi gambar, mutu audio, dan trek bahasa yang tercantum di halaman videonya. Jika tidak, atau jika ada yang gagal, semua klien ditanya seperti biasa. Ini terjadi pada video anak-anak dan video dengan audio surround. Percobaan unduh kedua selalu bertanya ke semua klien (`asksAllClients`).
- Unduhan memakai ulang data pratinjau lewat `--load-info-json`, supaya link tidak dibaca dua kali. Untuk YouTube data itu dipakai sampai 5 jam (alamatnya berlaku 6 jam). yt-dlp **tidak** membaca ulang link sendiri jika alamatnya ditolak saat mengunduh, jadi percobaan kedua di `fetch` berjalan tanpa data lama.
- `--concurrent-fragments` tidak berpengaruh pada format `https` YouTube, karena formatnya tidak punya potongan. `youtube:formats=dashy` memecahnya per 10 MB. Opsi ini harus bersama `proto:http_dash_segments` di `-S`; tanpa itu yt-dlp memilih HLS, dan di atas 1080p kodeknya ikut berubah.
- Potongan `dashy` punya ukuran pasti, jadi unduhan yang terputus dilanjutkan dari potongan utuh terakhir (`keepWholePieces`). Potongan utuh yang masih menunggu potongan sebelumnya (`.part-FragN` tanpa `.part` di belakang) ikut disimpan; yt-dlp melewatinya jika filenya sudah ada. Protokol ikut di nama folder kerja, karena yt-dlp akan menambahkan potongan ke `.part` lama yang bukan potongan dan merusak filenya.
- yt-dlp dibongkar menjadi folder (`unpackProgram`), karena Python mengompilasi ulang isi zip di setiap proses. `ZipFile` Android menolak zip yt-dlp (diawali baris `#!`), jadi dipakai `ZipInputStream`.
- Jangan memakai satu klien YouTube saja tanpa cadangan (misalnya `player_client=visionos`). Lebih cepat, tetapi gagal total saat klien itu ditolak, contohnya di video anak-anak.
- Membaca link YouTube berulang kali untuk uji membuat IP ditolak ("not a bot") untuk sementara. Pakai `info.json` yang sudah ada untuk menguji unduhan.
- YouTube menjawab setiap permintaan subtitle terjemahan (`tlang=`) dengan HTTP 429, walaupun yt-dlp mencantumkannya di `automatic_captions`. Yang asli (`-orig`) lancar.
- Jika subtitle gagal diambil dari `--load-info-json`, yt-dlp membaca ulang halamannya. Kesalahan terakhir lalu sering berbunyi "not a bot", padahal penyebabnya lain; karena itu laporan juga memuat kesalahan percobaan pertama.
- yt-dlp tidak mengenal link TikTok `/photo/`. `tiktokphoto.py` menaruh fotonya di `thumbnails` dengan id `photo-N`.
- `--ignore-no-formats-error` hanya untuk TikTok dan Instagram. Di YouTube opsi itu mengubah error menjadi peringatan, lalu sampul videonya tersimpan sebagai foto.
- yt-dlp melanjutkan file `.part` apa pun yang namanya cocok. Karena itu id format ada di jalur filenya (`%(format_id)s/media.%(ext)s`), supaya dua format tidak pernah tercampur.
- `--abort-on-unavailable-fragments` wajib ada. Tanpa itu yt-dlp melewati potongan HLS yang gagal diambil, lalu percobaan berikutnya menganggap gambar yang lebih pendek itu sudah utuh. Contohnya, video 120 detik tersimpan 42 detik tanpa error.
- Jika yt-dlp dimatikan paksa, catatan potongannya (`.ytdl`) bisa lebih maju daripada isi filenya. Karena itu `dropStaleResults` menghapus aliran potongan yang belum utuh.
- Menghentikan yt-dlp tidak menghentikan ffmpeg, dan pustakanya mencari proses yang salah. `YtDlpEngine.stopOrphans` mematikannya sendiri lewat `/proc`.
- Konversi MP3 yang terpotong meninggalkan `media.mp3` setengah jadi yang dianggap yt-dlp sudah selesai. `dropStaleResults` menghapusnya selama file sumbernya masih ada.
- stderr yt-dlp bisa memuat peringatan "sign in" atau "--cookies" sebelum error yang sebenarnya, jadi `classifyYtDlpError` hanya membaca teks setelah `ERROR:`.
- `--plugin-dirs` menunjuk ke folder induk: `<dir>/<nama>/yt_dlp_plugins/extractor/`.
- YouTube ("not a bot") dan Instagram ("empty media response") kadang menolak sesaat. `retryWhenRefused` mencoba ulang.

**PineDrama** (`api.tiktokv.com`, tidak resmi, bisa berubah kapan saja)
- Wajib `aid=845221` dan `app_name=tiktok_drama`. Dengan identitas TikTok, URL video ditolak.
- `video_ids` harus angka di JSON, maksimal 5 per permintaan. ID 64-bit jangan pernah lewat `Double`.
- Link Bagikan `shortdrama.tiktok.com/t/...` berujung ke halaman TikTok biasa. ID videonya bisa berupa cuplikan yang tidak ada di daftar episode, tetapi tetap memberi `collection_id`.

**FreeReels** (`apiv2.free-reels.com`, tidak resmi, bisa berubah kapan saja)
- Kesalahan datang dengan HTTP 200: sesi habis berupa `code` 401, dan drama yang tidak ada berupa `data` kosong.
- Link Bagikan berujung ke `m.mydramawave.com/free-app/share/episode/<id>`. Walaupun jalurnya bernama `episode`, isinya ID drama. Query-nya memuat ID pembagi, jadi dibuang.
- Dubbing hanya terlihat di master playlist (`TYPE=AUDIO`, `NAME="id-ID"`). `-f bv*+ba/b` mengambil suara asli walaupun dubbing ada; pakai `ba[format_id$=id-ID]`.
- Master playlist dibaca sendiri dan ditulis sebagai `info.json` (`MasterPlaylist.kt`, setelah 1.6.8), supaya yt-dlp tidak dijalankan dua kali per episode. Nama formatnya harus sama dengan buatan yt-dlp, supaya unduhan yang terputus bisa dilanjutkan. Playlist yang tidak biasa tetap dibaca yt-dlp.
- SRT dimasukkan sebagai `data` di `info.json`. Jika diberi `url` dan gagal, yt-dlp membaca ulang link lalu selesai tanpa subtitle dan tanpa error.
- `--merge-output-format` harus `mp4`. Nilai `mp4/mkv` menghasilkan MKV.
- Media3 punya ejaan sendiri untuk bahasa Indonesia. Bandingkan `Format.language` dengan `Util.normalizeLanguageCode("id")`, bukan dengan `"id"`.

**Lainnya**
- Untuk dokumen yang sudah dihapus, penyedia folder Android melempar `IllegalArgumentException` ("Missing file for ..."), bukan jawaban kosong.
- Saat ruang hampir habis, Android menghapus cache aplikasi, termasuk folder kerja unduhan.
- Di Robolectric, `FileProvider` mengingat folder dari tes sebelumnya. Panggil `forgetFileRoots()` di awal tes yang menyimpan file.
- Material memilih warna teks dari nilai warna latarnya. Di `Theme.kt`, `surfaceVariant` dan `surfaceContainer` harus berbeda; jika sama, judul di dalam kartu ikut menjadi abu-abu.
- Kompilasi memakai `compileSdk` 37.2 dengan build-tools 36.1.0, dan Gradle 9.9.4 dengan JDK 21.
- MIUI meminta persetujuan di HP saat memasang APK tes, dan `KEYCODE_SLEEP` tidak mematikan layarnya.
- adb lewat Wi-Fi bisa macet saat HP tertidur. HP dipakai pemiliknya sehari-hari: jangan mengambil alih layar tanpa bertanya.

## Menguji di HP

Selain HP, ada emulator khusus `Simpanin_32GB` (Android 16) di SSD eksternal pemilik. SSD harus terpasang:

```bash
~/Library/Android/sdk/emulator/emulator -avd Simpanin_32GB -no-snapshot
```

Uji alur lengkap tanpa mengambil alih layar. Pilihan: `pinedrama, freereels, youtube, 1080, audio, resolve, tiktokfoto, tiktok, instagram, carousel, batal`. Semua file uji dihapus lagi.

```bash
adb shell am instrument -w -e links tiktok,instagram com.downloader.app.debug.test/androidx.test.runner.AndroidJUnitRunner
```

Cara lain adalah membuka ikon "Uji Simpanin" dari versi debug.

`PickedFolderOnPhoneTest` dilewati sampai sebuah folder dipilih di versi debug lewat Pengaturan > Folder unduhan.

Untuk mencoba pemasangan baru tanpa menghapus data aplikasi di emulator, buat pengguna kedua (`adb shell pm create-user`), pasang dengan `pm install-existing --user`, lalu hapus penggunanya setelah selesai.

## Rilis

- `downloader-release.keystore` dan `keystore.properties` hanya ada di mesin pemilik dan diabaikan git. Tanpa keduanya, APK baru tidak bisa dipasang sebagai pembaruan. Jangan dibuat ulang jika sudah ada.
- `local.properties` harus berisi `freereels.signKey` sebelum membuat APK rilis, dan perlu ikut dicadangkan. Tanpa itu, APK-nya menolak link FreeReels.
- Naikkan `versionCode` dan `versionName` di `app/build.gradle.kts` sebelum membuat rilis baru.
- Repo publik dan proyek ini berlisensi GPL-3.0, mengikuti `youtubedl-android`. APK dibagikan lewat GitHub Releases dengan tag `v<versionName>`, dan harus di-build dari commit yang diberi tag supaya kode sumbernya cocok.

## Bekerja dengan agy

Pemilik proyek ingin pekerjaan ringan dikerjakan `agy` dengan Gemini Helium High, boleh beberapa sekaligus, lalu diperiksa Claude:

```bash
agy -p "Baca AGENTS.md dan docs/tasks/<tugas>.md, lalu kerjakan." --model gemini-helium-high --mode accept-edits --output-format json
```

Beri tiap agen folder sendiri, bekukan kontrak di `core/` lebih dulu, dan jalankan Gradle hanya dari satu tempat.
