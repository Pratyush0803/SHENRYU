package eu.kanade.tachiyomi.network.interceptor

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.ContextCompat
import app.shenryu.core.network.WebViewChallengeManager
import eu.kanade.tachiyomi.network.AndroidCookieJar
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class CloudflareInterceptor(
    context: Context,
    private val cookieManager: AndroidCookieJar,
    defaultUserAgentProvider: () -> String,
    private val challengeManager: WebViewChallengeManager? = null,
) : WebViewInterceptor(context, defaultUserAgentProvider) {

    private val executor by lazy { ContextCompat.getMainExecutor(context) }
    private val failedSilentHosts = ConcurrentHashMap<String, Long>()

    override fun shouldIntercept(response: Response): Boolean {
        return response.code in ERROR_CODES && response.header("Server")?.lowercase() in SERVER_CHECK
    }

    override fun intercept(chain: Interceptor.Chain, request: Request, response: Response): Response {
        if (chain.call().isCanceled()) {
            response.close()
            throw IOException("Canceled")
        }

        response.close()
        cookieManager.remove(request.url, listOf("cf_clearance"), 0)

        val host = request.url.host
        val urlStr = request.url.toString()
        val ua = request.header("User-Agent") ?: defaultUserAgentProvider()
        val headerMap = buildMap {
            for (i in 0 until request.headers.size) {
                val hName = request.headers.name(i)
                val hVal = request.headers.value(i)
                if (isSafeWebViewHeader(hName, hVal)) {
                    put(hName, hVal)
                }
            }
        }

        val hasUiObserver = challengeManager == null || challengeManager.hasUiObserver
        val lastFail = failedSilentHosts[host] ?: 0L
        val canTrySilent = hasUiObserver && (System.currentTimeMillis() - lastFail > SILENT_COOLDOWN_MS)
        var solved = if (canTrySilent) {
            trySilentWebView(urlStr, ua, headerMap) { chain.call().isCanceled() }
        } else {
            false
        }
        if (!solved && canTrySilent) {
            failedSilentHosts[host] = System.currentTimeMillis()
        }

        if (!solved && !chain.call().isCanceled() && challengeManager != null) {
            val cookies = runBlocking {
                challengeManager.requestChallenge(
                    title = host,
                    url = urlStr,
                    headers = mapOf("User-Agent" to ua),
                    targetCookieName = "cf_clearance",
                )
            }
            solved = !cookies.isNullOrEmpty()
            if (solved) failedSilentHosts.remove(host)
        }

        if (!solved) {
            throw IOException("Cloudflare verification required for $host")
        }
        failedSilentHosts.remove(host)
        return chain.proceed(request)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun trySilentWebView(
        targetUrl: String,
        userAgent: String,
        headers: Map<String, String>,
        isCanceled: () -> Boolean,
    ): Boolean {
        val latch = CountDownLatch(1)
        val bypassed = AtomicBoolean(false)
        val challengeFound = AtomicBoolean(false)
        val webViewRef = AtomicReference<WebView?>(null)

        executor.execute {
            if (isCanceled()) {
                latch.countDown()
                return@execute
            }
            runCatching {
                val manager = CookieManager.getInstance()
                manager.setAcceptCookie(true)
                val wv = WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = userAgent
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            val cookieStr = manager.getCookie(targetUrl).orEmpty()
                            if ("cf_clearance=" in cookieStr) {
                                bypassed.set(true)
                                latch.countDown()
                            } else if (url == targetUrl && !challengeFound.get()) {
                                latch.countDown()
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: WebResourceResponse?,
                        ) {
                            if (request?.isForMainFrame == true && errorResponse?.statusCode in ERROR_CODES) {
                                challengeFound.set(true)
                            }
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            req: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            if (req?.isForMainFrame == true && error?.errorCode in ERROR_CODES) {
                                challengeFound.set(true)
                            } else if (req?.isForMainFrame == true) {
                                latch.countDown()
                            }
                        }
                    }
                    loadUrl(targetUrl, headers)
                }
                webViewRef.set(wv)
            }.onFailure { latch.countDown() }
        }

        for (step in 0 until 20) {
            if (isCanceled()) break
            if (latch.await(500, TimeUnit.MILLISECONDS)) break
            val cookieStr = runCatching { CookieManager.getInstance().getCookie(targetUrl).orEmpty() }.getOrDefault("")
            if ("cf_clearance=" in cookieStr) {
                bypassed.set(true)
                break
            }
        }

        executor.execute {
            runCatching {
                webViewRef.getAndSet(null)?.apply {
                    stopLoading()
                    destroy()
                }
            }
        }
        return bypassed.get()
    }

    private fun isSafeWebViewHeader(name: String, value: String): Boolean {
        val lower = name.lowercase()
        if (lower.startsWith("proxy-") || lower.startsWith("sec-")) return false
        if (lower in UNSAFE_HEADERS) return false
        if (lower == "connection" && value.equals("upgrade", ignoreCase = true)) return false
        return true
    }

    companion object {
        private const val SILENT_COOLDOWN_MS = 15_000L
        private val ERROR_CODES = listOf(403, 503)
        private val SERVER_CHECK = setOf("cloudflare-nginx", "cloudflare")
        private val UNSAFE_HEADERS = setOf(
            "accept-charset", "accept-encoding", "access-control-request-headers",
            "access-control-request-method", "connection", "content-length", "cookie2",
            "date", "dnt", "expect", "host", "keep-alive", "origin", "referer", "te",
            "trailer", "transfer-encoding", "upgrade", "via",
        )
    }
}
