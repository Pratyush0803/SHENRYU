package app.shenryu.data.mal

import androidx.core.net.toUri

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import app.shenryu.BuildConfig
import app.shenryu.core.model.FuzzyDate
import app.shenryu.core.network.HttpClient
import app.shenryu.core.storage.MalTokenData
import app.shenryu.core.storage.TokenStore
import kotlinx.serialization.Serializable
import java.security.SecureRandom

@Serializable
data class MalUser(
    val id: Int,
    val name: String,
    val picture: String? = null,
)

class MalClient(
    private val httpClient: HttpClient,
    private val tokenStore: TokenStore,
) {
    private val apiUrl = "https://api.myanimelist.net/v2"

    @Volatile
    var cachedUser: MalUser? = null
        private set

    fun clearSessionCache() {
        cachedUser = null
    }

    suspend fun launchOAuth(context: Context) {
        val verifierBytes = ByteArray(96)
        SecureRandom().nextBytes(verifierBytes)
        val codeChallenge = Base64.encodeToString(verifierBytes, Base64.DEFAULT)
            .trimEnd('=')
            .replace("+", "-")
            .replace("/", "_")
            .replace("\n", "")
        tokenStore.saveMalCodeChallenge(codeChallenge)

        val requestUrl =
            "https://myanimelist.net/v1/oauth2/authorize?response_type=code&client_id=${BuildConfig.MAL_CLIENT_ID}&code_challenge=$codeChallenge"
        val uri = requestUrl.toUri()
        try {
            CustomTabsIntent.Builder().build().launchUrl(context, uri)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    suspend fun handleOAuthRedirect(uri: Uri): Boolean {
        val code = uri.getQueryParameter("code") ?: return false
        val codeVerifier = tokenStore.getMalCodeChallenge() ?: return false
        val res = runCatching {
            httpClient.post(
                url = "https://myanimelist.net/v1/oauth2/token",
                data = mapOf(
                    "client_id" to BuildConfig.MAL_CLIENT_ID,
                    "code" to code,
                    "code_verifier" to codeVerifier,
                    "grant_type" to "authorization_code",
                ),
            ).takeIf { it.isSuccessful }?.parsed<MalTokenData>(httpClient.json)?.takeIf { it.valid() }
        }.getOrNull() ?: return false
        val account = runCatching {
            httpClient.get("$apiUrl/users/@me", headers = mapOf("Authorization" to "Bearer ${res.accessToken}"))
                .takeIf { it.isSuccessful }?.parsed<MalUser>(httpClient.json)
        }.getOrNull() ?: return false
        if (account.id <= 0) return false
        cachedUser = account
        return tokenStore.saveMalToken(res, owner = account.id)
    }

    suspend fun getValidAccessToken(): String? {
        val current = tokenStore.getMalToken() ?: return null
        if (!current.isExpired()) return current.accessToken
        val refreshed = runCatching {
            httpClient.post(
                url = "https://myanimelist.net/v1/oauth2/token",
                data = mapOf(
                    "client_id" to BuildConfig.MAL_CLIENT_ID,
                    "grant_type" to "refresh_token",
                    "refresh_token" to current.refreshToken,
                ),
            ).takeIf { it.isSuccessful }?.parsed<MalTokenData>(httpClient.json)?.takeIf { it.valid() }
        }.getOrNull() ?: return null
        if (!tokenStore.saveMalToken(refreshed, previous = current)) return null
        return refreshed.accessToken
    }

    suspend fun getUserData(forceRefresh: Boolean = false): MalUser? {
        if (!forceRefresh && cachedUser != null) return cachedUser
        val token = getValidAccessToken() ?: return null
        val user = runCatching {
            httpClient.get(
                url = "$apiUrl/users/@me",
                headers = mapOf("Authorization" to "Bearer $token"),
            ).parsed<MalUser>(httpClient.json)
        }.getOrNull() ?: return null
        cachedUser = user
        return user
    }

    suspend fun currentProgress(id: Int, anime: Boolean): Pair<Int, String?>? {
        val token = getValidAccessToken() ?: return null
        val response = httpClient.get(
            "$apiUrl/${if (anime) "anime" else "manga"}/$id?fields=my_list_status",
            headers = mapOf("Authorization" to "Bearer $token"),
        )
        if (!response.isSuccessful) return null
        val body = response.parsed<kotlinx.serialization.json.JsonObject>(httpClient.json)
        if (body["id"]?.toString() != id.toString()) return null
        val status = body["my_list_status"] as? kotlinx.serialization.json.JsonObject ?: return 0 to null
        val number = status[if (anime) "num_episodes_watched" else "num_chapters_read"]
        return (number?.toString()?.toIntOrNull() ?: return null) to status["status"]?.toString()?.trim('"')
    }

    suspend fun editList(
        idMal: Int?,
        isAnime: Boolean,
        progress: Int? = null,
        score: Int? = null,
        status: String,
        rewatch: Int? = null,
        start: FuzzyDate? = null,
        end: FuzzyDate? = null,
    ): Boolean {
        if (idMal == null) return false
        val token = getValidAccessToken() ?: return false
        val data = buildMap {
            put("status", convertStatus(isAnime, status))
            if (progress != null) {
                put(if (isAnime) "num_watched_episodes" else "num_chapters_read", progress.toString())
            }
            put(if (isAnime) "is_rewatching" else "is_rereading", (status == "REPEATING").toString())
            if (score != null) {
                put("score", (score / 10).toString())
            }
            if (rewatch != null) {
                put(if (isAnime) "num_times_rewatched" else "num_times_reread", rewatch.toString())
            }
            if (start != null && !start.isEmpty()) {
                put("start_date", start.toIsoString())
            }
            if (end != null && !end.isEmpty()) {
                put("finish_date", end.toIsoString())
            }
        }
        return runCatching {
            httpClient.put(
                url = "$apiUrl/${if (isAnime) "anime" else "manga"}/$idMal/my_list_status",
                headers = mapOf("Authorization" to "Bearer $token"),
                data = data,
            ).isSuccessful
        }.getOrDefault(false)
    }

    suspend fun deleteList(isAnime: Boolean, idMal: Int?): Boolean {
        if (idMal == null) return false
        val token = getValidAccessToken() ?: return false
        return runCatching {
            httpClient.delete(
                url = "$apiUrl/${if (isAnime) "anime" else "manga"}/$idMal/my_list_status",
                headers = mapOf("Authorization" to "Bearer $token"),
            ).isSuccessful
        }.getOrDefault(false)
    }

    private fun convertStatus(isAnime: Boolean, status: String): String = when (status) {
        "PLANNING" -> if (isAnime) "plan_to_watch" else "plan_to_read"
        "COMPLETED" -> "completed"
        "PAUSED" -> "on_hold"
        "DROPPED" -> "dropped"
        else -> if (isAnime) "watching" else "reading"
    }
}
