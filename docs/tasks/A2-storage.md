# A2: storage

Hanya boleh membuat file di `app/src/main/java/com/downloader/app/storage/`, `app/src/androidTest/java/com/downloader/app/storage/`, dan `app/src/main/res/xml/file_paths.xml`.

Buat `AndroidMediaStorage(context: Context) : MediaStorage` sesuai KDoc di `core/Storage.kt`.

- Galeri memakai MediaStore dengan `RELATIVE_PATH`: video `Movies/Downloader/<Platform.label>[/<folder>]`, gambar `Pictures/Downloader/<label>[/<folder>]`, audio `Music/Downloader/<label>[/<folder>]`. Tulis dengan `IS_PENDING = 1`, lalu 0 setelah selesai. Jika gagal atau dibatalkan, hapus baris yang pending.
- Folder pribadi: `File(context.getExternalFilesDir(null) ?: context.filesDir, "media/<label>[/<folder>]")`. Tulis ke nama sementara `.part`, lalu rename. URI memakai `FileProvider` dengan authority `"${context.packageName}.files"`. Manifest sudah diurus pengintegrasi; Anda membuat `file_paths.xml` yang mencakup kedua kemungkinan lokasi. Pastikan ada file `.nomedia` di folder `media`.
- Nama bentrok di folder pribadi: tambahkan ` (1)`, ` (2)`, dan seterusnya. Dua penyimpanan bersamaan tidak boleh saling menimpa.
- Folder dan nama file dibersihkan dengan `com.downloader.app.core.link.sanitizeFileName(name: String, maxBytes: Int = 150): String`, yang dibuat agen lain. Cukup import.
- MIME dari ekstensi: mp4, webm, mkv, mov, jpg, jpeg, png, webp, heic, gif, mp3, m4a, opus, ogg. Lainnya lewat `MimeTypeMap`, lalu `application/octet-stream`.
- `move`: salin ke tujuan sampai lengkap, baru hapus asal. Nama file dipertahankan lewat `meta`. Jika penghapusan asal gagal, hapus salinan baru dan lempar error supaya tidak ada duplikat.
- `save` tidak menghapus `temp` jika gagal. Penyimpanan penuh (`ErrnoException` ENOSPC di rantai penyebab) menjadi `DownloadException(DownloadError.STORAGE_FULL, ...)`.
- Menghapus URI milik aplikasi sendiri tidak butuh izin. `delete` pada file yang sudah hilang bukan error. `exists` tidak boleh melempar error.
- Tanpa izin penyimpanan apa pun.

Tes instrumentasi: simpan ke galeri lalu baca isinya sama persis; simpan ke folder pribadi; nama bentrok; pindah dua arah dan asalnya hilang; hapus dua kali; temp hilang setelah sukses. Bersihkan semua file yang dibuat tes.
