package app.shenryu.feature.manga

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shenryu.core.model.Media
import app.shenryu.core.ui.ActiveSourcesRow
import app.shenryu.core.ui.ErrorStateView
import app.shenryu.core.ui.MediaLargeCard
import app.shenryu.core.ui.ShenryuHeroActionCard
import app.shenryu.core.ui.ShenryuTopSearchRow
import app.shenryu.core.ui.ShenryuTrendingPager
import app.shenryu.data.repository.AuthRepository
import app.shenryu.feature.home.MediaCarouselSection
import app.shenryu.feature.home.ProfileQuickSheet
import app.shenryu.ui.theme.LocalTitleLanguage
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MangaBrowseScreen(
    onOpenMedia: (Media) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenTopScore: () -> Unit = onOpenSearch,
    onOpenGenres: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExtensions: () -> Unit = {},
    onOpenSourceBrowse: (Int) -> Unit = {},
    viewModel: MangaBrowseViewModel = koinViewModel(),
    authRepository: AuthRepository = koinInject(),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val trustedSources by viewModel.trustedSourceNames.collectAsStateWithLifecycle()
    val trustedSourceIcons by viewModel.trustedSourceIcons.collectAsStateWithLifecycle()
    val uiSettings by viewModel.uiSettings.collectAsStateWithLifecycle()
    val user by authRepository.userProfile.collectAsStateWithLifecycle()
    val malUser by authRepository.malUser.collectAsStateWithLifecycle()
    val discordUser by authRepository.discordUser.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var showProfileSheet by remember { mutableStateOf(false) }

    val showScrollTop by remember { derivedStateOf { listState.firstVisibleItemIndex > 1 } }
    val shouldLoadMore by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 4 && last >= total - 4
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) viewModel.loadNextPage()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.loadAll(initial = false) },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Trending ViewPager (464.dp) + floating pill Search Bar + 52.dp Avatar
                item {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        ShenryuTrendingPager(
                            items = state.trendingManga,
                            smallView = uiSettings.smallView,
                            bannerAnimations = uiSettings.bannerAnimations,
                            animationSpeed = uiSettings.animationSpeed,
                            unitLabel = "Chapters",
                            onOpenMedia = onOpenMedia,
                        )
                        ShenryuTopSearchRow(
                            hint = "Manga",
                            avatarUrl = user?.avatar,
                            onSearchClick = onOpenSearch,
                            onAvatarClick = { showProfileSheet = true },
                        )
                    }
                }

                // GENRES & TOP SCORE 72.dp hero cards
                item {
                    val genreBg = state.trendingManga.getOrNull(1)?.banner ?: state.trendingManga.firstOrNull()?.cover
                    val topBg = state.trendingManga.getOrNull(2)?.banner ?: state.trendingNovels.firstOrNull()?.cover
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ShenryuHeroActionCard(
                            title = "Genres",
                            imageUrl = genreBg,
                            onClick = onOpenGenres,
                            modifier = Modifier.weight(1f),
                        )
                        ShenryuHeroActionCard(
                            title = "Top Score",
                            imageUrl = topBg,
                            onClick = onOpenTopScore,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                item {
                    ActiveSourcesRow(
                        sourceNames = trustedSources,
                        sourceIcons = trustedSourceIcons,
                        onSelectSource = onOpenSourceBrowse,
                        onOpenExtensions = onOpenExtensions,
                    )
                }

                if (state.trendingNovels.isNotEmpty()) {
                    item {
                        MediaCarouselSection(
                            title = "Trending Novel",
                            items = state.trendingNovels,
                            onOpenMedia = onOpenMedia,
                        )
                    }
                }

                // Popular header + Include List switch
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Popular Manga",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Include List", style = MaterialTheme.typography.labelMedium)
                            Switch(
                                checked = state.includeMyList,
                                onCheckedChange = viewModel::toggleIncludeList,
                            )
                        }
                    }
                }

                state.error?.let { err ->
                    item { ErrorStateView(message = err, onRetry = { viewModel.loadAll(true) }) }
                }

                items(state.popular, key = { "pop_manga_${it.id}" }) { media ->
                    MediaLargeCard(
                        title = media.displayTitle(LocalTitleLanguage.current),
                        subtitle = media.genres.take(3).joinToString(" • "),
                        coverUrl = media.cover,
                        bannerUrl = media.banner,
                        score = media.meanScore,
                        extraInfo = listOfNotNull(media.format, media.status).joinToString(" • "),
                        totalCount = media.manga?.totalChapters,
                        totalUnit = "Chapters",
                        isOngoing = media.status.equals("RELEASING", ignoreCase = true),
                        onClick = { onOpenMedia(media) },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }

                if (state.isLoading || state.isLoadingMore) {
                    item {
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

        AnimatedVisibility(
            visible = showScrollTop,
            enter = scaleIn(),
            exit = scaleOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 96.dp),
        ) {
            FloatingActionButton(
                onClick = { scope.launch { listState.animateScrollToItem(0) } },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Scroll to top")
            }
        }
    }

    if (showProfileSheet) {
        ProfileQuickSheet(
            user = user,
            malUser = malUser,
            discordUser = discordUser,
            onDismiss = { showProfileSheet = false },
            onLoginAnilist = {
                showProfileSheet = false
                authRepository.launchAnilistLogin(context)
            },
            onLogoutAnilist = {
                scope.launch { authRepository.logoutAnilist() }
                showProfileSheet = false
            },
            onToggleMal = {
                if (malUser == null) scope.launch { authRepository.launchMalLogin(context) }
                else scope.launch { authRepository.logoutMal() }
            },
            onToggleDiscord = {
                if (discordUser != null) scope.launch { authRepository.logoutDiscord() }
                else {
                    showProfileSheet = false
                    onOpenSettings()
                }
            },
            onOpenExtensions = {
                showProfileSheet = false
                onOpenExtensions()
            },
            onOpenSettings = {
                showProfileSheet = false
                onOpenSettings()
            },
        )
    }
}
