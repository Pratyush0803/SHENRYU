package app.shenryu.feature.userlist

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shenryu.core.model.Media
import app.shenryu.core.ui.ErrorStateView
import app.shenryu.core.ui.MediaCompactCard
import app.shenryu.core.ui.MediaLargeCard
import app.shenryu.ui.theme.LocalTitleLanguage
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserListScreen(
    userId: Int,
    username: String,
    isAnime: Boolean,
    onBack: () -> Unit,
    onOpenMedia: (Media) -> Unit,
    viewModel: UserListViewModel = koinViewModel(),
) {
    LaunchedEffect(userId, isAnime) { viewModel.load(isAnime, userId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showSortMenu by remember { mutableStateOf(false) }

    val tabNames = state.lists.keys.toList()
    val currentItems = tabNames.getOrNull(state.selectedTabIndex)?.let { state.lists[it] }.orEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("$username's ${if (isAnime) "Anime" else "Manga"} List") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::toggleGridMode) {
                        Icon(
                            imageVector = if (state.gridMode) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                            contentDescription = "Toggle View",
                        )
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort")
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            listOf(
                                "Default" to null,
                                "Score" to "score",
                                "Title" to "title",
                                "Last Updated" to "updatedAt",
                                "Release Date" to "release",
                                "AniList ID" to "id",
                            ).forEach { (label, key) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        showSortMenu = false
                                        viewModel.load(isAnime, userId, key)
                                    },
                                )
                            }
                        }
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
            if (tabNames.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tabNames.forEachIndexed { index, name ->
                        val count = state.lists[name]?.size ?: 0
                        val selected = state.selectedTabIndex == index
                        Surface(
                            onClick = { viewModel.selectTab(index) },
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            ),
                        ) {
                            Text(
                                text = "$name ($count)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.error != null -> ErrorStateView(
                    message = state.error!!,
                    onRetry = { viewModel.load(isAnime, userId) },
                )
                currentItems.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No entries in this list", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.gridMode -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 112.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(currentItems, key = { "ulg_${it.id}" }) { media ->
                            val total = media.anime?.totalEpisodes ?: media.manga?.totalChapters
                            val prog = media.userProgress?.let { p -> if (total != null) "$p/$total" else "$p" }
                            MediaCompactCard(
                                title = media.displayTitle(LocalTitleLanguage.current),
                                coverUrl = media.cover,
                                score = if (media.userScore > 0) media.userScore else media.meanScore,
                                progressText = prog,
                                isAdult = media.isAdult,
                                onClick = { onOpenMedia(media) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(currentItems, key = { "ull_${it.id}" }) { media ->
                            val total = media.anime?.totalEpisodes ?: media.manga?.totalChapters
                            val prog = media.userProgress?.let { p -> if (total != null) "Progress: $p/$total" else "Progress: $p" }
                            MediaLargeCard(
                                title = media.displayTitle(LocalTitleLanguage.current),
                                subtitle = prog,
                                coverUrl = media.cover,
                                bannerUrl = media.banner,
                                score = if (media.userScore > 0) media.userScore else media.meanScore,
                                extraInfo = listOfNotNull(media.format, media.userStatus).joinToString(" • "),
                                onClick = { onOpenMedia(media) },
                            )
                        }
                    }
                }
            }
        }
    }
}
