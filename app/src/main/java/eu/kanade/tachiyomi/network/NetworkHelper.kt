package eu.kanade.tachiyomi.network

import android.content.Context
import app.shenryu.core.network.NetworkManager
import app.shenryu.core.network.WebViewChallengeManager
import eu.kanade.tachiyomi.network.interceptor.CloudflareInterceptor
import eu.kanade.tachiyomi.network.interceptor.UncaughtExceptionInterceptor
import eu.kanade.tachiyomi.network.interceptor.UserAgentInterceptor
import okhttp3.OkHttpClient

/**
 * Aniyomi/Mihon compatibility bridge for [NetworkHelper] backed by SHENRYU's [NetworkManager].
 */
class NetworkHelper(
    private val context: Context,
    private val networkManager: NetworkManager,
    private val challengeManager: WebViewChallengeManager? = null,
) {
    val cookieJar: AndroidCookieJar = AndroidCookieJar()

    @Volatile
    private var cachedClientPair: Pair<OkHttpClient, OkHttpClient>? = null

    val client: OkHttpClient
        get() {
            val base = networkManager.okHttpClient
            val current = cachedClientPair
            if (current != null && current.first === base) {
                return current.second
            }
            return synchronized(this) {
                val again = cachedClientPair
                if (again != null && again.first === base) {
                    again.second
                } else {
                    base.newBuilder()
                        .cookieJar(cookieJar)
                        .addInterceptor(UncaughtExceptionInterceptor())
                        .addInterceptor(UserAgentInterceptor(::defaultUserAgentProvider))
                        .addInterceptor(
                            CloudflareInterceptor(
                                context = context,
                                cookieManager = cookieJar,
                                defaultUserAgentProvider = ::defaultUserAgentProvider,
                                challengeManager = challengeManager,
                            ),
                        )
                        .build()
                        .also { wrapped -> cachedClientPair = base to wrapped }
                }
            }
        }

    @Deprecated("The regular client handles Cloudflare by default")
    @Suppress("UNUSED")
    val cloudflareClient: OkHttpClient
        get() = client

    fun defaultUserAgentProvider(): String = DEFAULT_DESKTOP_USER_AGENT

    companion object {
        private const val DEFAULT_DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:136.0) Gecko/20100101 Firefox/136.0"
    }
}
