# Berkontribusi ke Simpanin

*English below.*

- **Ada masalah atau ide?** [Buat issue](https://github.com/ibnii/simpanin-video-downloader/issues/new/choose). Untuk unduhan yang gagal, sertakan hasil **Salin laporan** dari aplikasi.
- **Mau mengubah kode?** Untuk perubahan besar, buat issue dulu supaya arahnya bisa dibahas.

Cara build ada di [README](README.id.md#untuk-developer). Sebelum membuat pull request, jalankan:

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

- Teks yang dilihat pengguna berbahasa Indonesia. Nama kode dan komentar berbahasa Inggris.
- Tambahkan tes untuk perilaku yang berubah.
- Sebutkan apa yang sudah dicoba, dan di HP atau emulator mana.
- Baca [docs/HANDOFF.md](docs/HANDOFF.md) untuk keputusan dan jebakan yang sudah diketahui.
- Jangan menyertakan kunci, `local.properties`, atau `keystore.properties`.

Kontribusi Anda dibagikan dengan lisensi proyek ini, [GPL-3.0](LICENSE).

## English

- **A problem or an idea?** [Open an issue](https://github.com/ibnii/simpanin-video-downloader/issues/new/choose). For a failed download, include the result of **Salin laporan** from the app.
- **Want to change the code?** For a large change, open an issue first so we can discuss the direction.

Build steps are in the [README](README.md#for-developers). Run the command above before you open a pull request.

- Text that users see is in Indonesian. Names in code and comments are in English.
- Add tests for behavior that changes.
- Say what you tried, and on which phone or emulator.
- [docs/HANDOFF.md](docs/HANDOFF.md) (Indonesian) has the design decisions and known pitfalls.
- Leave out keys, `local.properties`, and `keystore.properties`.

Your contribution is shared under this project's license, [GPL-3.0](LICENSE).
