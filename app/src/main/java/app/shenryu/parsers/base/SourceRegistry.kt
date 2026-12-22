package app.shenryu.parsers.base

import app.shenryu.core.model.Episode
import app.shenryu.core.model.MangaChapter
import app.shenryu.core.model.Media
import app.shenryu.core.model.ShowResponse
import app.shenryu.parsers.anime.AnimeParser
import app.shenryu.parsers.extensions.ExtensionManager
import app.shenryu.parsers.manga.MangaParser
import app.shenryu.parsers.novel.NovelParser

class SourceRegistry(
    private val animeDummy: AnimeDummy,
    private val mangaDummy: MangaDummy,
    private val novelDummy: NovelDummy,
    private val extensionManager: ExtensionManager,
) {
    fun getAnimeParsers(includeAdult: Boolean): List<AnimeParser> {
        val ext = extensionManager.animeParsers.value.filter { includeAdult || !it.isNSFW }
        return if (ext.isNotEmpty()) ext + animeDummy else listOf(animeDummy)
    }

    fun getMangaParsers(includeAdult: Boolean): List<MangaParser> {
        val ext = extensionManager.mangaParsers.value.filter { includeAdult || !it.isNSFW }
        return if (ext.isNotEmpty()) ext + mangaDummy else listOf(mangaDummy)
    }

    fun getNovelParsers(): List<NovelParser> = listOf(novelDummy)

    fun resolveIndex(media: Media, selected: app.shenryu.core.model.Selected): Int {
        val parsers: List<BaseParser> = if (media.isAnime) getAnimeParsers(media.isAdult) else getMangaParsers(media.isAdult)
        val id = selected.sourceId
        if (id != null) return parsers.indexOfFirst {
            when (it) {
                is app.shenryu.parsers.extensions.DynamicAnimeExtensionAdapter -> it.sourceId == id
                is app.shenryu.parsers.extensions.DynamicMangaExtensionAdapter -> it.sourceId == id
                else -> false
            }
        }
        val name = selected.sourceName
        return if (name.isNullOrBlank()) selected.source else parsers.indexOfFirst { it.name.equals(name, true) }
    }

    fun getAnimeParser(index: Int, includeAdult: Boolean): AnimeParser {
        val list = getAnimeParsers(includeAdult)
        return list.getOrNull(index) ?: animeDummy
    }

    fun getMangaParser(index: Int, includeAdult: Boolean): MangaParser {
        val list = getMangaParsers(includeAdult)
        return list.getOrNull(index) ?: mangaDummy
    }

    fun getNovelParser(index: Int): NovelParser {
        val list = getNovelParsers()
        return list.getOrNull(index) ?: novelDummy
    }

    suspend fun loadEpisodesFromMedia(index: Int, media: Media): Map<String, Episode> {
        val parser = getAnimeParser(index, media.isAdult)
        val show = parser.autoSearch(media) ?: return emptyMap()
        return loadEpisodes(parser, show.link, show.extra)
    }

    suspend fun loadEpisodes(parser: AnimeParser, link: String, extra: Map<String, String>?): Map<String, Episode> =
        runCatching {
            parser.loadEpisodes(link, extra).associateBy { it.number }
        }.getOrDefault(emptyMap())

    suspend fun loadChaptersFromMedia(index: Int, media: Media): Map<String, MangaChapter> {
        val parser = getMangaParser(index, media.isAdult)
        val show = parser.autoSearch(media) ?: return emptyMap()
        return loadChapters(parser, show)
    }

    suspend fun loadChapters(parser: MangaParser, show: ShowResponse): Map<String, MangaChapter> =
        runCatching {
            parser.loadChapters(show.link, show.extra).associateBy { it.number }
        }.getOrDefault(emptyMap())
}
