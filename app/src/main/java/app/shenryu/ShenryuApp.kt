package app.shenryu

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import aniyomi.core.common.torrent.TorrentServerApi
import app.shenryu.core.di.coreModule
import app.shenryu.core.di.dataModule
import app.shenryu.core.di.parserModule
import app.shenryu.core.di.viewModelModule
import app.shenryu.core.model.ExtensionImageRequest
import app.shenryu.core.network.DnsProvider
import app.shenryu.core.network.NetworkManager
import app.shenryu.core.storage.SettingsStore
import app.shenryu.worker.SubscriptionManager
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.Options
import okio.Buffer
import dev.mihon.injekt.patchInjekt
import eu.kanade.tachiyomi.network.JavaScriptEngine
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.koin.android.ext.android.inject
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.InjektModule
import uy.kohesive.injekt.api.InjektRegistrar
import uy.kohesive.injekt.api.addSingleton

class ShenryuApp : Application(), SingletonImageLoader.Factory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val networkManager: NetworkManager by inject()
    private val settingsStore: SettingsStore by inject()

    override fun onCreate() {
        super.onCreate()
        patchInjekt()
        startKoin {
            androidContext(this@ShenryuApp)
            modules(coreModule, dataModule, parserModule, viewModelModule)
        }
        val json: Json by inject()
        val networkHelper: NetworkHelper by inject()
        val torrentServerApi: TorrentServerApi by inject()
        val jsEngine = JavaScriptEngine(this@ShenryuApp)
        Injekt.importModule(
            object : InjektModule {
                override fun InjektRegistrar.registerInjectables() {
                    addSingleton<Application>(this@ShenryuApp)
                    addSingleton<Json>(json)
                    addSingleton<NetworkHelper>(networkHelper)
                    addSingleton<TorrentServerApi>(torrentServerApi)
                    addSingleton<JavaScriptEngine>(jsEngine)
                }
            },
        )
        MainActivity.applyAppNightMode(this, settingsStore.getCachedDarkMode())
        createNotificationChannels()
        appScope.launch {
            val general = settingsStore.getGeneralSettings()
            networkManager.rebuild(DnsProvider.fromId(general.dnsProvider))
            if (general.notifyLibraryUpdates || general.subscriptionCheckingNotifications) {
                SubscriptionManager.schedule(this@ShenryuApp, general.subscriptionTimeIndex)
            } else {
                SubscriptionManager.schedule(this@ShenryuApp, 0)
            }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(ExtensionImageFetcher.Factory())
                add(OkHttpNetworkFetcherFactory(callFactory = { networkManager.okHttpClient }))
            }
            .build()
    }

    private class ExtensionImageFetcher(
        private val data: ExtensionImageRequest,
        private val options: Options,
    ) : Fetcher {
        override suspend fun fetch(): FetchResult {
            val (bytes, mime) = data.loader() ?: error("Empty image response for ${data.key}")
            val buffer = Buffer().write(bytes)
            return SourceFetchResult(
                source = ImageSource(buffer, options.fileSystem),
                mimeType = mime,
                dataSource = DataSource.NETWORK,
            )
        }

        class Factory : Fetcher.Factory<ExtensionImageRequest> {
            override fun create(data: ExtensionImageRequest, options: Options, imageLoader: ImageLoader): Fetcher =
                ExtensionImageFetcher(data, options)
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channels = listOf(
                NotificationChannel(
                    CHANNEL_SUBSCRIPTIONS,
                    "Release Subscriptions",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
                NotificationChannel(
                    CHANNEL_DOWNLOADS,
                    "Media Downloads",
                    NotificationManager.IMPORTANCE_LOW,
                ),
                NotificationChannel(
                    CHANNEL_SUBSCRIPTION_CHECK,
                    "Subscription Checking",
                    NotificationManager.IMPORTANCE_MIN,
                ),
                NotificationChannel(
                    CHANNEL_BACKUP,
                    "Backup & Sync",
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
            channels.forEach { nm.createNotificationChannel(it) }
        }
    }

    companion object {
        const val CHANNEL_SUBSCRIPTIONS = "shenryu_subscriptions"
        const val CHANNEL_DOWNLOADS = "shenryu_downloads"
        const val CHANNEL_SUBSCRIPTION_CHECK = "shenryu_subscription_checking"
        const val CHANNEL_BACKUP = "shenryu_backup"
    }
}
