package app.shenryu.data.anilist

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import app.shenryu.BuildConfig
import app.shenryu.core.network.HttpClient
import app.shenryu.core.storage.TokenStore
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Calendar

object AnilistConstants {
    const val GRAPHQL_URL = "https://graphql.anilist.co/"

    val sortBy = listOf(
        "SCORE_DESC",
        "POPULARITY_DESC",
        "TRENDING_DESC",
        "TITLE_ENGLISH",
        "TITLE_ENGLISH_DESC",
        "SCORE",
    )

    val seasons = listOf("WINTER", "SPRING", "SUMMER", "FALL")
    val animeFormats = listOf("TV", "TV SHORT", "MOVIE", "SPECIAL", "OVA", "ONA", "MUSIC")
    val mangaFormats = listOf("MANGA", "NOVEL", "ONE SHOT")
    val authorRoles = listOf("Original Creator", "Story & Art", "Story")

    fun currentSeasons(): List<Pair<String, Int>> {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val seasonIndex = when (cal.get(Calendar.MONTH)) {
            0, 1, 2 -> 0
            3, 4, 5 -> 1
            6, 7, 8 -> 2
            else -> 3
        }
        fun offset(delta: Int): Pair<String, Int> {
            var s = seasonIndex + delta
            var y = year
            if (s > 3) {
                s = 0; y++
            } else if (s < 0) {
                s = 3; y--
            }
            return seasons[s] to y
        }
        return listOf(offset(-1), offset(0), offset(1))
    }
}

class AnilistClient(
    @PublishedApi internal val httpClient: HttpClient,
    private val tokenStore: TokenStore,
) {
    fun launchOAuth(context: Context) {
        val authUrl = "https://anilist.co/api/v2/oauth/authorize?client_id=${BuildConfig.ANILIST_CLIENT_ID}&response_type=token"
        val uri = Uri.parse(authUrl)
        try {
            CustomTabsIntent.Builder().build().launchUrl(context, uri)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    suspend fun handleOAuthRedirect(uri: Uri): Boolean {
        val fragment = uri.fragment ?: return false
        val token = Regex("access_token=([^&]+)").find(fragment)?.groupValues?.getOrNull(1)
            ?: return false
        tokenStore.saveAnilistToken(token)
        return true
    }

    suspend inline fun <reified T> executeQuery(
        query: String,
        variables: JsonObject? = null,
        force: Boolean = false,
        useToken: Boolean = true,
    ): T? {
        val token = getTokenOrNull()
        if (token == null && !force) return null

        val headers = buildMap {
            put("Content-Type", "application/json")
            put("Accept", "application/json")
            if (token != null && useToken) {
                put("Authorization", "Bearer $token")
            }
        }
        val payload = buildJsonObject {
            put("query", query)
            if (variables != null) {
                put("variables", variables)
            }
        }
        val body = getJson().encodeToString(payload)
        val res = runCatching {
            httpClient.postJson(AnilistConstants.GRAPHQL_URL, body, headers)
        }.getOrNull() ?: return null

        if (!res.text.trimStart().startsWith("{")) return null
        return runCatching { res.parsed<T>(getJson()) }.getOrNull()
    }

    @PublishedApi
    internal suspend fun getTokenOrNull(): String? = tokenStore.getAnilistToken()

    @PublishedApi
    internal fun getJson() = httpClient.json
}
