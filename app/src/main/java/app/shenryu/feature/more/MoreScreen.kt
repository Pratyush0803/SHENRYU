package app.shenryu.feature.more

import androidx.compose.runtime.mutableIntStateOf

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import app.shenryu.BuildConfig
import app.shenryu.core.storage.AppGeneralSettings
import app.shenryu.core.storage.LocalLibraryState
import app.shenryu.core.storage.LocalLibraryStore
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.UiSettings
import app.shenryu.core.ui.CategoryManagerDialog
import app.shenryu.core.ui.ShenryuImage
import app.shenryu.core.ui.ShenryuNavClearance
import app.shenryu.core.ui.UpdateAvailableDialog
import app.shenryu.core.ui.WhatsNewDialog
import app.shenryu.core.ui.rememberNotificationPermissionRequester
import app.shenryu.data.backup.BackupArchive
import app.shenryu.data.backup.BackupDecoder
import app.shenryu.data.backup.BackupImportOptions
import app.shenryu.data.backup.BackupImportProgress
import app.shenryu.data.backup.BackupImportResult
import app.shenryu.data.backup.BackupImporter
import app.shenryu.data.backup.BackupPreview
import app.shenryu.data.metadata.AppUpdater
import app.shenryu.data.repository.AuthRepository
import app.shenryu.data.repository.TrackerSyncManager
import app.shenryu.data.repository.TrackerSyncResult
import app.shenryu.worker.BackupRestoreCoordinator
import app.shenryu.worker.LibraryReleaseChecker
import app.shenryu.ui.theme.shenryuColors
import app.shenryu.worker.VideoDownloadHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

@OptIn(UnstableApi::class)
@Composable
fun MoreScreen(
    onOpenLibrary: () -> Unit,
    onOpenUserList: (userId: Int, username: String, isAnime: Boolean) -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFaq: () -> Unit,
    authRepository: AuthRepository = koinInject(),
    settingsStore: SettingsStore = koinInject(),
    localLibraryStore: LocalLibraryStore = koinInject(),
    backupDecoder: BackupDecoder = koinInject(),
    backupImporter: BackupImporter = koinInject(),
    backupRestoreCoordinator: BackupRestoreCoordinator = koinInject(),
    trackerSyncManager: TrackerSyncManager = koinInject(),
    appUpdater: AppUpdater = koinInject(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val loggedIn by authRepository.isAnilistLoggedIn.collectAsStateWithLifecycle(initialValue = false)
    val user by authRepository.userProfile.collectAsStateWithLifecycle()
    val malUser by authRepository.malUser.collectAsStateWithLifecycle()
    val ui by settingsStore.uiSettings.collectAsStateWithLifecycle(initialValue = UiSettings())
    val general by settingsStore.generalSettings.collectAsStateWithLifecycle(initialValue = AppGeneralSettings())
    val localLibState by localLibraryStore.stateFlow.collectAsStateWithLifecycle(initialValue = LocalLibraryState())
    val malConnected by authRepository.isMalLoggedIn.collectAsStateWithLifecycle(initialValue = false)
    val pendingSyncCount by trackerSyncManager.pendingSyncCountFlow.collectAsStateWithLifecycle(initialValue = 0)

    var downloads by remember {
        mutableStateOf(emptyList<Download>())
    }

    var showDownloadsDialog by remember { mutableStateOf(false) }
    var showCategoryManager by remember { mutableStateOf(false) }
    var showAccountsDialog by remember { mutableStateOf(false) }
    var isSyncingTrackers by remember { mutableStateOf(false) }
    var syncProcessed by remember { mutableIntStateOf(0) }
    var syncTotal by remember { mutableIntStateOf(0) }
    var syncTitle by remember { mutableStateOf("") }
    var syncResult by remember { mutableStateOf<TrackerSyncResult?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var foundUpdate by remember { mutableStateOf<AppUpdater.UpdateRelease?>(null) }
    var whatsNewRelease by remember { mutableStateOf<AppUpdater.UpdateRelease?>(null) }

    var pendingArchive by remember { mutableStateOf<BackupArchive?>(null) }
    var pendingArchiveBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingPreview by remember { mutableStateOf<BackupPreview?>(null) }
    var hideRunningRestoreDialog by remember { mutableStateOf(false) }
    val restoreState by backupRestoreCoordinator.state.collectAsState()
    var pendingRestoreLaunch by remember { mutableStateOf<(() -> Unit)?>(null) }
    val backupNotificationRequester = rememberNotificationPermissionRequester { _ ->
        pendingRestoreLaunch?.invoke()
        pendingRestoreLaunch = null
    }

    LaunchedEffect(showDownloadsDialog) {
        downloads = withContext(Dispatchers.IO) { VideoDownloadHelper.listDownloads(context) }
        while (showDownloadsDialog) {
            delay(1_000L)
            downloads = withContext(Dispatchers.IO) { VideoDownloadHelper.listDownloads(context) }
        }
    }

    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val decoded = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = backupDecoder.readBytes(uri)
                    bytes to backupDecoder.decodeBytes(bytes)
                }
            }
            decoded.onSuccess { (bytes, archive) ->
                pendingArchiveBytes = bytes
                pendingArchive = archive
                pendingPreview = BackupPreview.fromArchive(archive)
                hideRunningRestoreDialog = false
                backupRestoreCoordinator.clearResult()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Unable to read backup file", Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header matching Stitch More & Account Hub
        Surface(
            color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.shenryuColors.dragonGold),
                    )
                    Text(
                        text = "More",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.shenryuColors.monoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 14.dp,
                bottom = ShenryuNavClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            // Account Hero Card (#FFFBF5 / Sumi)
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape),
                            ) {
                                if (user?.avatar != null) {
                                    ShenryuImage(
                                        url = user?.avatar,
                                        contentDescription = user?.username,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = "Guest",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = user?.username ?: "Guest Reader",
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (loggedIn && user != null) {
                                        Surface(
                                            onClick = { onOpenUserList(user!!.id, user!!.username, true) },
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text("My Lists", style = MaterialTheme.typography.labelSmall)
                                                Icon(
                                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TrackerStatusChip(
                                        label = "AniList",
                                        connected = loggedIn,
                                        dotColor = if (loggedIn) MaterialTheme.shenryuColors.statusWatching else MaterialTheme.colorScheme.outline,
                                    )
                                    TrackerStatusChip(
                                        label = "MAL",
                                        connected = malUser != null,
                                        dotColor = if (malUser != null) MaterialTheme.shenryuColors.statusWatching else MaterialTheme.colorScheme.outline,
                                    )
                                }
                            }
                        }

                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AccountStatTile(
                                label = "Episodes",
                                value = "${user?.episodesWatched ?: 0}",
                                modifier = Modifier.weight(1f),
                            )
                            AccountStatTile(
                                label = "Chapters",
                                value = "${user?.chaptersRead ?: 0}",
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (loggedIn) "Manage tracker connections" else "Sign in to sync watch & read history",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        if (!loggedIn) {
                                            authRepository.launchAnilistLogin(context)
                                        } else {
                                            showAccountsDialog = true
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddLink,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (!loggedIn) "Connect AniList" else if (malUser == null) "Connect MAL" else "Manage",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }

            // Quick Toggles Card
            item {
                MoreGroupCard {
                    MoreSwitchRow(
                        icon = Icons.Rounded.CloudOff,
                        title = "Downloaded Only",
                        subtitle = "Prioritize offline cached items in Library",
                        checked = ui.downloadedOnly,
                        onCheckedChange = { v ->
                            scope.launch { settingsStore.updateUiSettings { it.copy(downloadedOnly = v) } }
                        },
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    MoreSwitchRow(
                        icon = Icons.Rounded.VisibilityOff,
                        title = "Incognito Mode",
                        subtitle = "Pause local watch & reading history updates",
                        checked = ui.incognitoMode,
                        onCheckedChange = { v ->
                            scope.launch { settingsStore.updateUiSettings { it.copy(incognitoMode = v) } }
                        },
                    )
                }
            }

            // Group 1: Library Tools
            item {
                MoreGroupCard {
                    MoreNavRow(
                        icon = Icons.Rounded.DownloadForOffline,
                        title = "Downloads",
                        subtitle = if (downloads.isEmpty()) "No downloaded episodes" else "${downloads.size} episode(s) in queue",
                        badgeText = if (downloads.isNotEmpty()) "${downloads.size}" else null,
                        onClick = { showDownloadsDialog = true },
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    MoreNavRow(
                        icon = Icons.AutoMirrored.Rounded.Label,
                        title = "Categories",
                        subtitle = "${localLibState.customCategories.size} custom • Reorder Library tabs",
                        onClick = { showCategoryManager = true },
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    MoreNavRow(
                        icon = Icons.Rounded.Extension,
                        title = "Extensions & Repos",
                        subtitle = "Install & manage external sources",
                        onClick = onOpenExtensions,
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    MoreNavRow(
                        icon = Icons.Rounded.SettingsBackupRestore,
                        title = if (restoreState.isRunning) "Backup Restore Running..." else "Backup & Restore",
                        subtitle = restoreState.progress?.let { prog ->
                            if (restoreState.isRunning) {
                                "Restoring in background (${prog.processed}/${prog.total}): ${prog.currentTitle}"
                            } else {
                                null
                            }
                        } ?: ".tachibk / .proto.gz (${localLibState.entries.size} local entries)",
                        onClick = {
                            if (restoreState.isRunning) {
                                hideRunningRestoreDialog = false
                            } else {
                                backupPicker.launch(arrayOf("*/*"))
                            }
                        },
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    MoreSwitchRow(
                        icon = Icons.Rounded.Sync,
                        title = "Auto-Sync on Login",
                        subtitle = "Retry pending edits for each connected account",
                        checked = general.autoSyncTrackersOnLogin,
                        onCheckedChange = { v ->
                            scope.launch { settingsStore.updateGeneralSettings { it.copy(autoSyncTrackersOnLogin = v) } }
                        },
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    MoreNavRow(
                        icon = Icons.Rounded.Sync,
                        title = "Retry queued tracker uploads",
                        subtitle = if (pendingSyncCount > 0) "$pendingSyncCount pending upload" else "No queued uploads",
                        badgeText = if (pendingSyncCount > 0) "$pendingSyncCount" else null,
                        onClick = {
                            if (!loggedIn && !malConnected) {
                                Toast.makeText(context, "Connect a tracker to sync your library", Toast.LENGTH_SHORT).show()
                                authRepository.launchAnilistLogin(context)
                            } else if (!isSyncingTrackers) {
                                isSyncingTrackers = true
                                syncProcessed = 0
                                syncTotal = 0
                                syncTitle = ""
                                syncResult = null
                                scope.launch {
                                    syncResult = trackerSyncManager.syncToTrackers(
                                        onProgress = { p, t, title ->
                                            syncProcessed = p
                                            syncTotal = t
                                            syncTitle = title
                                        },
                                    )
                                    isSyncingTrackers = false
                                }
                            }
                        },
                    )
                }
            }

            // Group 2: Preferences & Support
            item {
                MoreGroupCard {
                    MoreNavRow(
                        icon = Icons.Rounded.Settings,
                        title = "Settings",
                        subtitle = "Theme, Player, Manga & Novel Readers",
                        onClick = onOpenSettings,
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    MoreNavRow(
                        icon = Icons.Rounded.SystemUpdate,
                        title = if (checkingUpdate) "Checking for Updates..." else "Check for Updates",
                        subtitle = "Installed v${BuildConfig.VERSION_NAME}",
                        onClick = {
                            if (!checkingUpdate) {
                                scope.launch {
                                    checkingUpdate = true
                                    val update = appUpdater.checkForUpdate(BuildConfig.VERSION_NAME)
                                    checkingUpdate = false
                                    if (update != null) {
                                        foundUpdate = update
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "SHENRYU v${BuildConfig.VERSION_NAME} is up to date",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                        },
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    MoreNavRow(
                        icon = Icons.Rounded.SystemUpdate,
                        title = "What's New",
                        subtitle = "Release notes for v${BuildConfig.VERSION_NAME}",
                        onClick = {
                            scope.launch {
                                whatsNewRelease = appUpdater.getCurrentVersionChangelog(BuildConfig.VERSION_NAME)
                            }
                        },
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    MoreNavRow(
                        icon = Icons.AutoMirrored.Rounded.HelpOutline,
                        title = "Help & FAQ",
                        onClick = onOpenFaq,
                    )
                }
            }
        }
    }

    if (isSyncingTrackers || syncResult != null) {
        AlertDialog(
            onDismissRequest = { if (!isSyncingTrackers) syncResult = null },
            title = { Text(if (isSyncingTrackers) "Syncing Library..." else "Tracker Sync Complete") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val res = syncResult
                    if (isSyncingTrackers) {
                        val frac = if (syncTotal > 0) syncProcessed.toFloat() / syncTotal else 0f
                        LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                        Text(
                            text = if (syncTotal > 0) "Syncing $syncProcessed / $syncTotal: $syncTitle" else "Preparing entries...",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else if (res != null) {
                        Text("Synced: ${res.synced}\nUp to date: ${res.upToDate}\nSkipped: ${res.skipped}")
                    }
                }
            },
            confirmButton = {
                if (!isSyncingTrackers) {
                    Button(onClick = { syncResult = null }) { Text("Done") }
                }
            },
        )
    }

    if (showCategoryManager) {
        CategoryManagerDialog(
            localLibraryStore = localLibraryStore,
            onDismiss = { showCategoryManager = false },
        )
    }

    if (showAccountsDialog) {
        AlertDialog(
            onDismissRequest = { showAccountsDialog = false },
            title = { Text("Tracker Connections") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("AniList", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = user?.username ?: if (loggedIn) "Connected" else "Not signed in",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (loggedIn) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch { authRepository.logoutAnilist() }
                                        showAccountsDialog = false
                                    },
                                    shape = CircleShape,
                                ) { Text("Sign Out") }
                            } else {
                                Button(
                                    onClick = {
                                        showAccountsDialog = false
                                        authRepository.launchAnilistLogin(context)
                                    },
                                    shape = CircleShape,
                                ) { Text("Connect") }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("MyAnimeList", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = malUser?.name ?: "Not signed in",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (malUser != null) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch { authRepository.logoutMal() }
                                        showAccountsDialog = false
                                    },
                                    shape = CircleShape,
                                ) { Text("Sign Out") }
                            } else {
                                Button(
                                    onClick = {
                                        showAccountsDialog = false
                                        scope.launch { authRepository.launchMalLogin(context) }
                                    },
                                    shape = CircleShape,
                                ) { Text("Connect") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAccountsDialog = false }) { Text("Close") }
            },
        )
    }

    if (showDownloadsDialog) {
        AlertDialog(
            onDismissRequest = { showDownloadsDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Download Queue (${downloads.size})")
                    if (downloads.isNotEmpty()) {
                        TextButton(onClick = {
                            VideoDownloadHelper.removeAllDownloads(context)
                            downloads = emptyList()
                        }) {
                            Text("Clear All", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            text = {
                if (downloads.isEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("No active or saved video downloads.")
                        Text(
                            text = "Tap the download icon inside the Video Player or open your Library to watch saved episodes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(downloads, key = { it.request.id }) { dl ->
                            val stateLabel = when (dl.state) {
                                Download.STATE_COMPLETED -> "Completed"
                                Download.STATE_DOWNLOADING -> "Downloading"
                                Download.STATE_STOPPED -> "Paused"
                                Download.STATE_QUEUED -> "Queued"
                                Download.STATE_FAILED -> "Failed"
                                Download.STATE_REMOVING -> "Removing"
                                else -> "Pending"
                            }
                            val pct = dl.percentDownloaded.toInt().coerceIn(0, 100)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = VideoDownloadHelper.label(dl.request) + if (dl.request.id.endsWith(":caption")) " • Subtitles" else "",
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "$stateLabel · $pct%",
                                                style = MaterialTheme.shenryuColors.monoStyle,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (dl.state == Download.STATE_COMPLETED && !dl.request.id.endsWith(":caption")) {
                                            VideoDownloadHelper.session(dl.request)?.let { session ->
                                                TextButton(onClick = {
                                                    scope.launch {
                                                        session.open(context, app.shenryu.feature.player.VideoPlayerActivity::class.java)
                                                    }
                                                }) { Text("Play") }
                                            }
                                        }
                                        if (dl.state != Download.STATE_COMPLETED && dl.state != Download.STATE_REMOVING) {
                                            val isPaused = dl.state == Download.STATE_STOPPED || dl.state == Download.STATE_FAILED
                                            IconButton(
                                                onClick = {
                                                    if (isPaused) VideoDownloadHelper.resumeDownload(context, dl.request.id)
                                                    else VideoDownloadHelper.pauseDownload(context, dl.request.id)
                                                },
                                                modifier = Modifier.size(32.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                                    contentDescription = if (isPaused) "Resume" else "Pause",
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                VideoDownloadHelper.removeDownload(context, dl.request.id)
                                                downloads = downloads.filterNot { it.request.id == dl.request.id }
                                            },
                                            modifier = Modifier.size(32.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = "Delete download",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    if (dl.state == Download.STATE_DOWNLOADING || dl.state == Download.STATE_QUEUED) {
                                        LinearProgressIndicator(
                                            progress = { (pct / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDownloadsDialog = false }) { Text("Close") }
            },
        )
    }

    whatsNewRelease?.let { rel ->
        WhatsNewDialog(
            release = rel,
            onDismiss = { whatsNewRelease = null },
        )
    }

    foundUpdate?.let { release ->
        UpdateAvailableDialog(
            release = release,
            appUpdater = appUpdater,
            onDismiss = { foundUpdate = null },
        )
    }

    if (pendingPreview != null && pendingArchive != null) {
        val p = pendingPreview!!
        val archive = pendingArchive!!
        var syncTrackers by remember(p) { mutableStateOf(false) }
        var onlyFavorites by remember(p) { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = {
                pendingPreview = null
                pendingArchive = null
                pendingArchiveBytes = null
            },
            title = { Text("Restore Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val shownManga = if (onlyFavorites) p.libraryMangaCount else p.mangaCount
                    val shownAnime = if (onlyFavorites) p.libraryAnimeCount else p.animeCount
                    val shownChapters = if (onlyFavorites) p.libraryReadChaptersCount else p.readChaptersCount
                    val shownEpisodes = if (onlyFavorites) p.libraryWatchedEpisodesCount else p.watchedEpisodesCount
                    Text("Manga: $shownManga ($shownChapters read) • Total in file: ${p.mangaCount}")
                    Text("Anime: $shownAnime ($shownEpisodes watched) • Total in file: ${p.animeCount}")
                    Text("Repositories: ${p.repoCount} • Categories: ${p.categoryCount}")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Library items only (exclude history-only)",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = onlyFavorites, onCheckedChange = { onlyFavorites = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Sync verified tracker IDs to connected accounts",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = syncTrackers, onCheckedChange = { syncTrackers = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val rawBytes = pendingArchiveBytes
                        val launchRestore = {
                            backupRestoreCoordinator.startRestore(
                                archive = archive,
                                rawBytes = rawBytes,
                                options = BackupImportOptions(
                                    syncToTrackers = syncTrackers,
                                    onlyFavorites = onlyFavorites,
                                ),
                            )
                            pendingPreview = null
                            pendingArchive = null
                            pendingArchiveBytes = null
                            hideRunningRestoreDialog = false
                        }
                        if (!LibraryReleaseChecker.hasNotificationPermission(context)) {
                            pendingRestoreLaunch = launchRestore
                            backupNotificationRequester()
                        } else {
                            launchRestore()
                        }
                    },
                ) {
                    Text("Import")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        pendingPreview = null
                        pendingArchive = null
                        pendingArchiveBytes = null
                    },
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    if (restoreState.isRunning && !hideRunningRestoreDialog) {
        val prog = restoreState.progress
        AlertDialog(
            onDismissRequest = { hideRunningRestoreDialog = true },
            title = { Text("Restoring Backup...") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearProgressIndicator(
                        progress = {
                            if (prog != null && prog.total > 0) prog.processed.toFloat() / prog.total else 0f
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = if (prog != null && prog.total > 0) {
                            "${prog.processed}/${prog.total}: ${prog.currentTitle}"
                        } else {
                            "Preparing backup restore..."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "Continues in the background and notification shade if you leave this screen.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { hideRunningRestoreDialog = true }) {
                    Text("Run in Background")
                }
            },
        )
    }

    restoreState.result?.let { res ->
        AlertDialog(
            onDismissRequest = { backupRestoreCoordinator.clearResult() },
            title = { Text("Backup Restored") },
            text = {
                Text(
                    "Synced to trackers: ${res.syncedToTrackers}\n" +
                        "Saved locally: ${res.matchedLocally}\n" +
                        "Repos added: ${res.reposAdded}\n" +
                        "Skipped: ${res.skippedOrFailed}",
                )
            },
            confirmButton = {
                TextButton(onClick = { backupRestoreCoordinator.clearResult() }) { Text("Done") }
            },
        )
    }

    restoreState.error?.let { err ->
        AlertDialog(
            onDismissRequest = { backupRestoreCoordinator.clearResult() },
            title = { Text("Backup Restore Failed") },
            text = { Text(err) },
            confirmButton = {
                TextButton(onClick = { backupRestoreCoordinator.clearResult() }) { Text("Dismiss") }
            },
        )
    }
}

@Composable
private fun TrackerStatusChip(
    label: String,
    connected: Boolean,
    dotColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (connected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (connected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.shenryuColors.monoStyle,
                color = if (connected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun AccountStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.shenryuColors.monoStyle,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun MoreGroupCard(
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(content = content)
    }
}

@Composable
private fun MoreSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun MoreNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!badgeText.isNullOrBlank()) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.shenryuColors.dragonGold,
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.shenryuColors.monoStyle,
                    color = Color(0xFF14120E),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}
