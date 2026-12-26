package com.downloader.app.ui.episodes

import com.downloader.app.core.Episode
import com.downloader.app.core.EpisodeAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun toggleAllSelectsAllDownloadableThenClears() {
        val expected = setOf("v1", "v2", "v4", "v6")
        val selected = EpisodeSelection.toggleAll(sampleEpisodes, setOf("v1"))
        assertEquals(expected, selected)
        assertTrue(EpisodeSelection.allDownloadableSelected(expected, selected))

        val cleared = EpisodeSelection.toggleAll(sampleEpisodes, selected)
        assertEquals(emptySet<String>(), cleared)
        assertFalse(EpisodeSelection.allDownloadableSelected(expected, cleared))
    }

    @Test
    fun allDownloadableSelectedIsFalseWhenAllLocked() {
        val lockedOnly = listOf(Episode("v1", 1, EpisodeAccess.LOCKED))
        val downloadable = EpisodeSelection.downloadableIds(lockedOnly)
        assertFalse(EpisodeSelection.allDownloadableSelected(downloadable, emptySet()))
        assertEquals(emptySet<String>(), EpisodeSelection.toggleAll(lockedOnly, emptySet()))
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
    fun selectRangeAllowsOnlyLockedRangeToResultInEmptySelection() {
        val result = EpisodeSelection.selectRange(sampleEpisodes, fromNumber = 3, toNumber = 3)
        assertEquals(RangeSelectionResult.Selected(emptySet()), result)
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
