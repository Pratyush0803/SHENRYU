package app.shenryu.parsers.anime

import app.shenryu.core.model.Episode
import app.shenryu.core.model.Media
import app.shenryu.core.model.ShowResponse
import app.shenryu.core.model.VideoContainer
import app.shenryu.core.model.VideoServer
import app.shenryu.core.network.HttpClient
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.data.metadata.MalSyncBackupApi
import app.shenryu.parsers.base.BaseParser
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

abstract class VideoExtractor(
    protected val httpClient: HttpClient,
) {
    abstract val server: VideoServer
    var container: VideoContainer = VideoContainer(serverName = "")
        protected set

    abstract suspend fun extract(): VideoContainer

    open suspend fun load(): VideoExtractor {
        container = extract()
        return this
    }

    protected suspend fun getSizeBytes(url: String, headers: Map<String, String> = emptyMap()): Double? {
        return runCatching {
            val res = httpClient.get(url, headers = headers)
            val len = res.headers.entries.firstOrNull { it.key.equals("Content-Length", ignoreCase = true) }
                ?.value?.toDoubleOrNull() ?: return@runCatching null
            len / (1024.0 * 1024.0)
        }.getOrNull()
    }
}

abstract class AnimeParser(
    httpClient: HttpClient,
    cacheStore: ShowCacheStore,
    private val malSyncBackupApi: MalSyncBackupApi,
) : BaseParser(httpClient, cacheStore) {

    abstract val isDubAvailableSeparately: Boolean
    open var selectDub: Boolean = false
    open val malSyncBackupName: String = ""
    open val allowsPreloading: Boolean = true

    abstract suspend fun loadEpisodes(animeLink: String, extra: Map<String, String>?): List<Episode>

    open suspend fun getLatestEpisode(animeLink: String, extra: Map<String, String>?, latest: Float): Episode? {
        return loadEpisodes(animeLink, extra)
            .maxByOrNull { it.number.toFloatOrNull() ?: 0f }
            ?.takeIf { latest < (it.number.toFloatOrNull() ?: 0.001f) }
    }

    abstract suspend fun loadVideoServers(episodeLink: String, extra: Map<String, String>?): List<VideoServer>

    open suspend fun getVideoExtractor(server: VideoServer): VideoExtractor? =
        AnimeExtractors.getExtractor(httpClient, server)

    open suspend fun loadByVideoServers(
        episodeUrl: String,
        extra: Map<String, String>?,
        onExtracted: suspend (VideoContainer) -> Unit,
    ) = coroutineScope {
        val servers = runCatching { loadVideoServers(episodeUrl, extra) }.getOrDefault(emptyList())
        servers.map { srv ->
            async {
                val extractor = getVideoExtractor(srv) ?: return@async
                runCatching { extractor.load() }.onSuccess { loaded ->
                    onExtracted(loaded.container.copy(serverName = srv.name))
                }
            }
        }.awaitAll()
    }

    open suspend fun loadSingleVideoServer(
        serverName: String,
        episodeUrl: String,
        extra: Map<String, String>?,
    ): VideoContainer? {
        val srv = loadVideoServers(episodeUrl, extra).firstOrNull { it.name == serverName } ?: return null
        val extractor = getVideoExtractor(srv) ?: return null
        return runCatching { extractor.load().container.copy(serverName = srv.name) }.getOrNull()
    }

    override suspend fun loadSavedShowResponse(mediaId: Int): ShowResponse? {
        val dub = if (isDubAvailableSeparately) "_${if (selectDub) "dub" else "sub"}" else ""
        var loaded = cacheStore.load<ShowResponse>("${saveName}${dub}_$mediaId")
        if (loaded == null && malSyncBackupName.isNotEmpty()) {
            loaded = malSyncBackupApi.get(mediaId, malSyncBackupName, selectDub)
                ?.also { saveShowResponse(mediaId, it, selected = true) }
        }
        return loaded
    }

    override suspend fun saveShowResponse(mediaId: Int, response: ShowResponse?, selected: Boolean) {
        if (response != null) {
            setUserText("${if (selected) "Selected" else "Found"}: ${response.name}")
            val dub = if (isDubAvailableSeparately) "_${if (selectDub) "dub" else "sub"}" else ""
            cacheStore.save("${saveName}${dub}_$mediaId", response)
        }
    }

    override suspend fun autoSearch(mediaObj: Media): ShowResponse? = super.autoSearch(mediaObj)
}
