package app.shenryu.data.repository

import app.shenryu.core.model.Media
import app.shenryu.core.storage.LocalLibraryEntry
import app.shenryu.core.storage.LocalLibraryState
import app.shenryu.core.storage.LocalLibraryStore
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.TokenStore
import app.shenryu.data.backup.BackupImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class TrackerSyncResult(
    val synced: Int,
    val upToDate: Int,
    val skipped: Int,
    val total: Int,
)

class TrackerSyncManager(
    private val localLibraryStore: LocalLibraryStore,
    private val mediaRepository: MediaRepository,
    private val tokenStore: TokenStore,
    private val settingsStore: SettingsStore,
) {
    private val syncMutex = Mutex()

    val pendingSyncCountFlow: Flow<Int> = localLibraryStore.pendingTrackerSyncCountFlow

    suspend fun countPendingTrackerSync(): Int = localLibraryStore.countPendingTrackerSync()

    suspend fun syncPendingIfEnabledOnLogin(): TrackerSyncResult? {
        if (tokenStore.getAnilistToken().isNullOrBlank()) return null
        val general = settingsStore.getGeneralSettings()
        if (!general.autoSyncTrackersOnLogin) return null
        if (localLibraryStore.countPendingTrackerSync() <= 0) return null
        return syncToTrackers(onlyPending = true)
    }

    suspend fun syncToTrackers(
        onlyPending: Boolean = true,
        onProgress: (processed: Int, total: Int, title: String) -> Unit = { _, _, _ -> },
    ): TrackerSyncResult = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val token = tokenStore.getAnilistToken()
            val titleLanguage = settingsStore.getGeneralSettings().titleLanguage
            val targets: List<LocalLibraryEntry> = if (onlyPending) {
                localLibraryStore.getPendingSyncEntries()
            } else {
                localLibraryStore.getState().entries.values.toList()
            }
            val total = targets.size
            if (token.isNullOrBlank()) {
                return@withLock TrackerSyncResult(synced = 0, upToDate = 0, skipped = total, total = total)
            }
            if (total == 0) {
                settingsStore.updateGeneralSettings { it.copy(lastTrackerSyncMs = System.currentTimeMillis()) }
                return@withLock TrackerSyncResult(synced = 0, upToDate = 0, skipped = 0, total = 0)
            }

            var processed = 0
            var synced = 0
            var upToDate = 0
            var skipped = 0

            for (entry in targets) {
                processed++
                val displayName = entry.media.displayTitle(titleLanguage).ifBlank { entry.media.mainName() }
                onProgress(processed, total, displayName)

                val mediaType = if (entry.media.isAnime) "ANIME" else "MANGA"
                val remote = resolveRemoteMedia(entry, mediaType)
                if (remote == null || remote.id <= 0) {
                    skipped++
                    continue
                }

                val needsUpload = shouldSyncEntryToRemote(remote, entry)
                if (!needsUpload) {
                    localLibraryStore.markTrackerSynced(entry.media.isAnime, entry.media.id)
                    upToDate++
                    continue
                }

                val targetProgress = maxOf(entry.progress, remote.userProgress ?: 0)
                val targetStatus = entry.status.takeIf { it.isNotBlank() } ?: remote.userStatus ?: LocalLibraryState.KEY_CURRENT
                val targetScore = if (entry.score > 0) entry.score else remote.userScore
                val targetRepeat = maxOf(entry.repeat, remote.userRepeat)
                val targetNotes = entry.notes?.takeIf { it.isNotBlank() } ?: remote.notes

                val ok = runCatching {
                    mediaRepository.syncRemoteEntry(
                        media = remote,
                        progress = targetProgress,
                        score = targetScore.takeIf { it > 0 },
                        repeat = targetRepeat.takeIf { it > 0 },
                        notes = targetNotes,
                        status = targetStatus,
                    )
                }.getOrDefault(false)

                if (ok) {
                    localLibraryStore.markTrackerSynced(entry.media.isAnime, entry.media.id)
                    if (entry.media.id < 0 && remote.id > 0) {
                        localLibraryStore.addOrUpdateEntry(
                            media = remote,
                            status = targetStatus,
                            progress = targetProgress,
                            score = targetScore,
                            repeat = targetRepeat,
                            notes = targetNotes,
                            isFav = entry.isFav,
                            categoryIds = entry.categoryIds,
                            pendingTrackerSync = false,
                        )
                    }
                    synced++
                    delay(SYNC_RATE_LIMIT_MS)
                } else {
                    skipped++
                }
            }

            settingsStore.updateGeneralSettings { it.copy(lastTrackerSyncMs = System.currentTimeMillis()) }
            mediaRepository.notifyRefresh()
            TrackerSyncResult(
                synced = synced,
                upToDate = upToDate,
                skipped = skipped,
                total = total,
            )
        }
    }

    private suspend fun resolveRemoteMedia(entry: LocalLibraryEntry, mediaType: String): Media? {
        if (entry.media.id > 0) {
            runCatching { mediaRepository.getMedia(entry.media.id, isMal = false) }
                .getOrNull()
                ?.let { return it }
        }
        val queryTitle = entry.media.mainName().ifBlank { entry.media.userPreferredName }
        if (queryTitle.isBlank()) return null
        val candidates = runCatching {
            mediaRepository.search(type = mediaType, page = 1, perPage = 10, search = queryTitle)
        }.getOrNull()?.results.orEmpty()
        return BackupImporter.pickBestSearchMatch(queryTitle, candidates)
    }

    companion object {
        private const val SYNC_RATE_LIMIT_MS = 450L

        internal fun shouldSyncEntryToRemote(remote: Media?, local: LocalLibraryEntry): Boolean {
            if (remote == null) return false
            val remoteProg = remote.userProgress ?: 0
            if (local.progress > remoteProg) return true
            if (remote.userStatus.isNullOrBlank()) return true
            if (local.score > 0 && remote.userScore == 0) return true
            return false
        }
    }
}
