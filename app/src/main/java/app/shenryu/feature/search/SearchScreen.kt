package app.shenryu.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shenryu.core.model.Media
import app.shenryu.core.navigation.ShenryuRoute
import app.shenryu.core.ui.ErrorStateView
import app.shenryu.core.ui.MediaCompactCard
import app.shenryu.core.ui.MediaLargeCard
import app.shenryu.data.anilist.AnilistConstants
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Surface
import app.shenryu.ui.theme.LocalTitleLanguage
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    route: ShenryuRoute.Search,
    onBack: () -> Unit,
    onOpenMedia: (Media) -> Unit,
    onOpenSourceBrowse: (type: String, sourceIndex: Int, initialQuery: String) -> Unit = { _, _, _ -> },
    onOpenImageSearch: () -> Unit = {},
    viewModel: SearchViewModel = koinViewModel(),
) {
    LaunchedEffect(route) { viewModel.initFromRoute(route) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val trustedAnimeSources by viewModel.trustedAnimeSources.collectAsStateWithLifecycle()
    val trustedMangaSources by viewModel.trustedMangaSources.collectAsStateWithLifecycle()
    val activeSourceList = if (state.type == "ANIME") trustedAnimeSources else trustedMangaSources
    val scope = rememberCoroutineScope()
    var showFilters by remember { mutableStateOf(false) }

    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()

    val loadMoreGrid by remember {
        derivedStateOf {
            val total = gridState.layoutInfo.totalItemsCount
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 6 && last >= total - 6
        }
    }
    val loadMoreList by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 4 && last >= total - 4
        }
    }
    LaunchedEffect(loadMoreGrid, loadMoreList) {
        if ((state.gridMode && loadMoreGrid) || (!state.gridMode && loadMoreList)) {
            viewModel.loadNextPage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Search ${state.type.lowercase().replaceFirstChar { it.uppercase() }}") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::toggleGridMode) {
                        Icon(
                            imageVector = if (state.gridMode) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                            contentDescription = "Switch View",
                        )
                    }
                    IconButton(onClick = { showFilters = true }) {
                        Icon(Icons.Rounded.FilterList, contentDescription = "Filters")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showFilters = true },
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = "Open genre filters")
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                placeholder = { Text("Search anime, manga, or sources...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                            }
                        }
                        IconButton(onClick = onOpenImageSearch) {
                            Icon(
                                Icons.Rounded.PhotoCamera,
                                contentDescription = "Frame Lookup",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = state.type == "ANIME",
                        onClick = {
                            viewModel.applyFilters(
                                type = if (state.type == "ANIME") "MANGA" else "ANIME",
                                sort = state.sort,
                                format = null,
                                season = state.season,
                                seasonYear = state.seasonYear,
                                selectedGenres = state.selectedGenres,
                                excludedGenres = state.excludedGenres,
                                selectedTags = state.selectedTags,
                                excludedTags = state.excludedTags,
                                onList = state.onList,
                                isAdult = state.isAdult,
                            )
                        },
                        label = { Text(state.type) },
                    )
                }
                state.format?.let { fmt ->
                    item {
                        AssistChip(onClick = { showFilters = true }, label = { Text(fmt) })
                    }
                }
                state.season?.let { s ->
                    item {
                        AssistChip(onClick = { showFilters = true }, label = { Text("$s ${state.seasonYear ?: ""}") })
                    }
                }
                items(state.selectedGenres) { g ->
                    AssistChip(onClick = { showFilters = true }, label = { Text(g) })
                }
                items(state.selectedTags) { t ->
                    AssistChip(onClick = { showFilters = true }, label = { Text("#$t") })
                }
                if (state.onList != null) {
                    item {
                        AssistChip(
                            onClick = { showFilters = true },
                            label = { Text(if (state.onList == true) "On My List" else "Not On List") },
                        )
                    }
                }
            }

            if (activeSourceList.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(activeSourceList) { idx, srcName ->
                        AssistChip(
                            onClick = { onOpenSourceBrowse(state.type, idx, state.query) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Extension,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text("Search $srcName") },
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            when {
                state.isLoading && state.results.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.error != null && state.results.isEmpty() -> {
                    ErrorStateView(message = state.error!!, onRetry = { viewModel.runSearch(true) })
                }
                state.results.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No results found", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                state.gridMode -> {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = 112.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.results, key = { "sg_${it.id}" }) { media ->
                            MediaCompactCard(
                                title = media.displayTitle(LocalTitleLanguage.current),
                                coverUrl = media.cover,
                                score = media.meanScore,
                                badgeText = media.format,
                                isAdult = media.isAdult,
                                onClick = { onOpenMedia(media) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (state.isLoadingMore) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    contentAlignment = Alignment.Center,
                                ) { CircularProgressIndicator() }
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.results, key = { "sl_${it.id}" }) { media ->
                            MediaLargeCard(
                                title = media.displayTitle(LocalTitleLanguage.current),
                                subtitle = media.genres.take(3).joinToString(" • "),
                                coverUrl = media.cover,
                                bannerUrl = media.banner,
                                score = media.meanScore,
                                extraInfo = listOfNotNull(media.format, media.status).joinToString(" • "),
                                onClick = { onOpenMedia(media) },
                            )
                        }
                        if (state.isLoadingMore) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    contentAlignment = Alignment.Center,
                                ) { CircularProgressIndicator() }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilters) {
        SearchFilterSheet(
            state = state,
            onDismiss = { showFilters = false },
            onClear = {
                viewModel.clearFilters()
                showFilters = false
            },
            onApply = { type, sort, fmt, season, year, genres, exGenres, tags, exTags, onList, adult ->
                viewModel.applyFilters(type, sort, fmt, season, year, genres, exGenres, tags, exTags, onList, adult)
                showFilters = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SearchFilterSheet(
    state: SearchUiState,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
    onApply: (
        type: String,
        sort: String?,
        format: String?,
        season: String?,
        seasonYear: Int?,
        genres: List<String>,
        exGenres: List<String>,
        tags: List<String>,
        exTags: List<String>,
        onList: Boolean?,
        isAdult: Boolean,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember { mutableStateOf(state.type) }
    var sort by remember { mutableStateOf(state.sort) }
    var format by remember { mutableStateOf(state.format) }
    var season by remember { mutableStateOf(state.season) }
    var yearText by remember { mutableStateOf(state.seasonYear?.toString().orEmpty()) }
    var genres by remember { mutableStateOf(state.selectedGenres) }
    var exGenres by remember { mutableStateOf(state.excludedGenres) }
    var tags by remember { mutableStateOf(state.selectedTags) }
    var exTags by remember { mutableStateOf(state.excludedTags) }
    var onList by remember { mutableStateOf(state.onList) }
    var isAdult by remember { mutableStateOf(state.isAdult) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Search Filters", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onClear) { Text("Reset") }
            }

            Text("Type", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ANIME", "MANGA").forEach { t ->
                    FilterChip(
                        selected = type == t,
                        onClick = { type = t; format = null },
                        label = { Text(t) },
                    )
                }
            }

            Text("Sort By", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnilistConstants.sortBy.forEach { s ->
                    FilterChip(
                        selected = sort == s,
                        onClick = { sort = if (sort == s) null else s },
                        label = { Text(s.replace('_', ' ')) },
                    )
                }
            }

            Text("Format", style = MaterialTheme.typography.titleSmall)
            val formats = if (type == "ANIME") AnilistConstants.animeFormats else AnilistConstants.mangaFormats
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                formats.forEach { f ->
                    FilterChip(
                        selected = format == f,
                        onClick = { format = if (format == f) null else f },
                        label = { Text(f) },
                    )
                }
            }

            if (type == "ANIME") {
                Text("Season & Year", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnilistConstants.seasons.forEach { s ->
                        FilterChip(
                            selected = season == s,
                            onClick = { season = if (season == s) null else s },
                            label = { Text(s) },
                        )
                    }
                }
                OutlinedTextField(
                    value = yearText,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) yearText = it },
                    label = { Text("Year (e.g. 2025)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Text("My List Filter", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = onList == null, onClick = { onList = null }, label = { Text("Any") })
                FilterChip(selected = onList == true, onClick = { onList = true }, label = { Text("On List") })
                FilterChip(selected = onList == false, onClick = { onList = false }, label = { Text("Not On List") })
            }

            if (state.adultAllowed) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("18+ Content", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = isAdult, onCheckedChange = { isAdult = it })
                }
            }

            if (state.availableGenres.isNotEmpty()) {
                Text("Genres (tap to include, tap again to exclude)", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.availableGenres.forEach { g ->
                        val included = g in genres
                        val excluded = g in exGenres
                        FilterChip(
                            selected = included || excluded,
                            onClick = {
                                when {
                                    included -> {
                                        genres = genres - g
                                        exGenres = exGenres + g
                                    }
                                    excluded -> exGenres = exGenres - g
                                    else -> genres = genres + g
                                }
                            },
                            label = { Text(if (excluded) "Not $g" else g) },
                        )
                    }
                }
            }

            if (state.availableTags.isNotEmpty()) {
                Text("Popular Tags", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.availableTags.take(36).forEach { tag ->
                        val included = tag in tags
                        val excluded = tag in exTags
                        FilterChip(
                            selected = included || excluded,
                            onClick = {
                                when {
                                    included -> {
                                        tags = tags - tag
                                        exTags = exTags + tag
                                    }
                                    excluded -> exTags = exTags - tag
                                    else -> tags = tags + tag
                                }
                            },
                            label = { Text(if (excluded) "Not $tag" else tag) },
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onApply(
                        type,
                        sort,
                        format,
                        season,
                        yearText.toIntOrNull(),
                        genres,
                        exGenres,
                        tags,
                        exTags,
                        onList,
                        isAdult,
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
            ) {
                Text("Apply Filters")
            }
        }
    }
}
