package com.downloader.app.ui.episodes

import com.downloader.app.core.Episode
import com.downloader.app.core.ResolvedMedia

/** What the user is asked or told about the languages of the episodes they picked. */
sealed interface LanguageQuestion {
    data object SubtitlesWithDub : LanguageQuestion
    data object DubOnly : LanguageQuestion
    data object SubtitlesOnly : LanguageQuestion

    /** [count] of [total] picked episodes have neither a dub nor subtitles. */
    data class NothingIndonesian(val count: Int, val total: Int) : LanguageQuestion
}

/** Null when there is nothing to ask. [remembered] only answers [LanguageQuestion.SubtitlesWithDub]. */
fun languageQuestion(series: ResolvedMedia.Series, episodes: List<Episode>, remembered: Boolean?): LanguageQuestion? {
    val withoutSubtitles = episodes.count { !it.hasSubtitle }
    return when (series.hasDub) {
        null -> null
        true -> when {
            withoutSubtitles == episodes.size -> LanguageQuestion.DubOnly
            remembered == null -> LanguageQuestion.SubtitlesWithDub
            else -> null
        }
        false -> if (withoutSubtitles == 0) {
            LanguageQuestion.SubtitlesOnly
        } else {
            LanguageQuestion.NothingIndonesian(withoutSubtitles, episodes.size)
        }
    }
}

/** Whether to download subtitles when nobody is asked. Without a dub they are always worth having. */
fun wantsSubtitles(series: ResolvedMedia.Series, remembered: Boolean?): Boolean =
    series.hasDub != true || remembered != false
