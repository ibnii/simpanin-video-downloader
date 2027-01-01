package com.downloader.app.ui.episodes

import com.downloader.app.core.Episode
import com.downloader.app.core.EpisodeAccess
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.DownloadSpec
import com.downloader.app.core.DownloadStatus
import com.downloader.app.core.MediaKind
import com.downloader.app.core.Platform
import org.junit.Assert.assertEquals
import org.junit.Test

class EpisodeSelectionTest {
    private val sampleEpisodes = listOf(
        Episode("v1", 1, EpisodeAccess.FREE),
        Episode("v2", 2, EpisodeAccess.LIMITED_FREE),
        Episode("v3", 3, EpisodeAccess.LOCKED),
        Episode("v4", 4, EpisodeAccess.PURCHASED),
        Episode("v5", 5, EpisodeAccess.LOCKED),
        Episode("v6", 6, EpisodeAccess.FREE),
    )

    @Test
    fun toggleAddsAndRemovesDownloadableEpisode() {
        val added = EpisodeSelection.toggle(sampleEpisodes, emptySet(), "v1")
        assertEquals(setOf("v1"), added)

        val removed = EpisodeSelection.toggle(sampleEpisodes, added, "v1")
        assertEquals(emptySet<String>(), removed)
    }

    @Test
    fun toggleIgnoresLockedAndUnknownEpisodes() {
        val initial = setOf("v1")
        assertEquals(initial, EpisodeSelection.toggle(sampleEpisodes, initial, "v3"))
        assertEquals(initial, EpisodeSelection.toggle(sampleEpisodes, initial, "missing"))
    }

    @Test
    fun nextContinuesAfterTheLastTakenEpisodeAndSkipsLockedOnes() {
        val episodes = (1..10).map {
            Episode("v$it", it, if (it == 5) EpisodeAccess.LOCKED else EpisodeAccess.FREE)
        }

        assertEquals(setOf("v4", "v6", "v7"), EpisodeSelection.next(episodes, setOf("v1", "v3"), 3))
        assertEquals(setOf("v1", "v2"), EpisodeSelection.next(episodes, emptySet(), 2))
        assertEquals(emptySet<String>(), EpisodeSelection.next(episodes, setOf("v10"), 6))
        assertEquals(setOf("v2", "v10"), EpisodeSelection.missing(episodes, setOf("v1", "v3", "v4", "v6", "v7", "v8", "v9")))
    }

    @Test
    fun addNextKeepsTheSelectionAndGoesOnAfterIt() {
        val episodes = (1..10).map {
            Episode("v$it", it, if (it == 5) EpisodeAccess.LOCKED else EpisodeAccess.FREE)
        }
        val taken = setOf("v1", "v3")

        val first = EpisodeSelection.addNext(episodes, emptySet(), taken, 3)
        assertEquals(setOf("v4", "v6", "v7"), first)
        val second = EpisodeSelection.addNext(episodes, first, taken, 3)
        assertEquals(first + setOf("v8", "v9", "v10"), second)
        assertEquals("gaps come last", second + "v2", EpisodeSelection.addNext(episodes, second, taken, 3))
        assertEquals("nothing left", second + "v2", EpisodeSelection.addNext(episodes, second + "v2", taken, 3))
    }

    @Test
    fun addNextFillsGapsAFewAtATime() {
        val episodes = (1..6).map { Episode("v$it", it, EpisodeAccess.FREE) }
        val taken = setOf("v6")

        val first = EpisodeSelection.addNext(episodes, emptySet(), taken, 2)
        assertEquals(setOf("v1", "v2"), first)
        assertEquals("after the last taken one there is nothing", setOf("v1", "v2", "v3", "v4"), EpisodeSelection.addNext(episodes, first, taken, 2))
    }

    @Test
    fun progressOnlyCountsEpisodesOfTheSameDrama() {
        fun record(id: Long, selector: String, status: DownloadStatus, platform: Platform = Platform.PINEDRAMA) = DownloadRecord(
            id = id,
            spec = DownloadSpec(platform, "u", selector, MediaKind.VIDEO, "t", "f", "n", null, true),
            status = status, progress = null, error = null, media = null, createdAt = id,
        )

        val records = listOf(
            record(1, "7:a", DownloadStatus.DONE),
            record(2, "7:b", DownloadStatus.RUNNING),
            record(3, "7:c", DownloadStatus.FAILED),
            record(4, "7:a", DownloadStatus.QUEUED),
            record(5, "77:d", DownloadStatus.DONE),
            record(6, "7:e:nosub", DownloadStatus.DONE, Platform.FREEREELS),
            record(7, "7:f", DownloadStatus.QUEUED, Platform.FREEREELS),
        )

        assertEquals(
            EpisodeProgress(saved = setOf("a"), queued = setOf("b")),
            episodeProgress(records, Platform.PINEDRAMA, collectionId = "7"),
        )
        assertEquals(
            "without subtitles it is still the same episode",
            EpisodeProgress(saved = setOf("e"), queued = setOf("f")),
            episodeProgress(records, Platform.FREEREELS, collectionId = "7"),
        )
    }

    @Test
    fun selectRangeReplacesPreviousSelectionAndSkipsLocked() {
        val result = EpisodeSelection.selectRange(sampleEpisodes, fromNumber = 2, toNumber = 5)
        assertEquals(RangeSelectionResult.Selected(setOf("v2", "v4")), result)
    }

    @Test
    fun selectRangeHandlesReversedBounds() {
        val result = EpisodeSelection.selectRange(sampleEpisodes, fromNumber = 6, toNumber = 3)
        assertEquals(RangeSelectionResult.Selected(setOf("v4", "v6")), result)
    }

    @Test
    fun selectRangeReportsWhenEverythingIsLockedOrTaken() {
        assertEquals(
            RangeSelectionResult.NothingToDownload,
            EpisodeSelection.selectRange(sampleEpisodes, fromNumber = 3, toNumber = 3),
        )
        assertEquals(
            RangeSelectionResult.NothingToDownload,
            EpisodeSelection.selectRange(sampleEpisodes, fromNumber = 1, toNumber = 3, taken = setOf("v1", "v2")),
        )
    }

    @Test
    fun selectRangeSkipsTakenEpisodes() {
        val result = EpisodeSelection.selectRange(sampleEpisodes, fromNumber = 1, toNumber = 6, taken = setOf("v1", "v4"))
        assertEquals(RangeSelectionResult.Selected(setOf("v2", "v6")), result)
    }

    @Test
    fun selectBetweenSkipsTakenEpisodesButKeepsTheOneThatWasPressed() {
        val result = EpisodeSelection.selectBetween(
            episodes = sampleEpisodes,
            selectedIds = setOf("v1"),
            anchorVideoId = "v1",
            targetVideoId = "v6",
            taken = setOf("v2", "v4", "v6"),
        )
        assertEquals(setOf("v1", "v6"), result)
    }

    @Test
    fun selectRangeRejectsOutOfBoundsNumbers() {
        assertEquals(
            RangeSelectionResult.OutOfBounds(minNumber = 1, maxNumber = 6),
            EpisodeSelection.selectRange(sampleEpisodes, fromNumber = 0, toNumber = 3),
        )
        assertEquals(
            RangeSelectionResult.OutOfBounds(minNumber = 1, maxNumber = 6),
            EpisodeSelection.selectRange(sampleEpisodes, fromNumber = 2, toNumber = 7),
        )
    }

    @Test
    fun selectRangeHandlesEmptyListAndSparseGaps() {
        assertEquals(
            RangeSelectionResult.EmptyList,
            EpisodeSelection.selectRange(emptyList(), fromNumber = 1, toNumber = 2),
        )

        val sparse = listOf(
            Episode("v1", 1, EpisodeAccess.FREE),
            Episode("v4", 4, EpisodeAccess.FREE),
        )
        assertEquals(
            RangeSelectionResult.NoMatchingEpisodes,
            EpisodeSelection.selectRange(sparse, fromNumber = 2, toNumber = 3),
        )
    }

    @Test
    fun selectBetweenAddsRangeForwardAndBackwardAndSkipsLocked() {
        val forward = EpisodeSelection.selectBetween(
            episodes = sampleEpisodes,
            selectedIds = setOf("v1"),
            anchorVideoId = "v2",
            targetVideoId = "v6",
        )
        assertEquals(setOf("v1", "v2", "v4", "v6"), forward)

        val backward = EpisodeSelection.selectBetween(
            episodes = sampleEpisodes,
            selectedIds = emptySet(),
            anchorVideoId = "v4",
            targetVideoId = "v1",
        )
        assertEquals(setOf("v1", "v2", "v4"), backward)
    }

    @Test
    fun selectBetweenWithoutAnchorSelectsOnlyTargetAndIgnoresLockedTarget() {
        val single = EpisodeSelection.selectBetween(
            episodes = sampleEpisodes,
            selectedIds = setOf("v1"),
            anchorVideoId = null,
            targetVideoId = "v4",
        )
        assertEquals(setOf("v1", "v4"), single)

        assertEquals(
            setOf("v1"),
            EpisodeSelection.selectBetween(
                episodes = sampleEpisodes,
                selectedIds = setOf("v1"),
                anchorVideoId = "v1",
                targetVideoId = "v3",
            ),
        )
    }

    @Test
    fun selectDraggedCoversBothDirectionsAndSkipsLockedAndTaken() {
        fun drag(from: String, to: String, before: Set<String> = emptySet(), taken: Set<String> = emptySet()) =
            EpisodeSelection.selectDragged(sampleEpisodes, before, from, to, taken)

        assertEquals(setOf("v2", "v4", "v6"), drag("v2", "v6"))
        assertEquals("backwards", setOf("v1", "v2", "v4"), drag("v4", "v1"))
        assertEquals("back at the start", setOf("v2"), drag("v2", "v2"))
        assertEquals("ends on a locked one", setOf("v2", "v4"), drag("v2", "v5"))
        assertEquals("earlier choices stay", setOf("v1", "v4", "v6"), drag("v4", "v6", before = setOf("v1")))
        assertEquals("only the held one may be taken", setOf("v1", "v2"), drag("v1", "v6", taken = setOf("v1", "v4", "v6")))
        assertEquals("gone", setOf("v1"), drag("missing", "v6", before = setOf("v1")))
    }

    @Test
    fun selectedEpisodesPreservesOrderAndExcludesLockedIds() {
        val result = EpisodeSelection.selectedEpisodes(sampleEpisodes, setOf("v6", "v3", "v1"))
        assertEquals(listOf("v1", "v6"), result.map(Episode::videoId))
    }

    @Test
    fun countSelectedIgnoresStaleOrLockedIds() {
        val downloadable = EpisodeSelection.downloadableIds(sampleEpisodes)
        assertEquals(2, EpisodeSelection.countSelected(downloadable, setOf("v1", "v3", "v6", "stale")))
    }
}
