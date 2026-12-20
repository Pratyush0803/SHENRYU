package app.shenryu.feature.player

import app.shenryu.core.model.Episode
import app.shenryu.core.model.MangaChapter
import app.shenryu.core.model.Media
import app.shenryu.core.model.Video
import app.shenryu.core.model.VideoContainer

/**
 * In-memory handoff for large media/episode/chapter collections passed to
 * fullscreen player & reader activities.
 */
object MediaSessionHandoff {
    var activeAnimeMedia: Media? = null
    var activeEpisodes: List<Episode> = emptyList()
    var activeEpisodeIndex: Int = 0
    var activeContainers: List<VideoContainer> = emptyList()
    var activeContainerIndex: Int = 0
    var activeVideoIndex: Int = 0

    var activeMangaMedia: Media? = null
    var activeChapters: List<MangaChapter> = emptyList()
    var activeChapterIndex: Int = 0
}
