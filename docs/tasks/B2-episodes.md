# B2: Pemilih episode

Hanya boleh membuat file di `ui/episodes/` dan `app/src/test/java/com/downloader/app/ui/episodes/`.

`@Composable fun EpisodePicker(series: ResolvedMedia.Series, saveToGallery: Boolean, onSaveToGalleryChange: (Boolean) -> Unit, onDownload: (List<Episode>) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier)`

- Tanpa ViewModel. Pilihan disimpan dengan `rememberSaveable` (ID video) dan bertahan saat rotasi. Logika pilihan berupa fungsi murni di file terpisah.
- Atas: tombol kembali, sampul 3:4 selebar 72 dp, judul maksimal 2 baris, "48 episode" dan jika ada "3 terkunci".
- Baris tindakan: "Pilih semua" (berubah menjadi "Kosongkan" jika semua yang bisa diunduh sudah terpilih) dan "Pilih rentang".
- "Pilih rentang": dialog dengan dua kolom angka "Dari" dan "Sampai". Rentang terbalik dianggap benar. Angka di luar daftar memunculkan pesan di dialog. Episode terkunci dalam rentang dilewati. Hasilnya **menggantikan** pilihan sebelumnya.
- Grid adaptif (`GridCells.Adaptive(56.dp)`) kotak bernomor. Terpilih: warna primary dan ikon centang kecil. Terkunci: ikon gembok, tidak bisa ditekan, dan `contentDescription` "Episode 12, terkunci".
- Geser untuk memilih banyak tidak diperlukan. Tekan lama sebuah episode memilih semua dari episode terakhir yang ditekan sampai episode itu, dengan getaran `HapticFeedbackType.LongPress`.
- Awalnya tidak ada yang terpilih.
- Bawah, menempel: Switch "Simpan ke galeri", lalu tombol selebar layar "Unduh 12 episode". Nonaktif dengan teks "Pilih episode" jika kosong.
- Semua terkunci: tampilkan `EmptyState` yang menjelaskan bahwa semua episode sedang terkunci di PineDrama.
- Harus lancar untuk 300 episode: pakai `key` dan hindari perhitungan ulang per item.
- Tes JVM untuk logika pilihan.
