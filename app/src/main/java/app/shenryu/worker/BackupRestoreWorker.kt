package app.shenryu.worker

import kotlinx.coroutines.launch

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.shenryu.MainActivity
import app.shenryu.R
import app.shenryu.ShenryuApp
import app.shenryu.data.backup.BackupArchive
import app.shenryu.data.backup.BackupDecoder
import app.shenryu.data.backup.BackupImportOptions
import app.shenryu.data.backup.BackupImportProgress
import app.shenryu.data.backup.BackupImportResult
import app.shenryu.data.backup.BackupImporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.protobuf.ProtoBuf
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.File

data class BackupRestoreUiState(
    val isRunning: Boolean = false,
    val progress: BackupImportProgress? = null,
    val result: BackupImportResult? = null,
    val error: String? = null,
    val fileName: String? = null,
)

object BackupProgressNotifier {
    fun shouldDispatchProgressUpdate(
        processed: Int,
        total: Int,
        nowMs: Long,
        lastUpdateMs: Long,
        minIntervalMs: Long = 300L,
    ): Boolean {
        if (processed <= 1) return true
        if (total > 0 && processed >= total) return true
        return (nowMs - lastUpdateMs) >= minIntervalMs
    }
}

@OptIn(ExperimentalSerializationApi::class)
class BackupRestoreCoordinator(
    private val context: Context? = null,
    private val backupDecoder: BackupDecoder,
    private val filesDirOverride: File? = null,
    private val tokenStore: app.shenryu.core.storage.TokenStore? = null,
    private val enqueueWork: ((stagedPath: String, options: BackupImportOptions) -> Unit)? = null,
) {
    private val _state = MutableStateFlow(BackupRestoreUiState())
    val state: StateFlow<BackupRestoreUiState> = _state.asStateFlow()

    @Volatile
    private var activePath: String? = null
    private val io = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    @Synchronized
    fun startRestore(
        archive: BackupArchive,
        rawBytes: ByteArray?,
        options: BackupImportOptions,
        fileName: String? = null,
    ) {
        if (_state.value.isRunning) return
        val totalEntries = if (options.onlyFavorites) {
            archive.anime.count { it.favorite } + archive.manga.count { it.favorite }
        } else {
            archive.anime.size + archive.manga.size
        }
        _state.value = BackupRestoreUiState(
            isRunning = true,
            progress = BackupImportProgress(
                processed = 0,
                total = totalEntries,
                currentTitle = "Preparing backup restore...",
            ),
            result = null,
            error = null,
            fileName = fileName,
        )

        val stage: suspend () -> Unit = {
            try {
                val dir = filesDirOverride ?: requireNotNull(context).noBackupFilesDir
                dir.mkdirs()
                val target = File.createTempFile("restore-", ".bin", dir)
                activePath = target.absolutePath
                target.writeBytes(rawBytes ?: ProtoBuf.encodeToByteArray(BackupArchive.serializer(), archive))
                if (enqueueWork != null) enqueueWork.invoke(target.absolutePath, options)
                else enqueueWorkerRequest(requireNotNull(context), target.absolutePath, options.copy(
                    aniOwner = tokenStore?.owner(false), malOwner = tokenStore?.owner(true),
                ))
            } catch (e: Exception) {
                markFailed(e.message ?: "Could not stage backup")
            }
        }
        io.launch { stage() }
    }

    internal fun takeOrDecodeArchive(stagedPath: String): BackupArchive {
        activePath = stagedPath
        return backupDecoder.decodeFile(File(stagedPath))
    }

    internal fun updateProgress(progress: BackupImportProgress) {
        val current = _state.value
        _state.value = current.copy(
            isRunning = true,
            progress = progress,
            error = null,
        )
    }

    internal fun markCompleted(result: BackupImportResult, path: String? = activePath) {
        path?.let { File(it).delete() }
        if (activePath == path) activePath = null
        val current = _state.value
        _state.value = current.copy(
            isRunning = false,
            progress = null,
            result = result,
            error = null,
        )
    }

    internal fun markFailed(message: String, path: String? = activePath) {
        path?.let { File(it).delete() }
        if (activePath == path) activePath = null
        val current = _state.value
        _state.value = current.copy(
            isRunning = false,
            progress = null,
            result = null,
            error = message,
        )
    }

    fun clearResult() {
        val current = _state.value
        if (!current.isRunning) {
            _state.value = BackupRestoreUiState()
        }
    }

    companion object {
        private const val WORK_NAME = "shenryu_backup_restore"

        private fun enqueueWorkerRequest(
            context: Context,
            stagedPath: String,
            options: BackupImportOptions,
        ) {
            val inputData = workDataOf(
                "ani_owner" to (options.aniOwner ?: 0),
                "mal_owner" to (options.malOwner ?: 0),
                BackupRestoreWorker.KEY_STAGED_PATH to stagedPath,
                BackupRestoreWorker.KEY_SYNC_TRACKERS to options.syncToTrackers,
                BackupRestoreWorker.KEY_IMPORT_SOURCE_MAPPINGS to options.importSourceMappings,
                BackupRestoreWorker.KEY_IMPORT_REPOS to options.importRepos,
                BackupRestoreWorker.KEY_ONLY_FAVORITES to options.onlyFavorites,
            )
            val request = OneTimeWorkRequestBuilder<BackupRestoreWorker>()
                .setInputData(inputData)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request,
            ).result.get()
        }
    }
}

class BackupRestoreWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params), KoinComponent {

    private val backupImporter: BackupImporter by inject()
    private val coordinator: BackupRestoreCoordinator by inject()

    override suspend fun doWork(): Result {
        val stagedPath = inputData.getString(KEY_STAGED_PATH)
        if (stagedPath.isNullOrBlank()) {
            coordinator.markFailed("Missing backup file path", null)
            return Result.failure()
        }

        val options = BackupImportOptions(
            aniOwner = inputData.getInt("ani_owner", 0).takeIf { it > 0 },
            malOwner = inputData.getInt("mal_owner", 0).takeIf { it > 0 },
            syncToTrackers = inputData.getBoolean(KEY_SYNC_TRACKERS, false),
            importSourceMappings = inputData.getBoolean(KEY_IMPORT_SOURCE_MAPPINGS, true),
            importRepos = inputData.getBoolean(KEY_IMPORT_REPOS, true),
            onlyFavorites = inputData.getBoolean(KEY_ONLY_FAVORITES, true),
        )

        runCatching {
            setForeground(
                createForegroundInfo(
                    processed = 0,
                    total = 0,
                    detail = "Preparing backup restore...",
                ),
            )
        }

        return try {
            coordinator.updateProgress(BackupImportProgress(0, 0, "Opening backup"))
            val archive = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                coordinator.takeOrDecodeArchive(stagedPath)
            }
            var lastNotificationMs = 0L
            val result = backupImporter.import(archive, options) { progress ->
                coordinator.updateProgress(progress)
                val now = System.currentTimeMillis()
                if (BackupProgressNotifier.shouldDispatchProgressUpdate(
                        processed = progress.processed,
                        total = progress.total,
                        nowMs = now,
                        lastUpdateMs = lastNotificationMs,
                    )
                ) {
                    lastNotificationMs = now
                    notifyProgress(progress)
                }
            }
            coordinator.markCompleted(result, stagedPath)
            notifyCompletion(
                title = "Backup restore complete",
                body = "Synced: ${result.syncedToTrackers} • Saved locally: ${result.matchedLocally} • Repos: ${result.reposAdded}",
            )
            Result.success()
        } catch (cancel: CancellationException) {
            // WorkManager may restart this request. Retain its private input until a terminal result.
            throw cancel
        } catch (err: Exception) {
            val msg = err.message ?: "Backup restore failed"
            coordinator.markFailed(msg, stagedPath)
            notifyCompletion(
                title = "Backup restore failed",
                body = msg,
            )
            Result.failure()
        }
    }

    private fun buildContentIntent(): PendingIntent {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_ID_PROGRESS,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildProgressNotification(
        processed: Int,
        total: Int,
        detail: String,
    ) = NotificationCompat.Builder(applicationContext, ShenryuApp.CHANNEL_BACKUP)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle("Restoring backup")
        .setContentText(
            if (total > 0) "$processed / $total • $detail" else detail,
        )
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setProgress(total.coerceAtLeast(1), processed.coerceAtLeast(0), total <= 0)
        .setContentIntent(buildContentIntent())
        .build()

    private fun createForegroundInfo(
        processed: Int,
        total: Int,
        detail: String,
    ): ForegroundInfo {
        val notification = buildProgressNotification(processed, total, detail)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID_PROGRESS,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID_PROGRESS, notification)
        }
    }

    @SuppressLint("MissingPermission")
    private fun notifyProgress(progress: BackupImportProgress) {
        if (!LibraryReleaseChecker.hasNotificationPermission(applicationContext)) return
        val notification = buildProgressNotification(
            processed = progress.processed,
            total = progress.total,
            detail = progress.currentTitle,
        )
        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID_PROGRESS, notification)
        }
    }

    @SuppressLint("MissingPermission")
    private fun notifyCompletion(title: String, body: String) {
        if (!LibraryReleaseChecker.hasNotificationPermission(applicationContext)) return
        val notification = NotificationCompat.Builder(applicationContext, ShenryuApp.CHANNEL_BACKUP)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setOngoing(false)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(buildContentIntent())
            .build()
        runCatching {
            NotificationManagerCompat.from(applicationContext).apply {
                cancel(NOTIFICATION_ID_PROGRESS)
                notify(NOTIFICATION_ID_RESULT, notification)
            }
        }
    }

    companion object {
        const val KEY_STAGED_PATH = "staged_path"
        const val KEY_SYNC_TRACKERS = "sync_trackers"
        const val KEY_IMPORT_SOURCE_MAPPINGS = "import_source_mappings"
        const val KEY_IMPORT_REPOS = "import_repos"
        const val KEY_ONLY_FAVORITES = "only_favorites"

        private const val NOTIFICATION_ID_PROGRESS = 2001
        private const val NOTIFICATION_ID_RESULT = 2002
    }
}
