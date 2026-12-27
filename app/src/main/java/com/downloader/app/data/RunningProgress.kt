package com.downloader.app.data

import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update

/**
 * Progress of the running downloads. It is kept out of the database because every write there makes each observer
 * read the whole history again.
 *
 * An entry may outlive its download until the next [start]. That is harmless: it is shown only on a running record.
 */
internal class RunningProgress {
    private val percents = MutableStateFlow<Map<Long, Int?>>(emptyMap())

    /** Starts [id] without progress and forgets every download that is not in [runningIds]. */
    fun start(id: Long, runningIds: List<Long>) {
        percents.update { known -> known.filterKeys { it in runningIds } + (id to null) }
    }

    fun set(id: Long, progress: Int?) {
        percents.update { known -> if (id in known) known + (id to progress?.coerceIn(0, 100)) else known }
    }

    fun applyTo(record: DownloadRecord): DownloadRecord = record.withProgress(percents.value)

    fun applyTo(records: Flow<List<DownloadRecord>>): Flow<List<DownloadRecord>> =
        combine(records, percents) { all, _ ->
            // The value handed over may be older than the records, and then belong to an earlier attempt.
            val known = percents.value
            all.map { it.withProgress(known) }
        }

    private fun DownloadRecord.withProgress(known: Map<Long, Int?>): DownloadRecord =
        if (status == DownloadStatus.RUNNING) copy(progress = known[id]) else this
}
