package app.shenryu.parsers.novel

import app.shenryu.core.model.Book
import app.shenryu.core.model.Media
import app.shenryu.core.model.ShowResponse
import app.shenryu.core.network.HttpClient
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.parsers.base.BaseParser

abstract class NovelParser(
    httpClient: HttpClient,
    cacheStore: ShowCacheStore,
) : BaseParser(httpClient, cacheStore) {

    abstract val volumeRegex: Regex

    abstract suspend fun loadBook(link: String, extra: Map<String, String>?): Book

    fun List<ShowResponse>.sortByVolume(query: String): List<ShowResponse> {
        val sorted = groupBy { res ->
            volumeRegex.find(res.name)?.groupValues
                ?.firstOrNull { it.isNotEmpty() }
                ?.substringAfter(" ")
                ?.toDoubleOrNull() ?: Double.MAX_VALUE
        }.toSortedMap().values

        val volumes = sorted.map { showList ->
            val nonDefault = showList.filter { it.coverUrl.url != defaultImage }
            nonDefault.firstOrNull { it.name.contains(query, ignoreCase = true) }
                ?: nonDefault.firstOrNull()
                ?: showList.first()
        }
        val remaining = sorted.flatten() - volumes.toSet()
        return volumes + remaining
    }

    suspend fun sortedSearch(mediaObj: Media): List<ShowResponse> {
        val query = mediaObj.name ?: mediaObj.nameRomaji
        return search(query).sortByVolume(query)
    }
}
