package app.shenryu.data.repository

import android.content.Context
import android.net.Uri
import app.shenryu.core.model.UserProfile
import app.shenryu.core.storage.TokenStore
import app.shenryu.data.anilist.AnilistClient
import app.shenryu.data.anilist.AnilistQueries
import app.shenryu.data.discord.DiscordRpcClient
import app.shenryu.data.discord.DiscordUser
import app.shenryu.data.mal.MalClient
import app.shenryu.data.mal.MalUser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

class AuthRepository(
    private val tokenStore: TokenStore,
    private val anilistClient: AnilistClient,
    private val anilistQueries: AnilistQueries,
    private val malClient: MalClient,
    private val discordRpcClient: DiscordRpcClient,
) {
    val isAnilistLoggedIn: Flow<Boolean> = tokenStore.anilistTokenFlow.map { !it.isNullOrBlank() }
    val isMalLoggedIn: Flow<Boolean> = tokenStore.malTokenFlow.map { it != null }
    val isDiscordLoggedIn: Flow<Boolean> = tokenStore.discordTokenFlow.map { !it.isNullOrBlank() }

    private val _userProfile = MutableStateFlow<UserProfile?>(null)
    val userProfile: StateFlow<UserProfile?> = _userProfile.asStateFlow()

    private val _malUser = MutableStateFlow<MalUser?>(null)
    val malUser: StateFlow<MalUser?> = _malUser.asStateFlow()

    private val _discordUser = MutableStateFlow<DiscordUser?>(null)
    val discordUser: StateFlow<DiscordUser?> = _discordUser.asStateFlow()

    suspend fun loadSessions(forceRefresh: Boolean = false) {
        if (tokenStore.getAnilistToken() != null) {
            anilistQueries.getUserData(forceRefresh)?.let { _userProfile.value = it }
        }
        if (tokenStore.getMalToken() != null) {
            malClient.getUserData(forceRefresh)?.let { _malUser.value = it }
        }
        if (tokenStore.getDiscordToken() != null) {
            discordRpcClient.getUserData(forceRefresh)?.let { _discordUser.value = it }
        }
    }

    fun launchAnilistLogin(context: Context) = anilistClient.launchOAuth(context)

    suspend fun launchMalLogin(context: Context) = malClient.launchOAuth(context)

    suspend fun handleOAuthRedirect(uri: Uri): Boolean {
        if (uri.scheme != "shenryu") return false
        return when (uri.host) {
            "anilist" -> anilistClient.handleOAuthRedirect(uri).also { ok ->
                if (ok) _userProfile.value = anilistQueries.getUserData(forceRefresh = true)
            }
            "mal" -> malClient.handleOAuthRedirect(uri).also { ok ->
                if (ok) _malUser.value = malClient.getUserData(forceRefresh = true)
            }
            else -> false
        }
    }

    suspend fun saveDiscordToken(token: String) {
        tokenStore.saveDiscordToken(token)
        _discordUser.value = discordRpcClient.getUserData(forceRefresh = true)
    }

    suspend fun logoutAnilist() {
        tokenStore.clearAnilistToken()
        anilistQueries.clearSessionCache()
        _userProfile.value = null
    }

    suspend fun logoutMal() {
        tokenStore.clearMalToken()
        malClient.clearSessionCache()
        _malUser.value = null
    }

    suspend fun logoutDiscord() {
        discordRpcClient.close()
        tokenStore.clearDiscordToken()
        _discordUser.value = null
    }
}
