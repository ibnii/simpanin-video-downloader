# Simpanin

Sebelumnya bernama Downloader; ID paket tetap `com.downloader.app`. Repo: `ibnii/simpanin-video-downloader` (publik, GPL-3.0).

Aplikasi Android (Kotlin, Compose) untuk mengunduh media dari YouTube, TikTok, PineDrama, FreeReels, Instagram, dan status WhatsApp. Pemakaian pribadi lewat APK, bukan Play Store. Teks aplikasi dan percakapan dengan pemilik proyek berbahasa Indonesia.

Baca [docs/HANDOFF.md](docs/HANDOFF.md) sebelum bekerja: isinya keadaan terakhir, keputusan, jebakan yang sudah ditemukan, dan yang belum diuji.

- Aturan kode dan aturan untuk agen `agy`: [AGENTS.md](AGENTS.md)
- Rencana awal dan alasannya: [docs/PLAN.md](docs/PLAN.md). Jika berbeda dengan HANDOFF atau kode, PLAN yang usang.

## Perintah

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
```

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug --console=plain
```

```bash
./gradlew :app:assembleRelease --console=plain
```

JDK 27 bawaan mesin tidak dipakai. `local.properties` harus berisi `sdk.dir`. Tanpa `freereels.signKey` di sana, build tetap berhasil tetapi menolak link FreeReels.

## File contoh dan hasil skill

File contoh (halaman mockup, pilihan desain, prototipe, tangkapan layar percobaan) tidak boleh di-commit atau di-push ke GitHub. Simpan di luar repo atau biarkan tidak di-stage, jangan dirujuk dari dokumen proyek, dan hapus setelah pilihannya diterapkan. Saat commit, stage file satu per satu, bukan `git add .` atau `git add -A`.

Aturan yang sama berlaku untuk file yang dihasilkan skill atau plugin, misalnya rencana dan spesifikasi superpowers (`docs/superpowers/`), `.impeccable/`, `PRODUCT.md`, dan `DESIGN.md`. Ini tetap berlaku walaupun skill-nya menyuruh commit.
