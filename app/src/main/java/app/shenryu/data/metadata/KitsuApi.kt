package app.shenryu.data.metadata

import app.shenryu.core.model.Episode
import app.shenryu.core.model.FileUrl
import app.shenryu.core.network.HttpClient
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class KitsuApi(private val httpClient: HttpClient) {

    suspend fun getEpisodesDetails(anilistId: Int): Pair<String?, Map<String, Episode>>? {
        val query = """
            query {
              lookupMapping(externalId: $anilistId, externalSite: ANILIST_ANIME) {
                ... on Anime {
                  id
                  episodes(first: 2000) {
                    nodes {
                      number
                      titles { canonical }
                      description
                      thumbnail { original { url } }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val body = httpClient.json.encodeToString(buildJsonObject { put("query", query) })
        val res = runCatching {
            httpClient.postJson(
                url = "https://kitsu.io/api/graphql",
                jsonBody = body,
                headers = mapOf("Origin" to "https://kitsu.io", "DNT" to "1"),
            ).parsed<KitsuResponse>(httpClient.json)
        }.getOrNull() ?: return null

        val mapping = res.data?.lookupMapping ?: return null
        val map = mapping.episodes?.nodes.orEmpty().mapNotNull { node ->
            val num = node?.number?.toString() ?: return@mapNotNull null
            num to Episode(
                number = num,
                title = node.titles?.canonical,
                description = node.description?.en,
                thumbnail = FileUrl.orNull(node.thumbnail?.original?.url),
            )
        }.toMap()
        return mapping.id to map
    }

    @Serializable
    data class KitsuResponse(val data: Data? = null) {
        @Serializable
        data class Data(val lookupMapping: LookupMapping? = null)

        @Serializable
        data class LookupMapping(
            val id: String? = null,
            val episodes: Episodes? = null,
        )

        @Serializable
        data class Episodes(val nodes: List<Node?>? = null)

        @Serializable
        data class Node(
            val number: Long? = null,
            val titles: Titles? = null,
            val description: Description? = null,
            val thumbnail: Thumbnail? = null,
        )

        @Serializable
        data class Titles(val canonical: String? = null)

        @Serializable
        data class Description(val en: String? = null)

        @Serializable
        data class Thumbnail(val original: Original? = null)

        @Serializable
        data class Original(val url: String? = null)
    }
}
