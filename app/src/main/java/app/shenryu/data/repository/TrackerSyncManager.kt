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
        if (tokenStore.owner(false) == null && tokenStore.owner(true) == null) return null
        val general = settingsStore.getGeneralSettings()
        if (!general.autoSyncTrackersOnLogin) return null
        if (localLibraryStore.countPendingTrackerSync() <= 0) return null
        return syncToTrackers()
    }

    suspend fun syncToTrackers(
        onProgress: (processed: Int, total: Int, title: String) -> Unit = { _, _, _ -> },
    ): TrackerSyncResult = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val operations = localLibraryStore.dao.operations()
            var sent = 0
            operations.forEachIndexed { index, op ->
                onProgress(index + 1, operations.size, if (op.mal) "MyAnimeList" else "AniList")
                if (mediaRepository.retry(op)) sent++
                delay(450)
            }
            settingsStore.updateGeneralSettings { it.copy(lastTrackerSyncMs = System.currentTimeMillis()) }
            mediaRepository.notifyRefresh()
            TrackerSyncResult(sent, 0, operations.size - sent, operations.size)
        }
    }

    companion object {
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
