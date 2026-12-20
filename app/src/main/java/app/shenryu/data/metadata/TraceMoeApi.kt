package app.shenryu.data.metadata

import app.shenryu.core.network.HttpClient
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

class TraceMoeApi(private val httpClient: HttpClient) {

    suspend fun searchImage(imageBytes: ByteArray): SearchResult? {
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "image",
                "image.jpg",
                imageBytes.toRequestBody("image/jpeg".toMediaType()),
            )
            .build()

        return runCatching {
            httpClient.post(
                url = "https://api.trace.moe/search?cutBorders&anilistInfo",
                requestBody = requestBody,
            ).parsed<SearchResult>(httpClient.json)
        }.getOrNull()
    }

    @Serializable
    data class SearchResult(
        val frameCount: Long? = null,
        val error: String? = null,
        val result: List<ImageResult>? = null,
    )

    @Serializable
    data class ImageResult(
        val anilist: AnilistData? = null,
        val filename: String? = null,
        @SerialName("episode") val rawEpisode: JsonElement? = null,
        val from: Double? = null,
        val to: Double? = null,
        val similarity: Double? = null,
        val video: String? = null,
        val image: String? = null,
    ) {
        val episode: String? get() = rawEpisode?.toString()
    }

    @Serializable
    data class AnilistData(
        val id: Long? = null,
        val idMal: Long? = null,
        val title: Title? = null,
        val synonyms: List<String>? = null,
        val isAdult: Boolean? = null,
    )

    @Serializable
    data class Title(
        val native: String? = null,
        val romaji: String? = null,
        val english: String? = null,
    )
}
