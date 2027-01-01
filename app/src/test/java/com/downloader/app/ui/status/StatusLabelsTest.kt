package com.downloader.app.ui.status

import com.downloader.app.core.DownloadSpecs
import com.downloader.app.core.MediaKind
import com.downloader.app.core.StatusItem
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusLabelsTest {
    private val jakarta = ZoneId.of("Asia/Jakarta")
    private val photo = StatusItem(
        "content://s/1", "abc.def.jpg", MediaKind.IMAGE, Instant.parse("2027-01-02T07:30:00Z").toEpochMilli(), 1000L,
    )

    @Test
    fun titleTellsWhenTheStatusIsFrom() {
        assertEquals("Status foto · 2 Jan 14.30", DownloadSpecs.statusTitle(photo, jakarta))
        assertEquals("Status video · 2 Jan 14.30", DownloadSpecs.statusTitle(photo.copy(kind = MediaKind.VIDEO), jakarta))
        assertEquals("Status foto", DownloadSpecs.statusTitle(photo.copy(modifiedAt = 0L), jakarta))
    }

    @Test
    fun fileNameAndAddressDoNotFollowTheTitle() {
        val spec = DownloadSpecs.status(photo, toGallery = true)

        assertEquals("abc.def", spec.fileName)
        assertEquals("abc.def.jpg", spec.selector)
        assertEquals(photo.uri, spec.sourceUrl)
    }

    @Test
    fun tileLabelHasPositionTimeAndSavedMark() {
        assertEquals("Status foto 3, 14.30", statusLabel(photo, 3, SaveState.NONE, jakarta))
        assertEquals("Status foto 3, 14.30, tersimpan", statusLabel(photo, 3, SaveState.SAVED, jakarta))
        assertEquals("Status foto 3, 14.30, sedang disimpan", statusLabel(photo, 3, SaveState.SAVING, jakarta))
        assertEquals("Status video 1", statusLabel(photo.copy(kind = MediaKind.VIDEO, modifiedAt = 0L), 1, SaveState.NONE, jakarta))
    }
}
