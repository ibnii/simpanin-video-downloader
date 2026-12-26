# A3: whatsapp

Hanya boleh membuat file di `app/src/main/java/com/downloader/app/whatsapp/` dan `app/src/test/java/com/downloader/app/whatsapp/`.

Buat:
1. `SafWhatsAppStatusSource(context: Context) : WhatsAppStatusSource` sesuai KDoc di `core/WhatsApp.kt`.
   - `accessIntent`: `ACTION_OPEN_DOCUMENT_TREE` dengan `EXTRA_INITIAL_URI` dari `DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:<statusPath>")` dan flag baca serta persistable.
   - `grantAccess`: hanya terima URI dengan authority external storage yang tree document id-nya sama persis dengan `primary:<statusPath>` akun itu (tanpa membedakan huruf besar kecil). Ambil izin **baca saja** dengan `takePersistableUriPermission`. Tangani `SecurityException` dengan mengembalikan false.
   - `hasAccess`: dibaca dari `contentResolver.persistedUriPermissions`, tanpa menyimpan data sendiri.
   - `list`: query langsung ke `DocumentsContract.buildChildDocumentsUriUsingTree` dengan proyeksi id, nama, mime, waktu ubah, dan ukuran. Jangan memakai `DocumentFile.listFiles` karena lambat. Lewati `.nomedia`, folder, dan tipe selain gambar/video. Folder yang hilang atau izin dicabut menghasilkan daftar kosong.
   - `isInstalled` memakai PackageManager. Elemen `<queries>` di manifest sudah diurus pengintegrasi.
2. `WhatsAppExtractor(context: Context) : MediaExtractor` untuk `Platform.WHATSAPP`.
   - `resolve` melempar `DownloadException(DownloadError.UNSUPPORTED_LINK, ...)`.
   - `download` menyalin `Uri.parse(spec.sourceUrl)` ke `workDir`, dengan ekstensi dari nama di `spec.selector` (nama file asli), melaporkan progres, dan bisa dibatalkan (`ensureActive` di loop salin). File yang sudah hilang menjadi `DownloadError.NOT_FOUND`.
3. Fungsi murni internal untuk memilih `MediaKind` dari mime dan nama, dan untuk mencocokkan document id folder, beserta tes JVM (JUnit4, tanpa Android framework).
