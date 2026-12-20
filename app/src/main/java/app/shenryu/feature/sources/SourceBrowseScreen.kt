package app.shenryu.feature.sources

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shenryu.core.ui.ExtensionLogo
import app.shenryu.core.ui.MediaCompactCard
import app.shenryu.parsers.base.SourceFilterItem
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceBrowseScreen(
    type: String,
    sourceIndex: Int,
    initialQuery: String = "",
    onBack: () -> Unit,
    onOpenMediaId: (Int) -> Unit,
    viewModel: SourceBrowseViewModel = koinViewModel(),
) {
    LaunchedEffect(type, sourceIndex, initialQuery) {
        viewModel.init(type, sourceIndex, initialQuery)
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    var showFiltersSheet by remember { mutableStateOf(false) }
    var showWebViewDialog by remember { mutableStateOf(false) }

    val shouldLoadMore by remember {
        derivedStateOf {
            val total = gridState.layoutInfo.totalItemsCount
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 6 && last >= total - 6
        }
    }

    LaunchedEffect(shouldLoadMore, state.hasNextPage) {
        if (shouldLoadMore && state.hasNextPage) {
            viewModel.loadNextPage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ExtensionLogo(
                            icon = state.iconDrawable,
                            name = state.sourceName.ifBlank { "Source" },
                            size = 28.dp,
                        )
                        Column {
                            Text(
                                text = state.sourceName.ifBlank { "Source" },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (state.mediaType == "ANIME") "Anime Source" else "Manga Source",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state.filters.isNotEmpty()) {
                        IconButton(onClick = { showFiltersSheet = true }) {
                            Icon(Icons.Rounded.FilterList, contentDescription = "Source Filters")
                        }
                    }
                    if (state.hostUrl.startsWith("http")) {
                        IconButton(onClick = { showWebViewDialog = true }) {
                            Icon(Icons.Rounded.Public, contentDescription = "Open in WebView")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    placeholder = { Text("Search ${state.sourceName}...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = {
                                viewModel.onQueryChange("")
                                viewModel.selectMode(BrowseListingMode.POPULAR)
                            }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { viewModel.submitSearch() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = state.listingMode == BrowseListingMode.POPULAR,
                        onClick = { viewModel.selectMode(BrowseListingMode.POPULAR) },
                        label = { Text("Popular") },
                    )
                    if (state.supportsLatest) {
                        FilterChip(
                            selected = state.listingMode == BrowseListingMode.LATEST,
                            onClick = { viewModel.selectMode(BrowseListingMode.LATEST) },
                            label = { Text("Latest") },
                        )
                    }
                    FilterChip(
                        selected = state.listingMode == BrowseListingMode.SEARCH,
                        onClick = { viewModel.submitSearch() },
                        label = { Text("Search") },
                    )
                }

                when {
                    state.isLoading -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    state.items.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = state.error ?: "No results returned from ${state.sourceName}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { viewModel.loadFirstPage() }) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Retry")
                                }
                                if (state.hostUrl.startsWith("http")) {
                                    OutlinedButton(onClick = { showWebViewDialog = true }) {
                                        Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Open in WebView")
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            itemsIndexed(
                                items = state.items,
                                key = { idx, item -> "${item.link}#$idx" },
                            ) { _, item ->
                                MediaCompactCard(
                                    title = item.name,
                                    coverUrl = item.coverUrl.url,
                                    score = null,
                                    onClick = {
                                        viewModel.openShow(item, onResolved = onOpenMediaId)
                                    },
                                )
                            }
                            if (state.isLoadingMore) {
                                item(span = { GridItemSpan(3) }) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (state.isOpeningItem) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        tonalElevation = 6.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Text("Opening from ${state.sourceName}...")
                        }
                    }
                }
            }
        }
    }

    if (showFiltersSheet) {
        ModalBottomSheet(onDismissRequest = { showFiltersSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(480.dp)
                    .padding(horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Filters",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Row {
                        TextButton(onClick = { viewModel.resetFilters() }) { Text("Reset") }
                        Button(onClick = {
                            showFiltersSheet = false
                            viewModel.submitSearch(useFilters = true)
                        }) {
                            Text("Apply")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val revision = state.filterRevision
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    state.filters.forEachIndexed { idx, node ->
                        item(key = "flt_${revision}_$idx") {
                            SourceFilterRow(
                                item = node,
                                onMutated = { viewModel.bumpFilterRevision() },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showWebViewDialog && state.hostUrl.startsWith("http")) {
        SourceWebViewDialog(
            title = state.sourceName,
            url = state.hostUrl,
            onClose = {
                showWebViewDialog = false
                viewModel.loadFirstPage()
            },
        )
    }
}

@Composable
private fun SourceFilterRow(
    item: SourceFilterItem,
    onMutated: () -> Unit,
) {
    when (item) {
        is SourceFilterItem.Header -> Text(
            text = item.name,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 6.dp),
        )
        is SourceFilterItem.Separator -> HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        is SourceFilterItem.CheckBox -> {
            var checked by remember(item) { mutableStateOf(item.state) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        checked = !checked
                        item.onChange(checked)
                        onMutated()
                    }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = {
                        checked = it
                        item.onChange(it)
                        onMutated()
                    },
                )
                Text(item.name, style = MaterialTheme.typography.bodyMedium)
            }
        }
        is SourceFilterItem.TriState -> {
            var stateInt by remember(item) { mutableStateOf(item.state) }
            val toggle = when (stateInt) {
                1 -> ToggleableState.On
                2 -> ToggleableState.Indeterminate
                else -> ToggleableState.Off
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        stateInt = (stateInt + 1) % 3
                        item.onChange(stateInt)
                        onMutated()
                    }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TriStateCheckbox(
                    state = toggle,
                    onClick = {
                        stateInt = (stateInt + 1) % 3
                        item.onChange(stateInt)
                        onMutated()
                    },
                )
                Text(item.name, style = MaterialTheme.typography.bodyMedium)
            }
        }
        is SourceFilterItem.Text -> {
            var text by remember(item) { mutableStateOf(item.state) }
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    item.onChange(it)
                },
                label = { Text(item.name) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        is SourceFilterItem.Select -> {
            var expanded by remember { mutableStateOf(false) }
            var selectedIdx by remember(item) { mutableStateOf(item.state) }
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { expanded = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("${item.name}: ${item.values.getOrElse(selectedIdx) { "" }}")
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    item.values.forEachIndexed { idx, label ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                selectedIdx = idx
                                item.onChange(idx)
                                expanded = false
                                onMutated()
                            },
                        )
                    }
                }
            }
        }
        is SourceFilterItem.Sort -> {
            var selIdx by remember(item) { mutableStateOf(item.selectedIndex ?: 0) }
            var asc by remember(item) { mutableStateOf(item.ascending) }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.name, style = MaterialTheme.typography.labelLarge)
                item.values.forEachIndexed { idx, label ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (selIdx == idx) asc = !asc else {
                                    selIdx = idx
                                    asc = false
                                }
                                item.onChange(selIdx, asc)
                                onMutated()
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                        if (selIdx == idx) {
                            Icon(
                                imageVector = if (asc) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
        is SourceFilterItem.Group -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    item.children.forEach { child ->
                        SourceFilterRow(item = child, onMutated = onMutated)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SourceWebViewDialog(
    title: String,
    url: String,
    onClose: () -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("WebView • $title", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = {
                            runCatching { CookieManager.getInstance().flush() }
                            onClose()
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                    },
                )
            },
        ) { padding ->
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                factory = { ctx ->
                    CookieManager.getInstance().setAcceptCookie(true)
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
                            override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                                runCatching { CookieManager.getInstance().flush() }
                            }
                        }
                        loadUrl(url)
                    }
                },
            )
        }
    }
}
