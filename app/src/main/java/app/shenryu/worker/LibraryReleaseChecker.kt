package app.shenryu.worker

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.shenryu.MainActivity
import app.shenryu.R
import app.shenryu.ShenryuApp
import app.shenryu.core.storage.LocalLibraryStore
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.data.repository.MediaRepository
import app.shenryu.parsers.base.SourceRegistry
import kotlin.math.abs

data class LibraryReleaseCheckSummary(
    val checkedCount: Int,
    val notificationsPosted: Int,
)

class LibraryReleaseChecker(
    private val context: Context,
    private val settingsStore: SettingsStore,
    private val localLibraryStore: LocalLibraryStore,
    private val mediaRepository: MediaRepository,
    private val cacheStore: ShowCacheStore,
    private val sourceRegistry: SourceRegistry,
) {
    @SuppressLint("MissingPermission")
    suspend fun checkAllReleases(postNotifications: Boolean = true): LibraryReleaseCheckSummary {
        val general = settingsStore.getGeneralSettings()
        val titleLanguage = general.titleLanguage
        val nm = NotificationManagerCompat.from(context)
        val canNotify = postNotifications && hasNotificationPermission(context)

        var checked = 0
        var posted = 0

        // 1. Check explicit SUBS_KEY subscriptions (legacy / manual subscribe parity)
        val subs = cacheStore.load<MutableMap<Int, SubscribedMedia>>(SubscriptionWorker.SUBS_KEY)
        var subsChanged = false
        subs?.values?.forEach { item ->
            checked++
            if (item.isAnime) {
                val parser = sourceRegistry.getAnimeParser(item.sourceIndex, item.isAdult)
                val show = parser.loadSavedShowResponse(item.id) ?: return@forEach
                val ep = runCatching { parser.getLatestEpisode(show.link, show.extra, item.lastLatest) }.getOrNull()
                    ?: return@forEach
                val epNum = ep.number.toFloatOrNull() ?: return@forEach
                if (isStrictlyNewerRelease(item.lastLatest, epNum)) {
                    subs[item.id] = item.copy(lastLatest = epNum)
                    subsChanged = true
                    if (canNotify) {
                        postReleaseNotification(
                            nm = nm,
                            mediaId = item.id,
                            isAnime = true,
                            title = item.name,
                            body = "Episode ${ep.number}${ep.title?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""} released",
                        )
                        posted++
                    }
                }
            } else {
                val parser = sourceRegistry.getMangaParser(item.sourceIndex, item.isAdult)
                val show = parser.loadSavedShowResponse(item.id) ?: return@forEach
                val ch = runCatching { parser.getLatestChapter(show.link, show.extra, item.lastLatest) }.getOrNull()
                    ?: return@forEach
                val chNum = ch.number.toFloatOrNull() ?: return@forEach
                if (isStrictlyNewerRelease(item.lastLatest, chNum)) {
                    subs[item.id] = item.copy(lastLatest = chNum)
                    subsChanged = true
                    if (canNotify) {
                        postReleaseNotification(
                            nm = nm,
                            mediaId = item.id,
                            isAnime = false,
                            title = item.name,
                            body = "Chapter ${ch.number}${ch.title?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""} released",
                        )
                        posted++
                    }
                }
            }
        }
        if (subsChanged && subs != null) {
            cacheStore.save(SubscriptionWorker.SUBS_KEY, subs)
        }

        // 2. Check active entries in the user's Room library
        if (general.notifyLibraryUpdates) {
            val entries = localLibraryStore.getState().entries.values.filter { entry ->
                val st = entry.status.uppercase()
                st != "COMPLETED" && st != "DROPPED"
            }

            val hasTrackableAnime = entries.any { it.media.isAnime && it.media.id > 0 }
            val recentAnimeMap = if (hasTrackableAnime) {
                runCatching { mediaRepository.getRecentlyUpdated() }
                    .getOrDefault(emptyList())
                    .associateBy { it.id }
            } else {
                emptyMap()
            }

            var liveFetchCount = 0
            for (entry in entries) {
                val media = entry.media
                checked++
                val baseline = effectiveBaseline(entry.lastNotifiedNumber, entry.progress)
                val selected = runCatching { mediaRepository.loadSelected(media) }.getOrNull()
                val sourceIdx = selected?.let { sourceRegistry.resolveIndex(media, it) } ?: if (media.isAnime) general.defaultAnimeSource else general.defaultMangaSource
                val displayName = media.displayTitle(titleLanguage).ifBlank { media.mainName() }

                var latestNum: Float? = null
                var releaseBody: String? = null

                if (media.isAnime) {
                    val parser = sourceRegistry.getAnimeParser(sourceIdx, media.isAdult)
                    val savedShow = parser.loadSavedShowResponse(media.id)
                    if (savedShow != null) {
                        val ep = runCatching { parser.getLatestEpisode(savedShow.link, savedShow.extra, baseline) }.getOrNull()
                        val epNum = ep?.number?.toFloatOrNull()
                        if (ep != null && epNum != null && isStrictlyNewerRelease(baseline, epNum)) {
                            latestNum = epNum
                            releaseBody = "Episode ${ep.number}${ep.title?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""} released"
                        }
                    }

                    // Fallback to AniList airing updates for tracked anime when no newer source episode was found
                    if (latestNum == null && media.id > 0) {
                        val recent = recentAnimeMap[media.id]
                            ?: if (media.status.equals("RELEASING", ignoreCase = true) && liveFetchCount < MAX_LIVE_ANILIST_CHECKS) {
                                liveFetchCount++
                                runCatching { mediaRepository.getMedia(media.id) }.getOrNull()
                            } else null
                        val airedEp = recent?.anime?.nextAiringEpisode?.minus(1)
                            ?: if (recent != null && !media.status.equals("RELEASING", ignoreCase = true)) null else null
                        if (airedEp != null && airedEp > 0 && isStrictlyNewerRelease(baseline, airedEp.toFloat())) {
                            latestNum = airedEp.toFloat()
                            releaseBody = "Episode $airedEp released"
                        }
                    }
                } else {
                    val parser = sourceRegistry.getMangaParser(sourceIdx, media.isAdult)
                    val savedShow = parser.loadSavedShowResponse(media.id)
                    if (savedShow != null) {
                        val ch = runCatching { parser.getLatestChapter(savedShow.link, savedShow.extra, baseline) }.getOrNull()
                        val chNum = ch?.number?.toFloatOrNull()
                        if (ch != null && chNum != null && isStrictlyNewerRelease(baseline, chNum)) {
                            latestNum = chNum
                            releaseBody = "Chapter ${ch.number}${ch.title?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""} released"
                        }
                    }
                }

                if (latestNum != null && releaseBody != null) {
                    if (canNotify && postReleaseNotification(
                            nm = nm,
                            mediaId = media.id,
                            isAnime = media.isAnime,
                            title = displayName,
                            body = releaseBody,
                        )) {
                        localLibraryStore.updateLastNotified(media.isAnime, media.id, latestNum)
                        posted++
                    }
                } else if (entry.lastNotifiedNumber <= 0f && baseline > 0f) {
                    // Persist initial baseline so subsequent checks only trigger on strictly newer releases
                    localLibraryStore.updateLastNotified(media.isAnime, media.id, baseline)
                }
            }
        }

        if (canNotify && posted >= 2) {
            postGroupSummary(nm, posted)
        }
        return LibraryReleaseCheckSummary(checkedCount = checked, notificationsPosted = posted)
    }

    @SuppressLint("MissingPermission")
    private fun postReleaseNotification(
        nm: NotificationManagerCompat,
        mediaId: Int,
        isAnime: Boolean,
        title: String,
        body: String,
    ): Boolean {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra("mediaId", mediaId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val notifId = notificationIdFor(isAnime, mediaId)
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, ShenryuApp.CHANNEL_SUBSCRIPTIONS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setGroup(GROUP_KEY_LIBRARY_RELEASES)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        if (!nm.areNotificationsEnabled()) return false
        if (android.os.Build.VERSION.SDK_INT >= 26 &&
            nm.getNotificationChannel(ShenryuApp.CHANNEL_SUBSCRIPTIONS)?.importance == 0) return false
        return runCatching { nm.notify(notifId, notification) }.isSuccess
    }

    @SuppressLint("MissingPermission")
    private fun postGroupSummary(nm: NotificationManagerCompat, count: Int) {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(
            context,
            SUMMARY_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val summary = NotificationCompat.Builder(context, ShenryuApp.CHANNEL_SUBSCRIPTIONS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("SHENRYU Library Updates")
            .setContentText("$count new episodes or chapters available")
            .setGroup(GROUP_KEY_LIBRARY_RELEASES)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { nm.notify(SUMMARY_NOTIFICATION_ID, summary) }
    }

    companion object {
        private const val GROUP_KEY_LIBRARY_RELEASES = "app.shenryu.LIBRARY_RELEASES"
        private const val SUMMARY_NOTIFICATION_ID = 9001
        private const val MAX_LIVE_ANILIST_CHECKS = 10

        internal fun effectiveBaseline(lastNotifiedNumber: Float, progress: Int): Float =
            maxOf(lastNotifiedNumber, progress.toFloat())

        internal fun isStrictlyNewerRelease(baseline: Float, latest: Float): Boolean =
            latest > 0f && latest > baseline + 0.001f

        internal fun notificationIdFor(isAnime: Boolean, mediaId: Int): Int {
            val base = if (isAnime) 10_000 else 20_000
            return base + (abs(mediaId) % 900_000)
        }

        fun hasNotificationPermission(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
            return ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        }
    }
}
