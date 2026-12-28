package com.downloader.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.Assert.assertTrue

/**
 * Ends the work of a view model and waits for it. What still runs on other threads reports back to Main, and a test
 * fails now and then if that happens while Main is being reset. [scheduler] is the one of Main.
 */
fun ViewModel.finish(scheduler: TestCoroutineScheduler) {
    val job = viewModelScope.coroutineContext.job
    job.cancel()
    val end = System.nanoTime() + 10_000_000_000
    while (!job.isCompleted) {
        assertTrue("The view model did not stop", System.nanoTime() < end)
        scheduler.runCurrent()
        Thread.yield()
    }
}
