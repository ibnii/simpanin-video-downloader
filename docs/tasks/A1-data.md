# A1: data

Hanya boleh membuat file di `app/src/main/java/com/downloader/app/data/` dan `app/src/androidTest/java/com/downloader/app/data/`.

Buat:
1. `RoomDownloadRepository(database: AppDatabase) : DownloadRepository` beserta entity, DAO, dan `AppDatabase` (Room, versi 1, `exportSchema = true`) dengan `companion fun create(context: Context): AppDatabase`.
   - Ikuti KDoc di `core/Download.kt` secara persis. Setiap perubahan status memakai satu perintah UPDATE dengan syarat status asal (`WHERE id = :id AND status = 'RUNNING'`) dan membaca jumlah baris yang berubah, supaya pembatalan tidak tertimpa worker.
   - `claimNext` berada dalam satu transaksi. Urutan: `createdAt` lalu `id`, terlama dulu.
   - `StoredMedia` disimpan sebagai kolom nullable. `meta` direkonstruksi dari kolom yang disimpan, termasuk `extension`.
   - Enum disimpan sebagai nama. Daftar ID lebih dari 900 dipecah.
2. `DataStoreSettingsRepository(context: Context) : SettingsRepository`.
   - Simpan platform yang galerinya **dimatikan**, sehingga platform baru otomatis menyala.
   - Nilai enum yang tidak dikenal kembali ke default. `IOException` saat membaca menghasilkan default.
3. Tes instrumentasi (AndroidJUnit4, Room in-memory, `runTest`): enqueue mempertahankan urutan; claimNext tidak memberi record yang sama dua kali saat dipanggil paralel; markDone setelah cancel mengembalikan false dan status tetap CANCELED; retry; requeueInterrupted; data StoredMedia utuh setelah dibaca ulang; default pengaturan dan mematikan satu platform.
   - Tes DataStore tidak boleh membuat dua instance untuk file yang sama. Beri konstruktor internal yang menerima `DataStore<Preferences>`.
