package app.shenryu.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.File
import java.net.InetAddress
import java.util.concurrent.TimeUnit

enum class DnsProvider(val id: Int, val label: String) {
    NONE(0, "None"),
    GOOGLE(1, "Google"),
    CLOUDFLARE(2, "Cloudflare"),
    ADGUARD(3, "AdGuard");

    companion object {
        fun fromId(id: Int): DnsProvider = entries.firstOrNull { it.id == id } ?: NONE
    }
}

object NetworkDefaults {
    val defaultHeaders: Map<String, String> = mapOf(
        "User-Agent" to
            "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; ${Build.MODEL}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    )

    @OptIn(ExperimentalSerializationApi::class)
    val json: Json = Json {
        isLenient = true
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }
}

class NetworkManager(private val context: Context) {
    private val cache = Cache(File(context.cacheDir, "http_cache"), 16L * 1024L * 1024L)

    @Volatile
    var okHttpClient: OkHttpClient = buildClient(DnsProvider.NONE)
        private set

    fun rebuild(dnsProvider: DnsProvider) {
        okHttpClient = buildClient(dnsProvider)
    }

    private fun buildClient(dnsProvider: DnsProvider): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .cache(cache)

        val bootstrap = OkHttpClient.Builder().cache(cache).build()
        when (dnsProvider) {
            DnsProvider.NONE -> Unit
            DnsProvider.GOOGLE -> builder.dns(
                DnsOverHttps.Builder().client(bootstrap)
                    .url("https://dns.google/dns-query".toHttpUrl())
                    .bootstrapDnsHosts(
                        InetAddress.getByName("8.8.4.4"),
                        InetAddress.getByName("8.8.8.8"),
                    )
                    .build()
            )
            DnsProvider.CLOUDFLARE -> builder.dns(
                DnsOverHttps.Builder().client(bootstrap)
                    .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
                    .bootstrapDnsHosts(
                        InetAddress.getByName("1.1.1.1"),
                        InetAddress.getByName("1.0.0.1"),
                    )
                    .build()
            )
            DnsProvider.ADGUARD -> builder.dns(
                DnsOverHttps.Builder().client(bootstrap)
                    .url("https://dns.adguard.com/dns-query".toHttpUrl())
                    .bootstrapDnsHosts(
                        InetAddress.getByName("94.140.14.140"),
                        InetAddress.getByName("94.140.14.141"),
                    )
                    .build()
            )
        }
        return builder.build()
    }

    fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val cap = cm.getNetworkCapabilities(network) ?: return false
        return cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                cap.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                cap.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                cap.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH))
    }
}
