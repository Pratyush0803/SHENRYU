package app.shenryu.worker

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.shenryu.MainActivity
import app.shenryu.R
import app.shenryu.ShenryuApp
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.parsers.base.SourceRegistry
import kotlinx.serialization.Serializable
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit

@Serializable
data class SubscribedMedia(
    val id: Int,
    val name: String,
    val image: String? = null,
    val isAnime: Boolean,
    val isAdult: Boolean = false,
    val sourceIndex: Int = 0,
    val lastLatest: Float = 0f,
)

object SubscriptionManager {
    private val timeMinutes = listOf(0L, 5, 10, 15, 30, 45, 60, 90, 120, 180, 240, 360, 480, 720, 1440)
    private const val WORK_NAME = "shenryu_subscriptions"

    fun schedule(context: Context, timeIndex: Int) {
        val minutes = timeMinutes.getOrElse(timeIndex) { 120L }
        val wm = WorkManager.getInstance(context)
        if (minutes <= 0L) {
            wm.cancelUniqueWork(WORK_NAME)
            return
        }
        val req = PeriodicWorkRequestBuilder<SubscriptionWorker>(minutes.coerceAtLeast(15L), TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
    }
}

class SubscriptionWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params), KoinComponent {

    private val cacheStore: ShowCacheStore by inject()
    private val sourceRegistry: SourceRegistry by inject()

    @SuppressLint("MissingPermission")
    override suspend fun doWork(): Result {
        val subs = cacheStore.load<MutableMap<Int, SubscribedMedia>>(SUBS_KEY) ?: return Result.success()
        var changed = false
        val nm = NotificationManagerCompat.from(applicationContext)

        subs.values.forEach { item ->
            if (item.isAnime) {
                val parser = sourceRegistry.getAnimeParser(item.sourceIndex, item.isAdult)
                val show = parser.loadSavedShowResponse(item.id) ?: return@forEach
                val ep = runCatching { parser.getLatestEpisode(show.link, show.extra, item.lastLatest) }.getOrNull()
                    ?: return@forEach
                val epNum = ep.number.toFloatOrNull() ?: return@forEach
                subs[item.id] = item.copy(lastLatest = epNum)
                changed = true
                postReleaseNotification(nm, item, "Episode ${ep.number}${ep.title?.let { ": $it" } ?: ""} released")
            } else {
                val parser = sourceRegistry.getMangaParser(item.sourceIndex, item.isAdult)
                val show = parser.loadSavedShowResponse(item.id) ?: return@forEach
                val ch = runCatching { parser.getLatestChapter(show.link, show.extra, item.lastLatest) }.getOrNull()
                    ?: return@forEach
                val chNum = ch.number.toFloatOrNull() ?: return@forEach
                subs[item.id] = item.copy(lastLatest = chNum)
                changed = true
                postReleaseNotification(nm, item, "Chapter ${ch.number}${ch.title?.let { ": $it" } ?: ""} released")
            }
        }
        if (changed) cacheStore.save(SUBS_KEY, subs)
        return Result.success()
    }

    @SuppressLint("MissingPermission")
    private fun postReleaseNotification(
        nm: NotificationManagerCompat,
        media: SubscribedMedia,
        body: String,
    ) {
        val intent = Intent(applicationContext, MainActivity::class.java)
            .putExtra("mediaId", media.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(
            applicationContext,
            media.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, ShenryuApp.CHANNEL_SUBSCRIPTIONS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(media.name)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { nm.notify(100 + media.id, notification) }
    }

    companion object {
        const val SUBS_KEY = "subscribed_media"
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            SubscriptionManager.schedule(context, 8)
        }
    }
}
