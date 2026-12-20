package app.shenryu.parsers.base

import app.shenryu.core.model.Book
import app.shenryu.core.model.Episode
import app.shenryu.core.model.FileUrl
import app.shenryu.core.model.MangaChapter
import app.shenryu.core.model.MangaImage
import app.shenryu.core.model.ShowResponse
import app.shenryu.core.model.VideoServer
import app.shenryu.core.network.HttpClient
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.data.metadata.MalSyncBackupApi
import app.shenryu.parsers.anime.AnimeParser
import app.shenryu.parsers.manga.MangaParser
import app.shenryu.parsers.novel.NovelParser

class AnimeDummy(
    httpClient: HttpClient,
    cacheStore: ShowCacheStore,
    malSyncBackupApi: MalSyncBackupApi,
) : AnimeParser(httpClient, cacheStore, malSyncBackupApi) {
    override val name: String = "Dummy (Install Extensions)"
    override val saveName: String = "anime_dummy"
    override val hostUrl: String = "https://example.com"
    override val isDubAvailableSeparately: Boolean = false

    override suspend fun search(query: String): List<ShowResponse> = emptyList()
    override suspend fun loadEpisodes(animeLink: String, extra: Map<String, String>?): List<Episode> = emptyList()
    override suspend fun loadVideoServers(episodeLink: String, extra: Map<String, String>?): List<VideoServer> = emptyList()
}

class MangaDummy(
    httpClient: HttpClient,
    cacheStore: ShowCacheStore,
) : MangaParser(httpClient, cacheStore) {
    override val name: String = "Dummy (Install Extensions)"
    override val saveName: String = "manga_dummy"
    override val hostUrl: String = "https://example.com"

    override suspend fun search(query: String): List<ShowResponse> = emptyList()
    override suspend fun loadChapters(mangaLink: String, extra: Map<String, String>?): List<MangaChapter> = emptyList()
    override suspend fun loadImages(chapterLink: String): List<MangaImage> = emptyList()
}

class NovelDummy(
    httpClient: HttpClient,
    cacheStore: ShowCacheStore,
) : NovelParser(httpClient, cacheStore) {
    override val name: String = "Dummy (No Novel Source)"
    override val saveName: String = "novel_dummy"
    override val hostUrl: String = "https://example.com"
    override val volumeRegex: Regex = Regex("""(Volume|Vol\.?)\s*(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    override suspend fun search(query: String): List<ShowResponse> = emptyList()
    override suspend fun loadBook(link: String, extra: Map<String, String>?): Book =
        Book(name = "No Novel Source", img = FileUrl(defaultImage), links = emptyList())
}
