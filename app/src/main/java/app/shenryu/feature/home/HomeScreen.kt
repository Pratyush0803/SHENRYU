package app.shenryu.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shenryu.core.model.Media
import app.shenryu.core.storage.LocalLibraryState
import app.shenryu.core.ui.CategoryManagerDialog
import app.shenryu.core.ui.ShenryuImage
import app.shenryu.core.ui.ShenryuNavClearance
import app.shenryu.core.ui.ShimmerBox
import app.shenryu.data.repository.AuthRepository
import app.shenryu.ui.theme.LocalTitleLanguage
import app.shenryu.ui.theme.shenryuColors
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    onOpenMedia: (Media) -> Unit,
    onOpenUserList: (userId: Int, username: String, isAnime: Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExtensions: () -> Unit,
    onSwitchTab: (Int) -> Unit,
    viewModel: HomeViewModel = koinViewModel(),
    authRepository: AuthRepository = koinInject(),
) {
    val context = LocalContext.current
    val titleLanguage = LocalTitleLanguage.current
    val loggedIn by viewModel.isAnilistLoggedIn.collectAsStateWithLifecycle()
    val malUser by viewModel.malUser.collectAsStateWithLifecycle()
    val uiSettings by viewModel.uiSettings.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showCategoryManager by remember { mutableStateOf(false) }
    var showRemoveConfirm by remember { mutableStateOf(false) }

    val selectionMode = state.selectedKeys.isNotEmpty()
    BackHandler(enabled = selectionMode) {
        viewModel.clearSelection()
    }

    val activeSourceList = if (state.mediaTypeIndex == 0) state.animeLibrary else state.mangaLibrary
    val continueItems = remember(state.animeContinue, state.mangaContinue) {
        (state.animeContinue.take(4) + state.mangaContinue.take(4)).distinctBy { it.id to it.isAnime }
    }

    val filteredList = remember(
        activeSourceList,
        state.searchQuery,
        state.selectedCategoryKey,
        state.entryCategories,
        state.downloadedKeys,
        uiSettings.downloadedOnly,
        state.sortMode,
        titleLanguage,
    ) {
        val query = state.searchQuery.trim().lowercase()
        val offlineFiltered = if (uiSettings.downloadedOnly) {
            activeSourceList.filter { media ->
                val titleLower = media.displayTitle(titleLanguage).lowercase()
                val mainLower = media.mainName().lowercase()
                media.id < 0 || state.downloadedKeys.any { it.contains(titleLower) || it.contains(mainLower) }
            }
        } else {
            activeSourceList
        }
        val key = state.selectedCategoryKey
        val byCategory = when {
            key == LocalLibraryState.KEY_ALL -> offlineFiltered
            key == LocalLibraryState.KEY_CURRENT -> offlineFiltered.filter {
                val st = it.userStatus.orEmpty().uppercase()
                st == "CURRENT" || st == "REPEATING" || st == "WATCHING" || st == "READING" || st.isBlank()
            }
            key == LocalLibraryState.KEY_COMPLETED -> offlineFiltered.filter {
                it.userStatus.equals("COMPLETED", ignoreCase = true)
            }
            key == LocalLibraryState.KEY_PAUSED -> offlineFiltered.filter {
                it.userStatus.equals("PAUSED", ignoreCase = true)
            }
            key == LocalLibraryState.KEY_PLANNING -> offlineFiltered.filter {
                it.userStatus.equals("PLANNING", ignoreCase = true)
            }
            key.startsWith(LocalLibraryState.CUSTOM_PREFIX) -> {
                val catId = key.removePrefix(LocalLibraryState.CUSTOM_PREFIX)
                offlineFiltered.filter { media ->
                    val mediaKey = LocalLibraryState.mediaKey(media.isAnime, media.id)
                    state.entryCategories[mediaKey]?.contains(catId) == true
                }
            }
            else -> offlineFiltered
        }
        val byQuery = if (query.isBlank()) {
            byCategory
        } else {
            byCategory.filter { media ->
                media.displayTitle(titleLanguage).lowercase().contains(query) ||
                    media.mainName().lowercase().contains(query) ||
                    media.nameRomaji.lowercase().contains(query)
            }
        }
        when (state.sortMode) {
            LibrarySortMode.UPDATED -> byQuery.sortedByDescending { it.userUpdatedAt ?: 0L }
            LibrarySortMode.TITLE -> byQuery.sortedBy { it.displayTitle(titleLanguage).lowercase() }
            LibrarySortMode.PROGRESS -> byQuery.sortedByDescending { it.userProgress ?: 0 }
            LibrarySortMode.SCORE -> byQuery.sortedByDescending { it.meanScore ?: it.userScore }
        }
    }

    val resumeTarget = remember(state.mediaTypeIndex, state.animeContinue, state.mangaContinue, filteredList) {
        val list = if (state.mediaTypeIndex == 0) state.animeContinue else state.mangaContinue
        list.firstOrNull() ?: filteredList.firstOrNull()
    }
    val selectedItems = remember(activeSourceList, state.selectedKeys) {
        if (state.selectedKeys.isEmpty()) {
            emptyList()
        } else {
            activeSourceList.filter { LocalLibraryState.mediaKey(it.isAnime, it.id) in state.selectedKeys }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Sticky Top Header matching Stitch Library (Washi Light & Sumi Dark)
            Surface(
                color = if (selectionMode) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.96f)
                } else {
                    MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (selectionMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = viewModel::clearSelection,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear selection",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                                Text(
                                    text = "${selectedItems.size} selected",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = {
                                        if (filteredList.isNotEmpty() &&
                                            selectedItems.size >= filteredList.size
                                        ) {
                                            viewModel.clearSelection()
                                        } else {
                                            viewModel.selectAll(filteredList)
                                        }
                                    },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SelectAll,
                                        contentDescription = "Select all visible",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                                IconButton(
                                    enabled = selectedItems.isNotEmpty() && !state.isDeletingSelected,
                                    onClick = { showRemoveConfirm = true },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove selected",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    } else {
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
                                text = "SHENRYU",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (uiSettings.downloadedOnly) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                ) {
                                    Text(
                                        text = "Offline",
                                        style = MaterialTheme.shenryuColors.monoStyle,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            if (uiSettings.incognitoMode) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.VisibilityOff,
                                            contentDescription = "Incognito",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = "Incognito",
                                            style = MaterialTheme.shenryuColors.monoStyle,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            ) {
                                Text(
                                    text = "${filteredList.size} Titles",
                                    style = MaterialTheme.shenryuColors.monoStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                    }

                    // Search Pill + Display Mode & Sort
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                if (state.searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search library...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                BasicTextField(
                                    value = state.searchQuery,
                                    onValueChange = viewModel::updateSearchQuery,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (state.searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { viewModel.updateSearchQuery("") },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear library search",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = viewModel::toggleDisplayMode,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = if (state.isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                    contentDescription = "Display mode",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = viewModel::cycleSortMode,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "Sort (${state.sortMode.label})",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    // Anime | Manga Segmented Toggle Pill
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf("Anime" to 0, "Manga" to 1).forEach { (label, idx) ->
                                val selected = state.mediaTypeIndex == idx
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        )
                                        .clickable { viewModel.selectMediaType(idx) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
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

                    // Scrollable Category Filter Chips (Current primary, Custom ordered, All last) + Manage button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        state.categoryTabs.forEach { category ->
                            val selected = state.selectedCategoryKey == category.key
                            val dotColor = when (category.key) {
                                LocalLibraryState.KEY_ALL -> null
                                LocalLibraryState.KEY_CURRENT -> MaterialTheme.shenryuColors.statusWatching
                                LocalLibraryState.KEY_COMPLETED -> MaterialTheme.shenryuColors.statusCompleted
                                LocalLibraryState.KEY_PAUSED -> MaterialTheme.shenryuColors.statusPaused
                                LocalLibraryState.KEY_PLANNING -> MaterialTheme.shenryuColors.statusPlanning
                                else -> MaterialTheme.shenryuColors.dragonGold
                            }
                            Surface(
                                onClick = { viewModel.selectCategory(category.key) },
                                shape = CircleShape,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (dotColor != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(dotColor),
                                        )
                                    }
                                    Text(
                                        text = category.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = { showCategoryManager = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Label,
                                    contentDescription = "Manage Categories",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Categories",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

            // Main Pull-to-Refresh Library Content
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = { viewModel.refresh(isInitial = false) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (state.isLoading && activeSourceList.isEmpty()) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = ShenryuNavClearance,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(9) {
                            ShimmerBox(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(2f / 3f),
                                shape = RoundedCornerShape(16.dp),
                            )
                        }
                    }
                } else if (state.isGridView) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = ShenryuNavClearance + if (resumeTarget != null) 60.dp else 0.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (!loggedIn) {
                            item(span = { GridItemSpan(3) }) {
                                GuestTrackerBanner(
                                    onSignIn = { authRepository.launchAnilistLogin(context) },
                                    onOpenBrowse = { onSwitchTab(2) },
                                    onOpenSettings = onOpenSettings,
                                )
                            }
                        }

                        if (continueItems.isNotEmpty() && state.searchQuery.isBlank()) {
                            item(span = { GridItemSpan(3) }) {
                                CollapsibleContinueStrip(
                                    items = continueItems,
                                    expanded = state.continueExpanded,
                                    onToggle = viewModel::toggleContinueExpanded,
                                    onOpenMedia = { media ->
                                        onOpenMedia(media.copy(cameFromContinue = true))
                                    },
                                )
                            }
                        }

                        if (filteredList.isEmpty()) {
                            item(span = { GridItemSpan(3) }) {
                                EmptyLibraryCard(
                                    isAnime = state.mediaTypeIndex == 0,
                                    hasSearch = state.searchQuery.isNotBlank(),
                                    onClearSearch = { viewModel.updateSearchQuery("") },
                                    onBrowseSources = { onSwitchTab(2) },
                                    onOpenExtensions = onOpenExtensions,
                                )
                            }
                        } else {
                            items(
                                items = filteredList,
                                key = { "${it.id}_${it.isAnime}" },
                            ) { media ->
                                val isSelected = LocalLibraryState.mediaKey(media.isAnime, media.id) in state.selectedKeys
                                LibraryPosterCard(
                                    media = media,
                                    hasMal = malUser != null && media.idMal != null,
                                    isSelected = isSelected,
                                    selectionMode = selectionMode,
                                    onClick = {
                                        if (selectionMode) {
                                            viewModel.toggleSelection(media)
                                        } else {
                                            onOpenMedia(media)
                                        }
                                    },
                                    onLongClick = { viewModel.toggleSelection(media) },
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = ShenryuNavClearance + if (resumeTarget != null) 60.dp else 0.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (!loggedIn) {
                            item {
                                GuestTrackerBanner(
                                    onSignIn = { authRepository.launchAnilistLogin(context) },
                                    onOpenBrowse = { onSwitchTab(2) },
                                    onOpenSettings = onOpenSettings,
                                )
                            }
                        }
                        if (continueItems.isNotEmpty() && state.searchQuery.isBlank()) {
                            item {
                                CollapsibleContinueStrip(
                                    items = continueItems,
                                    expanded = state.continueExpanded,
                                    onToggle = viewModel::toggleContinueExpanded,
                                    onOpenMedia = { media ->
                                        onOpenMedia(media.copy(cameFromContinue = true))
                                    },
                                )
                            }
                        }
                        if (filteredList.isEmpty()) {
                            item {
                                EmptyLibraryCard(
                                    isAnime = state.mediaTypeIndex == 0,
                                    hasSearch = state.searchQuery.isNotBlank(),
                                    onClearSearch = { viewModel.updateSearchQuery("") },
                                    onBrowseSources = { onSwitchTab(2) },
                                    onOpenExtensions = onOpenExtensions,
                                )
                            }
                        } else {
                            items(
                                items = filteredList,
                                key = { "${it.id}_${it.isAnime}" },
                            ) { media ->
                                val isSelected = LocalLibraryState.mediaKey(media.isAnime, media.id) in state.selectedKeys
                                LibraryListRow(
                                    media = media,
                                    isSelected = isSelected,
                                    selectionMode = selectionMode,
                                    onClick = {
                                        if (selectionMode) {
                                            viewModel.toggleSelection(media)
                                        } else {
                                            onOpenMedia(media)
                                        }
                                    },
                                    onLongClick = { viewModel.toggleSelection(media) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Contextual Remove FAB when multi-selecting, or Resume FAB otherwise
        if (selectionMode && selectedItems.isNotEmpty()) {
            Surface(
                onClick = { if (!state.isDeletingSelected) showRemoveConfirm = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = ShenryuNavClearance),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
                shadowElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (state.isDeletingSelected) "Removing..." else "Remove (${selectedItems.size})",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        } else if (resumeTarget != null) {
            Surface(
                onClick = { onOpenMedia(resumeTarget.copy(cameFromContinue = true)) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = ShenryuNavClearance),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Resume",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
        if (showCategoryManager) {
            CategoryManagerDialog(
                localLibraryStore = viewModel.localLibraryStore,
                onDismiss = { showCategoryManager = false },
            )
        }
        if (showRemoveConfirm && selectedItems.isNotEmpty()) {
            val hasTrackedSelection = loggedIn && selectedItems.any { it.userListId != null }
            var removeFromTrackers by remember(selectedItems) { mutableStateOf(hasTrackedSelection) }
            AlertDialog(
                onDismissRequest = {
                    if (!state.isDeletingSelected) showRemoveConfirm = false
                },
                title = {
                    Text(
                        "Remove ${selectedItems.size} ${if (selectedItems.size == 1) "title" else "titles"}?",
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "These titles will be removed from your SHENRYU library.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (hasTrackedSelection) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { removeFromTrackers = !removeFromTrackers }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Checkbox(
                                    checked = removeFromTrackers,
                                    onCheckedChange = { removeFromTrackers = it },
                                )
                                Column {
                                    Text(
                                        text = "Also remove from AniList / MAL",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    )
                                    Text(
                                        text = "Synced entries reappear on refresh unless removed remotely.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !state.isDeletingSelected,
                        onClick = {
                            viewModel.removeSelected(
                                items = selectedItems,
                                removeFromTrackers = removeFromTrackers,
                            )
                            showRemoveConfirm = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text("Remove")
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !state.isDeletingSelected,
                        onClick = { showRemoveConfirm = false },
                    ) {
                        Text("Cancel")
                    }
                },
            )
        }
    }
}

@Composable
private fun CollapsibleContinueStrip(
    items: List<Media>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenMedia: (Media) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "CONTINUE WATCHING / READING",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items, key = { "cont_${it.id}_${it.isAnime}" }) { media ->
                        Surface(
                            onClick = { onOpenMedia(media) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Row(
                                modifier = Modifier.padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val displayTitle = media.displayTitle(LocalTitleLanguage.current)
                                ShenryuImage(
                                    url = media.cover,
                                    contentDescription = displayTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 36.dp, height = 48.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                                Column(
                                    modifier = Modifier.padding(end = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = displayTitle,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.width(96.dp),
                                    )
                                    val unit = if (media.isAnime) "EP" else "Ch"
                                    val next = (media.userProgress ?: 0) + 1
                                    Text(
                                        text = "$unit $next",
                                        style = MaterialTheme.shenryuColors.monoStyle,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryPosterCard(
    media: Media,
    hasMal: Boolean,
    isSelected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val displayTitle = media.displayTitle(LocalTitleLanguage.current)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = if (isSelected) {
                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            } else {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                ShenryuImage(
                    url = media.cover,
                    contentDescription = displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                    )
                }
                val badgeText = if (media.isAnime) {
                    "EP ${media.userProgress ?: 0}"
                } else {
                    "Ch ${media.userProgress ?: 0}"
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.shenryuColors.dragonGold,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.shenryuColors.monoStyle,
                        color = Color(0xFF14120E),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }

                if (selectionMode) {
                    Surface(
                        shape = CircleShape,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                    ) {
                        Icon(
                            imageVector = if (isSelected) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.RadioButtonUnchecked
                            },
                            contentDescription = if (isSelected) "Selected" else "Not selected",
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .padding(2.dp)
                                .size(20.dp),
                        )
                    }
                }

                val trackerTag = when {
                    media.id < 0 -> "SRC"
                    hasMal -> "MAL"
                    else -> "AL"
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                ) {
                    Text(
                        text = trackerTag,
                        style = MaterialTheme.shenryuColors.monoStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Text(
            text = displayTitle,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryListRow(
    media: Media,
    isSelected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = if (isSelected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        val displayTitle = media.displayTitle(LocalTitleLanguage.current)
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ShenryuImage(
                url = media.cover,
                contentDescription = displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 48.dp, height = 72.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val unit = if (media.isAnime) "EP" else "Ch"
                val total = if (media.isAnime) media.anime?.totalEpisodes else media.manga?.totalChapters
                Text(
                    text = "$unit ${media.userProgress ?: 0}${total?.let { " / $it" } ?: ""}",
                    style = MaterialTheme.shenryuColors.monoStyle,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (selectionMode) {
                Icon(
                    imageVector = if (isSelected) {
                        Icons.Rounded.CheckCircle
                    } else {
                        Icons.Rounded.RadioButtonUnchecked
                    },
                    contentDescription = if (isSelected) "Selected" else "Not selected",
                    tint = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun GuestTrackerBanner(
    onSignIn: () -> Unit,
    onOpenBrowse: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Sync Your Anime & Manga Library",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = "Sign in with AniList or restore a .tachibk backup from More -> Backup & Restore, or browse sources immediately.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onSignIn,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sign In")
                }
                OutlinedButton(
                    onClick = onOpenBrowse,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Text("Browse")
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Text("Settings")
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    isAnime: Boolean,
    hasSearch: Boolean,
    onClearSearch: () -> Unit,
    onBrowseSources: () -> Unit,
    onOpenExtensions: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = if (hasSearch) "No matching titles" else if (isAnime) "Your Anime Library is empty" else "Your Manga Library is empty",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = if (hasSearch) {
                    "Try a different search query or switch category filters."
                } else {
                    "Open Browse to explore sources or add compatible extensions."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasSearch) {
                    Button(onClick = onClearSearch, shape = CircleShape) {
                        Text("Clear Search")
                    }
                } else {
                    Button(onClick = onBrowseSources, shape = CircleShape) {
                        Text("Open Browse")
                    }
                    OutlinedButton(onClick = onOpenExtensions, shape = CircleShape) {
                        Text("Extensions")
                    }
                }
            }
        }
    }
}
