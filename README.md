<p align="center">
  <img src="docs/images/icon.svg" width="96" alt="Simpanin icon">
</p>

<h1 align="center">Simpanin</h1>

<p align="center">
  Save videos, photos, whole short dramas, and WhatsApp statuses to your Android phone.<br>
  No server, no account, no ads.
</p>

<p align="center"><b>English</b> · <a href="README.id.md">Bahasa Indonesia</a></p>

<p align="center">
  <img src="docs/images/episodes.png" width="270" alt="Episode picker with episodes 1 and 2 of 48 selected">
  &nbsp;&nbsp;
  <img src="docs/images/quality.png" width="270" alt="YouTube video with quality choices from 144p to 2160p, plus audio">
</p>

## What it can save

| Source | Content |
|---|---|
| **YouTube** | Videos and Shorts up to the best available quality, or audio as M4A or MP3 |
| **TikTok** | Videos and photo posts |
| **PineDrama** | Short dramas: every episode, a range, or the ones you pick |
| **FreeReels** | Short dramas with the Indonesian dub, or with Indonesian subtitles inside the video |
| **Instagram** | Reels, photos, and mixed carousels from public posts |
| **WhatsApp** | Photo and video statuses you have already viewed, including WA Business |

The app itself is in Indonesian.

## Features

- **You decide what reaches the gallery.** One switch per platform. When it is off, files do not show up in the gallery. You can move a file in or out later.
- **Share to download.** Use the Share button in another app, or copy a link and tap *Tempel link*.
- **Easy to continue a drama.** Episodes you already have are marked, and one tap selects the next six.
- **A collection by platform.** Everything you saved is sorted by where it came from, with dramas grouped by title.
- **Watch inside the app.** Swipe to change drama episodes. In other videos, double-tap to skip 5 seconds. Subtitles can be hidden, moved, resized, and recolored.
- **Downloads continue in the background**, also with the screen off. Two run at a time and the rest wait in line.
- **One failed episode does not stop the others.** Retry only the ones that failed.
- **The download engine updates itself**, so many site changes do not need a new APK.
- **Few permissions.** Access to all files is optional and only used to create a Simpanin folder at the top of your storage; without it, downloads go to Download/Simpanin. For WhatsApp you allow a single folder, once.

## Install

Requires Android 10 or newer. There is no Play Store version.

1. Open the [latest release](https://github.com/ibnii/simpanin-video-downloader/releases/latest) on your phone.
2. Download the `arm64-v8a` APK for almost any recent phone, or `armeabi-v7a` for older ones.
3. Open the file and allow installs from that source if Android asks.

From version 1.2.0, you can check for and install updates in **Pengaturan > Pembaruan Simpanin**. It checks when you open that page and does not send notifications. From an older version, install the newer APK over the old one. Do not uninstall first, because that deletes your history and any files stored inside the app.

The APK is close to 60 MB because it carries its own Python and FFmpeg.

## How to use it

1. Copy a link, or tap **Share** in the other app and choose Simpanin.
2. Pick a resolution or audio only. For albums and dramas, pick the photos or episodes. To skip the question for videos, turn off **Pengaturan > Tanya setiap kali unduh**.
3. Follow the progress in **Unduh** or **Riwayat**.

For WhatsApp, open the **Status** tab, tap **Buka folder**, then *Use this folder* and *Allow*.

## Good to know

- The first YouTube link can take around 30 seconds to read. Later ones take about 10.
- YouTube and Instagram sometimes refuse a request for a short while. The app retries by itself.
- Private posts are not supported, and locked PineDrama and FreeReels episodes cannot be downloaded.
- With the Simpanin folder at the top of your storage, files kept outside the gallery go to `Simpanin/Pribadi` and stay after you uninstall the app. Without that folder they are stored inside the app and deleted with it.
- Other players and galleries may not show the subtitles of a FreeReels video, because they are a separate track in the file.
- PineDrama and FreeReels support relies on unofficial APIs and may stop working without notice.

## Build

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

## How it is built

Kotlin, Jetpack Compose with Material 3, Room, DataStore, WorkManager, OkHttp, and Coil, in one module without a dependency injection framework. YouTube, TikTok, and Instagram go through [yt-dlp](https://github.com/yt-dlp/yt-dlp) by way of [youtubedl-android](https://github.com/yausername/youtubedl-android). PineDrama has its own small client. FreeReels has one for its episode lists, and yt-dlp fetches the videos.

```
link → resolve → choose → queue (Room) → background worker → gallery or private folder
```

Shared contracts live in [`core/`](app/src/main/java/com/downloader/app/core). Design decisions and known pitfalls are in [docs/HANDOFF.md](docs/HANDOFF.md) (Indonesian).

## Responsible use

Save only content you own or are allowed to keep. Downloading may break a platform's terms or copyright law where you live. Simpanin is not affiliated with YouTube, TikTok, PineDrama, FreeReels, Instagram, or WhatsApp.

## License

Simpanin is free software under the [GNU General Public License v3.0](LICENSE). If you share a modified version, you must share its source code under the same license. It includes youtubedl-android, which is also GPL-3.0.
