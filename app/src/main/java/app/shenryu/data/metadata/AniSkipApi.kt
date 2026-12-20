package app.shenryu.data.metadata

import app.shenryu.core.network.HttpClient
import kotlinx.serialization.Serializable
import java.net.URLEncoder

class AniSkipApi(private val httpClient: HttpClient) {

    suspend fun getSkipTimes(
        malId: Int,
        episodeNumber: Int,
        episodeLengthSeconds: Long,
        useProxy: Boolean,
    ): List<Stamp> {
        val rawUrl =
            "https://api.aniskip.com/v2/skip-times/$malId/$episodeNumber?types[]=ed&types[]=mixed-ed&types[]=mixed-op&types[]=op&types[]=recap&episodeLength=$episodeLengthSeconds"
        val targetUrl = if (useProxy) {
            "https://corsproxy.io/?${URLEncoder.encode(rawUrl, "utf-8").replace("+", "%20")}"
        } else {
            rawUrl
        }
        val res = runCatching {
            httpClient.get(targetUrl).parsed<AniSkipResponse>(httpClient.json)
        }.getOrNull() ?: return emptyList()

        return if (res.found) res.results.orEmpty() else emptyList()
    }

    @Serializable
    data class AniSkipResponse(
        val found: Boolean = false,
        val results: List<Stamp>? = null,
        val message: String? = null,
        val statusCode: Int = 0,
    )

    @Serializable
    data class Stamp(
        val interval: AniSkipInterval,
        val skipType: String,
        val skipId: String,
        val episodeLength: Double = 0.0,
    ) {
        fun displayType(): String = when (skipType) {
            "op" -> "Opening"
            "ed" -> "Ending"
            "recap" -> "Recap"
            "mixed-ed" -> "Mixed Ending"
            "mixed-op" -> "Mixed Opening"
            else -> skipType
        }
    }

    @Serializable
    data class AniSkipInterval(
        val startTime: Double,
        val endTime: Double,
    )
}
