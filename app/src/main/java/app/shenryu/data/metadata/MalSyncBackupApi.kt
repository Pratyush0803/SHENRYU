package app.shenryu.data.metadata

import app.shenryu.core.model.ShowResponse
import app.shenryu.core.network.HttpClient
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

class MalSyncBackupApi(private val httpClient: HttpClient) {

    @Serializable
    data class MalBackUpSync(
        @SerialName("Pages") val pages: Map<String, Map<String, Page>>? = null,
    )

    @Serializable
    data class Page(
        val identifier: String,
        val title: String,
        val url: String? = null,
        val image: String? = null,
        val active: Boolean? = null,
    )

    suspend fun get(anilistId: Int, providerName: String, dub: Boolean = false): ShowResponse? {
        return runCatching {
            val res = httpClient.get(
                "https://raw.githubusercontent.com/MALSync/MAL-Sync-Backup/master/data/anilist/anime/$anilistId.json"
            )
            if (!res.isSuccessful || res.text == "404: Not Found") return@runCatching null
            val parsed = res.parsed<MalBackUpSync>(httpClient.json)
            parsed.pages?.get(providerName)?.values?.forEach { page ->
                val isDub = page.title.lowercase().replace(" ", "").endsWith("(dub)")
                if (dub == isDub && page.active == true && page.url != null) {
                    val url = when (providerName) {
                        "Gogoanime", "Tenshi" -> page.identifier
                        else -> page.url
                    }
                    return@runCatching ShowResponse(page.title, url, page.image.orEmpty())
                }
            }
            null
        }.getOrNull()
    }
}
