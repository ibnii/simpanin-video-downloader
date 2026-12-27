package com.downloader.app.extractor

import com.downloader.app.core.DownloadError
import com.downloader.app.core.DownloadException
import com.downloader.app.extractor.pinedrama.PineDramaApi
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.buffer
import okio.source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PineDramaApiTest {
    /** Every answer starts well, but its body breaks as soon as it is read. */
    private fun brokenApi(onRead: () -> Unit = {}) = PineDramaApi(
        OkHttpClient.Builder().addInterceptor { chain ->
            val body = object : InputStream() {
                override fun read(): Int {
                    onRead()
                    throw IOException("Connection reset")
                }
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.source().buffer().asResponseBody()).build()
        }.build(),
    )

    @Test
    fun `a connection lost while reading is a lost connection`() = runBlocking {
        val error = try { brokenApi().video("1"); null } catch (e: DownloadException) { e.error }
        assertEquals(DownloadError.NO_INTERNET, error)
    }

    @Test
    fun `a read that fails after cancelling is not a lost connection`() = runBlocking {
        lateinit var job: Job
        var failure: Throwable? = null
        job = launch {
            try {
                brokenApi(onRead = { job.cancel() }).video("1")
            } catch (e: Exception) {
                failure = e
            }
        }
        job.join()
        assertTrue("failed with $failure", failure is CancellationException)
    }
}
