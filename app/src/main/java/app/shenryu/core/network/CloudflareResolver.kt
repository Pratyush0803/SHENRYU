package app.shenryu.core.network

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

data class WebViewChallenge(
    val title: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val targetCookieName: String = "cf_clearance",
    val deferred: CompletableDeferred<Map<String, String>?>,
)

/**
 * Coordinates interactive WebView challenges (such as Cloudflare clearance) between
 * background network/parser calls and the Compose UI layer.
 */
class WebViewChallengeManager {
    private val _activeChallenge = MutableStateFlow<WebViewChallenge?>(null)
    val activeChallenge: StateFlow<WebViewChallenge?> = _activeChallenge.asStateFlow()

    val hasUiObserver: Boolean
        get() = !suppressInteractiveUi && _activeChallenge.subscriptionCount.value > 0

    @Volatile
    var suppressInteractiveUi: Boolean = false

    suspend fun requestChallenge(
        title: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        targetCookieName: String = "cf_clearance",
        timeoutMs: Long = 120_000L,
    ): Map<String, String>? {
        if (!hasUiObserver) {
            return null
        }
        val deferred = CompletableDeferred<Map<String, String>?>()
        _activeChallenge.value = WebViewChallenge(
            title = title,
            url = url,
            headers = headers,
            targetCookieName = targetCookieName,
            deferred = deferred,
        )
        return try {
            withTimeoutOrNull(timeoutMs) { deferred.await() }
        } finally {
            _activeChallenge.value = null
        }
    }

    fun complete(result: Map<String, String>?) {
        val current = _activeChallenge.value ?: return
        if (!current.deferred.isCompleted) {
            current.deferred.complete(result)
        }
        _activeChallenge.value = null
    }
}
