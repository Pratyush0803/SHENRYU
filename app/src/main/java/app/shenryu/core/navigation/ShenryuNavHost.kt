package app.shenryu.core.navigation

import android.content.Intent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import app.shenryu.core.ui.ShenryuBottomBar
import app.shenryu.core.ui.ShenryuNavTab
import app.shenryu.data.anilist.AnilistConstants
import app.shenryu.feature.anime.AnimeBrowseScreen
import app.shenryu.feature.browse.BrowseScreen
import app.shenryu.feature.calendar.ReleaseCalendarScreen
import app.shenryu.feature.character.CharacterDetailsScreen
import app.shenryu.feature.creator.AuthorDetailsScreen
import app.shenryu.feature.creator.StudioDetailsScreen
import app.shenryu.feature.details.MediaDetailsScreen
import app.shenryu.feature.extensions.ExtensionsScreen
import app.shenryu.feature.home.HomeScreen
import app.shenryu.feature.imagesearch.ImageSearchScreen
import app.shenryu.feature.manga.MangaBrowseScreen
import app.shenryu.feature.more.MoreScreen
import app.shenryu.feature.novel.NovelReaderActivity
import app.shenryu.feature.player.VideoPlayerActivity
import app.shenryu.feature.reader.MangaReaderActivity
import app.shenryu.feature.search.GenreDirectoryScreen
import app.shenryu.feature.search.SearchScreen
import app.shenryu.feature.settings.FaqScreen
import app.shenryu.feature.settings.NovelSettingsScreen
import app.shenryu.feature.settings.PlayerSettingsScreen
import app.shenryu.feature.settings.ReaderSettingsScreen
import app.shenryu.feature.settings.SettingsScreen
import app.shenryu.feature.settings.UiSettingsScreen
import app.shenryu.feature.sources.SourceBrowseScreen
import app.shenryu.feature.updates.UpdatesScreen
import app.shenryu.feature.updates.UpdatesViewModel
import app.shenryu.feature.userlist.UserListScreen
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun ShenryuNavHost(
    navController: NavHostController,
    defaultStartUpTab: Int,
) {
    val context = LocalContext.current

    NavHost(
        navController = navController,
        startDestination = ShenryuRoute.MainTabs,
        enterTransition = { fadeIn() },
        exitTransition = { fadeOut() },
    ) {
        composable<ShenryuRoute.MainTabs> {
            MainTabsShell(
                initialTab = defaultStartUpTab.coerceIn(0, 3),
                onOpenMedia = { media ->
                    navController.navigate(
                        ShenryuRoute.MediaDetails(
                            mediaId = media.id,
                            cameFromContinue = media.cameFromContinue,
                            initialTab = if (media.cameFromContinue) 1 else 0,
                        ),
                    )
                },
                onOpenSearch = { type, sortBy ->
                    navController.navigate(ShenryuRoute.Search(type = type, sortBy = sortBy))
                },
                onOpenGenres = { type ->
                    navController.navigate(ShenryuRoute.GenreDirectory(type = type))
                },
                onOpenCalendar = { navController.navigate(ShenryuRoute.Calendar) },
                onOpenImageSearch = { navController.navigate(ShenryuRoute.ImageSearch) },
                onOpenUserList = { uid, name, isAnime ->
                    navController.navigate(ShenryuRoute.UserList(uid, name, isAnime))
                },
                onOpenSettings = { navController.navigate(ShenryuRoute.Settings) },
                onOpenUiSettings = { navController.navigate(ShenryuRoute.UiSettingsRoute) },
                onOpenPlayerSettings = { navController.navigate(ShenryuRoute.PlayerSettingsRoute) },
                onOpenReaderSettings = { navController.navigate(ShenryuRoute.ReaderSettingsRoute) },
                onOpenNovelSettings = { navController.navigate(ShenryuRoute.NovelSettingsRoute) },
                onOpenFaq = { navController.navigate(ShenryuRoute.Faq) },
                onOpenExtensions = { type -> navController.navigate(ShenryuRoute.Extensions(type)) },
                onOpenSourceBrowse = { type, idx, query ->
                    navController.navigate(ShenryuRoute.SourceBrowse(type = type, sourceIndex = idx, initialQuery = query))
                },
            )
        }

        composable<ShenryuRoute.Search> { backStackEntry ->
            val route = backStackEntry.toRoute<ShenryuRoute.Search>()
            SearchScreen(
                route = route,
                onBack = { navController.popBackStack() },
                onOpenMedia = { media ->
                    navController.navigate(ShenryuRoute.MediaDetails(media.id))
                },
                onOpenSourceBrowse = { type, idx, query ->
                    navController.navigate(ShenryuRoute.SourceBrowse(type = type, sourceIndex = idx, initialQuery = query))
                },
                onOpenImageSearch = { navController.navigate(ShenryuRoute.ImageSearch) },
            )
        }

        composable<ShenryuRoute.GenreDirectory> { backStackEntry ->
            val route = backStackEntry.toRoute<ShenryuRoute.GenreDirectory>()
            GenreDirectoryScreen(
                type = route.type,
                onBack = { navController.popBackStack() },
                onSelectGenre = { genre ->
                    navController.navigate(ShenryuRoute.Search(type = route.type, genre = genre))
                },
            )
        }

        composable<ShenryuRoute.MediaDetails> { backStackEntry ->
            val route = backStackEntry.toRoute<ShenryuRoute.MediaDetails>()
            val sessionScope = rememberCoroutineScope()
            MediaDetailsScreen(
                mediaId = route.mediaId,
                isMal = route.isMal,
                initialTab = route.initialTab,
                onBack = { navController.popBackStack() },
                onOpenMedia = { media ->
                    navController.navigate(ShenryuRoute.MediaDetails(media.id))
                },
                onOpenCharacter = { ch ->
                    navController.navigate(ShenryuRoute.CharacterDetails(ch.id, ch.name, ch.image))
                },
                onOpenStudio = { id, name ->
                    navController.navigate(ShenryuRoute.StudioDetails(id, name))
                },
                onOpenAuthor = { id, name ->
                    navController.navigate(ShenryuRoute.AuthorDetails(id, name))
                },
                onSearchGenre = { type, genre ->
                    navController.navigate(ShenryuRoute.Search(type = type, genre = genre))
                },
                onSearchTag = { type, tag ->
                    navController.navigate(ShenryuRoute.Search(type = type, tag = tag))
                },
                onPlayEpisode = { session ->
                    sessionScope.launch { session.open(context, VideoPlayerActivity::class.java) }
                },
                onReadChapter = { session ->
                    sessionScope.launch { session.open(context, MangaReaderActivity::class.java) }
                },
                onOpenNovelUrl = { title, url ->
                    context.startActivity(NovelReaderActivity.createIntent(context, title, url))
                },
                onOpenExtensions = { type ->
                    navController.navigate(ShenryuRoute.Extensions(type))
                },
            )
        }

        composable<ShenryuRoute.UserList> { backStackEntry ->
            val route = backStackEntry.toRoute<ShenryuRoute.UserList>()
            UserListScreen(
                userId = route.userId,
                username = route.username,
                isAnime = route.isAnime,
                onBack = { navController.popBackStack() },
                onOpenMedia = { media ->
                    navController.navigate(ShenryuRoute.MediaDetails(media.id))
                },
            )
        }

        composable<ShenryuRoute.Calendar> {
            ReleaseCalendarScreen(
                onBack = { navController.popBackStack() },
                onOpenMedia = { media ->
                    navController.navigate(ShenryuRoute.MediaDetails(media.id))
                },
            )
        }

        composable<ShenryuRoute.CharacterDetails> { backStackEntry ->
            val route = backStackEntry.toRoute<ShenryuRoute.CharacterDetails>()
            CharacterDetailsScreen(
                characterId = route.characterId,
                initialName = route.name,
                initialImage = route.image,
                onBack = { navController.popBackStack() },
                onOpenMedia = { media ->
                    navController.navigate(ShenryuRoute.MediaDetails(media.id))
                },
            )
        }

        composable<ShenryuRoute.AuthorDetails> { backStackEntry ->
            val route = backStackEntry.toRoute<ShenryuRoute.AuthorDetails>()
            AuthorDetailsScreen(
                authorId = route.authorId,
                initialName = route.name,
                onBack = { navController.popBackStack() },
                onOpenMedia = { media ->
                    navController.navigate(ShenryuRoute.MediaDetails(media.id))
                },
            )
        }

        composable<ShenryuRoute.StudioDetails> { backStackEntry ->
            val route = backStackEntry.toRoute<ShenryuRoute.StudioDetails>()
            StudioDetailsScreen(
                studioId = route.studioId,
                initialName = route.name,
                onBack = { navController.popBackStack() },
                onOpenMedia = { media ->
                    navController.navigate(ShenryuRoute.MediaDetails(media.id))
                },
            )
        }

        composable<ShenryuRoute.ImageSearch> {
            ImageSearchScreen(
                onBack = { navController.popBackStack() },
                onOpenMediaId = { id ->
                    navController.navigate(ShenryuRoute.MediaDetails(mediaId = id))
                },
            )
        }

        composable<ShenryuRoute.Extensions> { backStackEntry ->
            val route = backStackEntry.toRoute<ShenryuRoute.Extensions>()
            ExtensionsScreen(
                initialType = route.initialType,
                onBack = { navController.popBackStack() },
                onOpenSourceBrowse = { type, idx ->
                    navController.navigate(ShenryuRoute.SourceBrowse(type = type, sourceIndex = idx))
                },
            )
        }

        composable<ShenryuRoute.SourceBrowse> { backStackEntry ->
            val route = backStackEntry.toRoute<ShenryuRoute.SourceBrowse>()
            SourceBrowseScreen(
                type = route.type,
                sourceIndex = route.sourceIndex,
                initialQuery = route.initialQuery,
                onBack = { navController.popBackStack() },
                onOpenMediaId = { mediaId ->
                    navController.navigate(ShenryuRoute.MediaDetails(mediaId = mediaId, initialTab = 1))
                },
            )
        }

        composable<ShenryuRoute.Settings> {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenUiSettings = { navController.navigate(ShenryuRoute.UiSettingsRoute) },
                onOpenPlayerSettings = { navController.navigate(ShenryuRoute.PlayerSettingsRoute) },
                onOpenReaderSettings = { navController.navigate(ShenryuRoute.ReaderSettingsRoute) },
                onOpenNovelSettings = { navController.navigate(ShenryuRoute.NovelSettingsRoute) },
                onOpenExtensions = { navController.navigate(ShenryuRoute.Extensions()) },
                onOpenFaq = { navController.navigate(ShenryuRoute.Faq) },
            )
        }

        composable<ShenryuRoute.UiSettingsRoute> {
            UiSettingsScreen(onBack = { navController.popBackStack() })
        }
        composable<ShenryuRoute.PlayerSettingsRoute> {
            PlayerSettingsScreen(onBack = { navController.popBackStack() })
        }
        composable<ShenryuRoute.ReaderSettingsRoute> {
            ReaderSettingsScreen(onBack = { navController.popBackStack() })
        }
        composable<ShenryuRoute.NovelSettingsRoute> {
            NovelSettingsScreen(onBack = { navController.popBackStack() })
        }
        composable<ShenryuRoute.Faq> {
            FaqScreen(onBack = { navController.popBackStack() })
        }
    }
}

@Composable
private fun MainTabsShell(
    initialTab: Int,
    onOpenMedia: (app.shenryu.core.model.Media) -> Unit,
    onOpenSearch: (type: String, sortBy: String?) -> Unit,
    onOpenGenres: (type: String) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenImageSearch: () -> Unit,
    onOpenUserList: (userId: Int, username: String, isAnime: Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUiSettings: () -> Unit,
    onOpenPlayerSettings: () -> Unit,
    onOpenReaderSettings: () -> Unit,
    onOpenNovelSettings: () -> Unit,
    onOpenFaq: () -> Unit,
    onOpenExtensions: (type: String?) -> Unit,
    onOpenSourceBrowse: (type: String, sourceIndex: Int, initialQuery: String) -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = initialTab, pageCount = { 4 })
    val scope = rememberCoroutineScope()

    LaunchedEffect(initialTab) {
        if (pagerState.currentPage != initialTab) {
            pagerState.scrollToPage(initialTab)
        }
    }

    val tabs = listOf(
        ShenryuNavTab(0, "Library", Icons.Outlined.CollectionsBookmark, Icons.Rounded.CollectionsBookmark),
        ShenryuNavTab(1, "Updates", Icons.Outlined.Update, Icons.Rounded.Update),
        ShenryuNavTab(2, "Browse", Icons.Outlined.Explore, Icons.Rounded.Explore),
        ShenryuNavTab(3, "More", Icons.Outlined.MoreHoriz, Icons.Rounded.MoreHoriz),
    )

    var browseSubTab by remember { mutableIntStateOf(0) } // 0 = Anime, 1 = Manga
    val updatesViewModel: UpdatesViewModel = koinViewModel()

    Box(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = false,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            when (page) {
                0 -> HomeScreen(
                    onOpenMedia = onOpenMedia,
                    onOpenUserList = onOpenUserList,
                    onOpenSettings = onOpenSettings,
                    onOpenExtensions = { onOpenExtensions(null) },
                    onSwitchTab = { target ->
                        when (target) {
                            0 -> {
                                browseSubTab = 0
                                scope.launch { pagerState.animateScrollToPage(2) }
                            }
                            2 -> {
                                browseSubTab = 1
                                scope.launch { pagerState.animateScrollToPage(2) }
                            }
                            else -> scope.launch { pagerState.animateScrollToPage(target.coerceIn(0, 3)) }
                        }
                    },
                )
                1 -> UpdatesScreen(
                    onOpenMedia = onOpenMedia,
                    viewModel = updatesViewModel,
                )
                2 -> BrowseScreen(
                    initialSubTab = browseSubTab,
                    onOpenMedia = onOpenMedia,
                    onOpenSearch = onOpenSearch,
                    onOpenGenres = onOpenGenres,
                    onOpenCalendar = onOpenCalendar,
                    onOpenImageSearch = onOpenImageSearch,
                    onOpenSourceBrowse = onOpenSourceBrowse,
                )
                else -> MoreScreen(
                    onOpenLibrary = { scope.launch { pagerState.animateScrollToPage(0) } },
                    onOpenUserList = onOpenUserList,
                    onOpenExtensions = { onOpenExtensions(null) },
                    onOpenSettings = onOpenSettings,
                    onOpenFaq = onOpenFaq,
                )
            }
        }

        val isUpdatesTab = pagerState.currentPage == 1
        ShenryuBottomBar(
            tabs = tabs,
            selectedIndex = pagerState.currentPage,
            onSelect = { idx -> scope.launch { pagerState.scrollToPage(idx) } },
            fabIcon = if (isUpdatesTab) Icons.Rounded.Refresh else Icons.Rounded.Search,
            fabContentDescription = if (isUpdatesTab) "Refresh updates" else "Global search",
            onFabClick = {
                if (isUpdatesTab) {
                    updatesViewModel.refresh(isInitial = false)
                } else {
                    onOpenSearch(if (browseSubTab == 1 && pagerState.currentPage == 2) "MANGA" else "ANIME", null)
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
