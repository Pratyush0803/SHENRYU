package app.shenryu.parsers.extensions

import android.graphics.drawable.Drawable
import android.util.Log
import app.shenryu.core.model.Episode
import app.shenryu.core.model.FileUrl
import app.shenryu.core.model.MangaChapter
import app.shenryu.core.model.MangaImage
import app.shenryu.core.model.ShowResponse
import app.shenryu.core.model.Subtitle
import app.shenryu.core.model.SubtitleType
import app.shenryu.core.model.Video
import app.shenryu.core.model.VideoContainer
import app.shenryu.core.model.VideoServer
import app.shenryu.core.model.VideoType
import app.shenryu.core.network.HttpClient
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.data.metadata.MalSyncBackupApi
import app.shenryu.parsers.anime.AnimeParser
import app.shenryu.parsers.anime.VideoExtractor
import app.shenryu.parsers.base.SourceFilterItem
import app.shenryu.parsers.base.SourcePageResult
import app.shenryu.parsers.base.SourceShowDetails
import app.shenryu.parsers.manga.MangaParser
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.Headers
import java.util.concurrent.ConcurrentHashMap
import eu.kanade.tachiyomi.animesource.model.Video as ExtVideo

/**
 * Bridges a loaded Mihon/Tachiyomi [MangaSource] / [CatalogueSource] into SHENRYU's [MangaParser].
 */
class DynamicMangaExtensionAdapter(
    private val sourceObj: Any,
    override val name: String,
    override val saveName: String,
    override val hostUrl: String,
    override val language: String,
    override val isNSFW: Boolean,
    httpClient: HttpClient,
    cacheStore: ShowCacheStore,
    override val iconDrawable: Drawable? = null,
) : MangaParser(httpClient, cacheStore) {

    private val mangaSource: MangaSource? = sourceObj as? MangaSource
    private val catalogueSource: CatalogueSource? = sourceObj as? CatalogueSource
    private val httpSource: HttpSource? = sourceObj as? HttpSource
    val sourceId: Long = mangaSource?.id ?: 0L

    private var activeFilters: FilterList? = null
    private val cachedChapters = ConcurrentHashMap<String, SChapter>()

    override val supportsLatest: Boolean
        get() = catalogueSource?.supportsLatest ?: false

    override fun getFilterItems(): List<SourceFilterItem> {
        val list = activeFilters ?: runCatching { catalogueSource?.getFilterList() }.getOrNull().also {
            activeFilters = it
        } ?: return emptyList()
        return list.map { mapMangaFilter(it) }
    }

    override fun resetFilters() {
        activeFilters = runCatching { catalogueSource?.getFilterList() }.getOrNull()
    }

    override suspend fun search(query: String): List<ShowResponse> =
        searchPage(page = 1, query = query, useFilters = false).items

    override suspend fun loadPopular(page: Int): SourcePageResult = withContext(Dispatchers.IO) {
        val src = catalogueSource ?: return@withContext SourcePageResult(emptyList(), false)
        clearStatus()
        runCatching {
            val result = src.getPopularManga(page)
            SourcePageResult(
                items = result.mangas.map { m ->
                    ShowResponse(
                        name = m.title,
                        link = m.url,
                        coverUrl = m.thumbnail_url ?: defaultImage,
                        extra = mapOf("title" to m.title),
                    )
                },
                hasNextPage = result.hasNextPage,
            )
        }.onFailure { err ->
            Log.e(TAG, "Popular manga failed in $name", err)
            setUserText(err.message ?: "Failed loading popular (${err.javaClass.simpleName})")
        }.getOrDefault(SourcePageResult(emptyList(), false))
    }

    override suspend fun loadLatest(page: Int): SourcePageResult = withContext(Dispatchers.IO) {
        val src = catalogueSource ?: return@withContext SourcePageResult(emptyList(), false)
        clearStatus()
        runCatching {
            val result = src.getLatestUpdates(page)
            SourcePageResult(
                items = result.mangas.map { m ->
                    ShowResponse(
                        name = m.title,
                        link = m.url,
                        coverUrl = m.thumbnail_url ?: defaultImage,
                        extra = mapOf("title" to m.title),
                    )
                },
                hasNextPage = result.hasNextPage,
            )
        }.onFailure { err ->
            Log.e(TAG, "Latest manga failed in $name", err)
            setUserText(err.message ?: "Failed loading latest (${err.javaClass.simpleName})")
        }.getOrDefault(SourcePageResult(emptyList(), false))
    }

    override suspend fun searchPage(page: Int, query: String, useFilters: Boolean): SourcePageResult =
        withContext(Dispatchers.IO) {
            val src = catalogueSource ?: return@withContext SourcePageResult(emptyList(), false)
            clearStatus()
            runCatching {
                val filters = if (useFilters) {
                    activeFilters ?: runCatching { src.getFilterList() }.getOrDefault(FilterList())
                } else {
                    runCatching { src.getFilterList() }.getOrDefault(FilterList())
                }
                val result = if (query.isBlank() && !useFilters) {
                    src.getPopularManga(page)
                } else {
                    src.getSearchManga(page, query, filters)
                }
                SourcePageResult(
                    items = result.mangas.map { m ->
                        ShowResponse(
                            name = m.title,
                            link = m.url,
                            coverUrl = m.thumbnail_url ?: defaultImage,
                            extra = mapOf("title" to m.title),
                        )
                    },
                    hasNextPage = result.hasNextPage,
                )
            }.onFailure { err ->
                Log.e(TAG, "Manga search failed in $name", err)
                setUserText(err.message ?: "Search failed (${err.javaClass.simpleName})")
            }.getOrDefault(SourcePageResult(emptyList(), false))
        }

    override suspend fun loadShowDetails(show: ShowResponse): SourceShowDetails? = withContext(Dispatchers.IO) {
        val src = mangaSource ?: return@withContext null
        runCatching {
            val req = SManga.create().apply {
                url = show.link
                title = show.name
                thumbnail_url = show.coverUrl.url
            }
            val details = runCatching {
                src.getMangaDetails(req)
            }.recoverCatching { err ->
                (src as? Source)?.getMangaUpdate(
                    manga = req,
                    chapters = emptyList(),
                    fetchDetails = true,
                    fetchChapters = false,
                )?.manga?.invoke() ?: throw err
            }.getOrThrow()
            SourceShowDetails(
                title = details.title.ifBlank { show.name },
                coverUrl = details.thumbnail_url ?: show.coverUrl.url,
                description = details.description,
                genres = details.genres.ifEmpty {
                    @Suppress("DEPRECATION")
                    details.genre?.split(", ")?.map { it.trim() }?.filterNot { it.isBlank() }?.distinct().orEmpty()
                },
                author = listOfNotNull(details.author, details.artist).distinct().joinToString(" • ").ifBlank { null },
                status = when (details.status) {
                    SManga.ONGOING -> "RELEASING"
                    SManga.COMPLETED -> "FINISHED"
                    SManga.CANCELLED -> "CANCELLED"
                    SManga.ON_HIATUS -> "HIATUS"
                    else -> null
                },
            )
        }.getOrNull()
    }

    override suspend fun loadChapters(mangaLink: String, extra: Map<String, String>?): List<MangaChapter> =
        withContext(Dispatchers.IO) {
            val src = mangaSource ?: return@withContext emptyList()
            runCatching {
                val sManga = SManga.create().apply {
                    url = mangaLink
                    title = extra?.get("title").orEmpty()
                }
                val chapters = runCatching {
                    src.getChapterList(sManga)
                }.recoverCatching { err ->
                    (src as? Source)?.getMangaUpdate(
                        manga = sManga,
                        chapters = emptyList(),
                        fetchDetails = false,
                        fetchChapters = true,
                    )?.chapters?.invoke() ?: throw err
                }.getOrThrow()
                chapters.reversed().mapIndexed { idx, ch ->
                    cachedChapters[ch.url] = ch
                    val num = ch.number?.takeIf { it.isNotBlank() && !it.equals("nan", ignoreCase = true) }
                        ?: ch.chapter_number.takeIf { it >= 0f }
                            ?.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }
                        ?: (idx + 1).toString()
                    MangaChapter(
                        number = num,
                        link = ch.url,
                        title = ch.name,
                        scanlator = ch.scanlator,
                        dateUpload = ch.date_upload,
                        memoJson = ch.memo.takeIf { it.isNotEmpty() }?.toString(),
                    )
                }
            }.onFailure { err ->
                Log.e(TAG, "loadChapters failed in $name", err)
                setUserText(err.message ?: "Failed loading chapters")
            }.getOrDefault(emptyList())
        }

    override suspend fun loadImages(chapterLink: String): List<MangaImage> =
        loadImages(MangaChapter(number = "", link = chapterLink))

    override suspend fun loadImages(chapter: MangaChapter): List<MangaImage> = withContext(Dispatchers.IO) {
        val src = mangaSource ?: return@withContext emptyList()
        val extraHeaders = httpSource?.headers?.toHeaderMap().orEmpty()
        runCatching {
            val sChapter = cachedChapters[chapter.link] ?: SChapter.create().apply {
                url = chapter.link
                name = chapter.title?.takeIf { it.isNotBlank() } ?: chapter.link
                scanlator = chapter.scanlator
                date_upload = chapter.dateUpload
                chapter.number.toFloatOrNull()?.let { chapter_number = it }
                if (!chapter.memoJson.isNullOrBlank()) {
                    runCatching { Json.decodeFromString<JsonObject>(chapter.memoJson) }
                        .getOrNull()?.let { memo = it }
                }
            }
            val pages = src.getPageList(sChapter)
            Log.d(TAG, "loadImages in $name: getPageList returned ${pages.size} pages")
            pages.mapIndexedNotNull { idx, page ->
                val rawKey = page.imageUrl?.takeIf { it.isNotBlank() }
                    ?: page.url.takeIf { it.isNotBlank() }
                    ?: "${chapter.link}#$idx"
                val loader: (suspend () -> Pair<ByteArray, String?>?)? = httpSource?.let { hs ->
                    {
                        withContext(Dispatchers.IO) {
                            if (page.imageUrl.isNullOrBlank() && page.url.isNotBlank()) {
                                val resolved = runCatching { hs.getImageUrl(page) }
                                    .onFailure { err ->
                                        Log.w(TAG, "getImageUrl failed in $name for ${page.url}", err)
                                    }
                                    .getOrNull()
                                if (!resolved.isNullOrBlank()) {
                                    page.imageUrl = resolved
                                } else if (page.url.startsWith("http", ignoreCase = true)) {
                                    page.imageUrl = page.url
                                }
                            }
                            hs.getImage(page).use { resp ->
                                if (!resp.isSuccessful) {
                                    error("HTTP ${resp.code} loading page ${idx + 1}")
                                }
                                val bytes = resp.body.bytes()
                                val mime = resp.body.contentType()?.let { "${it.type}/${it.subtype}" }
                                bytes to mime
                            }
                        }
                    }
                }
                if (httpSource == null && !rawKey.startsWith("http", ignoreCase = true)) {
                    null
                } else {
                    MangaImage(
                        url = FileUrl(rawKey, extraHeaders),
                        pageLoader = loader,
                    )
                }
            }
        }.onFailure { err ->
            Log.e(TAG, "loadImages failed in $name", err)
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val TAG = "DynamicMangaAdapter"
    }
}

/**
 * Bridges an Aniyomi [AnimeSource] (both ext-lib 15 Rx and ext-lib 16/17 suspend + Hoster APIs)
 * into SHENRYU's [AnimeParser].
 */
class DynamicAnimeExtensionAdapter(
    private val sourceObj: Any,
    override val name: String,
    override val saveName: String,
    override val hostUrl: String,
    override val language: String,
    override val isNSFW: Boolean,
    httpClient: HttpClient,
    cacheStore: ShowCacheStore,
    malSyncBackupApi: MalSyncBackupApi,
    override val iconDrawable: Drawable? = null,
) : AnimeParser(httpClient, cacheStore, malSyncBackupApi) {

    private val animeSource: AnimeSource? = sourceObj as? AnimeSource
    private val catalogueSource: AnimeCatalogueSource? = sourceObj as? AnimeCatalogueSource
    private val httpSource: AnimeHttpSource? = sourceObj as? AnimeHttpSource
    val sourceId: Long = animeSource?.id ?: 0L

    private var activeFilters: AnimeFilterList? = null
    private val cachedEpisodes = ConcurrentHashMap<String, SEpisode>()

    override val isDubAvailableSeparately: Boolean = false

    override val supportsLatest: Boolean
        get() = catalogueSource?.supportsLatest ?: false

    override fun getFilterItems(): List<SourceFilterItem> {
        val list = activeFilters ?: runCatching { animeSource?.getFilterList() }.getOrNull().also {
            activeFilters = it
        } ?: return emptyList()
        return list.map { mapAnimeFilter(it) }
    }

    override fun resetFilters() {
        activeFilters = runCatching { animeSource?.getFilterList() }.getOrNull()
    }

    override suspend fun search(query: String): List<ShowResponse> =
        searchPage(page = 1, query = query, useFilters = false).items

    override suspend fun loadPopular(page: Int): SourcePageResult = withContext(Dispatchers.IO) {
        val src = animeSource ?: return@withContext SourcePageResult(emptyList(), false)
        clearStatus()
        runCatching {
            val result = src.getPopularAnime(page)
            SourcePageResult(
                items = result.animes.map { anime ->
                    ShowResponse(
                        name = anime.title,
                        link = anime.url,
                        coverUrl = anime.thumbnail_url ?: defaultImage,
                        extra = mapOf("title" to anime.title),
                    )
                },
                hasNextPage = result.hasNextPage,
            )
        }.onFailure { err ->
            Log.e(TAG, "Popular anime failed in $name", err)
            setUserText(err.message ?: "Failed loading popular (${err.javaClass.simpleName})")
        }.getOrDefault(SourcePageResult(emptyList(), false))
    }

    override suspend fun loadLatest(page: Int): SourcePageResult = withContext(Dispatchers.IO) {
        val src = animeSource ?: return@withContext SourcePageResult(emptyList(), false)
        clearStatus()
        runCatching {
            val result = src.getLatestUpdates(page)
            SourcePageResult(
                items = result.animes.map { anime ->
                    ShowResponse(
                        name = anime.title,
                        link = anime.url,
                        coverUrl = anime.thumbnail_url ?: defaultImage,
                        extra = mapOf("title" to anime.title),
                    )
                },
                hasNextPage = result.hasNextPage,
            )
        }.onFailure { err ->
            Log.e(TAG, "Latest anime failed in $name", err)
            setUserText(err.message ?: "Failed loading latest (${err.javaClass.simpleName})")
        }.getOrDefault(SourcePageResult(emptyList(), false))
    }

    override suspend fun searchPage(page: Int, query: String, useFilters: Boolean): SourcePageResult =
        withContext(Dispatchers.IO) {
            val src = animeSource ?: return@withContext SourcePageResult(emptyList(), false)
            clearStatus()
            runCatching {
                val filters = if (useFilters) {
                    activeFilters ?: runCatching { src.getFilterList() }.getOrDefault(AnimeFilterList())
                } else {
                    runCatching { src.getFilterList() }.getOrDefault(AnimeFilterList())
                }
                val result = if (query.isBlank() && !useFilters) {
                    src.getPopularAnime(page)
                } else {
                    src.getSearchAnime(page, query, filters)
                }
                SourcePageResult(
                    items = result.animes.map { anime ->
                        ShowResponse(
                            name = anime.title,
                            link = anime.url,
                            coverUrl = anime.thumbnail_url ?: defaultImage,
                            extra = mapOf("title" to anime.title),
                        )
                    },
                    hasNextPage = result.hasNextPage,
                )
            }.onFailure { err ->
                Log.e(TAG, "Anime search failed in $name", err)
                setUserText(err.message ?: "Search failed (${err.javaClass.simpleName})")
            }.getOrDefault(SourcePageResult(emptyList(), false))
        }

    override suspend fun loadShowDetails(show: ShowResponse): SourceShowDetails? = withContext(Dispatchers.IO) {
        val src = animeSource ?: return@withContext null
        runCatching {
            val req = SAnime.create().apply {
                url = show.link
                title = show.name
                thumbnail_url = show.coverUrl.url
            }
            val details = src.getAnimeDetails(req)
            SourceShowDetails(
                title = details.title.ifBlank { show.name },
                coverUrl = details.thumbnail_url ?: show.coverUrl.url,
                bannerUrl = details.background_url,
                description = details.description,
                genres = details.getGenres().orEmpty(),
                author = listOfNotNull(details.author, details.artist).distinct().joinToString(" • ").ifBlank { null },
                status = when (details.status) {
                    SAnime.ONGOING -> "RELEASING"
                    SAnime.COMPLETED -> "FINISHED"
                    SAnime.CANCELLED -> "CANCELLED"
                    SAnime.ON_HIATUS -> "HIATUS"
                    else -> null
                },
            )
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    override suspend fun loadEpisodes(animeLink: String, extra: Map<String, String>?): List<Episode> =
        withContext(Dispatchers.IO) {
            val src = animeSource ?: return@withContext emptyList()
            runCatching {
                val sAnime = SAnime.create().apply {
                    url = animeLink
                    title = extra?.get("title").orEmpty()
                }
                val episodes = runCatching {
                    src.getEpisodeList(sAnime)
                }.recoverCatching {
                    src.getAnimeEpisodeUpdate(
                        anime = sAnime,
                        episodes = emptyList(),
                        fetchDetails = false,
                        fetchEpisodes = true,
                    ).episodes
                }.getOrThrow()

                episodes.reversed().mapIndexed { idx, ep ->
                    cachedEpisodes[ep.url] = ep
                    val num = ep.episode_number.takeIf { it >= 0f }
                        ?.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }
                        ?: (idx + 1).toString()
                    val memoStr = ep.memo.takeIf { it.isNotEmpty() }?.toString()
                    Episode(
                        number = num,
                        link = ep.url,
                        title = ep.name,
                        thumbnail = ep.preview_url?.let { FileUrl(it) },
                        description = ep.summary,
                        isFiller = ep.fillermark,
                        extra = memoStr?.let { mapOf("memoJson" to it) },
                        memoJson = memoStr,
                    )
                }
            }.onFailure { err ->
                Log.e(TAG, "loadEpisodes failed in $name", err)
                setUserText(err.message ?: "Failed loading episodes")
            }.getOrDefault(emptyList())
        }

    @Suppress("DEPRECATION")
    override suspend fun loadVideoServers(episodeLink: String, extra: Map<String, String>?): List<VideoServer> =
        withContext(Dispatchers.IO) {
            val src = animeSource ?: return@withContext emptyList()
            runCatching {
                val sEpisode = cachedEpisodes[episodeLink] ?: SEpisode.create().apply {
                    url = episodeLink
                    name = extra?.get("title") ?: episodeLink
                    val rawMemo = extra?.get("memoJson")
                    if (!rawMemo.isNullOrBlank()) {
                        runCatching { Json.decodeFromString<JsonObject>(rawMemo) }
                            .getOrNull()?.let { memo = it }
                    }
                }
                val directVideos = runCatching { src.getVideoList(sEpisode) }
                    .onFailure { err -> Log.w(TAG, "getVideoList(episode) failed in $name: ${err.message}") }
                    .getOrNull()
                    .orEmpty()
                val videos: List<ExtVideo> = if (directVideos.isNotEmpty()) {
                    directVideos.map { vid ->
                        val resolved = httpSource?.let { hs ->
                            runCatching { hs.resolveVideo(vid) }.getOrNull()
                        } ?: vid
                        if (resolved.videoUrl.isBlank() || resolved.videoUrl == "null") {
                            val lazyUrl = httpSource?.let { hs ->
                                runCatching { hs.getVideoUrl(resolved) }.getOrNull()
                            }
                            if (!lazyUrl.isNullOrBlank()) resolved.copy(videoUrl = lazyUrl) else resolved
                        } else {
                            resolved
                        }
                    }
                } else {
                    val hosters = runCatching { src.getHosterList(sEpisode) }
                        .onFailure { err -> Log.w(TAG, "getHosterList failed in $name: ${err.message}") }
                        .getOrNull()
                        .orEmpty()
                    hosters.flatMap { hoster ->
                        val inline = hoster.videoList
                        val list = if (!hoster.lazy && !inline.isNullOrEmpty()) {
                            inline
                        } else {
                            runCatching { src.getVideoList(hoster) }
                                .onFailure { err -> Log.w(TAG, "getVideoList(hoster) failed in $name: ${err.message}") }
                                .getOrDefault(emptyList())
                        }
                        list.map { vid ->
                            val resolved = httpSource?.let { hs ->
                                runCatching { hs.resolveVideo(vid) }.getOrNull()
                            } ?: vid
                            val finalVid = if (resolved.videoUrl.isBlank() || resolved.videoUrl == "null") {
                                val lazyUrl = httpSource?.let { hs ->
                                    runCatching { hs.getVideoUrl(resolved) }.getOrNull()
                                }
                                if (!lazyUrl.isNullOrBlank()) resolved.copy(videoUrl = lazyUrl) else resolved
                            } else {
                                resolved
                            }
                            val titlePrefix = hoster.hosterName
                                .takeIf { it.isNotBlank() && it != "no_hoster_list" }
                                ?.let { "$it - " }
                                .orEmpty()
                            finalVid.copy(
                                videoTitle = titlePrefix + finalVid.videoTitle.ifBlank { "Stream" },
                            )
                        }
                    }
                }

                val defaultHeaders = httpSource?.headers?.toHeaderMap().orEmpty()
                videos.mapIndexedNotNull { idx, v ->
                    val rawUrl = v.videoUrl.takeIf { it.isNotBlank() && it != "null" }
                        ?: v.url.takeIf { it.isNotBlank() && it != "null" }
                        ?: return@mapIndexedNotNull null
                    val label = v.videoTitle.ifBlank { v.quality }.ifBlank { "Stream ${idx + 1}" }
                    val mergedHeaders = defaultHeaders + v.headers?.toHeaderMap().orEmpty()
                    val mappedSubs = v.subtitleTracks.mapNotNull { tr ->
                        val subUrl = tr.url.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val cleanPath = subUrl.substringBefore("?").substringBefore("#")
                        val subType = when {
                            cleanPath.endsWith(".ass", ignoreCase = true) ||
                                cleanPath.endsWith(".ssa", ignoreCase = true) ||
                                subUrl.contains(".ass", ignoreCase = true) ||
                                subUrl.contains(".ssa", ignoreCase = true) -> SubtitleType.ASS
                            cleanPath.endsWith(".srt", ignoreCase = true) ||
                                subUrl.contains(".srt", ignoreCase = true) -> SubtitleType.SRT
                            else -> SubtitleType.VTT
                        }
                        Subtitle(
                            language = tr.lang.ifBlank { "Subtitles" },
                            file = FileUrl(subUrl, mergedHeaders),
                            type = subType,
                        )
                    }
                    VideoServer(
                        name = label,
                        embed = FileUrl(rawUrl, mergedHeaders),
                        extraData = mapOf("direct" to "true"),
                        subtitles = mappedSubs,
                    )
                }
            }.onFailure { err ->
                Log.e(TAG, "loadVideoServers failed in $name", err)
            }.getOrDefault(emptyList())
        }

    override suspend fun getVideoExtractor(server: VideoServer): VideoExtractor? {
        if (server.extraData?.get("direct") == "true") {
            val url = server.embed.url
            val format = when {
                url.contains(".m3u8", ignoreCase = true) -> VideoType.M3U8
                url.contains(".mpd", ignoreCase = true) -> VideoType.DASH
                else -> VideoType.CONTAINER
            }
            val qualityNum = Regex("(\\d{3,4})p").find(server.name)?.groupValues?.get(1)?.toIntOrNull()
            return object : VideoExtractor(httpClient) {
                override val server: VideoServer = server
                override suspend fun extract(): VideoContainer = VideoContainer(
                    serverName = server.name,
                    videos = listOf(Video(quality = qualityNum, format = format, file = server.embed)),
                    subtitles = server.subtitles,
                )
            }
        }
        return super.getVideoExtractor(server)
    }

    companion object {
        private const val TAG = "DynamicAnimeAdapter"
    }
}

private fun mapMangaFilter(f: Filter<*>): SourceFilterItem = when (f) {
    is Filter.Header -> SourceFilterItem.Header(f.name)
    is Filter.Separator -> SourceFilterItem.Separator(f.name)
    is Filter.CheckBox -> SourceFilterItem.CheckBox(f.name, f.state) { f.state = it }
    is Filter.TriState -> SourceFilterItem.TriState(f.name, f.state) { f.state = it }
    is Filter.Text -> SourceFilterItem.Text(f.name, f.state) { f.state = it }
    is Filter.Select<*> -> SourceFilterItem.Select(
        name = f.name,
        values = f.values.map { it.toString() },
        state = f.state,
        onChange = { f.state = it },
    )
    is Filter.Sort -> SourceFilterItem.Sort(
        name = f.name,
        values = f.values.toList(),
        selectedIndex = f.state?.index,
        ascending = f.state?.ascending ?: false,
        onChange = { idx, asc -> f.state = Filter.Sort.Selection(idx, asc) },
    )
    is Filter.Group<*> -> SourceFilterItem.Group(
        name = f.name,
        children = f.state.mapNotNull { (it as? Filter<*>)?.let(::mapMangaFilter) },
    )
}

private fun mapAnimeFilter(f: AnimeFilter<*>): SourceFilterItem = when (f) {
    is AnimeFilter.Header -> SourceFilterItem.Header(f.name)
    is AnimeFilter.Separator -> SourceFilterItem.Separator(f.name)
    is AnimeFilter.CheckBox -> SourceFilterItem.CheckBox(f.name, f.state) { f.state = it }
    is AnimeFilter.TriState -> SourceFilterItem.TriState(f.name, f.state) { f.state = it }
    is AnimeFilter.Text -> SourceFilterItem.Text(f.name, f.state) { f.state = it }
    is AnimeFilter.Select<*> -> SourceFilterItem.Select(
        name = f.name,
        values = f.values.map { it.toString() },
        state = f.state,
        onChange = { f.state = it },
    )
    is AnimeFilter.Sort -> SourceFilterItem.Sort(
        name = f.name,
        values = f.values.toList(),
        selectedIndex = f.state?.index,
        ascending = f.state?.ascending ?: false,
        onChange = { idx, asc -> f.state = AnimeFilter.Sort.Selection(idx, asc) },
    )
    is AnimeFilter.Group<*> -> SourceFilterItem.Group(
        name = f.name,
        children = f.state.mapNotNull { (it as? AnimeFilter<*>)?.let(::mapAnimeFilter) },
    )
}

private fun Headers.toHeaderMap(): Map<String, String> {
    val map = LinkedHashMap<String, String>(size)
    for (i in 0 until size) {
        map[name(i)] = value(i)
    }
    return map
}
