package app.shenryu.worker

import kotlinx.coroutines.withContext

import kotlinx.coroutines.Dispatchers

import app.shenryu.core.model.FileUrl

import androidx.media3.exoplayer.offline.DownloaderFactory

import androidx.media3.datasource.ResolvingDataSource

import androidx.media3.exoplayer.offline.DefaultDownloadIndex

import androidx.media3.exoplayer.offline.DefaultDownloaderFactory

import androidx.media3.datasource.cache.CacheDataSource

import app.shenryu.core.model.VideoContainer

import app.shenryu.feature.player.PlaybackSession

import androidx.core.net.toUri

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import app.shenryu.R
import app.shenryu.ShenryuApp
import app.shenryu.core.model.Subtitle
import app.shenryu.core.model.Video
import app.shenryu.core.model.VideoType
import app.shenryu.core.network.NetworkDefaults
import app.shenryu.core.network.NetworkManager
import org.koin.android.ext.android.inject
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.File
import java.util.concurrent.Executors

@OptIn(UnstableApi::class)
object VideoDownloadHelper : KoinComponent {
    private val networkManager: NetworkManager by inject()
    private var downloadManager: DownloadManager? = null
    private var downloadCache: SimpleCache? = null

    @Synchronized
    fun getDownloadManager(context: Context): DownloadManager {
        return downloadManager ?: run {
            val dbProvider = StandaloneDatabaseProvider(context.applicationContext)
            val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "downloads").apply { mkdirs() }
            val cache = downloadCache ?: SimpleCache(dir, NoOpCacheEvictor(), dbProvider).also { downloadCache = it }
            val executor = Executors.newFixedThreadPool(4)
            val factory = DownloaderFactory { request ->
                val session = session(request)
                val container = session?.containers?.firstOrNull()
                val upstream = source(container?.videos?.firstOrNull()?.file, container?.subtitles?.firstOrNull()?.file)
                DefaultDownloaderFactory(
                    CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(upstream), executor,
                ).createDownloader(request)
            }
            DownloadManager(context.applicationContext, DefaultDownloadIndex(dbProvider), factory).apply {
                maxParallelDownloads = 3
            }.also { downloadManager = it }
        }
    }

    private fun source(video: FileUrl?, caption: FileUrl?): DataSource.Factory {
        val upstream = OkHttpDataSource.Factory(networkManager.okHttpClient)
        return ResolvingDataSource.Factory(upstream) { spec ->
            val uri = spec.uri
            val headers = when {
                caption != null && uri.toString() == caption.url -> caption.headers
                video != null && video.url.toUri().let { it.scheme == uri.scheme && it.authority == uri.authority } -> video.headers
                else -> emptyMap()
            }
            spec.withAdditionalHeaders(NetworkDefaults.defaultHeaders + headers)
        }
    }

    fun playbackSource(context: Context, video: Video, subtitle: Subtitle?): DataSource.Factory {
        getDownloadManager(context)
        return CacheDataSource.Factory().setCache(requireNotNull(downloadCache))
            .setCacheWriteDataSinkFactory(null)
            .setUpstreamDataSourceFactory(source(video.file, subtitle?.file))
    }

    fun session(request: DownloadRequest): PlaybackSession? = runCatching {
        NetworkDefaults.json.decodeFromString(PlaybackSession.serializer(), request.data.decodeToString())
    }.getOrNull()

    fun label(request: DownloadRequest): String = session(request)?.let {
        "${it.media.mainName()} Ep ${it.episodes.first().number}"
    } ?: request.id

    suspend fun completedKeys(context: Context): Set<String> = withContext(Dispatchers.IO) {
        listDownloads(context).filter { it.state == Download.STATE_COMPLETED && !it.request.id.endsWith(":caption") }
            .mapNotNull { session(it.request)?.media?.id?.toString() }.toSet()
    }

    fun startDownload(
        context: Context,
        media: app.shenryu.core.model.Media,
        episode: app.shenryu.core.model.Episode,
        video: Video,
        subtitle: Subtitle? = null,
    ) {
        val mime = when (video.format) {
            VideoType.M3U8 -> MimeTypes.APPLICATION_M3U8
            VideoType.DASH -> MimeTypes.APPLICATION_MPD
            VideoType.CONTAINER -> MimeTypes.APPLICATION_MP4
        }
        val key = "anime:${media.id}:${episode.number}"
        val session = PlaybackSession(
            media, listOf(episode),
            containers = listOf(VideoContainer("Downloads", listOf(video), listOfNotNull(subtitle))),
        )
        val data = NetworkDefaults.json.encodeToString(PlaybackSession.serializer(), session).encodeToByteArray()
        val req = DownloadRequest.Builder(key, video.file.url.toUri()).setMimeType(mime).setData(data).build()
        DownloadService.sendAddDownload(context, VideoDownloadService::class.java, req, false)
        if (subtitle != null) {
            val caption = DownloadRequest.Builder("$key:caption", subtitle.file.url.toUri())
                .setMimeType(MimeTypes.TEXT_VTT).setData(data).build()
            DownloadService.sendAddDownload(context, VideoDownloadService::class.java, caption, false)
        }
    }

    fun listDownloads(context: Context): List<Download> = runCatching {
        val cursor = getDownloadManager(context).downloadIndex.getDownloads()
        val list = mutableListOf<Download>()
        cursor.use {
            while (it.moveToNext()) {
                list.add(it.download)
            }
        }
        if (list.isNotEmpty()) list else getDownloadManager(context).currentDownloads
    }.getOrDefault(emptyList())

    fun pauseDownload(context: Context, id: String) {
        runCatching {
            DownloadService.sendSetStopReason(context, VideoDownloadService::class.java, id, 1, false)
        }
    }

    fun resumeDownload(context: Context, id: String) {
        runCatching {
            DownloadService.sendSetStopReason(context, VideoDownloadService::class.java, id, Download.STOP_REASON_NONE, false)
            DownloadService.sendResumeDownloads(context, VideoDownloadService::class.java, false)
        }
    }

    fun removeDownload(context: Context, id: String) {
        runCatching {
            DownloadService.sendRemoveDownload(context, VideoDownloadService::class.java, id, false)
            if (id.startsWith("anime:") && !id.endsWith(":caption")) {
                DownloadService.sendRemoveDownload(context, VideoDownloadService::class.java, "$id:caption", false)
            }
        }
    }

    fun removeAllDownloads(context: Context) {
        runCatching {
            DownloadService.sendRemoveAllDownloads(context, VideoDownloadService::class.java, false)
        }
    }
}

@OptIn(UnstableApi::class)
class VideoDownloadService : DownloadService(
    1001,
    DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    ShenryuApp.CHANNEL_DOWNLOADS,
    R.string.app_name,
    0,
) {
    override fun getDownloadManager(): DownloadManager = VideoDownloadHelper.getDownloadManager(this)

    override fun getScheduler(): Scheduler = PlatformScheduler(this, 1002)

    override fun getForegroundNotification(downloads: MutableList<Download>, notMetRequirements: Int): Notification {
        val title = downloads.firstOrNull()?.request?.let(VideoDownloadHelper::label) ?: "Downloading media"
        return NotificationCompat.Builder(this, ShenryuApp.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("SHENRYU Downloads")
            .setContentText("$title (${downloads.size} active)")
            .setOngoing(true)
            .build()
    }
}
