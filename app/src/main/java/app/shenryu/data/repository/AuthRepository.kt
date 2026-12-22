package app.shenryu.data.repository

import kotlinx.coroutines.sync.withLock

import android.content.Context
import android.net.Uri
import app.shenryu.core.model.UserProfile
import app.shenryu.core.storage.TokenStore
import app.shenryu.data.anilist.AnilistClient
import app.shenryu.data.anilist.AnilistQueries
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
) {
    val isAnilistLoggedIn: Flow<Boolean> = tokenStore.anilistTokenFlow.map { !it.isNullOrBlank() }
    val isMalLoggedIn: Flow<Boolean> = tokenStore.malTokenFlow.map { it != null }

    private val _userProfile = MutableStateFlow<UserProfile?>(null)
    val userProfile: StateFlow<UserProfile?> = _userProfile.asStateFlow()

    private val _malUser = MutableStateFlow<MalUser?>(null)
    val malUser: StateFlow<MalUser?> = _malUser.asStateFlow()

    suspend fun loadSessions(forceRefresh: Boolean = false) = tokenStore.sessionLock.withLock {
        tokenStore.clearDiscordToken()
        if (tokenStore.getAnilistToken() != null) {
            anilistQueries.getUserData(forceRefresh)?.let {
                _userProfile.value = it
                tokenStore.bindOwner(false, it.id)
            }
        }
        if (tokenStore.getMalToken() != null) {
            malClient.getUserData(forceRefresh)?.let {
                _malUser.value = it
                tokenStore.bindOwner(true, it.id)
            }
        }
    }

    fun launchAnilistLogin(context: Context) = anilistClient.launchOAuth(context)

    suspend fun launchMalLogin(context: Context) = malClient.launchOAuth(context)

    suspend fun handleOAuthRedirect(uri: Uri): Boolean = tokenStore.sessionLock.withLock {
        if (!uri.isHierarchical || !uri.path.isNullOrEmpty() || uri.port != -1 || uri.userInfo != null) return false
        if (uri.scheme != app.shenryu.BuildConfig.OAUTH_SCHEME) return false
        return when (uri.host) {
            "anilist" -> anilistClient.handleOAuthRedirect(uri).also { ok ->
                if (ok) {
                    anilistQueries.clearSessionCache()
                    _userProfile.value = anilistQueries.getUserData(forceRefresh = true)
                }
            }
            "mal" -> malClient.handleOAuthRedirect(uri).also { ok ->
                if (ok) _malUser.value = malClient.getUserData(forceRefresh = true)
            }
            else -> false
        }
    }

    suspend fun logoutAnilist() = tokenStore.sessionLock.withLock {
        tokenStore.clearAnilistToken()
        anilistQueries.clearSessionCache()
        _userProfile.value = null
    }

    suspend fun logoutMal() = tokenStore.sessionLock.withLock {
        tokenStore.clearMalToken()
        malClient.clearSessionCache()
        _malUser.value = null
    }
}
