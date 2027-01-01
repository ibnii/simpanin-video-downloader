<p align="center">
  <img src="docs/images/banner.png" width="100%" alt="Simpanin: videos, short dramas, and statuses, saved to your Android phone">
</p>

<h1 align="center">Simpanin: video downloader for Android</h1>

<p align="center">
  Save YouTube, TikTok, and Instagram videos, whole short dramas, and WhatsApp statuses to your phone.<br>
  <b>Free. No ads. No account.</b>
</p>

<p align="center">
  <a href="https://github.com/ibnii/simpanin-video-downloader/releases/latest"><img src="https://img.shields.io/badge/Download_APK-1D4ED8?style=for-the-badge&logo=android&logoColor=white" height="42" alt="Download the Simpanin APK"></a>
</p>

<p align="center">
  <img src="https://img.shields.io/github/v/release/ibnii/simpanin-video-downloader?label=version&color=1D4ED8" alt="Latest version">
  <img src="https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white" alt="Android 10+">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-555" alt="GPL-3.0 license"></a>
  <a href="https://github.com/ibnii/simpanin-video-downloader/actions/workflows/ci.yml"><img src="https://github.com/ibnii/simpanin-video-downloader/actions/workflows/ci.yml/badge.svg?branch=main" alt="Build and test status"></a>
</p>

<p align="center"><b>English</b> · <a href="README.id.md">Bahasa Indonesia</a></p>

<p align="center">
  <img src="docs/images/home.png" width="24%" alt="Simpanin home screen with saved videos and the Tempel link button">
  <img src="docs/images/quality.png" width="24%" alt="Downloading a YouTube video: choose a quality from 144p to 2160p, or audio as M4A or MP3">
  <img src="docs/images/episodes.png" width="24%" alt="Downloading a short drama: episodes 1 to 6 of 48 are selected">
  <img src="docs/images/audio.png" width="24%" alt="Playing saved audio in the app">
  <br><sub>Films shown: Big Buck Bunny, Sintel, Tears of Steel, Spring, and CHARGE, © Blender Foundation / Blender Studio, CC BY.</sub>
</p>

**Simpanin** ("save it" in Indonesian) is an open-source Android app. Paste a link, pick the quality, and the file is on your phone. The app itself is in Indonesian.

**Jump to:** [What you can download](#what-you-can-download) · [Install](#install-in-3-steps) · [How to use](#how-to-use) · [Questions](#questions) · [For developers](#for-developers)

## What you can download

| From | What you get |
|---|---|
| ▶️&nbsp;**YouTube** | Videos and Shorts in the quality you choose, or only the sound as MP3 or M4A. Also playlists, and subtitles inside the video |
| 🎵&nbsp;**TikTok** | Videos and photo posts |
| 📷&nbsp;**Instagram** | Reels, photos, and carousels from public accounts |
| 💬&nbsp;**WhatsApp** | Photo and video statuses you have already viewed, also from WA Business |
| 🎬&nbsp;**PineDrama** | Short dramas: all episodes, a range, or only the ones you pick |
| 🎬&nbsp;**FreeReels** | Short dramas with the Indonesian dub or Indonesian subtitles |

**Not supported:** private posts, locked drama episodes, Instagram Stories, and YouTube live streams that are still running.

## Why Simpanin

- **Download a drama in one go.** Select many episodes at once. The ones you already have are marked.
- **Keep using your phone.** Downloads continue in the background, also with the screen off, and pick up again after the connection drops.
- **Watch in the app.** Swipe to the next drama episode, double-tap to skip 5 seconds, and change how subtitles look. Videos from your file manager open here too.
- **Never wait for the next episode.** Simpanin can download the next ones while you watch. Turn it on in **Pengaturan > Unduh otomatis saat menonton**.
- **Save mobile data.** Turn on **Hanya lewat Wi-Fi** to download only over Wi-Fi.
- **Listen with the screen off.** Saved audio plays in the app and keeps going in the background.
- **Free up space.** See what takes up room, and delete every episode you have watched at once.
- **Keep your gallery tidy.** Choose per platform whether files show up in the gallery. You can move a file in or out later.
- **Find everything again.** Your collection is sorted by platform, and dramas by title.
- **Fewer updates to install.** The download engine updates itself when sites change.

## Install in 3 steps

You need a phone with **Android 10 or newer**. Simpanin is not on the Play Store.

1. On your phone, open the **[download page](https://github.com/ibnii/simpanin-video-downloader/releases/latest)**.
2. Under *Assets*, tap the file ending in **`arm64-v8a.apk`**. It fits almost every recent phone.
3. Open the file and tap **Install**. If Android asks, allow installs from that source.

> [!TIP]
> Does the phone say the app is not compatible? It may be an older phone. Try the file ending in `armeabi-v7a.apk`. That version has not been tested on a real phone yet.

Google Play Protect may warn you, because the app does not come from the Play Store. To check that your file is the original, compare its SHA-256 with the one in the [release notes](https://github.com/ibnii/simpanin-video-downloader/releases/latest).

**Updating:** open **Pengaturan > Pembaruan** in the app, or install the new APK over the old one.

> [!WARNING]
> Do not uninstall the old version first. That deletes your history and any files stored inside the app.

## How to use

**Videos, photos, and dramas**

1. Copy the link, then tap **Tempel link** in Simpanin. Or tap **Share** in the other app and choose Simpanin.
2. Pick the quality, photos, or episodes.
3. Follow the download in **Unduh** or **Riwayat**.

To skip the question for videos, turn off **Pengaturan > Tanya setiap kali unduh**.

**YouTube playlists**

Paste the link of the playlist itself, then pick the videos. Simpanin reads up to 200 videos and downloads up to 50 at a time. The link of a video inside a playlist downloads only that video.

**WhatsApp statuses**

1. View the status in WhatsApp first.
2. Open the **Status** tab in Simpanin and tap **Buka folder**.
3. Tap *Use this folder*, then *Allow*. You only do this once.

## Questions

<details>
<summary><b>Is it really free?</b></summary>
<br>

Yes. There are no ads and no account, and the app has no server of its own. The source code is open for anyone to read.
</details>

<details>
<summary><b>Which permissions does it ask for, and why?</b></summary>
<br>

- **Notifications:** to show download progress.
- **Access to all files** (optional): to create the `Simpanin` folder at the top of your storage.
- **Install unknown apps:** to install updates of Simpanin itself.
- **The WhatsApp status folder:** only when you use the Status tab.
</details>

<details>
<summary><b>What does the app connect to?</b></summary>
<br>

The platforms you download from, and GitHub to check for updates of the app and its download engine. Failure reports are never sent automatically.
</details>

<details>
<summary><b>Where are my files?</b></summary>
<br>

In the `Simpanin` folder at the top of your storage, or in `Download/Simpanin` if you did not allow access to all files. That access is optional and only used for the Simpanin folder.

Files you keep out of the gallery go to `Simpanin/Pribadi` and stay after you uninstall the app. Without the Simpanin folder, they are stored inside the app and deleted with it.
</details>

<details>
<summary><b>Can I save YouTube as MP3?</b></summary>
<br>

Yes. Paste the YouTube link, then choose **Audio MP3** or **Audio M4A** instead of a video quality.
</details>

<details>
<summary><b>Why does a YouTube link take so long?</b></summary>
<br>

The first link can take around 30 seconds to read. Later ones take about 10.
</details>

<details>
<summary><b>Why did my download fail?</b></summary>
<br>

YouTube and Instagram sometimes refuse a request for a short while, and the app retries by itself. If one episode fails, the others continue, and you can retry only that one.

Private posts and locked PineDrama or FreeReels episodes cannot be downloaded. Support for those two drama apps relies on unofficial APIs and may stop working without notice.
</details>

<details>
<summary><b>Why are the subtitles missing in another player?</b></summary>
<br>

YouTube and FreeReels subtitles are a separate track in the video file, and some players and galleries do not show them. They do show up in Simpanin's own player.
</details>

<details>
<summary><b>Why is the app about 17 MB?</b></summary>
<br>

It carries its own download tools (Python and FFmpeg), so it works without a server.
</details>

<details>
<summary><b>Is there an iPhone version?</b></summary>
<br>

No, Simpanin is only for Android.
</details>

Something not working? [Open an issue](https://github.com/ibnii/simpanin-video-downloader/issues/new/choose) and say which platform, app version, and phone you use. For a failed download, tap **Salin laporan** in the app and paste the result. It leaves out the link and title unless you choose to include them.

New features are mostly tested on an Android 16 emulator, so reports from real phones help a lot.

## Use it responsibly

Save only content you own or are allowed to keep. Downloading may break a platform's terms or copyright law where you live. Simpanin is not affiliated with YouTube, TikTok, PineDrama, FreeReels, Instagram, or WhatsApp.

## For developers

<details>
<summary><b>Build it yourself</b></summary>
<br>

You need JDK 21 and an Android SDK with platform 37.2 and build-tools 36.1.0.

```bash
git clone https://github.com/ibnii/simpanin-video-downloader.git
cd simpanin-video-downloader
echo "sdk.dir=/path/to/Android/sdk" > local.properties
./gradlew :app:assembleDebug
```

The APKs appear in `app/build/outputs/apk/debug/`. Run the tests with `./gradlew :app:testDebugUnitTest`.

FreeReels links only work in a build whose `local.properties` has `freereels.signKey`. Without it, everything else still works.

A release build is only signed when `keystore.properties` exists in the project root, with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`.
</details>

<details>
<summary><b>How it is built</b></summary>
<br>

Kotlin, Jetpack Compose with Material 3, Room, DataStore, WorkManager, OkHttp, Coil, and Media3, in one module without a dependency injection framework. YouTube, TikTok, and Instagram go through [yt-dlp](https://github.com/yt-dlp/yt-dlp) by way of [youtubedl-android](https://github.com/yausername/youtubedl-android). PineDrama has its own small client. FreeReels has one for its episode lists, and yt-dlp fetches the videos.

```
link → resolve → choose → queue (Room) → background worker → gallery or private folder
```

Shared contracts live in [`core/`](app/src/main/java/com/downloader/app/core). Design decisions and known pitfalls are in [docs/HANDOFF.md](docs/HANDOFF.md) (Indonesian).
</details>

Want to help? See [CONTRIBUTING.md](CONTRIBUTING.md).

## License

Simpanin is free software under the [GNU General Public License v3.0](LICENSE). If you share a modified version, you must share its source code under the same license. It includes youtubedl-android, which is also GPL-3.0, and FFmpeg 7.1.2 with LAME 3.100, built from unmodified sources with [`scripts/build-ffmpeg.sh`](scripts/build-ffmpeg.sh).
