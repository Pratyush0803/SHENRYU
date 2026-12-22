package app.shenryu.feature.extensions

import androidx.core.net.toUri

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shenryu.core.ui.ExtensionLogo
import app.shenryu.parsers.base.BaseParser
import app.shenryu.parsers.extensions.ExtensionManager
import app.shenryu.parsers.extensions.ExtensionRepoClient
import app.shenryu.parsers.extensions.ExtensionRepoConfig
import app.shenryu.parsers.extensions.ExtensionType
import app.shenryu.parsers.extensions.RemoteExtensionEntry
import app.shenryu.ui.theme.shenryuColors
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import java.net.URLDecoder

private enum class TypeFilter(val label: String) {
    ALL("All"),
    ANIME("Anime"),
    MANGA("Manga"),
}

private data class ActiveSourceEntry(
    val type: ExtensionType,
    val sourceIndex: Int,
    val parser: BaseParser,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsScreen(
    initialType: String? = null,
    onBack: () -> Unit,
    onOpenSourceBrowse: (type: String, sourceIndex: Int) -> Unit = { _, _ -> },
    extensionManager: ExtensionManager = koinInject(),
    repoClient: ExtensionRepoClient = koinInject(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val installed by extensionManager.installed.collectAsStateWithLifecycle()
    val animeParsers by extensionManager.animeParsers.collectAsStateWithLifecycle()
    val mangaParsers by extensionManager.mangaParsers.collectAsStateWithLifecycle()

    val initialFilter = remember(initialType) {
        when {
            initialType.equals("ANIME", ignoreCase = true) -> TypeFilter.ANIME
            initialType.equals("MANGA", ignoreCase = true) -> TypeFilter.MANGA
            else -> TypeFilter.ALL
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var typeFilter by remember(initialFilter) { mutableStateOf(initialFilter) }
    var searchQuery by remember { mutableStateOf("") }
    var repos by remember { mutableStateOf<List<ExtensionRepoConfig>>(emptyList()) }
    var remoteEntries by remember { mutableStateOf<List<Pair<String, RemoteExtensionEntry>>>(emptyList()) }
    var isLoadingRemote by remember { mutableStateOf(false) }
    var showAddRepoDialog by remember { mutableStateOf(false) }

    suspend fun refreshRemote(repoList: List<ExtensionRepoConfig>) {
        isLoadingRemote = true
        remoteEntries = repoList.flatMap { repoClient.fetchRepoIndex(it.url) }
        isLoadingRemote = false
    }

    LaunchedEffect(Unit) {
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

    val trustedCount = animeParsers.size + mangaParsers.size
    val activeSources = remember(animeParsers, mangaParsers, typeFilter, searchQuery) {
        buildList {
            animeParsers.forEachIndexed { idx, p -> add(ActiveSourceEntry(ExtensionType.ANIME, idx, p)) }
            mangaParsers.forEachIndexed { idx, p -> add(ActiveSourceEntry(ExtensionType.MANGA, idx, p)) }
        }.filter { entry ->
            val matchesType = when (typeFilter) {
                TypeFilter.ALL -> true
                TypeFilter.ANIME -> entry.type == ExtensionType.ANIME
                TypeFilter.MANGA -> entry.type == ExtensionType.MANGA
            }
            val matchesQuery = searchQuery.isBlank() ||
                entry.parser.name.contains(searchQuery, ignoreCase = true) ||
                entry.parser.language.contains(searchQuery, ignoreCase = true)
            matchesType && matchesQuery
        }
    }

    val animeInstalledCount = remember(installed) { installed.count { it.type == ExtensionType.ANIME } }
    val mangaInstalledCount = remember(installed) { installed.count { it.type == ExtensionType.MANGA } }
    val installedPkgs = remember(installed) { installed.mapTo(HashSet()) { it.pkgName } }

    val filteredInstalled = remember(installed, typeFilter, searchQuery) {
        installed.filter { ext ->
            val matchesType = when (typeFilter) {
                TypeFilter.ALL -> true
                TypeFilter.ANIME -> ext.type == ExtensionType.ANIME
                TypeFilter.MANGA -> ext.type == ExtensionType.MANGA
            }
            val matchesQuery = searchQuery.isBlank() ||
                ext.name.contains(searchQuery, ignoreCase = true) ||
                ext.lang.contains(searchQuery, ignoreCase = true)
            matchesType && matchesQuery
        }
    }

    val animeRemoteCount = remember(remoteEntries) { remoteEntries.count { it.second.type == ExtensionType.ANIME } }
    val mangaRemoteCount = remember(remoteEntries) { remoteEntries.count { it.second.type == ExtensionType.MANGA } }

    val filteredRemote = remember(remoteEntries, typeFilter, searchQuery) {
        remoteEntries.filter { (_, entry) ->
            val matchesType = when (typeFilter) {
                TypeFilter.ALL -> true
                TypeFilter.ANIME -> entry.type == ExtensionType.ANIME
                TypeFilter.MANGA -> entry.type == ExtensionType.MANGA
            }
            val matchesQuery = searchQuery.isBlank() ||
                entry.name.contains(searchQuery, ignoreCase = true) ||
                entry.lang.contains(searchQuery, ignoreCase = true)
            matchesType && matchesQuery
        }
    }

    val titleText = when (typeFilter) {
        TypeFilter.ANIME -> "Anime Sources & Extensions"
        TypeFilter.MANGA -> "Manga Sources & Extensions"
        TypeFilter.ALL -> "Sources & Extensions"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titleText) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            extensionManager.refreshExtensions()
                            refreshRemote(repos)
                        }
                    }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                    IconButton(onClick = { showAddRepoDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add Repo")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            PrimaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Sources ($trustedCount)") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Installed (${installed.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Available (${remoteEntries.size})") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Repos (${repos.size})") })
            }

            if (selectedTab in 0..2) {
                val totalCount = when (selectedTab) {
                    0 -> trustedCount
                    1 -> installed.size
                    else -> remoteEntries.size
                }
                val animeCount = when (selectedTab) {
                    0 -> animeParsers.size
                    1 -> animeInstalledCount
                    else -> animeRemoteCount
                }
                val mangaCount = when (selectedTab) {
                    0 -> mangaParsers.size
                    1 -> mangaInstalledCount
                    else -> mangaRemoteCount
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = typeFilter == TypeFilter.ALL,
                        onClick = { typeFilter = TypeFilter.ALL },
                        label = { Text("All ($totalCount)") },
                    )
                    FilterChip(
                        selected = typeFilter == TypeFilter.ANIME,
                        onClick = { typeFilter = TypeFilter.ANIME },
                        label = { Text("Anime ($animeCount)") },
                    )
                    FilterChip(
                        selected = typeFilter == TypeFilter.MANGA,
                        onClick = { typeFilter = TypeFilter.MANGA },
                        label = { Text("Manga ($mangaCount)") },
                    )
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Filter by name or language...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            when (selectedTab) {
                0 -> {
                    if (activeSources.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = if (installed.isNotEmpty()) {
                                        "No trusted ${typeFilter.label.lowercase()} sources yet.\nOpen the Installed tab to trust extensions."
                                    } else {
                                        "No active sources yet.\nInstall or trust an extension APK to browse."
                                    },
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (installed.isNotEmpty()) {
                                    Button(onClick = { selectedTab = 1 }) { Text("Go to Installed") }
                                } else {
                                    Button(onClick = { selectedTab = 2 }) { Text("Browse Repositories") }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(activeSources, key = { "${it.type.name}_${it.sourceIndex}_${it.parser.saveName}" }) { entry ->
                                val typeArg = if (entry.type == ExtensionType.ANIME) "ANIME" else "MANGA"
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                    modifier = Modifier.clickable { onOpenSourceBrowse(typeArg, entry.sourceIndex) },
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ExtensionLogo(
                                            icon = entry.parser.iconDrawable,
                                            name = entry.parser.name,
                                            size = 40.dp,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(entry.parser.name, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "${entry.type.name} • ${entry.parser.language.uppercase()}${if (entry.parser.supportsLatest) " • Popular / Latest" else ""}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Button(onClick = { onOpenSourceBrowse(typeArg, entry.sourceIndex) }) {
                                            Text("Browse")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (filteredInstalled.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(
                                if (installed.isEmpty()) {
                                    "No extensions detected yet.\nAdd a repository URL or install a compatible extension APK."
                                } else {
                                    "No matching ${typeFilter.label.lowercase()} extensions."
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(filteredInstalled, key = { it.pkgName }) { ext ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ExtensionLogo(
                                            icon = ext.icon,
                                            name = ext.name,
                                            size = 40.dp,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${ext.name} (${ext.type.name})", style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "v${ext.versionName} • ${ext.lang.uppercase()}${if (ext.isNsfw) " • 18+" else ""}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = {
                                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                    data = Uri.fromParts("package", ext.pkgName, null)
                                                }
                                                runCatching { context.startActivity(intent) }
                                            }) {
                                                Icon(Icons.Rounded.Info, contentDescription = "Extension Info")
                                            }
                                            if (!ext.isTrusted) {
                                                Button(onClick = { scope.launch { extensionManager.trustExtension(ext.pkgName, ext.signatureHash) } }) {
                                                    Text("Trust")
                                                }
                                            } else {
                                                OutlinedButton(onClick = { scope.launch { extensionManager.untrustExtension(ext.pkgName, ext.signatureHash) } }) {
                                                    Icon(
                                                        Icons.Rounded.VerifiedUser,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.shenryuColors.statusWatching,
                                                    )
                                                    Spacer(Modifier.padding(horizontal = 3.dp))
                                                    Text("Trusted")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    if (isLoadingRemote && filteredRemote.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else if (filteredRemote.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            if (remoteEntries.isEmpty()) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = if (repos.isEmpty()) {
                                            "Add an extension repository URL to browse downloadable extensions."
                                        } else {
                                            "No extensions could be loaded from the added repositories. Check the URL and refresh."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Button(onClick = { showAddRepoDialog = true }) {
                                        Text("Add Extension Repo URL")
                                    }
                                }
                            } else {
                                Text(
                                    "No matching ${typeFilter.label.lowercase()} extensions.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(filteredRemote, key = { "${it.second.pkg}_${it.second.code}" }) { (apkUrl, entry) ->
                                val alreadyInstalled = entry.pkg in installedPkgs
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ExtensionLogo(
                                            icon = entry.icon,
                                            name = entry.name,
                                            size = 40.dp,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${entry.name} (${entry.type.name})", style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "v${entry.version} • ${entry.lang.uppercase()}${if (entry.isNsfw) " • 18+" else ""}${if (alreadyInstalled) " • Installed" else ""}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        IconButton(onClick = {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, apkUrl.toUri()))
                                        }) {
                                            Icon(Icons.Rounded.Download, contentDescription = "Download Extension APK")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                3 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(repos, key = { it.url }) { repo ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(repo.name, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            repo.url,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        }
    }

    if (showAddRepoDialog) {
        var repoUrl by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddRepoDialog = false },
            title = { Text("Add Extension Repository") },
            text = {
                Column {
                    Text(
                        "Enter an extension index.min.json repository URL:",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = repoUrl,
                        onValueChange = { repoUrl = it },
                        label = { Text("https://.../index.json or index.min.json") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleaned = normalizeRepoInput(repoUrl)
                    if (cleaned != null) {
                        scope.launch {
                            repos = repoClient.addRepo(cleaned)
                            selectedTab = 2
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

private fun normalizeRepoInput(raw: String): String? {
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
