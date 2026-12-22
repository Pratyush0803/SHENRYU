package app.shenryu.feature.browse

import androidx.core.net.toUri

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shenryu.core.model.Media
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.core.ui.ExtensionLogo
import app.shenryu.core.ui.ShenryuImage
import app.shenryu.core.ui.ShenryuNavClearance
import app.shenryu.data.anilist.AnilistConstants
import app.shenryu.feature.anime.AnimeBrowseViewModel
import app.shenryu.feature.manga.MangaBrowseViewModel
import app.shenryu.parsers.base.BaseParser
import app.shenryu.parsers.extensions.ExtensionManager
import app.shenryu.parsers.extensions.ExtensionRepoClient
import app.shenryu.parsers.extensions.ExtensionRepoConfig
import app.shenryu.parsers.extensions.ExtensionType
import app.shenryu.parsers.extensions.RemoteExtensionEntry
import app.shenryu.ui.theme.LocalTitleLanguage
import app.shenryu.ui.theme.shenryuColors
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import java.net.URLDecoder

private data class BrowseSourceRow(
    val type: ExtensionType,
    val sourceIndex: Int,
    val parser: BaseParser,
    val pinKey: String,
    val isPinned: Boolean,
)

@Composable
fun BrowseScreen(
    initialSubTab: Int = 0, // 0 = Anime Sources, 1 = Manga Sources, 2 = Extensions, 3 = Discover
    onOpenMedia: (Media) -> Unit,
    onOpenSearch: (type: String, sortBy: String?) -> Unit,
    onOpenGenres: (type: String) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenImageSearch: () -> Unit,
    onOpenSourceBrowse: (type: String, sourceIndex: Int, initialQuery: String) -> Unit,
    extensionManager: ExtensionManager = koinInject(),
    repoClient: ExtensionRepoClient = koinInject(),
    cacheStore: ShowCacheStore = koinInject(),
    animeBrowseViewModel: AnimeBrowseViewModel = koinViewModel(),
    mangaBrowseViewModel: MangaBrowseViewModel = koinViewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val installed by extensionManager.installed.collectAsStateWithLifecycle()
    val animeParsers by extensionManager.animeParsers.collectAsStateWithLifecycle()
    val mangaParsers by extensionManager.mangaParsers.collectAsStateWithLifecycle()
    val animeState by animeBrowseViewModel.uiState.collectAsStateWithLifecycle()
    val mangaState by mangaBrowseViewModel.uiState.collectAsStateWithLifecycle()

    var selectedTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab.coerceIn(0, 3)) }
    var discoverIsManga by remember { mutableStateOf(false) }
    var pinnedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var repos by remember { mutableStateOf<List<ExtensionRepoConfig>>(emptyList()) }
    var remoteEntries by remember { mutableStateOf<List<Pair<String, RemoteExtensionEntry>>>(emptyList()) }
    var isLoadingRemote by remember { mutableStateOf(false) }
    var showAddRepoDialog by remember { mutableStateOf(false) }
    var quickSearchTarget by remember { mutableStateOf<BrowseSourceRow?>(null) }

    suspend fun refreshRemote(repoList: List<ExtensionRepoConfig>) {
        isLoadingRemote = true
        remoteEntries = repoList.flatMap { repoClient.fetchRepoIndex(it.url) }
        isLoadingRemote = false
    }

    LaunchedEffect(Unit) {
        pinnedKeys = cacheStore.load<Set<String>>(PINNED_SOURCES_KEY).orEmpty()
        extensionManager.refreshExtensions()
        val saved = repoClient.getSavedRepos()
        repos = saved
        if (saved.isNotEmpty()) refreshRemote(saved)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch { extensionManager.refreshExtensions() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun togglePin(pinKey: String) {
        val updated = if (pinKey in pinnedKeys) pinnedKeys - pinKey else pinnedKeys + pinKey
        pinnedKeys = updated
        scope.launch { cacheStore.save(PINNED_SOURCES_KEY, updated) }
    }

    val animeSourceRows = remember(animeParsers, pinnedKeys) {
        animeParsers.mapIndexed { idx, parser ->
            val key = "ANIME:${parser.saveName}:${parser.name}"
            BrowseSourceRow(ExtensionType.ANIME, idx, parser, key, key in pinnedKeys)
        }.sortedByDescending { it.isPinned }
    }

    val mangaSourceRows = remember(mangaParsers, pinnedKeys) {
        mangaParsers.mapIndexed { idx, parser ->
            val key = "MANGA:${parser.saveName}:${parser.name}"
            BrowseSourceRow(ExtensionType.MANGA, idx, parser, key, key in pinnedKeys)
        }.sortedByDescending { it.isPinned }
    }

    val installedPkgs = remember(installed) { installed.mapTo(HashSet()) { it.pkgName } }

    Column(modifier = Modifier.fillMaxSize()) {
        // Sticky Top Header & Segmented Tabs matching Stitch [02] Browse
        Surface(
            color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                            text = "Browse",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Surface(
                        onClick = {
                            onOpenSearch(if (selectedTab == 1 || (selectedTab == 3 && discoverIsManga)) "MANGA" else "ANIME", null)
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Global source search",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                // Segmented Capsule Tabs: Anime Sources, Manga Sources, Extensions, Discover
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(
                            "Anime Sources" to 0,
                            "Manga Sources" to 1,
                            "Extensions" to 2,
                            "Discover" to 3,
                        ).forEach { (label, idx) ->
                            val selected = selectedTab == idx
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .clickable { selectedTab = idx }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when (selectedTab) {
                0, 1 -> {
                    val isAnime = selectedTab == 0
                    val rows = if (isAnime) animeSourceRows else mangaSourceRows
                    val typeArg = if (isAnime) "ANIME" else "MANGA"

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (rows.any { it.isPinned }) "PINNED & ACTIVE SOURCES" else if (isAnime) "ANIME SOURCES" else "MANGA SOURCES",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${rows.size} Active",
                                style = MaterialTheme.shenryuColors.monoStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (rows.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = if (installed.isNotEmpty()) {
                                            "No trusted ${if (isAnime) "anime" else "manga"} sources yet."
                                        } else {
                                            "No active extensions detected yet."
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = "Open the Extensions tab to add a repository or trust installed extension APKs.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Button(
                                        onClick = { selectedTab = 2 },
                                        shape = CircleShape,
                                    ) {
                                        Text("Open Extensions")
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column {
                                    rows.forEachIndexed { i, row ->
                                        if (i > 0) {
                                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                        }
                                        SourceListItemRow(
                                            row = row,
                                            onOpenCatalog = { onOpenSourceBrowse(typeArg, row.sourceIndex, "") },
                                            onQuickSearch = { quickSearchTarget = row },
                                            onTogglePin = { togglePin(row.pinKey) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Extensions & Repositories Tab matching Stitch [02]
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Repositories (${repos.size})", style = MaterialTheme.typography.titleMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    extensionManager.refreshExtensions()
                                                    refreshRemote(repos)
                                                }
                                            },
                                            modifier = Modifier.size(32.dp),
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh extensions")
                                        }
                                        Button(
                                            onClick = { showAddRepoDialog = true },
                                            shape = CircleShape,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text("Add Repo", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                                if (repos.isEmpty()) {
                                    Text(
                                        text = "Add an extension index.json / index.min.json repository URL to fetch extensions.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    repos.forEach { repo ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(repo.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                                Text(
                                                    repo.url,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            IconButton(onClick = {
                                                scope.launch {
                                                    repos = repoClient.removeRepo(repo.url)
                                                    refreshRemote(repos)
                                                }
                                            }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Remove Repo")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "INSTALLED (${installed.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (installed.isEmpty()) {
                        item {
                            Text(
                                text = "No extensions detected yet. Add a repository URL or install a compatible extension APK.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column {
                                    installed.forEachIndexed { idx, ext ->
                                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            ExtensionLogo(icon = ext.icon, name = ext.name, size = 38.dp)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${ext.name} (${ext.type.name})", style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    "v${ext.versionName} · ${ext.lang.uppercase()}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(onClick = {
                                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                    data = Uri.fromParts("package", ext.pkgName, null)
                                                }
                                                runCatching { context.startActivity(intent) }
                                            }) {
                                                Icon(Icons.Rounded.Info, contentDescription = "Extension info")
                                            }
                                            if (!ext.isTrusted) {
                                                Button(
                                                    onClick = { scope.launch { extensionManager.trustExtension(ext.pkgName, ext.signatureHash) } },
                                                    shape = CircleShape,
                                                ) {
                                                    Text("Trust")
                                                }
                                            } else {
                                                OutlinedButton(
                                                    onClick = { scope.launch { extensionManager.untrustExtension(ext.pkgName, ext.signatureHash) } },
                                                    shape = CircleShape,
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.VerifiedUser,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.shenryuColors.statusWatching,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                    Spacer(Modifier.size(4.dp))
                                                    Text("Trusted")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isLoadingRemote || remoteEntries.isNotEmpty()) {
                        item {
                            Text(
                                text = "AVAILABLE FROM REPOSITORIES (${remoteEntries.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (isLoadingRemote && remoteEntries.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (remoteEntries.isNotEmpty()) {
                        items(remoteEntries, key = { "${it.second.pkg}_${it.second.code}" }) { (apkUrl, entry) ->
                            val alreadyInstalled = entry.pkg in installedPkgs
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    ExtensionLogo(icon = entry.icon, name = entry.name, size = 38.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${entry.name} (${entry.type.name})", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "v${entry.version} · ${entry.lang.uppercase()}${if (alreadyInstalled) " · Installed" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Surface(
                                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, apkUrl.toUri())) },
                                        shape = CircleShape,
                                        color = if (alreadyInstalled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.primary,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = "Download APK",
                                                tint = if (alreadyInstalled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = if (alreadyInstalled) "Reinstall" else "Install",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (alreadyInstalled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onPrimary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    // Discover Tab matching Stitch [02] Browse -> Discover
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            DiscoverShortcutCard(
                                icon = Icons.Rounded.CalendarMonth,
                                title = "Airing",
                                subtitle = "Weekly Schedule",
                                onClick = onOpenCalendar,
                                modifier = Modifier.weight(1f),
                            )
                            DiscoverShortcutCard(
                                icon = Icons.Rounded.ImageSearch,
                                title = "Scene Search",
                                subtitle = "Frame Lookup",
                                onClick = onOpenImageSearch,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "ANILIST & MAL TRENDING",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                DiscoverPill(
                                    label = "Anime",
                                    selected = !discoverIsManga,
                                    onClick = { discoverIsManga = false },
                                )
                                DiscoverPill(
                                    label = "Manga",
                                    selected = discoverIsManga,
                                    onClick = { discoverIsManga = true },
                                )
                                DiscoverPill(
                                    label = "Genres",
                                    selected = false,
                                    onClick = { onOpenGenres(if (discoverIsManga) "MANGA" else "ANIME") },
                                )
                            }
                        }
                    }

                    val trendingItems = if (discoverIsManga) mangaState.trendingManga else animeState.trending
                    val popularItems = if (discoverIsManga) mangaState.popular else animeState.popular
                    val gridPool = (trendingItems + popularItems).distinctBy { it.id }.take(18)

                    if (gridPool.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(32.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    } else {
                        val rows = gridPool.chunked(3)
                        items(rows) { trio ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                trio.forEach { media ->
                                    DiscoverGridPoster(
                                        media = media,
                                        onClick = { onOpenMedia(media) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(3 - trio.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onOpenSearch(
                                            if (discoverIsManga) "MANGA" else "ANIME",
                                            AnilistConstants.sortBy[0],
                                        )
                                    },
                                    shape = CircleShape,
                                ) {
                                    Text("Explore Full Catalog")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    quickSearchTarget?.let { target ->
        var query by remember(target) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { quickSearchTarget = null },
            title = { Text("Search ${target.parser.name}") },
            text = {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Title or keyword...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    val typeArg = if (target.type == ExtensionType.ANIME) "ANIME" else "MANGA"
                    val q = query.trim()
                    quickSearchTarget = null
                    onOpenSourceBrowse(typeArg, target.sourceIndex, q)
                }) {
                    Text("Search")
                }
            },
            dismissButton = {
                TextButton(onClick = { quickSearchTarget = null }) { Text("Cancel") }
            },
        )
    }

    if (showAddRepoDialog) {
        var repoUrl by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddRepoDialog = false },
            title = { Text("Add Extension Repository") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter an extension index.json or index.min.json repository URL:",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = repoUrl,
                        onValueChange = { repoUrl = it },
                        label = { Text("https://.../index.min.json") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleaned = normalizeBrowseRepoInput(repoUrl)
                    if (cleaned != null) {
                        scope.launch {
                            repos = repoClient.addRepo(cleaned)
                            refreshRemote(repos)
                        }
                    } else {
                        Toast.makeText(context, "Enter a valid http(s) repository URL", Toast.LENGTH_SHORT).show()
                    }
                    showAddRepoDialog = false
                }) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddRepoDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SourceListItemRow(
    row: BrowseSourceRow,
    onOpenCatalog: () -> Unit,
    onQuickSearch: () -> Unit,
    onTogglePin: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenCatalog)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ExtensionLogo(
            icon = row.parser.iconDrawable,
            name = row.parser.name,
            size = 40.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = row.parser.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (row.parser.language.equals("all", ignoreCase = true)) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Text(
                        text = row.parser.language.ifBlank { "EN" }.uppercase(),
                        style = MaterialTheme.shenryuColors.monoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                text = buildString {
                    append(if (row.type == ExtensionType.ANIME) "Anime" else "Manga")
                    if (row.parser.supportsLatest) append(" · Popular & Latest") else append(" · Catalog")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            IconButton(onClick = onQuickSearch, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Quick search ${row.parser.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onTogglePin, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = if (row.isPinned) "Unpin" else "Pin",
                    tint = if (row.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun DiscoverShortcutCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DiscoverPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun DiscoverGridPoster(
    media: Media,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayTitle = media.displayTitle(LocalTitleLanguage.current)
    Column(
        modifier = modifier.clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f),
        ) {
            Box {
                ShenryuImage(
                    url = media.cover,
                    contentDescription = displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                media.meanScore?.let { sc ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.shenryuColors.dragonGold,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                    ) {
                        Text(
                            text = String.format(androidx.compose.ui.platform.LocalLocale.current.platformLocale, "%.1f", sc / 10f),
                            style = MaterialTheme.shenryuColors.monoStyle,
                            color = Color(0xFF14120E),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
        Text(
            text = displayTitle,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val PINNED_SOURCES_KEY = "pinned_source_keys"

private fun normalizeBrowseRepoInput(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null
    val extracted = if (trimmed.contains("add-repo", ignoreCase = true) && trimmed.contains("url=", ignoreCase = true)) {
        runCatching {
            val encoded = trimmed.substringAfter("url=").substringBefore("&")
            URLDecoder.decode(encoded, "UTF-8")
        }.getOrDefault(trimmed)
    } else {
        trimmed
    }
    val withScheme = when {
        extracted.startsWith("https://", ignoreCase = true) -> "https://" + extracted.substring(8)
        extracted.startsWith("http://", ignoreCase = true) -> "http://" + extracted.substring(7)
        else -> "https://$extracted"
    }
    return withScheme.takeIf { it.substringAfter("://").contains(".") }
}
