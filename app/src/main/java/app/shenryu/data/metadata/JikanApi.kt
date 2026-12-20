package app.shenryu.data.metadata

import app.shenryu.core.model.Episode
import app.shenryu.core.network.HttpClient
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

class JikanApi(private val httpClient: HttpClient) {

    suspend fun getEpisodes(malId: Int): Map<String, Episode> {
        val result = mutableMapOf<String, Episode>()
        var page = 1
        var hasNext: Boolean
        do {
            val res = runCatching {
                httpClient.get("https://api.jikan.moe/v4/anime/$malId/episodes?page=$page")
                    .parsed<EpisodeResponse>(httpClient.json)
            }.getOrNull() ?: break

            res.data.orEmpty().forEach { datum ->
                val epNum = datum.malId.toString()
                result[epNum] = Episode(
                    number = epNum,
                    title = datum.title,
                    isFiller = if (malId != 34566) datum.filler else true,
                )
            }
            hasNext = res.pagination?.hasNextPage == true
            page++
        } while (hasNext)
        return result
    }

    @Serializable
    data class EpisodeResponse(
        val pagination: Pagination? = null,
        val data: List<Datum>? = null,
    ) {
        @Serializable
        data class Datum(
            @SerialName("mal_id") val malId: Int,
            val title: String? = null,
            val filler: Boolean = false,
        )

        @Serializable
        data class Pagination(
            @SerialName("has_next_page") val hasNextPage: Boolean? = null,
        )
    }
}
