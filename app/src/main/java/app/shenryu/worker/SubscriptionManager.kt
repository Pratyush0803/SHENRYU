package app.shenryu.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.shenryu.core.storage.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
    private const val ONE_TIME_WORK_NAME = "shenryu_subscriptions_now"

    fun intervalLabel(timeIndex: Int): String {
        val min = timeMinutes.getOrElse(timeIndex) { 120L }
        return when {
            min <= 0L -> "Disabled"
            min < 60L -> "Every ${min} min"
            min == 60L -> "Every 1 hour"
            else -> "Every ${min / 60L} hours"
        }
    }

    fun availableIntervals(): List<Pair<Int, String>> =
        timeMinutes.indices.map { idx -> idx to intervalLabel(idx) }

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

    fun checkNow(context: Context) {
        val req = OneTimeWorkRequestBuilder<SubscriptionWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            ONE_TIME_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            req,
        )
    }
}

class SubscriptionWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params), KoinComponent {

    private val libraryReleaseChecker: LibraryReleaseChecker by inject()
    private val settingsStore: SettingsStore by inject()

    override suspend fun doWork(): Result {
        val general = settingsStore.getGeneralSettings()
        val postNotifications = general.notifyLibraryUpdates || general.subscriptionCheckingNotifications
        libraryReleaseChecker.checkAllReleases(postNotifications = postNotifications)
        return Result.success()
    }

    companion object {
        const val SUBS_KEY = "subscribed_media"
    }
}

class AlarmReceiver : BroadcastReceiver(), KoinComponent {
    private val settingsStore: SettingsStore by inject()

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    val general = settingsStore.getGeneralSettings()
                    if (general.notifyLibraryUpdates || general.subscriptionCheckingNotifications) {
                        SubscriptionManager.schedule(context, general.subscriptionTimeIndex)
                    } else {
                        SubscriptionManager.schedule(context, 0)
                    }
                }
                pending.finish()
            }
        }
    }
}
