# Aturan kerja agen

Aplikasi Android Kotlin untuk mengunduh media. Rencana: `docs/PLAN.md`. Kontrak bersama: `app/src/main/java/com/downloader/app/core/*.kt`.

- Ubah atau buat **hanya** file yang disebut di tugas Anda. Agen lain sedang bekerja di folder lain pada saat yang sama.
- Jangan mengubah kontrak di `core/`, file Gradle, manifest, atau `gradle/libs.versions.toml`. Jika kontrak kurang, tulis di laporan akhir.
- Jangan menjalankan Gradle, adb, git, atau memasang apa pun. Build dan tes dijalankan oleh pengintegrasi.
- Hanya pakai dependensi yang sudah ada di `gradle/libs.versions.toml`.
- Android 10+ (`minSdk 29`), Kotlin 2.5, coroutine. Kerja I/O di `Dispatchers.IO`. Tanpa Hilt, tanpa `GlobalScope`, tanpa `runBlocking` di kode produksi.
- `CancellationException` tidak boleh tertelan oleh `catch` atau `runCatching`.
- Kode ringkas dengan nama yang jelas. Komentar hanya untuk alasan yang tidak terlihat dari kode. Tanpa TODO dan tanpa kode contoh.
- Teks yang dilihat pengguna berbahasa Indonesia. Nama kode dan komentar berbahasa Inggris.
- Laporan akhir maksimal 15 baris: file yang dibuat, keputusan yang diambil, dan hal yang belum pasti.
