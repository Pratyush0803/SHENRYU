package app.shenryu.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shenryu.R
import app.shenryu.core.model.Media
import app.shenryu.core.model.UserProfile
import app.shenryu.core.ui.ErrorStateView
import app.shenryu.core.ui.KenBurnsBanner
import app.shenryu.core.ui.MediaCompactCard
import app.shenryu.core.ui.ShenryuHeroActionCard
import app.shenryu.core.ui.ShenryuImage
import app.shenryu.core.ui.ShimmerBox
import app.shenryu.data.discord.DiscordUser
import app.shenryu.data.mal.MalUser
import app.shenryu.data.repository.AuthRepository
import app.shenryu.ui.theme.shenryuColors
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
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
    val scope = rememberCoroutineScope()
    val loggedIn by viewModel.isAnilistLoggedIn.collectAsStateWithLifecycle()
    val user by viewModel.userProfile.collectAsStateWithLifecycle()
    val malUser by viewModel.malUser.collectAsStateWithLifecycle()
    val discordUser by viewModel.discordUser.collectAsStateWithLifecycle()
    val uiSettings by viewModel.uiSettings.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showProfileSheet by remember { mutableStateOf(false) }

    if (!loggedIn) {
        val isDark = uiSettings.darkMode ?: isSystemInDarkTheme()
        LoginPromptScreen(
            isDark = isDark,
            onLoginClick = { authRepository.launchAnilistLogin(context) },
            onBrowseAnime = { onSwitchTab(0) },
            onBrowseManga = { onSwitchTab(2) },
            onOpenSettings = onOpenSettings,
            onOpenExtensions = onOpenExtensions,
        )
        return
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh(isInitial = false) },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header: 216dp KenBurns banner + user stats + 52dp avatar + ANIME LIST / MANGA LIST cards
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    KenBurnsBanner(
                        imageUrl = user?.banner,
                        enabled = uiSettings.bannerAnimations,
                        animationSpeed = uiSettings.animationSpeed,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 28.dp, vertical = 22.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            if (user == null) {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 16.dp),
                                )
                            } else {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = user!!.username,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Episodes Watched:",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.62f),
                                        )
                                        Text(
                                            text = "${user!!.episodesWatched}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.shenryuColors.dragonGold,
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Chapters Read:",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.62f),
                                        )
                                        Text(
                                            text = "${user!!.chaptersRead}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.shenryuColors.dragonGold,
                                        )
                                    }
                                }
                            }

                            Card(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .clickable { showProfileSheet = true },
                                shape = CircleShape,
                                border = BorderStroke(1.5.dp, MaterialTheme.shenryuColors.dragonGold.copy(alpha = 0.7f)),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ),
                            ) {
                                ShenryuImage(
                                    url = user?.avatar,
                                    contentDescription = user?.username ?: "Account",
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        if (user != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                ShenryuHeroActionCard(
                                    title = "Anime List",
                                    imageUrl = state.animeBanner,
                                    onClick = { onOpenUserList(user!!.id, user!!.username, true) },
                                    modifier = Modifier.weight(1f),
                                )
                                ShenryuHeroActionCard(
                                    title = "Manga List",
                                    imageUrl = state.mangaBanner,
                                    onClick = { onOpenUserList(user!!.id, user!!.username, false) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            state.error?.let { msg ->
                item { ErrorStateView(message = msg, onRetry = { viewModel.refresh(true) }) }
            }

            val showFlags = uiSettings.homeLayoutShow
            val sectionSpecs = listOf(
                HomeSectionSpec(
                    index = 0,
                    title = "Continue Watching",
                    items = state.animeContinue,
                    emptyIcon = Icons.Rounded.Movie,
                    emptyText = "Nothing to continue watching yet.",
                    emptyAction = "Browse Anime" to { onSwitchTab(0) },
                ),
                HomeSectionSpec(
                    index = 2,
                    title = "Favorite Anime",
                    items = state.animeFav,
                    emptyIcon = Icons.Rounded.FavoriteBorder,
                    emptyText = "No favorite anime added yet.",
                ),
                HomeSectionSpec(
                    index = 1,
                    title = "Planned Anime",
                    items = state.animePlanned,
                    emptyIcon = Icons.Rounded.Movie,
                    emptyText = "No planned anime yet.",
                    emptyAction = "Browse Anime" to { onSwitchTab(0) },
                ),
                HomeSectionSpec(
                    index = 3,
                    title = "Continue Reading",
                    items = state.mangaContinue,
                    emptyIcon = Icons.AutoMirrored.Rounded.MenuBook,
                    emptyText = "Nothing to continue reading yet.",
                    emptyAction = "Browse Manga" to { onSwitchTab(2) },
                ),
                HomeSectionSpec(
                    index = 5,
                    title = "Favorite Manga",
                    items = state.mangaFav,
                    emptyIcon = Icons.Rounded.FavoriteBorder,
                    emptyText = "No favorite manga added yet.",
                ),
                HomeSectionSpec(
                    index = 4,
                    title = "Planned Manga",
                    items = state.mangaPlanned,
                    emptyIcon = Icons.AutoMirrored.Rounded.MenuBook,
                    emptyText = "No planned manga yet.",
                    emptyAction = "Browse Manga" to { onSwitchTab(2) },
                ),
                HomeSectionSpec(
                    index = 6,
                    title = "Recommended",
                    items = state.recommendations,
                    emptyIcon = Icons.Rounded.AutoAwesome,
                    emptyText = "Rate & track series to get recommendations.",
                ),
            )

            sectionSpecs.forEach { spec ->
                val enabled = showFlags.getOrElse(spec.index) { false }
                if (enabled) {
                    item(key = "home_sec_${spec.index}") {
                        HomeSectionCarousel(
                            spec = spec,
                            isLoading = state.isLoading,
                            onOpenMedia = onOpenMedia,
                        )
                    }
                }
            }
        }
    }

    if (showProfileSheet) {
        ProfileQuickSheet(
            user = user,
            malUser = malUser,
            discordUser = discordUser,
            onDismiss = { showProfileSheet = false },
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

private data class HomeSectionSpec(
    val index: Int,
    val title: String,
    val items: List<Media>,
    val emptyIcon: ImageVector,
    val emptyText: String,
    val emptyAction: Pair<String, () -> Unit>? = null,
)

@Composable
private fun HomeSectionCarousel(
    spec: HomeSectionSpec,
    isLoading: Boolean,
    onOpenMedia: (Media) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = spec.title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
        )
        when {
            isLoading && spec.items.isEmpty() -> {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    repeat(3) {
                        ShimmerBox(modifier = Modifier.size(108.dp, 160.dp))
                    }
                }
            }
            spec.items.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = spec.emptyIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f),
                        modifier = Modifier.size(32.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = spec.emptyText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp),
                    )
                    spec.emptyAction?.let { (label, action) ->
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = action,
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text(label)
                        }
                    }
                }
            }
            else -> {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(spec.items, key = { "${spec.title}_${it.id}" }) { media ->
                        val total = media.anime?.totalEpisodes ?: media.manga?.totalChapters
                        MediaCompactCard(
                            title = media.userPreferredName,
                            coverUrl = media.cover,
                            score = media.meanScore,
                            userProgress = media.userProgress,
                            totalCount = total,
                            badgeText = media.relation,
                            isOngoing = media.status.equals("RELEASING", ignoreCase = true),
                            isAdult = media.isAdult,
                            onClick = { onOpenMedia(media) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MediaCarouselSection(
    title: String,
    items: List<Media>,
    onOpenMedia: (Media) -> Unit,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (actionLabel != null && onActionClick != null) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable(onClick = onActionClick),
                )
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { "${title}_${it.id}" }) { media ->
                val total = media.anime?.totalEpisodes ?: media.manga?.totalChapters
                MediaCompactCard(
                    title = media.userPreferredName,
                    coverUrl = media.cover,
                    score = media.meanScore,
                    userProgress = media.userProgress,
                    totalCount = total,
                    badgeText = media.relation,
                    isOngoing = media.status.equals("RELEASING", ignoreCase = true),
                    isAdult = media.isAdult,
                    onClick = { onOpenMedia(media) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileQuickSheet(
    user: UserProfile?,
    malUser: MalUser?,
    discordUser: DiscordUser?,
    onDismiss: () -> Unit,
    onLogoutAnilist: (() -> Unit)? = null,
    onLoginAnilist: (() -> Unit)? = null,
    onToggleMal: () -> Unit,
    onToggleDiscord: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            if (user != null) {
                ListItem(
                    headlineContent = { Text(user.username) },
                    supportingContent = { Text("AniList connected") },
                    leadingContent = {
                        ShenryuImage(
                            url = user.avatar,
                            contentDescription = null,
                            modifier = Modifier.size(44.dp).clip(CircleShape),
                        )
                    },
                    trailingContent = {
                        onLogoutAnilist?.let { logout ->
                            IconButton(onClick = logout) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Logout AniList")
                            }
                        }
                    },
                )
            } else {
                ListItem(
                    headlineContent = { Text("AniList") },
                    supportingContent = { Text("Tap to sign in") },
                    leadingContent = { Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null) },
                    modifier = Modifier.clickable { onLoginAnilist?.invoke() },
                )
            }
            HorizontalDivider()
            ListItem(
                headlineContent = { Text(malUser?.name ?: "MyAnimeList") },
                supportingContent = { Text(if (malUser != null) "Connected" else "Tap to connect MAL") },
                leadingContent = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onToggleMal),
            )
            ListItem(
                headlineContent = { Text(discordUser?.username ?: "Discord Rich Presence") },
                supportingContent = { Text(if (discordUser != null) "Connected (tap to disconnect)" else "Configure in Settings") },
                leadingContent = { Icon(Icons.Rounded.Person, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onToggleDiscord),
            )
            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Extensions & Sources") },
                leadingContent = { Icon(Icons.Rounded.Extension, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onOpenExtensions),
            )
            ListItem(
                headlineContent = { Text("Settings") },
                leadingContent = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onOpenSettings),
            )
        }
    }
}

@Composable
private fun LoginPromptScreen(
    isDark: Boolean,
    onLoginClick: () -> Unit,
    onBrowseAnime: () -> Unit,
    onBrowseManga: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExtensions: () -> Unit,
) {
    val extended = MaterialTheme.shenryuColors
    val logoRes = if (isDark) R.drawable.ic_launcher_artwork_dark else R.drawable.ic_launcher_artwork

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainerLowest,
                        MaterialTheme.colorScheme.background,
                    ),
                ),
            ),
    ) {
        // Subtle ambient dragon-gold radial halo behind the emblem
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp)
                .size(320.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            extended.dragonGold.copy(alpha = if (isDark) 0.16f else 0.18f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Theme-matched circular crest holding the SHENRYU app artwork
            Surface(
                shape = CircleShape,
                color = if (isDark) Color(0xFF0E0B08) else Color(0xFFFBF2E6),
                border = BorderStroke(1.5.dp, extended.dragonGold.copy(alpha = 0.55f)),
                shadowElevation = if (isDark) 14.dp else 8.dp,
                modifier = Modifier.size(144.dp),
            ) {
                Image(
                    painter = painterResource(id = logoRes),
                    contentDescription = "SHENRYU Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp)
                        .clip(CircleShape),
                )
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = "SHENRYU",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 7.sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
            )

            Spacer(Modifier.height(8.dp))

            // Delicate gold hairline & category subtitle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(1.dp)
                        .background(extended.dragonGold.copy(alpha = 0.65f)),
                )
                Text(
                    text = "ANIME  •  MANGA  •  LIGHT NOVELS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.6.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(1.dp)
                        .background(extended.dragonGold.copy(alpha = 0.65f)),
                )
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = "Sync your watchlist and reading progress, or jump straight into browsing with community extensions.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 310.dp),
            )

            Spacer(Modifier.height(28.dp))

            // Main sign-in & guest exploration card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 380.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Button(
                        onClick = onLoginClick,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Login,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Continue with AniList",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        )
                        Text(
                            text = "OR EXPLORE AS GUEST",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        FilledTonalButton(
                            onClick = onBrowseAnime,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                        ) {
                            Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Anime")
                        }
                        FilledTonalButton(
                            onClick = onBrowseManga,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                        ) {
                            Icon(Icons.Rounded.Book, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Manga")
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Subtle utility links for Extensions & Settings (including theme switching)
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onOpenExtensions,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Icon(Icons.Rounded.Extension, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Extensions")
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Settings")
                }
            }
        }
    }
}
