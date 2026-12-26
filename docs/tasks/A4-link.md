# A4: link

Hanya boleh membuat file di `app/src/main/java/com/downloader/app/core/link/` dan `app/src/test/java/com/downloader/app/core/link/`.

Kotlin murni, tanpa import `android.*`, supaya bisa dipindah ke KMP. Pakai `java.net.URI` bila perlu.

1. `fun parseLink(text: String): ParsedLink?` di `LinkParser.kt`.
   - Ambil URL pertama yang didukung dari teks bebas (pesan Bagikan sering berisi kalimat, emoji, dan baris baru). Buang tanda baca penutup di akhir URL. Terima URL tanpa skema seperti `youtu.be/abc`. Hasil selalu `https`.
   - YOUTUBE: `youtube.com/watch?v=`, `/shorts/`, `/live/`, `youtu.be/`, `m.` dan `music.`. Normalkan ke `https://www.youtube.com/watch?v=ID` sehingga parameter `list` hilang.
   - PINEDRAMA: host `shortdrama.tiktok.com`, atau host tiktok.com dengan path diawali `/drama/` atau `/shortdrama/`.
   - TIKTOK: `vm.tiktok.com/X`, `vt.tiktok.com/X`, `tiktok.com/t/X`, `tiktok.com/@user/video/ID`, `tiktok.com/@user/photo/ID`, dan `m.tiktok.com/v/ID.html`. Untuk bentuk video/foto, buang query.
   - INSTAGRAM: `instagram.com/p/`, `/reel/`, `/reels/`, `/tv/`, `/share/`, dengan atau tanpa nama user di depan. Buang query. `/reels/ID` menjadi `/reel/ID`.
   - Host harus cocok persis atau berupa subdomain yang disebut di atas. `evil-youtube.com`, `youtube.com.evil.com`, dan `https://youtube.com@evil.com/watch?v=x` harus ditolak. Halaman profil, beranda, dan link tanpa ID menghasilkan null.
2. `fun sanitizeFileName(name: String, maxBytes: Int = 150): String` di `FileNames.kt`.
   - Ganti `/ \ : * ? " < > |` dan karakter kontrol dengan spasi, rapatkan spasi, buang titik dan spasi di awal dan akhir. Potong menurut byte UTF-8 tanpa membelah emoji atau surrogate pair, lalu rapikan lagi. Hasil kosong menjadi `media`. Hasil `..` tidak mungkin terjadi.
3. Tes JVM JUnit4 yang mencakup semua aturan di atas, termasuk contoh nyata `https://shortdrama.tiktok.com/t/ZSt8CjwSc/`, `https://vt.tiktok.com/ZS123abc/`, dan `https://www.instagram.com/p/-Cmh1cukG2/`.
