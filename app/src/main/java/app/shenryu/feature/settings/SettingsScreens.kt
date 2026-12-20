package app.shenryu.feature.settings

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shenryu.BuildConfig
import app.shenryu.MainActivity
import app.shenryu.R
import app.shenryu.core.network.DnsProvider
import app.shenryu.core.network.NetworkManager
import app.shenryu.core.storage.AppGeneralSettings
import app.shenryu.core.storage.CurrentNovelReaderSettings
import app.shenryu.core.storage.CurrentReaderSettings.Directions
import app.shenryu.core.storage.CurrentReaderSettings.DualPageModes
import app.shenryu.core.storage.CurrentReaderSettings.Layouts
import app.shenryu.core.storage.NovelReaderSettings
import app.shenryu.core.storage.PlayerSettings
import app.shenryu.core.storage.ReaderSettings
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.TitleLanguage
import app.shenryu.core.storage.UiSettings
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
import app.shenryu.parsers.base.SourceRegistry
import app.shenryu.ui.theme.AntiqueGold
import app.shenryu.ui.theme.DragonGold
import app.shenryu.ui.theme.ParchmentCream
import app.shenryu.ui.theme.SumiInk
import app.shenryu.ui.theme.shenryuColors
import app.shenryu.worker.LibraryReleaseChecker
import app.shenryu.worker.SubscriptionManager
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import kotlin.math.roundToInt

private enum class ThemeChoice(
    val mode: Boolean?,
    val title: String,
    val badge: String,
    val primaryFill: Color,
    val secondaryFill: Color,
    val accentColor: Color,
) {
    WASHI_LIGHT(
        mode = false,
        title = "Washi Light",
        badge = "Default",
        primaryFill = ParchmentCream,
        secondaryFill = SumiInk,
        accentColor = AntiqueGold,
    ),
    SUMI_DARK(
        mode = true,
        title = "Sumi Dark",
        badge = "Obsidian",
        primaryFill = Color(0xFF14120E),
        secondaryFill = ParchmentCream,
        accentColor = DragonGold,
    ),
    FOLLOW_SYSTEM(
        mode = null,
        title = "System",
        badge = "Auto",
        primaryFill = ParchmentCream,
        secondaryFill = Color(0xFF14120E),
        accentColor = DragonGold,
    ),
}

private fun themeModeLabel(mode: Boolean?): String = when (mode) {
    false -> "Washi Light (Default)"
    true -> "Sumi Dark"
    null -> "Follow System"
}

private suspend fun applyThemeAndRestart(
    context: Context,
    settingsStore: SettingsStore,
    targetMode: Boolean?,
) {
    settingsStore.updateUiSettings { it.copy(darkMode = targetMode) }
    MainActivity.applyAppNightMode(context, targetMode)
    val restartIntent = Intent(context, MainActivity.targetActivityClass(targetMode)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
    context.startActivity(restartIntent)
    (context as? Activity)?.finishAffinity()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenUiSettings: () -> Unit,
    onOpenPlayerSettings: () -> Unit,
    onOpenReaderSettings: () -> Unit,
    onOpenNovelSettings: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenFaq: () -> Unit,
    settingsStore: SettingsStore = koinInject(),
    networkManager: NetworkManager = koinInject(),
    authRepository: AuthRepository = koinInject(),
    sourceRegistry: SourceRegistry = koinInject(),
    appUpdater: AppUpdater = koinInject(),
    backupDecoder: BackupDecoder = koinInject(),
    backupImporter: BackupImporter = koinInject(),
    backupRestoreCoordinator: BackupRestoreCoordinator = koinInject(),
    trackerSyncManager: TrackerSyncManager = koinInject(),
    libraryReleaseChecker: LibraryReleaseChecker = koinInject(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val general by settingsStore.generalSettings.collectAsStateWithLifecycle(initialValue = AppGeneralSettings())
    val uiSettings by settingsStore.uiSettings.collectAsStateWithLifecycle(initialValue = UiSettings())
    val discordUser by authRepository.discordUser.collectAsStateWithLifecycle()
    val isAnilistLoggedIn by authRepository.isAnilistLoggedIn.collectAsStateWithLifecycle(initialValue = false)
    val pendingSyncCount by trackerSyncManager.pendingSyncCountFlow.collectAsStateWithLifecycle(initialValue = 0)
    val requestNotificationPermission = rememberNotificationPermissionRequester { granted ->
        if (!granted) {
            Toast.makeText(context, "Allow notifications in system settings to receive release alerts", Toast.LENGTH_SHORT).show()
        }
    }

    val isDark = uiSettings.darkMode ?: isSystemInDarkTheme()
    val extended = MaterialTheme.shenryuColors
    val crestRes = if (isDark) R.drawable.ic_launcher_artwork_dark else R.drawable.ic_launcher_artwork

    var showDnsDialog by remember { mutableStateOf(false) }
    var showDiscordDialog by remember { mutableStateOf(false) }
    var showTitleLangDialog by remember { mutableStateOf(false) }
    var showIntervalDialog by remember { mutableStateOf(false) }
    var pendingThemeMode by remember { mutableStateOf<Boolean?>(null) }
    var showThemeWarning by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<AppUpdater.UpdateRelease?>(null) }
    var whatsNewInfo by remember { mutableStateOf<AppUpdater.UpdateRelease?>(null) }
    var decodedBackup by remember { mutableStateOf<BackupArchive?>(null) }
    var decodedBackupRawBytes by remember { mutableStateOf<ByteArray?>(null) }
    var backupPreview by remember { mutableStateOf<BackupPreview?>(null) }
    var hideRunningBackupDialog by remember { mutableStateOf(false) }
    var backupError by remember { mutableStateOf<String?>(null) }
    val restoreState by backupRestoreCoordinator.state.collectAsState()
    var pendingBackupRestoreAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val backupNotificationRequester = rememberNotificationPermissionRequester { _ ->
        pendingBackupRestoreAction?.invoke()
        pendingBackupRestoreAction = null
    }
    var isSyncingTrackers by remember { mutableStateOf(false) }
    var trackerSyncProcessed by remember { mutableStateOf(0) }
    var trackerSyncTotal by remember { mutableStateOf(0) }
    var trackerSyncTitle by remember { mutableStateOf("") }
    var trackerSyncResult by remember { mutableStateOf<TrackerSyncResult?>(null) }
    var isCheckingReleases by remember { mutableStateOf(false) }

    val backupPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = backupDecoder.readBytes(uri)
                    bytes to backupDecoder.decodeBytes(bytes)
                }
            }.onSuccess { (bytes, archive) ->
                decodedBackupRawBytes = bytes
                decodedBackup = archive
                backupPreview = BackupPreview.fromArchive(archive)
                hideRunningBackupDialog = false
                backupRestoreCoordinator.clearResult()
                backupError = null
            }.onFailure { err ->
                backupError = err.message ?: "Failed to decode backup file"
                Toast.makeText(context, backupError, Toast.LENGTH_LONG).show()
            }
        }
    }

    fun requestThemeChange(mode: Boolean?) {
        if (mode == uiSettings.darkMode) return
        pendingThemeMode = mode
        showThemeWarning = true
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    )
                },
                navigationIcon = {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(40.dp),
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                // Hero Appearance & Theme card with live crest and quick theme switcher
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, extended.dragonGold.copy(alpha = 0.35f)),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isDark) Color(0xFF0E0B08) else Color(0xFFFBF2E6),
                                border = BorderStroke(1.25.dp, extended.dragonGold.copy(alpha = 0.6f)),
                                modifier = Modifier.size(54.dp),
                            ) {
                                Image(
                                    painter = painterResource(id = crestRes),
                                    contentDescription = "SHENRYU Crest",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(3.dp)
                                        .clip(CircleShape),
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "App Theme & Icon",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    text = "Active: ${themeModeLabel(uiSettings.darkMode)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = extended.dragonGold.copy(alpha = 0.16f),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Palette,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(8.dp).size(20.dp),
                                )
                            }
                        }

                        ThemeSelectorRow(
                            currentMode = uiSettings.darkMode,
                            onSelectMode = ::requestThemeChange,
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Switching themes updates the UI, splash & app icon and restarts SHENRYU.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                val animeCount = sourceRegistry.getAnimeParsers(false).size
                val mangaCount = sourceRegistry.getMangaParsers(false).size
                SettingsGroupCard(title = "Interface, Readers & Sources") {
                    SettingsNavRow(
                        icon = Icons.Rounded.Tune,
                        title = "User Interface",
                        subtitle = "Startup tab, home sections, spotlight & animations",
                        onClick = onOpenUiSettings,
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.PlayCircle,
                        title = "Video Player",
                        subtitle = "Playback speed, subtitles, AniSkip, gestures & PiP",
                        onClick = onOpenPlayerSettings,
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        title = "Manga Reader",
                        subtitle = "Reading direction, webtoon layout & dual page",
                        onClick = onOpenReaderSettings,
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Book,
                        title = "Light Novel Reader",
                        subtitle = "EPUB flow, dark reader mode & volume keys",
                        onClick = onOpenNovelSettings,
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Extension,
                        title = "Extensions & Sources",
                        subtitle = "$animeCount Anime • $mangaCount Manga sources active",
                        onClick = onOpenExtensions,
                    )
                }
            }

            item {
                SettingsGroupCard(title = "Playback, Sync & Network") {
                    SettingsNavRow(
                        icon = Icons.Rounded.Translate,
                        title = "Title Language",
                        subtitle = general.titleLanguage.label,
                        onClick = { showTitleLangDialog = true },
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        title = "Prefer Dubbed Audio",
                        subtitle = "Select dub streams automatically when available",
                        checked = general.preferDub,
                    ) { v ->
                        scope.launch { settingsStore.updateGeneralSettings { it.copy(preferDub = v) } }
                    }
                    SettingsDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.PlayArrow,
                        title = "Continue Media on Launch",
                        subtitle = "Resume recent anime or manga quicker from Home",
                        checked = general.continueMedia,
                    ) { v ->
                        scope.launch { settingsStore.updateGeneralSettings { it.copy(continueMedia = v) } }
                    }
                    SettingsDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.VerifiedUser,
                        title = "Recently Updated (My List Only)",
                        subtitle = "Filter Home feed updates to entries in your lists",
                        checked = general.recentlyListOnly,
                    ) { v ->
                        scope.launch { settingsStore.updateGeneralSettings { it.copy(recentlyListOnly = v) } }
                    }
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Dns,
                        title = "DNS-over-HTTPS",
                        subtitle = DnsProvider.fromId(general.dnsProvider).label,
                        onClick = { showDnsDialog = true },
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Person,
                        title = "Discord Rich Presence",
                        subtitle = discordUser?.username ?: "Not connected (tap to configure token)",
                        onClick = { showDiscordDialog = true },
                    )
                }
            }

            item {
                SettingsGroupCard(title = "Backup & Tracker Sync") {
                    SettingsNavRow(
                        icon = Icons.Rounded.Restore,
                        title = if (restoreState.isRunning) {
                            "Backup Restore Running..."
                        } else {
                            "Import Backup (.tachibk / .proto.gz)"
                        },
                        subtitle = restoreState.progress?.let { prog ->
                            if (restoreState.isRunning) {
                                "Restoring in background (${prog.processed}/${prog.total}): ${prog.currentTitle}"
                            } else {
                                null
                            }
                        } ?: "Restore read chapters, watched episodes, progress & repos into Room",
                        onClick = {
                            if (restoreState.isRunning) {
                                hideRunningBackupDialog = false
                            } else {
                                backupPickerLauncher.launch(arrayOf("*/*"))
                            }
                        },
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Sync,
                        title = "Auto-sync restored/offline data on login",
                        subtitle = "Upload pending backup or offline entries when AniList connects",
                        checked = general.autoSyncTrackersOnLogin,
                    ) { v ->
                        scope.launch { settingsStore.updateGeneralSettings { it.copy(autoSyncTrackersOnLogin = v) } }
                    }
                    SettingsDivider()
                    val lastSyncText = if (general.lastTrackerSyncMs > 0L) {
                        "Last synced: ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(general.lastTrackerSyncMs))}"
                    } else {
                        "Not synced yet"
                    }
                    SettingsNavRow(
                        icon = Icons.Rounded.Sync,
                        title = "Sync Library to AniList & MAL Now",
                        subtitle = if (pendingSyncCount > 0) {
                            "$pendingSyncCount pending • $lastSyncText"
                        } else {
                            "All caught up • $lastSyncText"
                        },
                        onClick = {
                            if (!isAnilistLoggedIn) {
                                Toast.makeText(context, "Connect AniList first to sync your library", Toast.LENGTH_SHORT).show()
                                authRepository.launchAnilistLogin(context)
                            } else if (!isSyncingTrackers) {
                                isSyncingTrackers = true
                                trackerSyncProcessed = 0
                                trackerSyncTotal = 0
                                trackerSyncTitle = ""
                                trackerSyncResult = null
                                scope.launch {
                                    trackerSyncResult = trackerSyncManager.syncToTrackers(
                                        onlyPending = pendingSyncCount > 0,
                                        onProgress = { p, t, title ->
                                            trackerSyncProcessed = p
                                            trackerSyncTotal = t
                                            trackerSyncTitle = title
                                        },
                                    )
                                    isSyncingTrackers = false
                                }
                            }
                        },
                    )
                }
            }

            item {
                SettingsGroupCard(title = "Notifications, Subscriptions & Updates") {
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Notifications,
                        title = "Library Release Notifications",
                        subtitle = "Local alerts when Anime episodes or Manga chapters release in your Library",
                        checked = general.notifyLibraryUpdates,
                    ) { v ->
                        if (v) requestNotificationPermission()
                        scope.launch {
                            settingsStore.updateGeneralSettings { it.copy(notifyLibraryUpdates = v) }
                            val enabled = v || general.subscriptionCheckingNotifications
                            SubscriptionManager.schedule(context, if (enabled) general.subscriptionTimeIndex else 0)
                        }
                    }
                    SettingsDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Notifications,
                        title = "Subscription Notifications",
                        subtitle = "Notify for subscribed source releases",
                        checked = general.subscriptionCheckingNotifications,
                    ) { v ->
                        if (v) requestNotificationPermission()
                        scope.launch {
                            settingsStore.updateGeneralSettings { it.copy(subscriptionCheckingNotifications = v) }
                            val enabled = v || general.notifyLibraryUpdates
                            SubscriptionManager.schedule(context, if (enabled) general.subscriptionTimeIndex else 0)
                        }
                    }
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Schedule,
                        title = "Release Check Interval",
                        subtitle = SubscriptionManager.intervalLabel(general.subscriptionTimeIndex),
                        onClick = { showIntervalDialog = true },
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Refresh,
                        title = if (isCheckingReleases) "Checking Releases..." else "Check for New Releases Now",
                        subtitle = "Poll library & saved sources for newly released chapters & episodes",
                        onClick = {
                            if (!isCheckingReleases) {
                                requestNotificationPermission()
                                isCheckingReleases = true
                                scope.launch {
                                    val summary = runCatching {
                                        withContext(Dispatchers.IO) { libraryReleaseChecker.checkAllReleases(postNotifications = true) }
                                    }.getOrNull()
                                    isCheckingReleases = false
                                    val msg = if (summary != null) {
                                        "Checked ${summary.checkedCount} titles • ${summary.notificationsPosted} new release alert(s)"
                                    } else {
                                        "Release check failed"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.SystemUpdate,
                        title = "Auto-Check App Updates",
                        subtitle = "Check GitHub releases periodically in background",
                        checked = general.checkUpdate,
                    ) { v ->
                        scope.launch { settingsStore.updateGeneralSettings { it.copy(checkUpdate = v) } }
                    }
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Download,
                        title = "Check for Updates",
                        subtitle = "Verify installed version (v${BuildConfig.VERSION_NAME}) against GitHub releases",
                        onClick = {
                            scope.launch {
                                val rel = appUpdater.checkForUpdate(BuildConfig.VERSION_NAME)
                                if (rel != null) updateInfo = rel
                                else Toast.makeText(context, "SHENRYU is up to date", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.SystemUpdate,
                        title = "What's New",
                        subtitle = "View release notes for v${BuildConfig.VERSION_NAME}",
                        onClick = {
                            scope.launch {
                                whatsNewInfo = appUpdater.getCurrentVersionChangelog(BuildConfig.VERSION_NAME)
                            }
                        },
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.DeleteSweep,
                        title = "Clear Image & HTTP Cache",
                        subtitle = "Free temporary image and API disk cache",
                        onClick = {
                            context.cacheDir.deleteRecursively()
                            Toast.makeText(context, "Cache cleared", Toast.LENGTH_SHORT).show()
                        },
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        icon = Icons.AutoMirrored.Rounded.HelpOutline,
                        title = "FAQ & Help",
                        subtitle = "Extensions, 18+ filters, MAL sync & local novels",
                        onClick = onOpenFaq,
                    )
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .combinedClickable(
                            onClick = {},
                            onLongClick = {
                                val info = """
                                    SHENRYU Version: ${BuildConfig.VERSION_NAME}
                                    Device: ${Build.BRAND} ${Build.DEVICE}
                                    Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})
                                """.trimIndent()
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Device Info", info))
                                Toast.makeText(context, "Copied device info", Toast.LENGTH_SHORT).show()
                            },
                        ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "SHENRYU v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = "Long-press to copy device & build diagnostics",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showThemeWarning) {
        ThemeRestartWarningDialog(
            targetMode = pendingThemeMode,
            onDismiss = { showThemeWarning = false },
            onConfirm = {
                val target = pendingThemeMode
                showThemeWarning = false
                scope.launch {
                    applyThemeAndRestart(context, settingsStore, target)
                }
            },
        )
    }

    if (showTitleLangDialog) {
        AlertDialog(
            onDismissRequest = { showTitleLangDialog = false },
            title = { Text("Title Language") },
            text = {
                Column {
                    TitleLanguage.entries.forEach { lang ->
                        ListItem(
                            headlineContent = { Text(lang.label) },
                            trailingContent = {
                                if (general.titleLanguage == lang) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Active", tint = MaterialTheme.colorScheme.primary)
                                }
                            },
                            modifier = Modifier.clickable {
                                scope.launch { settingsStore.updateGeneralSettings { it.copy(titleLanguage = lang) } }
                                showTitleLangDialog = false
                            },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTitleLangDialog = false }) { Text("Close") } },
        )
    }

    if (showIntervalDialog) {
        AlertDialog(
            onDismissRequest = { showIntervalDialog = false },
            title = { Text("Release Check Interval") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    SubscriptionManager.availableIntervals().forEach { (idx, label) ->
                        ListItem(
                            headlineContent = { Text(label) },
                            trailingContent = {
                                if (general.subscriptionTimeIndex == idx) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Active", tint = MaterialTheme.colorScheme.primary)
                                }
                            },
                            modifier = Modifier.clickable {
                                scope.launch {
                                    settingsStore.updateGeneralSettings { it.copy(subscriptionTimeIndex = idx) }
                                    val enabled = general.notifyLibraryUpdates || general.subscriptionCheckingNotifications
                                    SubscriptionManager.schedule(context, if (enabled) idx else 0)
                                }
                                showIntervalDialog = false
                            },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showIntervalDialog = false }) { Text("Close") } },
        )
    }

    if (isSyncingTrackers || trackerSyncResult != null) {
        AlertDialog(
            onDismissRequest = { if (!isSyncingTrackers) trackerSyncResult = null },
            title = { Text(if (isSyncingTrackers) "Syncing Library..." else "Sync Complete", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val res = trackerSyncResult
                    if (isSyncingTrackers) {
                        val frac = if (trackerSyncTotal > 0) trackerSyncProcessed.toFloat() / trackerSyncTotal else 0f
                        LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                        Text(
                            text = if (trackerSyncTotal > 0) {
                                "Syncing $trackerSyncProcessed / $trackerSyncTotal: $trackerSyncTitle"
                            } else {
                                "Preparing library entries..."
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else if (res != null) {
                        Text(
                            text = "Synced: ${res.synced}\nUp to date: ${res.upToDate}\nSkipped / unmatched: ${res.skipped}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                if (!isSyncingTrackers) {
                    Button(onClick = { trackerSyncResult = null }) { Text("Done") }
                }
            },
        )
    }

    if (showDnsDialog) {
        AlertDialog(
            onDismissRequest = { showDnsDialog = false },
            title = { Text("DNS-over-HTTPS") },
            text = {
                Column {
                    DnsProvider.entries.forEach { provider ->
                        ListItem(
                            headlineContent = { Text(provider.label) },
                            trailingContent = {
                                if (general.dnsProvider == provider.id) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Active", tint = MaterialTheme.colorScheme.primary)
                                }
                            },
                            modifier = Modifier.clickable {
                                scope.launch {
                                    settingsStore.updateGeneralSettings { it.copy(dnsProvider = provider.id) }
                                    networkManager.rebuild(provider)
                                }
                                showDnsDialog = false
                            },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDnsDialog = false }) { Text("Close") } },
        )
    }

    if (showDiscordDialog) {
        var tokenInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDiscordDialog = false },
            title = { Text("Discord Rich Presence") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste your Discord token to display watching/reading status. Leave empty to disconnect.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("Discord Token") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        if (tokenInput.isBlank()) authRepository.logoutDiscord()
                        else authRepository.saveDiscordToken(tokenInput.trim())
                    }
                    showDiscordDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showDiscordDialog = false }) { Text("Cancel") } },
        )
    }

    updateInfo?.let { rel ->
        UpdateAvailableDialog(
            release = rel,
            appUpdater = appUpdater,
            onDismiss = { updateInfo = null },
        )
    }

    whatsNewInfo?.let { rel ->
        WhatsNewDialog(
            release = rel,
            onDismiss = { whatsNewInfo = null },
        )
    }

    val isImportingBackup = restoreState.isRunning
    val backupProgress = restoreState.progress
    val backupResult = restoreState.result
    val backupWorkerError = restoreState.error
    val showBackupDialog = decodedBackup != null ||
        (isImportingBackup && !hideRunningBackupDialog) ||
        backupResult != null ||
        backupWorkerError != null

    if (showBackupDialog) {
        var syncToTrackers by remember(decodedBackup) { mutableStateOf(true) }
        var importMappings by remember(decodedBackup) { mutableStateOf(true) }
        var importRepos by remember(decodedBackup) { mutableStateOf(true) }
        var onlyFavorites by remember(decodedBackup) { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = {
                if (isImportingBackup) {
                    hideRunningBackupDialog = true
                } else {
                    decodedBackup = null
                    decodedBackupRawBytes = null
                    backupPreview = null
                    backupRestoreCoordinator.clearResult()
                }
            },
            title = {
                Text(
                    when {
                        isImportingBackup -> "Importing Backup..."
                        backupResult != null -> "Import Complete"
                        backupWorkerError != null -> "Import Failed"
                        else -> "Backup Preview"
                    },
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val currentResult = backupResult
                    val preview = backupPreview
                    when {
                        isImportingBackup -> {
                            val prog = backupProgress
                            val fraction = if (prog != null && prog.total > 0) {
                                prog.processed.toFloat() / prog.total.toFloat()
                            } else {
                                0f
                            }
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = if (prog != null && prog.total > 0) {
                                    "Processing ${prog.processed} / ${prog.total}: ${prog.currentTitle}"
                                } else {
                                    "Preparing entries & repositories..."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Continues in the background and notification shade if you leave this screen.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        currentResult != null -> {
                            Text(
                                text = buildString {
                                    appendLine("Processed: ${currentResult.totalProcessed} items")
                                    appendLine("Synced to AniList / MAL: ${currentResult.syncedToTrackers}")
                                    appendLine("Matched locally: ${currentResult.matchedLocally}")
                                    appendLine("Repositories added: ${currentResult.reposAdded}")
                                    append("Unmatched / skipped: ${currentResult.skippedOrFailed}")
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        backupWorkerError != null -> {
                            Text(
                                text = backupWorkerError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        preview != null -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    BackupStatTile(
                                        label = "ANIME",
                                        value = (if (onlyFavorites) preview.libraryAnimeCount else preview.animeCount).toString(),
                                        modifier = Modifier.weight(1f),
                                    )
                                    BackupStatTile(
                                        label = "MANGA",
                                        value = (if (onlyFavorites) preview.libraryMangaCount else preview.mangaCount).toString(),
                                        modifier = Modifier.weight(1f),
                                    )
                                    BackupStatTile(
                                        label = "REPOS",
                                        value = preview.repoCount.toString(),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    BackupStatTile(
                                        label = "READ CH.",
                                        value = (if (onlyFavorites) preview.libraryReadChaptersCount else preview.readChaptersCount).toString(),
                                        modifier = Modifier.weight(1f),
                                    )
                                    BackupStatTile(
                                        label = "WATCHED EP.",
                                        value = (if (onlyFavorites) preview.libraryWatchedEpisodesCount else preview.watchedEpisodesCount).toString(),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            BackupOptionRow("Sync progress to AniList / MAL", syncToTrackers) { syncToTrackers = it }
                            BackupOptionRow("Save local history & source mappings", importMappings) { importMappings = it }
                            BackupOptionRow("Import extension repositories", importRepos) { importRepos = it }
                            BackupOptionRow("Library items only (exclude non-library history)", onlyFavorites) { onlyFavorites = it }
                        }
                    }
                }
            },
            confirmButton = {
                when {
                    isImportingBackup -> {
                        TextButton(onClick = { hideRunningBackupDialog = true }) {
                            Text("Run in Background")
                        }
                    }
                    backupResult != null || backupWorkerError != null -> {
                        Button(onClick = {
                            decodedBackup = null
                            decodedBackupRawBytes = null
                            backupPreview = null
                            backupRestoreCoordinator.clearResult()
                        }) { Text("Done") }
                    }
                    else -> {
                        Button(onClick = {
                            val archive = decodedBackup ?: return@Button
                            val rawBytes = decodedBackupRawBytes
                            val options = BackupImportOptions(
                                syncToTrackers = syncToTrackers,
                                importSourceMappings = importMappings,
                                importRepos = importRepos,
                                onlyFavorites = onlyFavorites,
                            )
                            val launchRestore = {
                                backupRestoreCoordinator.startRestore(
                                    archive = archive,
                                    rawBytes = rawBytes,
                                    options = options,
                                )
                                decodedBackup = null
                                decodedBackupRawBytes = null
                                backupPreview = null
                                hideRunningBackupDialog = false
                            }
                            if (!LibraryReleaseChecker.hasNotificationPermission(context)) {
                                pendingBackupRestoreAction = launchRestore
                                backupNotificationRequester()
                            } else {
                                launchRestore()
                            }
                        }) { Text("Start Import") }
                    }
                }
            },
            dismissButton = {
                if (!isImportingBackup && backupResult == null && backupWorkerError == null) {
                    TextButton(onClick = {
                        decodedBackup = null
                        decodedBackupRawBytes = null
                        backupPreview = null
                    }) { Text("Cancel") }
                }
            },
        )
    }
}

@Composable
private fun BackupStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val extended = MaterialTheme.shenryuColors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = extended.monoStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = label,
                style = extended.monoStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BackupOptionRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UiSettingsScreen(
    onBack: () -> Unit,
    settingsStore: SettingsStore = koinInject(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ui by settingsStore.uiSettings.collectAsStateWithLifecycle(initialValue = UiSettings())

    var pendingThemeMode by remember { mutableStateOf<Boolean?>(null) }
    var showThemeWarning by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("User Interface", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            SettingsGroupCard(title = "Theme Mode (Restarts App)") {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ThemeSelectorRow(
                        currentMode = ui.darkMode,
                        onSelectMode = { mode ->
                            if (mode != ui.darkMode) {
                                pendingThemeMode = mode
                                showThemeWarning = true
                            }
                        },
                    )
                    Text(
                        text = "Selecting a different theme updates the app colors, animated splash, and launcher icon, then restarts SHENRYU.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SettingsGroupCard(title = "Navigation & Spotlight") {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Default Startup Tab", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Library" to 0, "Updates" to 1, "Browse" to 2, "More" to 3).forEach { (label, idx) ->
                            FilterChip(
                                selected = ui.defaultStartUpTab == idx,
                                onClick = { scope.launch { settingsStore.updateUiSettings { it.copy(defaultStartUpTab = idx) } } },
                                label = { Text(label) },
                            )
                        }
                    }
                }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Compact Hero Spotlight (Small View)",
                    checked = ui.smallView,
                ) { v ->
                    scope.launch { settingsStore.updateUiSettings { it.copy(smallView = v) } }
                }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "KenBurns Banner Animations",
                    checked = ui.bannerAnimations,
                ) { v ->
                    scope.launch { settingsStore.updateUiSettings { it.copy(bannerAnimations = v) } }
                }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Layout Animations",
                    checked = ui.layoutAnimations,
                ) { v ->
                    scope.launch { settingsStore.updateUiSettings { it.copy(layoutAnimations = v) } }
                }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Show YouTube Trailer Button",
                    checked = ui.showYtButton,
                ) { v ->
                    scope.launch { settingsStore.updateUiSettings { it.copy(showYtButton = v) } }
                }
            }

            SettingsGroupCard(title = "Visible Home Sections") {
                val sectionNames = listOf(
                    "Continue Watching",
                    "Planned Anime",
                    "Favorite Anime",
                    "Continue Reading",
                    "Planned Manga",
                    "Favorite Manga",
                    "Recommended",
                )
                FlowRow(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    sectionNames.forEachIndexed { idx, name ->
                        val enabled = ui.homeLayoutShow.getOrElse(idx) { false }
                        FilterChip(
                            selected = enabled,
                            onClick = {
                                scope.launch {
                                    settingsStore.updateUiSettings { cur ->
                                        val next = cur.homeLayoutShow.toMutableList()
                                        while (next.size <= idx) next.add(false)
                                        next[idx] = !next[idx]
                                        cur.copy(homeLayoutShow = next)
                                    }
                                }
                            },
                            label = { Text(name) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showThemeWarning) {
        ThemeRestartWarningDialog(
            targetMode = pendingThemeMode,
            onDismiss = { showThemeWarning = false },
            onConfirm = {
                val target = pendingThemeMode
                showThemeWarning = false
                scope.launch {
                    applyThemeAndRestart(context, settingsStore, target)
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSettingsScreen(
    onBack: () -> Unit,
    settingsStore: SettingsStore = koinInject(),
) {
    val scope = rememberCoroutineScope()
    val p by settingsStore.playerSettings.collectAsStateWithLifecycle(initialValue = PlayerSettings())

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Player Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                SettingsGroupCard(title = "Playback & Tracking") {
                    SettingsSwitchRow(title = "Auto-Play Next Episode", checked = p.autoPlay) { v -> scope.launch { settingsStore.updatePlayerSettings { it.copy(autoPlay = v) } } }
                    SettingsDivider()
                    SettingsSwitchRow(title = "Always Continue From Last Position", checked = p.alwaysContinue) { v -> scope.launch { settingsStore.updatePlayerSettings { it.copy(alwaysContinue = v) } } }
                    SettingsDivider()
                    SettingsSwitchRow(title = "Ask Before Updating Progress", checked = p.askIndividual) { v -> scope.launch { settingsStore.updatePlayerSettings { it.copy(askIndividual = v) } } }
                    SettingsDivider()
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text("Watch Threshold: ${(p.watchPercentage * 100).roundToInt()}%", style = MaterialTheme.typography.titleSmall)
                        Slider(
                            value = p.watchPercentage,
                            onValueChange = { v -> scope.launch { settingsStore.updatePlayerSettings { it.copy(watchPercentage = v) } } },
                            valueRange = 0.5f..0.95f,
                        )
                    }
                }
            }

            item {
                SettingsGroupCard(title = "AniSkip & Controls") {
                    SettingsSwitchRow(title = "AniSkip Timestamps", checked = p.timeStampsEnabled) { v -> scope.launch { settingsStore.updatePlayerSettings { it.copy(timeStampsEnabled = v) } } }
                    SettingsDivider()
                    SettingsSwitchRow(title = "Show AniSkip Button", checked = p.showTimeStampButton) { v -> scope.launch { settingsStore.updatePlayerSettings { it.copy(showTimeStampButton = v) } } }
                    SettingsDivider()
                    SettingsSwitchRow(title = "Auto-Skip OP / ED", checked = p.autoSkipOpEd) { v -> scope.launch { settingsStore.updatePlayerSettings { it.copy(autoSkipOpEd = v) } } }
                    SettingsDivider()
                    SettingsSwitchRow(title = "Brightness / Volume Gestures", checked = p.gestures) { v -> scope.launch { settingsStore.updatePlayerSettings { it.copy(gestures = v) } } }
                    SettingsDivider()
                    SettingsSwitchRow(title = "Double-Tap Seek", checked = p.doubleTap) { v -> scope.launch { settingsStore.updatePlayerSettings { it.copy(doubleTap = v) } } }
                    SettingsDivider()
                    SettingsSwitchRow(title = "Picture-in-Picture (PiP)", checked = p.pip) { v -> scope.launch { settingsStore.updatePlayerSettings { it.copy(pip = v) } } }
                    SettingsDivider()
                    SettingsSwitchRow(title = "Cursed Speeds (up to 10x)", checked = p.cursedSpeeds) { v -> scope.launch { settingsStore.updatePlayerSettings { it.copy(cursedSpeeds = v) } } }
                }
            }

            item {
                SettingsGroupCard(title = "Subtitles") {
                    SettingsSwitchRow(title = "Subtitles Enabled", checked = p.subtitles) { v -> scope.launch { settingsStore.updatePlayerSettings { it.copy(subtitles = v) } } }
                    SettingsDivider()
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text("Subtitle Font Size: ${p.fontSize}sp", style = MaterialTheme.typography.titleSmall)
                        Slider(
                            value = p.fontSize.toFloat(),
                            onValueChange = { v -> scope.launch { settingsStore.updatePlayerSettings { it.copy(fontSize = v.roundToInt()) } } },
                            valueRange = 12f..32f,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReaderSettingsScreen(
    onBack: () -> Unit,
    settingsStore: SettingsStore = koinInject(),
) {
    val scope = rememberCoroutineScope()
    val r by settingsStore.readerSettings.collectAsStateWithLifecycle(initialValue = ReaderSettings())

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Manga Reader Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                SettingsGroupCard(title = "Behavior & Display") {
                    SettingsSwitchRow(title = "Auto-Detect Webtoon (KR/CN)", checked = r.autoDetectWebtoon) { v -> scope.launch { settingsStore.updateReaderSettings { it.copy(autoDetectWebtoon = v) } } }
                    SettingsDivider()
                    SettingsSwitchRow(title = "Show Source Name", checked = r.showSource) { v -> scope.launch { settingsStore.updateReaderSettings { it.copy(showSource = v) } } }
                    SettingsDivider()
                    SettingsSwitchRow(title = "Show System Bars", checked = r.showSystemBars) { v -> scope.launch { settingsStore.updateReaderSettings { it.copy(showSystemBars = v) } } }
                    SettingsDivider()
                    SettingsSwitchRow(title = "Ask Before Updating Progress", checked = r.askIndividual) { v -> scope.launch { settingsStore.updateReaderSettings { it.copy(askIndividual = v) } } }
                    SettingsDivider()
                    SettingsSwitchRow(title = "Volume Keys Turn Pages", checked = r.default.volumeButtons) { v -> scope.launch { settingsStore.updateReaderSettings { it.copy(default = it.default.copy(volumeButtons = v)) } } }
                    SettingsDivider()
                    SettingsSwitchRow(title = "Keep Screen On", checked = r.default.keepScreenOn) { v -> scope.launch { settingsStore.updateReaderSettings { it.copy(default = it.default.copy(keepScreenOn = v)) } } }
                }
            }

            item {
                SettingsGroupCard(title = "Layout & Paging Defaults") {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Default Layout", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Layouts.entries.forEach { l ->
                                FilterChip(
                                    selected = r.default.layout == l,
                                    onClick = { scope.launch { settingsStore.updateReaderSettings { it.copy(default = it.default.copy(layout = l)) } } },
                                    label = { Text(l.name.replace('_', ' ')) },
                                )
                            }
                        }
                        Text("Default Direction", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Directions.entries.forEach { d ->
                                FilterChip(
                                    selected = r.default.direction == d,
                                    onClick = { scope.launch { settingsStore.updateReaderSettings { it.copy(default = it.default.copy(direction = d)) } } },
                                    label = { Text(d.name.replace('_', ' ')) },
                                )
                            }
                        }
                        Text("Default Dual Page Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DualPageModes.entries.forEach { m ->
                                FilterChip(
                                    selected = r.default.dualPageMode == m,
                                    onClick = { scope.launch { settingsStore.updateReaderSettings { it.copy(default = it.default.copy(dualPageMode = m)) } } },
                                    label = { Text(m.name) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovelSettingsScreen(
    onBack: () -> Unit,
    settingsStore: SettingsStore = koinInject(),
) {
    val scope = rememberCoroutineScope()
    val n by settingsStore.novelReaderSettings.collectAsStateWithLifecycle(initialValue = NovelReaderSettings())

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Novel Reader Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SettingsGroupCard(title = "EPUB & Light Novel Preferences") {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Default Layout", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CurrentNovelReaderSettings.Layouts.entries.forEach { l ->
                            FilterChip(
                                selected = n.default.layout == l,
                                onClick = { scope.launch { settingsStore.updateNovelReaderSettings { it.copy(default = it.default.copy(layout = l)) } } },
                                label = { Text(l.label) },
                            )
                        }
                    }
                }
                SettingsDivider()
                SettingsSwitchRow(title = "Dark Theme Default", checked = n.default.useDarkTheme) { v ->
                    scope.launch { settingsStore.updateNovelReaderSettings { it.copy(default = it.default.copy(useDarkTheme = v)) } }
                }
                SettingsDivider()
                SettingsSwitchRow(title = "Keep Screen On", checked = n.default.keepScreenOn) { v ->
                    scope.launch { settingsStore.updateNovelReaderSettings { it.copy(default = it.default.copy(keepScreenOn = v)) } }
                }
                SettingsDivider()
                SettingsSwitchRow(title = "Volume Keys Navigation", checked = n.default.volumeButtons) { v ->
                    scope.launch { settingsStore.updateNovelReaderSettings { it.copy(default = it.default.copy(volumeButtons = v)) } }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FaqScreen(onBack: () -> Unit) {
    val faqs = listOf(
        "Why do Anime/Manga sources show Dummy?" to
            "SHENRYU ships only with metadata trackers and video extractors. Open Extensions & Sources to add extension repositories and install/trust your preferred sources.",
        "How do I enable 18+ content?" to
            "Enable 18+ content in your AniList account settings on anilist.co, then refresh your profile in SHENRYU.",
        "How does MAL sync work?" to
            "Once both AniList and MyAnimeList are connected in Profile / Settings, updating progress in SHENRYU syncs both lists automatically.",
        "How do I open EPUB/CBZ light novels from storage?" to
            "Tap any .epub, .fb2, .mobi, or .cbz file in your file manager and select SHENRYU.",
    )
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("FAQ", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(faqs) { (q, a) ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(q, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        Text(a, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSelectorRow(
    currentMode: Boolean?,
    onSelectMode: (Boolean?) -> Unit,
) {
    val extended = MaterialTheme.shenryuColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ThemeChoice.entries.forEach { choice ->
            val selected = currentMode == choice.mode
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                border = BorderStroke(
                    width = if (selected) 1.75.dp else 1.dp,
                    color = if (selected) extended.dragonGold else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                ),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelectMode(choice.mode) },
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.size(30.dp)) {
                            if (choice == ThemeChoice.FOLLOW_SYSTEM) {
                                drawArc(
                                    color = choice.primaryFill,
                                    startAngle = 90f,
                                    sweepAngle = 180f,
                                    useCenter = true,
                                )
                                drawArc(
                                    color = choice.secondaryFill,
                                    startAngle = -90f,
                                    sweepAngle = 180f,
                                    useCenter = true,
                                )
                            } else {
                                drawCircle(color = choice.primaryFill)
                            }
                            drawCircle(
                                color = choice.accentColor,
                                radius = size.minDimension * 0.16f,
                            )
                            drawCircle(
                                color = choice.accentColor.copy(alpha = 0.55f),
                                style = Stroke(width = 1.5.dp.toPx()),
                            )
                        }
                    }
                    Text(
                        text = choice.title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (selected) "Active" else choice.badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeRestartWarningDialog(
    targetMode: Boolean?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        },
        title = { Text("Restart App to Apply Theme?") },
        text = {
            Text(
                text = "Switching to ${themeModeLabel(targetMode)} will update the theme, splash screen, and launcher icon, and will restart SHENRYU.",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Apply & Restart")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun SettingsGroupCard(
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.shenryuColors.monoStyle.copy(
                    fontSize = 11.sp,
                    letterSpacing = 1.1.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
    )
}
