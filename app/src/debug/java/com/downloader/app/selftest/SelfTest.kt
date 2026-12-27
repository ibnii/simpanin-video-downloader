package com.downloader.app.selftest

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import com.downloader.app.DownloaderApp
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadSpecs
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.ResolvedMedia
import com.downloader.app.core.link.parseLink
import com.downloader.app.core.preferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout

/** Runs real links through the real queue, checks the files, and removes them again. */
class SelfTest(private val context: Context, private val report: (String) -> Unit) {
    private val app = (context.applicationContext as DownloaderApp).container

    suspend fun run(only: String?) {
        val steps = listOf(
            "pinedrama" to suspend {
                val media = resolve("https://shortdrama.tiktok.com/t/ZSt8CjwSc/") as ResolvedMedia.Series
                val records = download(DownloadSpecs.series(media, media.episodes.take(3), toGallery = false))
                "${media.title}, ${media.episodes.size} episode; " + verify(records)
            },
            "freereels" to suspend {
                val subtitled = freeReels("fJ5eFWdxcR")
                check("3gpp-tt" in subtitled) { "tanpa subtitle: $subtitled" }
                "$subtitled; " + freeReels("TxCz3hQFxJ")
            },
            "youtube" to suspend {
                val media = resolve("https://youtu.be/aqz-KE-bpKQ") as ResolvedMedia.Single
                val option = media.options.first { it.height == 480 }
                "${media.options.map { it.label }}; " + verify(download(listOf(DownloadSpecs.single(media, option, true))))
            },
            "1080" to suspend {
                val media = resolve("https://www.youtube.com/shorts/VV_JW4iCni0") as ResolvedMedia.Single
                val option = checkNotNull(media.options.preferred(1080))
                "${option.label}; " + verify(download(listOf(DownloadSpecs.single(media, option, true))))
            },
            "audio" to suspend {
                val media = resolve("https://www.youtube.com/watch?v=jNQXAC9IVRw") as ResolvedMedia.Single
                verify(download(listOf(DownloadSpecs.single(media, media.options.last { it.kind == MediaKind.AUDIO }, true))))
            },
            "resolve" to suspend {
                resolve("https://www.youtube.com/watch?v=jNQXAC9IVRw").title
            },
            "tiktokfoto" to suspend { post("https://www.tiktok.com/@user/photo/7508442021644782866") },
            "tiktok" to suspend {
                val media = resolve("https://www.tiktok.com/@patroxofficial/video/6742501081818877190") as ResolvedMedia.Single
                verify(download(listOf(DownloadSpecs.single(media, media.options.first(), true))))
            },
            "instagram" to suspend { post("https://www.instagram.com/p/DW1nEqGEbhB/") },
            "carousel" to suspend { post("https://www.instagram.com/p/BQ0eAlwhDrw/") },
            "batal" to ::cancelWhileRunning,
        )
        for ((name, block) in steps) if (only == null || name in only.split(',')) step(name, block)
        emit("SELESAI")
    }

    private suspend fun step(name: String, block: suspend () -> String) {
        val start = System.currentTimeMillis()
        val line = try {
            "LULUS $name: ${block()}"
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            "GAGAL $name: terlalu lama; ${app.downloads.observeAll().first().map { "${it.status} ${it.progress} ${it.error}" }}"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "GAGAL $name: ${e.javaClass.simpleName}: ${e.message?.takeLast(500)}"
        }
        emit("$line (${(System.currentTimeMillis() - start) / 1000}s)")
    }

    private fun emit(line: String) {
        Log.i("SELFTEST", line)
        report(line)
    }

    private suspend fun resolve(text: String): ResolvedMedia = app.resolve(checkNotNull(parseLink(text)) { "link ditolak" })

    private suspend fun freeReels(id: String): String {
        val media = resolve("https://m.mydramawave.com/free-app/share/episode/$id") as ResolvedMedia.Series
        val summary = verify(download(DownloadSpecs.series(media, media.episodes.take(1), toGallery = false)))
        check("avc" in summary && "mp4a" in summary) { "gambar atau suara hilang: $summary" }
        return "${media.title}, ${media.episodes.size} episode, dubbing ${media.hasDub}: $summary"
    }

    private suspend fun post(url: String): String {
        val media = resolve(url) as ResolvedMedia.Gallery
        return "${media.title.take(40)}; " + verify(download(DownloadSpecs.gallery(media, media.items, toGallery = true)))
    }

    private suspend fun download(specs: List<DownloadSpec>): List<DownloadRecord> {
        val before = app.downloads.observeAll().first().map { it.id }.toSet()
        app.manager.enqueue(specs)
        return withTimeout(180_000) {
            app.downloads.observeAll().first { all ->
                all.filter { it.id !in before }.let { new -> new.size == specs.size && new.none { it.status in PENDING } }
            }.filter { it.id !in before }
        }
    }

    private suspend fun verify(records: List<DownloadRecord>): String {
        val failed = records.filter { it.status != DownloadStatus.DONE }
        val summary = records.sortedBy { it.id }.filter { it.status == DownloadStatus.DONE }.map { record ->
            val media = record.media!!
            val text = describe(Uri.parse(media.uri), record.spec.kind)
            app.manager.move(record.id, !media.inGallery)
            val moved = app.downloads.get(record.id)!!.media!!
            check(moved.inGallery != media.inGallery && app.storage.exists(moved) && !app.storage.exists(media)) { "gagal pindah" }
            describe(Uri.parse(moved.uri), record.spec.kind)
            app.manager.delete(record.id)
            check(!app.storage.exists(moved)) { "gagal hapus" }
            text
        }
        failed.forEach { app.manager.delete(it.id) }
        check(failed.isEmpty()) { "${failed.size} dari ${records.size} gagal: ${failed.map { it.error }}" }
        return "$summary"
    }

    private suspend fun cancelWhileRunning(): String {
        val media = resolve("https://youtu.be/aqz-KE-bpKQ") as ResolvedMedia.Single
        app.manager.enqueue(listOf(DownloadSpecs.single(media, media.options.first(), true)))
        val running = withTimeout(60_000) {
            app.downloads.observeAll().first { all -> all.any { it.status == DownloadStatus.RUNNING && (it.progress ?: 0) > 0 } }
                .first { it.status == DownloadStatus.RUNNING }
        }
        app.manager.cancel(listOf(running.id))
        delay(4_000)
        check(app.downloads.get(running.id)?.status == DownloadStatus.CANCELED) { "status bukan CANCELED" }
        val leftovers = java.io.File(context.cacheDir, "work").walk().filter { it.isFile }.toList()
        app.manager.delete(running.id)
        check(leftovers.isEmpty()) { "sisa file: $leftovers" }
        return "berhenti di ${running.progress}%, tanpa sisa file"
    }

    private fun describe(uri: Uri, kind: MediaKind): String {
        if (kind == MediaKind.IMAGE) {
            val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri).use { android.graphics.BitmapFactory.decodeStream(it, null, options) }
            check(options.outWidth > 0) { "gambar rusak" }
            return "${options.outWidth}x${options.outHeight}"
        }
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val formats = List(extractor.trackCount) { extractor.getTrackFormat(it) }
            val mimes = formats.mapNotNull { it.getString(MediaFormat.KEY_MIME) }
            check(mimes.any { it.startsWith(if (kind == MediaKind.VIDEO) "video/" else "audio/") }) { "isi salah: $mimes" }
            val video = formats.firstOrNull { it.containsKey(MediaFormat.KEY_HEIGHT) }
            return mimes.joinToString("+") { it.substringAfter('/') } +
                (video?.let { " ${it.getInteger(MediaFormat.KEY_WIDTH)}x${it.getInteger(MediaFormat.KEY_HEIGHT)}" } ?: "")
        } finally {
            extractor.release()
        }
    }

    private companion object {
        val PENDING = setOf(DownloadStatus.QUEUED, DownloadStatus.RUNNING)
    }
}
