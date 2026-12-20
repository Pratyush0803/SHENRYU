package app.shenryu.feature.details

import android.content.Intent
import android.net.Uri
import android.text.Html
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RemoveDone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.widget.Toast
import app.shenryu.core.model.Book
import app.shenryu.core.model.Character
import app.shenryu.core.model.Episode
import app.shenryu.core.model.FuzzyDate
import app.shenryu.core.model.MangaChapter
import app.shenryu.core.model.Media
import app.shenryu.core.model.ShowResponse
import app.shenryu.core.model.Video
import app.shenryu.core.model.VideoContainer
import app.shenryu.core.storage.CustomCategory
import app.shenryu.core.storage.ItemProgressStore
import app.shenryu.core.storage.LocalLibraryState
import app.shenryu.core.ui.ErrorStateView
import app.shenryu.core.ui.ExpandableText
import app.shenryu.core.ui.ImagePreviewDialog
import app.shenryu.core.ui.KenBurnsBanner
import app.shenryu.core.ui.MediaCompactCard
import app.shenryu.core.ui.ShenryuImage
import app.shenryu.core.ui.rememberNotificationPermissionRequester
import app.shenryu.feature.player.MediaSessionHandoff
import app.shenryu.ui.theme.LocalTitleLanguage
import app.shenryu.ui.theme.shenryuColors
import org.koin.androidx.compose.koinViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaDetailsScreen(
    mediaId: Int,
    isMal: Boolean,
    initialTab: Int,
    onBack: () -> Unit,
    onOpenMedia: (Media) -> Unit,
    onOpenCharacter: (Character) -> Unit,
    onOpenStudio: (Int, String) -> Unit,
    onOpenAuthor: (Int, String) -> Unit,
    onSearchGenre: (type: String, genre: String) -> Unit,
    onSearchTag: (type: String, tag: String) -> Unit,
    onPlayEpisode: (Media, Episode, VideoContainer, Video) -> Unit,
    onReadChapter: (Media, MangaChapter) -> Unit,
    onOpenNovelUrl: (title: String, url: String) -> Unit,
    onOpenExtensions: (type: String) -> Unit,
    viewModel: MediaDetailsViewModel = koinViewModel(),
) {
    LaunchedEffect(mediaId, isMal) { viewModel.load(mediaId, isMal, initialTab) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val uiSettings by viewModel.uiSettings.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val isAnilistLoggedIn by viewModel.isAnilistLoggedIn.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val titleLang = LocalTitleLanguage.current
    val requestNotificationPermission = rememberNotificationPermissionRequester()

    var previewImage by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var showListEditor by remember { mutableStateOf(false) }
    var showLibraryCategoriesSheet by remember { mutableStateOf(false) }
    var showSourceSearch by remember { mutableStateOf(false) }

    val media = state.media

    Scaffold { padding ->
        when {
            media == null && state.isLoadingDetails -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            media == null -> {
                ErrorStateView(
                    message = state.error ?: "Unable to load media",
                    onRetry = { viewModel.load(mediaId, isMal, initialTab) },
                    modifier = Modifier.padding(padding),
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = padding.calculateBottomPadding()),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(254.dp),
                        ) {
                            KenBurnsBanner(
                                imageUrl = media.banner ?: media.cover,
                                enabled = uiSettings.bannerAnimations,
                                animationSpeed = uiSettings.animationSpeed,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .combinedClickable(
                                        onClick = {},
                                        onLongClick = { previewImage = "${media.displayTitle(titleLang)} [Banner]" to (media.banner ?: media.cover) },
                                    ),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        androidx.compose.ui.graphics.Brush.verticalGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.background.copy(alpha = 0.25f),
                                                MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                                                MaterialTheme.colorScheme.background,
                                            ),
                                        ),
                                    ),
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .align(Alignment.TopCenter),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    onClick = onBack,
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.9f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = "Back",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        onClick = {
                                            viewModel.toggleFavorite()
                                            Toast.makeText(
                                                context,
                                                if (media.isFav) "Removed from Favorites" else "Added to Favorites & Library",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        },
                                        shape = CircleShape,
                                        color = if (media.isFav) {
                                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.9f)
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (media.isFav) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                                        ),
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (media.isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                contentDescription = "Favorite",
                                                tint = if (media.isFav) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    media.shareLink?.let { url ->
                                        Surface(
                                            onClick = {
                                                context.startActivity(
                                                    Intent.createChooser(
                                                        Intent(Intent.ACTION_SEND).apply {
                                                            type = "text/plain"
                                                            putExtra(Intent.EXTRA_TEXT, url)
                                                        },
                                                        media.displayTitle(titleLang),
                                                    ),
                                                )
                                            },
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.9f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                            modifier = Modifier.size(40.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Rounded.Share,
                                                    contentDescription = "Share",
                                                    tint = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomStart)
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .width(102.dp)
                                        .height(148.dp)
                                        .combinedClickable(
                                            onClick = {},
                                            onLongClick = { previewImage = "${media.displayTitle(titleLang)} [Cover]" to media.cover },
                                        ),
                                ) {
                                    ShenryuImage(
                                        url = media.cover,
                                        contentDescription = media.displayTitle(titleLang),
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        media.meanScore?.let { sc ->
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.shenryuColors.dragonGold,
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Star,
                                                        contentDescription = null,
                                                        tint = Color(0xFF14120E),
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                    Text(
                                                        text = String.format("%.1f", sc / 10f),
                                                        style = MaterialTheme.shenryuColors.monoStyle,
                                                        color = Color(0xFF14120E),
                                                    )
                                                }
                                            }
                                        }
                                        media.status?.let { st ->
                                            val releasing = st.equals("RELEASING", ignoreCase = true)
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (releasing) {
                                                    MaterialTheme.shenryuColors.statusWatching.copy(alpha = 0.18f)
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerLow
                                                },
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (releasing) MaterialTheme.shenryuColors.statusWatching.copy(alpha = 0.45f)
                                                    else MaterialTheme.colorScheme.outline,
                                                ),
                                            ) {
                                                Text(
                                                    text = if (releasing) "Ongoing" else st.lowercase().replaceFirstChar { it.uppercase() },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = media.displayTitle(titleLang),
                                        style = MaterialTheme.typography.headlineSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.combinedClickable(
                                            onClick = {},
                                            onLongClick = {
                                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                                cm.setPrimaryClip(android.content.ClipData.newPlainText("Title", media.displayTitle(titleLang)))
                                            },
                                        ),
                                    )
                                    val countMeta = when {
                                        media.isAnime -> media.anime?.totalEpisodes?.let { "$it Episodes" }
                                        else -> media.manga?.totalChapters?.let { "$it Chapters" }
                                    }
                                    Text(
                                        text = listOfNotNull(
                                            media.anime?.mainStudio?.name ?: media.format,
                                            media.startDate?.year?.toString(),
                                            countMeta,
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        // 3 Compact Action Chips: Library + Categories, Tracking, Sources
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                onClick = {
                                    if (!state.isInLibrary) {
                                        viewModel.quickAddToLibrary()
                                        requestNotificationPermission()
                                        Toast.makeText(context, "Added to Library (Current)", Toast.LENGTH_SHORT).show()
                                    }
                                    showLibraryCategoriesSheet = true
                                },
                                shape = CircleShape,
                                color = if (state.isInLibrary) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    1.dp,
                                    if (state.isInLibrary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                ),
                                modifier = Modifier.weight(1f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = if (state.isInLibrary) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkBorder,
                                        contentDescription = null,
                                        tint = if (state.isInLibrary) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = when {
                                            !state.isInLibrary -> "Add Library"
                                            state.assignedCategoryIds.isNotEmpty() -> "In Library (${state.assignedCategoryIds.size})"
                                            else -> "In Library"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (state.isInLibrary) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Surface(
                                onClick = { showListEditor = true },
                                shape = CircleShape,
                                color = if (!media.userStatus.isNullOrBlank()) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (!media.userStatus.isNullOrBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                ),
                                modifier = Modifier.weight(1f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Sync,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    val statusChipText = media.userStatus?.let { st ->
                                        val clean = st.lowercase().replaceFirstChar { it.uppercase() }
                                        val prog = media.userProgress ?: 0
                                        if (prog > 0) "$clean · $prog" else clean
                                    } ?: "Tracking"
                                    Text(
                                        text = statusChipText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Surface(
                                onClick = { viewModel.selectTab(1) },
                                shape = CircleShape,
                                color = if (state.activeTab == 1) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    1.dp,
                                    if (state.activeTab == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                ),
                                modifier = Modifier.weight(1f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Dns,
                                        contentDescription = null,
                                        tint = if (state.activeTab == 1) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = state.sourceNames.getOrElse(state.selected.source) { "Sources" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (state.activeTab == 1) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        // Capsule Segmented Switch: Info | Watch / Read / Novels
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val contentLabel = when {
                                    media.isAnime -> "Watch"
                                    media.isNovel -> "Novels"
                                    else -> "Read"
                                }
                                listOf("Info" to 0, contentLabel to 1).forEach { (tabLabel, idx) ->
                                    val selected = state.activeTab == idx
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                            .clickable { viewModel.selectTab(idx) }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = tabLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when (state.activeTab) {
                                0 -> MediaInfoTab(
                                    media = media,
                                    showYtButton = uiSettings.showYtButton,
                                    onOpenMedia = onOpenMedia,
                                    onOpenCharacter = onOpenCharacter,
                                    onOpenStudio = onOpenStudio,
                                    onOpenAuthor = onOpenAuthor,
                                    onSearchGenre = onSearchGenre,
                                    onSearchTag = onSearchTag,
                                )
                                else -> MediaContentTab(
                                    media = media,
                                    state = state,
                                    onSelectSource = viewModel::selectSource,
                                    onToggleDub = viewModel::togglePreferDub,
                                    onToggleReverse = viewModel::toggleReversed,
                                    onOpenSourceSearch = {
                                        viewModel.searchInSource(media.mainName())
                                        showSourceSearch = true
                                    },
                                    onOpenExtensions = { onOpenExtensions(if (media.isAnime) "ANIME" else "MANGA") },
                                    onClickEpisode = viewModel::extractEpisodeStreams,
                                    onClickChapter = { ch ->
                                        val chapList = state.chapters.values.toList()
                                        MediaSessionHandoff.activeMangaMedia = media
                                        MediaSessionHandoff.activeChapters = chapList
                                        MediaSessionHandoff.activeChapterIndex = chapList.indexOfFirst { it.link == ch.link }.coerceAtLeast(0)
                                        onReadChapter(media, ch)
                                    },
                                    onClickNovelShow = viewModel::loadBookDetails,
                                    onToggleSingleItem = viewModel::toggleSingleItemCompleted,
                                    onToggleItemSelection = viewModel::toggleItemSelection,
                                    onSelectAllItems = viewModel::selectAllItems,
                                    onClearItemSelection = viewModel::clearItemSelection,
                                    onSetSelectedCompleted = viewModel::setItemsCompleted,
                                    onMarkPreviousCompleted = viewModel::markPreviousCompleted,
                                )
                            }
                        }
                    }

                    // Floating Extended Watch / Read FAB at Bottom-Right (Stitch [03] / [05])
                    val nextEpisode = if (media.isAnime) {
                        state.episodes.values.firstOrNull { ep ->
                            !ItemProgressStore.isCompleted(state.itemProgress, ep.link, ep.number, media.userProgress)
                        } ?: state.episodes.values.firstOrNull()
                    } else null
                    val nextChapter = if (!media.isAnime && !media.isNovel) {
                        state.chapters.values.firstOrNull { ch ->
                            !ItemProgressStore.isCompleted(state.itemProgress, ch.link, ch.number, media.userProgress)
                        } ?: state.chapters.values.firstOrNull()
                    } else null

                    if (state.selectedItemKeys.isEmpty() && (nextEpisode != null || nextChapter != null)) {
                        val fabLabel = when {
                            nextEpisode != null -> if ((media.userProgress ?: 0) > 0) "Resume Ep ${nextEpisode.number}" else "Watch Ep ${nextEpisode.number}"
                            else -> "Read Ch ${nextChapter!!.number}"
                        }
                        Surface(
                            onClick = {
                                when {
                                    nextEpisode != null -> viewModel.extractEpisodeStreams(nextEpisode)
                                    nextChapter != null -> {
                                        val chapList = state.chapters.values.toList()
                                        MediaSessionHandoff.activeMangaMedia = media
                                        MediaSessionHandoff.activeChapters = chapList
                                        MediaSessionHandoff.activeChapterIndex = chapList.indexOfFirst { it.link == nextChapter.link }.coerceAtLeast(0)
                                        onReadChapter(media, nextChapter)
                                    }
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(end = 16.dp, bottom = 20.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shadowElevation = 8.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (nextEpisode != null) Icons.Rounded.PlayArrow else Icons.AutoMirrored.Rounded.MenuBook,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = fabLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    previewImage?.let { (title, url) ->
        ImagePreviewDialog(title = title, imageUrl = url, onDismiss = { previewImage = null })
    }

    if (showLibraryCategoriesSheet && media != null) {
        LibraryCategoriesSheet(
            media = media,
            isInLibrary = state.isInLibrary,
            assignedCategoryIds = state.assignedCategoryIds,
            customCategories = state.customCategories,
            onDismiss = { showLibraryCategoriesSheet = false },
            onSaveCategories = { status, catIds ->
                viewModel.setLibraryCategories(catIds, status)
                showLibraryCategoriesSheet = false
            },
            onCreateCategory = viewModel::createAndAssignCategory,
            onRemoveFromLibrary = {
                viewModel.deleteListEntry()
                showLibraryCategoriesSheet = false
            },
        )
    }

    if (showListEditor && media != null) {
        val customListNames = if (media.isAnime) {
            userProfile?.animeCustomLists.orEmpty()
        } else {
            userProfile?.mangaCustomLists.orEmpty()
        }
        MediaListEditorSheet(
            media = media,
            isRemoteConnected = isAnilistLoggedIn,
            availableCustomLists = customListNames,
            onDismiss = { showListEditor = false },
            onSave = { prog, score, rep, notes, status, priv, start, end, customs ->
                viewModel.saveListEntry(prog, score, rep, notes, status, priv, start, end, customs)
                showListEditor = false
            },
            onDelete = {
                viewModel.deleteListEntry()
                showListEditor = false
            },
        )
    }

    if (showSourceSearch && media != null) {
        SourceSearchSheet(
            initialQuery = media.mainName(),
            results = state.searchResults,
            isLoading = state.isSearchingSource,
            onSearch = viewModel::searchInSource,
            onSelect = { show ->
                viewModel.overrideSelectedShow(show)
                showSourceSearch = false
            },
            onDismiss = { showSourceSearch = false },
        )
    }

    state.activeEpisodeForSelector?.let { ep ->
        if (media != null) {
            StreamSelectorSheet(
                episode = ep,
                servers = state.extractedServers,
                isLoading = state.isExtractingVideos,
                onSelectVideo = { container, video ->
                    val epList = state.episodes.values.toList()
                    MediaSessionHandoff.activeAnimeMedia = media
                    MediaSessionHandoff.activeEpisodes = epList
                    MediaSessionHandoff.activeEpisodeIndex = epList.indexOfFirst { it.number == ep.number }.coerceAtLeast(0)
                    MediaSessionHandoff.activeContainers = state.extractedServers
                    MediaSessionHandoff.activeContainerIndex = state.extractedServers.indexOf(container).coerceAtLeast(0)
                    MediaSessionHandoff.activeVideoIndex = container.videos.indexOf(video).coerceAtLeast(0)
                    viewModel.dismissSelector()
                    onPlayEpisode(media, ep, container, video)
                },
                onDismiss = viewModel::dismissSelector,
            )
        }
    }

    state.selectedBook?.let { book ->
        BookDetailsSheet(
            book = book,
            onOpenUrl = { url ->
                viewModel.dismissBookDialog()
                onOpenNovelUrl(book.name, url)
            },
            onDismiss = viewModel::dismissBookDialog,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MediaInfoTab(
    media: Media,
    showYtButton: Boolean,
    onOpenMedia: (Media) -> Unit,
    onOpenCharacter: (Character) -> Unit,
    onOpenStudio: (Int, String) -> Unit,
    onOpenAuthor: (Int, String) -> Unit,
    onSearchGenre: (String, String) -> Unit,
    onSearchTag: (String, String) -> Unit,
) {
    val context = LocalContext.current
    val titleLang = LocalTitleLanguage.current
    val requestNotificationPermission = rememberNotificationPermissionRequester()
    val mediaTypeStr = if (media.isAnime) "ANIME" else "MANGA"

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        media.description?.takeIf { it.isNotBlank() && it != "null" }?.let { raw ->
            val plain = Html.fromHtml(raw, Html.FROM_HTML_MODE_COMPACT).toString().trim()
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Synopsis", style = MaterialTheme.typography.titleMedium)
                    ExpandableText(text = plain, collapsedMaxLines = 4)
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val studio = media.anime?.mainStudio
                    val author = media.anime?.author ?: media.manga?.author
                    InfoRow("Source", media.source)
                    InfoRow("Origin", media.countryOfOrigin)
                    media.startDate?.let { InfoRow("Start Date", it.toString()) }
                    media.endDate?.let { InfoRow("End Date", it.toString()) }
                    media.anime?.episodeDuration?.let { InfoRow("Duration", "$it min/ep") }
                    studio?.let { st ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { st.id.toIntOrNull()?.let { onOpenStudio(it, st.name) } },
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Studio", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(st.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    author?.let { au ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { au.id.toIntOrNull()?.let { onOpenAuthor(it, au.name) } },
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Author / Staff", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(au.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        if (showYtButton && !media.trailer.isNullOrBlank()) {
            item {
                OutlinedButton(
                    onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(media.trailer))) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Watch Trailer")
                }
            }
        }

        if (media.genres.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Genres", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        media.genres.forEach { genre ->
                            AssistChip(
                                onClick = { onSearchGenre(mediaTypeStr, genre) },
                                label = { Text(genre) },
                            )
                        }
                    }
                }
            }
        }

        if (media.tags.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tags", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        media.tags.take(18).forEach { tagEntry ->
                            val cleanTag = tagEntry.substringBefore(" :").trim()
                            AssistChip(
                                onClick = { onSearchTag(mediaTypeStr, cleanTag) },
                                label = { Text(tagEntry) },
                            )
                        }
                    }
                }
            }
        }

        if (media.characters.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Characters", style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(media.characters, key = { it.id }) { ch ->
                            Column(
                                modifier = Modifier
                                    .width(88.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { onOpenCharacter(ch) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                ShenryuImage(
                                    url = ch.image,
                                    contentDescription = ch.name,
                                    modifier = Modifier.size(80.dp).clip(CircleShape),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = ch.name.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (media.relations.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Relations", style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(media.relations, key = { "rel_${it.id}_${it.relation}" }) { rel ->
                            MediaCompactCard(
                                title = rel.displayTitle(LocalTitleLanguage.current),
                                coverUrl = rel.cover,
                                score = rel.meanScore,
                                badgeText = rel.relation,
                                onClick = { onOpenMedia(rel) },
                            )
                        }
                    }
                }
            }
        }

        if (media.recommendations.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Recommendations", style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(media.recommendations, key = { "rec_${it.id}" }) { rec ->
                            MediaCompactCard(
                                title = rec.displayTitle(LocalTitleLanguage.current),
                                coverUrl = rec.cover,
                                score = rec.meanScore,
                                onClick = { onOpenMedia(rec) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun MediaContentTab(
    media: Media,
    state: MediaDetailsUiState,
    onSelectSource: (Int) -> Unit,
    onToggleDub: (Boolean) -> Unit,
    onToggleReverse: () -> Unit,
    onOpenSourceSearch: () -> Unit,
    onOpenExtensions: () -> Unit,
    onClickEpisode: (Episode) -> Unit,
    onClickChapter: (MangaChapter) -> Unit,
    onClickNovelShow: (ShowResponse) -> Unit,
    onToggleSingleItem: (String, String, Boolean, List<Pair<String, String>>) -> Unit,
    onToggleItemSelection: (String) -> Unit,
    onSelectAllItems: (List<String>) -> Unit,
    onClearItemSelection: () -> Unit,
    onSetSelectedCompleted: (List<Pair<String, String>>, Boolean, List<Pair<String, String>>) -> Unit,
    onMarkPreviousCompleted: (String, List<Pair<String, String>>) -> Unit,
) {
    var sourceDropdownExpanded by remember { mutableStateOf(false) }
    val itemSelectionMode = state.selectedItemKeys.isNotEmpty()
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val completedBadgeBg = if (isDarkTheme) {
        Color(0xFF1D4B34)
    } else {
        Color(0xFFE1F5EA)
    }
    val completedBadgeFg = if (isDarkTheme) {
        Color(0xFF7BE8AD)
    } else {
        Color(0xFF13683E)
    }

    BackHandler(enabled = itemSelectionMode) {
        onClearItemSelection()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExposedDropdownMenuBox(
                expanded = sourceDropdownExpanded,
                onExpandedChange = { sourceDropdownExpanded = it },
                modifier = Modifier.weight(1f),
            ) {
                OutlinedTextField(
                    value = state.sourceNames.getOrElse(state.selected.source) { "Select Source" },
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Source") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sourceDropdownExpanded) },
                    modifier = Modifier
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                )
                ExposedDropdownMenu(
                    expanded = sourceDropdownExpanded,
                    onDismissRequest = { sourceDropdownExpanded = false },
                ) {
                    state.sourceNames.forEachIndexed { idx, name ->
                        DropdownMenuItem(
                            text = { Text(name) },
                            onClick = {
                                sourceDropdownExpanded = false
                                onSelectSource(idx)
                            },
                        )
                    }
                }
            }
            IconButton(onClick = onOpenSourceSearch) {
                Icon(Icons.Rounded.Search, contentDescription = "Wrong title? Search source")
            }
            IconButton(onClick = onToggleReverse) {
                Icon(Icons.Rounded.SwapVert, contentDescription = "Reverse order")
            }
        }

        state.savedSourceHint?.let { missingSource ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Restored extension \"$missingSource\" isn't installed or enabled yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onOpenExtensions) {
                        Text("Extensions")
                    }
                }
            }
        }

        if (media.isAnime) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Prefer Dub", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = state.selected.preferDub, onCheckedChange = onToggleDub)
            }
        }

        when {
            state.isLoadingContent -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator()
                    if (state.parserStatus.isNotBlank()) {
                        Text(state.parserStatus, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            media.isAnime && state.episodes.isEmpty() -> EmptySourceNotice(
                statusHint = state.savedSourceHint?.let {
                    "Restored extension \"$it\" is not installed or enabled yet. Install or enable it in Extensions, or pick another source."
                } ?: state.parserStatus,
                onSearchSource = onOpenSourceSearch,
                onOpenExtensions = onOpenExtensions,
            )
            media.isNovel && state.novelResults.isEmpty() -> EmptySourceNotice(
                statusHint = state.parserStatus,
                onSearchSource = onOpenSourceSearch,
                onOpenExtensions = onOpenExtensions,
            )
            !media.isAnime && !media.isNovel && state.chapters.isEmpty() -> EmptySourceNotice(
                statusHint = state.savedSourceHint?.let {
                    "Restored extension \"$it\" is not installed or enabled yet. Install or enable it in Extensions, or pick another source."
                } ?: state.parserStatus,
                onSearchSource = onOpenSourceSearch,
                onOpenExtensions = onOpenExtensions,
            )
            media.isAnime -> {
                val naturalItems = remember(state.episodes) {
                    state.episodes.values.map { it.link to it.number }
                }
                val fullList = remember(state.episodes, state.selected.recyclerReversed) {
                    state.episodes.values.toList().let {
                        if (state.selected.recyclerReversed) it.reversed() else it
                    }
                }
                val chunkSize = if (fullList.size > 200) 100 else 50
                val chunks = remember(fullList, chunkSize) {
                    if (fullList.size > 40) fullList.chunked(chunkSize) else emptyList()
                }
                var selectedChunkIndex by remember(fullList.size, state.selected.source) {
                    val matched = if (chunks.isNotEmpty()) {
                        chunks.indexOfFirst { chunk ->
                            chunk.any { ep ->
                                !ItemProgressStore.isCompleted(state.itemProgress, ep.link, ep.number, media.userProgress)
                            }
                        }.takeIf { it >= 0 } ?: 0
                    } else 0
                    mutableIntStateOf(if (chunks.isNotEmpty()) matched else -1)
                }
                val visibleList = if (selectedChunkIndex in chunks.indices) chunks[selectedChunkIndex] else fullList
                val visiblePairs = remember(visibleList) { visibleList.map { it.link to it.number } }

                if (itemSelectionMode) {
                    val selectedTargets = remember(naturalItems, state.selectedItemKeys) {
                        naturalItems.filter { "${it.first}#${it.second}" in state.selectedItemKeys }
                    }
                    ItemSelectionActionBar(
                        selectedCount = selectedTargets.size,
                        allVisibleSelected = visiblePairs.isNotEmpty() &&
                            visiblePairs.all { "${it.first}#${it.second}" in state.selectedItemKeys },
                        markDoneLabel = "Mark Watched",
                        markUndoneLabel = "Mark Unwatched",
                        canMarkPrevious = selectedTargets.size == 1,
                        onClear = onClearItemSelection,
                        onToggleSelectAll = {
                            val visKeys = visiblePairs.map { "${it.first}#${it.second}" }
                            if (visKeys.isNotEmpty() && visKeys.all { it in state.selectedItemKeys }) {
                                onClearItemSelection()
                            } else {
                                onSelectAllItems(visKeys)
                            }
                        },
                        onMarkCompleted = { onSetSelectedCompleted(selectedTargets, true, naturalItems) },
                        onMarkUncompleted = { onSetSelectedCompleted(selectedTargets, false, naturalItems) },
                        onMarkPrevious = {
                            selectedTargets.singleOrNull()?.let { target ->
                                onMarkPreviousCompleted("${target.first}#${target.second}", naturalItems)
                            }
                        },
                    )
                }

                if (chunks.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionRangeChip(
                            label = "All (${fullList.size})",
                            selected = selectedChunkIndex == -1,
                            onClick = { selectedChunkIndex = -1 },
                        )
                        chunks.forEachIndexed { cIdx, chunk ->
                            val firstLabel = chunk.firstOrNull()?.number ?: (cIdx * chunkSize + 1).toString()
                            val lastLabel = chunk.lastOrNull()?.number ?: ((cIdx + 1) * chunkSize).toString()
                            SectionRangeChip(
                                label = "$firstLabel - $lastLabel",
                                selected = selectedChunkIndex == cIdx,
                                onClick = { selectedChunkIndex = cIdx },
                            )
                        }
                    }
                }

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(visibleList, key = { idx, ep -> "${ep.number}#${ep.link}#$idx" }) { _, ep ->
                        val itemKey = "${ep.link}#${ep.number}"
                        val isSelected = itemKey in state.selectedItemKeys
                        val watched = ItemProgressStore.isCompleted(
                            record = state.itemProgress,
                            link = ep.link,
                            number = ep.number,
                            fallbackProgress = media.userProgress,
                        )
                        val resumeSeconds = ItemProgressStore.getResumePosition(state.itemProgress, ep.link, ep.number)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                watched -> MaterialTheme.colorScheme.surfaceContainerLow
                                else -> MaterialTheme.colorScheme.surfaceContainerLowest
                            },
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    ep.isFiller -> MaterialTheme.shenryuColors.fillerBadge
                                    watched -> MaterialTheme.colorScheme.outlineVariant
                                    else -> MaterialTheme.colorScheme.outline
                                },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .combinedClickable(
                                    onClick = {
                                        if (itemSelectionMode) {
                                            onToggleItemSelection(itemKey)
                                        } else {
                                            onClickEpisode(ep)
                                        }
                                    },
                                    onLongClick = { onToggleItemSelection(itemKey) },
                                ),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ep.thumbnail?.let { thumb ->
                                    ShenryuImage(
                                        url = thumb.url,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(92.dp, 58.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "Episode ${ep.number}${ep.title?.let { " • $it" } ?: ""}",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (watched) FontWeight.Normal else FontWeight.SemiBold,
                                        ),
                                        color = if (watched) {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (watched) {
                                            Surface(
                                                shape = CircleShape,
                                                color = completedBadgeBg,
                                            ) {
                                                Text(
                                                    text = "WATCHED",
                                                    style = MaterialTheme.shenryuColors.monoStyle,
                                                    color = completedBadgeFg,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                )
                                            }
                                        } else if (resumeSeconds > 0L) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.shenryuColors.dragonGold.copy(alpha = 0.2f),
                                            ) {
                                                Text(
                                                    text = "RESUME ${formatDurationBrief(resumeSeconds)}",
                                                    style = MaterialTheme.shenryuColors.monoStyle,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                        if (ep.isFiller) {
                                            Text(
                                                text = "FILLER",
                                                style = MaterialTheme.shenryuColors.monoStyle,
                                                color = MaterialTheme.shenryuColors.fillerBadge,
                                            )
                                        }
                                    }
                                    ep.description?.let { desc ->
                                        Text(
                                            text = desc,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (itemSelectionMode) {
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
                                } else {
                                    IconButton(
                                        onClick = {
                                            onToggleSingleItem(ep.link, ep.number, watched, naturalItems)
                                        },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (watched) {
                                                Icons.Rounded.CheckCircle
                                            } else {
                                                Icons.Rounded.RadioButtonUnchecked
                                            },
                                            contentDescription = if (watched) "Mark unwatched" else "Mark watched",
                                            tint = if (watched) completedBadgeFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            media.isNovel -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(130.dp),
                    contentPadding = PaddingValues(bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    gridItemsIndexed(state.novelResults, key = { idx, item -> "${item.link}#$idx" }) { _, item ->
                        MediaCompactCard(
                            title = item.name,
                            coverUrl = item.coverUrl.url,
                            score = null,
                            onClick = { onClickNovelShow(item) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            else -> {
                val naturalItems = remember(state.chapters) {
                    state.chapters.values.map { it.link to it.number }
                }
                val fullList = remember(state.chapters, state.selected.recyclerReversed) {
                    state.chapters.values.toList().let {
                        if (state.selected.recyclerReversed) it.reversed() else it
                    }
                }
                val chunkSize = if (fullList.size > 200) 100 else 50
                val chunks = remember(fullList, chunkSize) {
                    if (fullList.size > 40) fullList.chunked(chunkSize) else emptyList()
                }
                var selectedChunkIndex by remember(fullList.size, state.selected.source) {
                    val matched = if (chunks.isNotEmpty()) {
                        chunks.indexOfFirst { chunk ->
                            chunk.any { ch ->
                                !ItemProgressStore.isCompleted(state.itemProgress, ch.link, ch.number, media.userProgress)
                            }
                        }.takeIf { it >= 0 } ?: 0
                    } else 0
                    mutableIntStateOf(if (chunks.isNotEmpty()) matched else -1)
                }
                val visibleList = if (selectedChunkIndex in chunks.indices) chunks[selectedChunkIndex] else fullList
                val visiblePairs = remember(visibleList) { visibleList.map { it.link to it.number } }

                if (itemSelectionMode) {
                    val selectedTargets = remember(naturalItems, state.selectedItemKeys) {
                        naturalItems.filter { "${it.first}#${it.second}" in state.selectedItemKeys }
                    }
                    ItemSelectionActionBar(
                        selectedCount = selectedTargets.size,
                        allVisibleSelected = visiblePairs.isNotEmpty() &&
                            visiblePairs.all { "${it.first}#${it.second}" in state.selectedItemKeys },
                        markDoneLabel = "Mark Read",
                        markUndoneLabel = "Mark Unread",
                        canMarkPrevious = selectedTargets.size == 1,
                        onClear = onClearItemSelection,
                        onToggleSelectAll = {
                            val visKeys = visiblePairs.map { "${it.first}#${it.second}" }
                            if (visKeys.isNotEmpty() && visKeys.all { it in state.selectedItemKeys }) {
                                onClearItemSelection()
                            } else {
                                onSelectAllItems(visKeys)
                            }
                        },
                        onMarkCompleted = { onSetSelectedCompleted(selectedTargets, true, naturalItems) },
                        onMarkUncompleted = { onSetSelectedCompleted(selectedTargets, false, naturalItems) },
                        onMarkPrevious = {
                            selectedTargets.singleOrNull()?.let { target ->
                                onMarkPreviousCompleted("${target.first}#${target.second}", naturalItems)
                            }
                        },
                    )
                }

                if (chunks.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionRangeChip(
                            label = "All (${fullList.size})",
                            selected = selectedChunkIndex == -1,
                            onClick = { selectedChunkIndex = -1 },
                        )
                        chunks.forEachIndexed { cIdx, chunk ->
                            val firstLabel = chunk.firstOrNull()?.number ?: (cIdx * chunkSize + 1).toString()
                            val lastLabel = chunk.lastOrNull()?.number ?: ((cIdx + 1) * chunkSize).toString()
                            SectionRangeChip(
                                label = "$firstLabel - $lastLabel",
                                selected = selectedChunkIndex == cIdx,
                                onClick = { selectedChunkIndex = cIdx },
                            )
                        }
                    }
                }

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(visibleList, key = { idx, ch -> "${ch.link}#$idx" }) { _, ch ->
                        val itemKey = "${ch.link}#${ch.number}"
                        val isSelected = itemKey in state.selectedItemKeys
                        val isRead = ItemProgressStore.isCompleted(
                            record = state.itemProgress,
                            link = ch.link,
                            number = ch.number,
                            fallbackProgress = media.userProgress,
                        )
                        val resumePage = ItemProgressStore.getResumePosition(state.itemProgress, ch.link, ch.number)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                isRead -> MaterialTheme.colorScheme.surfaceContainerLow
                                else -> MaterialTheme.colorScheme.surfaceContainerLowest
                            },
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    isRead -> MaterialTheme.colorScheme.outlineVariant
                                    else -> MaterialTheme.colorScheme.outline
                                },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .combinedClickable(
                                    onClick = {
                                        if (itemSelectionMode) {
                                            onToggleItemSelection(itemKey)
                                        } else {
                                            onClickChapter(ch)
                                        }
                                    },
                                    onLongClick = { onToggleItemSelection(itemKey) },
                                ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "Chapter ${ch.number}${ch.title?.let { " — $it" } ?: ""}",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (isRead) FontWeight.Normal else FontWeight.SemiBold,
                                        ),
                                        color = if (isRead) {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (isRead) {
                                            Surface(
                                                shape = CircleShape,
                                                color = completedBadgeBg,
                                            ) {
                                                Text(
                                                    text = "READ",
                                                    style = MaterialTheme.shenryuColors.monoStyle,
                                                    color = completedBadgeFg,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                )
                                            }
                                        } else if (resumePage > 0L) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.shenryuColors.dragonGold.copy(alpha = 0.2f),
                                            ) {
                                                Text(
                                                    text = "PAGE ${resumePage + 1}",
                                                    style = MaterialTheme.shenryuColors.monoStyle,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                        ch.scanlator?.takeIf { it.isNotBlank() }?.let { scan ->
                                            Text(
                                                text = scan,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                if (itemSelectionMode) {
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
                                } else {
                                    IconButton(
                                        onClick = {
                                            onToggleSingleItem(ch.link, ch.number, isRead, naturalItems)
                                        },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isRead) {
                                                Icons.Rounded.CheckCircle
                                            } else {
                                                Icons.Rounded.RadioButtonUnchecked
                                            },
                                            contentDescription = if (isRead) "Mark unread" else "Mark read",
                                            tint = if (isRead) completedBadgeFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp),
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
}

@Composable
private fun ItemSelectionActionBar(
    selectedCount: Int,
    allVisibleSelected: Boolean,
    markDoneLabel: String,
    markUndoneLabel: String,
    canMarkPrevious: Boolean,
    onClear: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onMarkCompleted: () -> Unit,
    onMarkUncompleted: () -> Unit,
    onMarkPrevious: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClear, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear selection",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = "$selectedCount",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleSelectAll, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SelectAll,
                        contentDescription = if (allVisibleSelected) "Clear visible" else "Select all visible",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(onClick = onMarkCompleted, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DoneAll,
                        contentDescription = markDoneLabel,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(onClick = onMarkUncompleted, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.RemoveDone,
                        contentDescription = markUndoneLabel,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(19.dp),
                    )
                }
                if (canMarkPrevious) {
                    IconButton(onClick = onMarkPrevious, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.PlaylistAddCheck,
                            contentDescription = "Mark previous",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatDurationBrief(seconds: Long): String {
    val total = seconds.coerceAtLeast(0L)
    val mins = total / 60L
    val secs = total % 60L
    return "%d:%02d".format(mins, secs)
}

@Composable
private fun EmptySourceNotice(
    statusHint: String,
    onSearchSource: () -> Unit,
    onOpenExtensions: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "No episodes or chapters found for this source.",
            style = MaterialTheme.typography.titleSmall,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = statusHint.takeIf { it.isNotBlank() }
                ?: "Try searching manually on the source or installing compatible extensions.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onSearchSource) { Text("Manual Search") }
            Button(onClick = onOpenExtensions) { Text("Extensions") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MediaListEditorSheet(
    media: Media,
    isRemoteConnected: Boolean,
    availableCustomLists: List<String>,
    onDismiss: () -> Unit,
    onSave: (Int?, Int?, Int?, String?, String?, Boolean, FuzzyDate, FuzzyDate, List<String>) -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val statuses = listOf("CURRENT", "PLANNING", "COMPLETED", "DROPPED", "PAUSED", "REPEATING")
    var status by remember { mutableStateOf(media.userStatus ?: "CURRENT") }
    var progressText by remember { mutableStateOf((media.userProgress ?: 0).toString()) }
    var scoreSlider by remember { mutableFloatStateOf(media.userScore.toFloat()) }
    var repeatText by remember { mutableStateOf(media.userRepeat.toString()) }
    var notes by remember { mutableStateOf(media.notes.orEmpty()) }
    var isPrivate by remember { mutableStateOf(media.isListPrivate) }
    var selectedCustom by remember {
        mutableStateOf(media.inCustomListsOf.filterValues { it }.keys.toSet())
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Edit List Entry", style = MaterialTheme.typography.titleLarge)
                if (media.userListId != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                statuses.forEach { st ->
                    FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) })
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = progressText,
                    onValueChange = { if (it.all(Char::isDigit)) progressText = it },
                    label = { Text(if (media.isAnime) "Episodes" else "Chapters") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = {
                    val next = (progressText.toIntOrNull() ?: 0) + 1
                    progressText = next.toString()
                }) { Text("+1") }
            }

            Text("Score: ${scoreSlider.roundToInt()} / 100", style = MaterialTheme.typography.titleSmall)
            Slider(
                value = scoreSlider,
                onValueChange = { scoreSlider = it },
                valueRange = 0f..100f,
            )

            OutlinedTextField(
                value = repeatText,
                onValueChange = { if (it.all(Char::isDigit)) repeatText = it },
                label = { Text("Rewatches / Rereads") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Private Entry")
                Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
            }

            if (availableCustomLists.isNotEmpty()) {
                Text("Custom Lists", style = MaterialTheme.typography.titleSmall)
                availableCustomLists.forEach { listName ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedCustom = if (listName in selectedCustom) {
                                    selectedCustom - listName
                                } else {
                                    selectedCustom + listName
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = listName in selectedCustom,
                            onCheckedChange = { checked ->
                                selectedCustom = if (checked) selectedCustom + listName else selectedCustom - listName
                            },
                        )
                        Text(listName)
                    }
                }
            }

            Button(
                onClick = {
                    onSave(
                        progressText.toIntOrNull(),
                        scoreSlider.roundToInt(),
                        repeatText.toIntOrNull(),
                        notes.takeIf { it.isNotBlank() },
                        status,
                        isPrivate,
                        media.userStartedAt,
                        media.userCompletedAt,
                        selectedCustom.toList(),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
            ) {
                Text(if (isRemoteConnected && media.id > 0) "Save & Sync Entry" else "Save to Library")
            }
        }
    }
}

@Composable
private fun SectionRangeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.shenryuColors.monoStyle,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LibraryCategoriesSheet(
    media: Media,
    isInLibrary: Boolean,
    assignedCategoryIds: Set<String>,
    customCategories: List<CustomCategory>,
    onDismiss: () -> Unit,
    onSaveCategories: (status: String, categoryIds: Set<String>) -> Unit,
    onCreateCategory: (String) -> Unit,
    onRemoveFromLibrary: () -> Unit,
) {
    val statuses = listOf(
        LocalLibraryState.KEY_CURRENT to "Current",
        LocalLibraryState.KEY_COMPLETED to "Completed",
        LocalLibraryState.KEY_PAUSED to "Paused",
        LocalLibraryState.KEY_PLANNING to "Plan",
    )
    var selectedStatus by remember(media.userStatus) {
        mutableStateOf(
            when (val st = media.userStatus?.uppercase()) {
                "CURRENT", "REPEATING", "WATCHING", "READING", null, "" -> LocalLibraryState.KEY_CURRENT
                else -> st
            },
        )
    }
    var selectedCats by remember(assignedCategoryIds) { mutableStateOf(assignedCategoryIds) }
    var newCategoryName by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Library & Categories", style = MaterialTheme.typography.titleLarge)
                }
                if (isInLibrary) {
                    TextButton(onClick = onRemoveFromLibrary) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Status", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    statuses.forEach { (key, label) ->
                        FilterChip(
                            selected = selectedStatus == key,
                            onClick = { selectedStatus = key },
                            label = { Text(label) },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Custom Categories", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newCategoryName,
                        onValueChange = { newCategoryName = it },
                        placeholder = { Text("Create category...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        enabled = newCategoryName.isNotBlank(),
                        shape = CircleShape,
                        onClick = {
                            onCreateCategory(newCategoryName.trim())
                            newCategoryName = ""
                        },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Create")
                    }
                }

                if (customCategories.isEmpty()) {
                    Text(
                        text = "No custom categories yet. Create one above to organize this title.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    customCategories.forEach { cat ->
                        val checked = cat.id in selectedCats
                        Surface(
                            onClick = {
                                selectedCats = if (checked) selectedCats - cat.id else selectedCats + cat.id
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        selectedCats = if (isChecked) selectedCats + cat.id else selectedCats - cat.id
                                    },
                                )
                                Text(cat.name, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { onSaveCategories(selectedStatus, selectedCats) },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
            ) {
                Text("Save to Library")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourceSearchSheet(
    initialQuery: String,
    results: List<ShowResponse>,
    isLoading: Boolean,
    onSearch: (String) -> Unit,
    onSelect: (ShowResponse) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf(initialQuery) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(480.dp)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Search Source", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = { onSearch(query) }) { Text("Go") }
            }
            if (isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (results.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No results returned from source.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(results, key = { idx, item -> "${item.link}#$idx" }) { _, item ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(item) },
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ShenryuImage(
                                    url = item.coverUrl.url,
                                    contentDescription = item.name,
                                    modifier = Modifier.size(48.dp, 68.dp).clip(MaterialTheme.shapes.small),
                                )
                                Text(item.name, style = MaterialTheme.typography.titleSmall)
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
private fun StreamSelectorSheet(
    episode: Episode,
    servers: List<VideoContainer>,
    isLoading: Boolean,
    onSelectVideo: (VideoContainer, Video) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Select Stream — Episode ${episode.number}", style = MaterialTheme.typography.titleLarge)
            if (isLoading && servers.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (servers.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No playable streams extracted for this episode.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.height(340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                servers.forEach { container ->
                    items(container.videos) { video ->
                        val qualityLabel = video.quality?.let { "${it}p" } ?: "Auto / Multi-Quality"
                        val sizeText = video.size?.let { String.format(" • %.1f MB", it) }.orEmpty()
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectVideo(container, video) },
                        ) {
                            ListItem(
                                headlineContent = { Text("${container.serverName} — $qualityLabel") },
                                supportingContent = { Text("${video.format.name}$sizeText${video.extraNote?.let { " • $it" } ?: ""}") },
                                trailingContent = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                            )
                        }
                    }
                }
            }
            if (!isLoading && servers.isEmpty()) {
                Text("No playable video streams found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookDetailsSheet(
    book: Book,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShenryuImage(
                    url = book.img.url,
                    contentDescription = book.name,
                    modifier = Modifier.size(84.dp, 120.dp).clip(MaterialTheme.shapes.small),
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(book.name, style = MaterialTheme.typography.titleMedium)
                    book.description?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            book.links.forEachIndexed { idx, fileUrl ->
                Button(
                    onClick = { onOpenUrl(fileUrl.url) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Open EPUB / Volume Link #${idx + 1}")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
