package app.shenryu.worker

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
            val dsFactory = DataSource.Factory {
                OkHttpDataSource.Factory(networkManager.okHttpClient).createDataSource().apply {
                    NetworkDefaults.defaultHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
                }
            }
            DownloadManager(
                context.applicationContext,
                dbProvider,
                cache,
                dsFactory,
                Executors.newFixedThreadPool(4),
            ).apply {
                maxParallelDownloads = 3
            }.also { downloadManager = it }
        }
    }

    fun startDownload(
        context: Context,
        title: String,
        video: Video,
        subtitle: Subtitle? = null,
    ) {
        val mime = when (video.format) {
            VideoType.M3U8 -> MimeTypes.APPLICATION_M3U8
            VideoType.DASH -> MimeTypes.APPLICATION_MPD
            VideoType.CONTAINER -> MimeTypes.APPLICATION_MP4
        }
        val req = DownloadRequest.Builder(title, Uri.parse(video.file.url))
            .setMimeType(mime)
            .build()
        DownloadService.sendAddDownload(
            context,
            VideoDownloadService::class.java,
            req,
            false,
        )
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
        val title = downloads.firstOrNull()?.request?.id ?: "Downloading media"
        return NotificationCompat.Builder(this, ShenryuApp.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("SHENRYU Downloads")
            .setContentText("$title (${downloads.size} active)")
            .setOngoing(true)
            .build()
    }
}
