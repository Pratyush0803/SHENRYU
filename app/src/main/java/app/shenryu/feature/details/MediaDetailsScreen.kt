package app.shenryu.feature.details

import android.content.Intent
import android.net.Uri
import android.text.Html
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shenryu.core.model.Book
import app.shenryu.core.model.Character
import app.shenryu.core.model.Episode
import app.shenryu.core.model.FuzzyDate
import app.shenryu.core.model.MangaChapter
import app.shenryu.core.model.Media
import app.shenryu.core.model.ShowResponse
import app.shenryu.core.model.Video
import app.shenryu.core.model.VideoContainer
import app.shenryu.core.ui.ErrorStateView
import app.shenryu.core.ui.ExpandableText
import app.shenryu.core.ui.ImagePreviewDialog
import app.shenryu.core.ui.KenBurnsBanner
import app.shenryu.core.ui.MediaCompactCard
import app.shenryu.core.ui.ShenryuImage
import app.shenryu.feature.player.MediaSessionHandoff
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
    val context = LocalContext.current

    var previewImage by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var showListEditor by remember { mutableStateOf(false) }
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
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = padding.calculateBottomPadding()),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp),
                    ) {
                        KenBurnsBanner(
                            imageUrl = media.banner ?: media.cover,
                            enabled = uiSettings.bannerAnimations,
                            animationSpeed = uiSettings.animationSpeed,
                            modifier = Modifier
                                .fillMaxSize()
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = { previewImage = "${media.userPreferredName} [Banner]" to (media.banner ?: media.cover) },
                                ),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .align(Alignment.TopCenter),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                            ) {
                                IconButton(onClick = onBack) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                                ) {
                                    IconButton(onClick = viewModel::toggleFavorite) {
                                        Icon(
                                            imageVector = if (media.isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = "Favorite",
                                            tint = if (media.isFav) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                media.shareLink?.let { url ->
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                                    ) {
                                        IconButton(onClick = {
                                            context.startActivity(
                                                Intent.createChooser(
                                                    Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_TEXT, url)
                                                    },
                                                    media.userPreferredName,
                                                ),
                                            )
                                        }) {
                                            Icon(Icons.Rounded.Share, contentDescription = "Share")
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            ShenryuImage(
                                url = media.cover,
                                contentDescription = media.userPreferredName,
                                modifier = Modifier
                                    .width(96.dp)
                                    .height(138.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .combinedClickable(
                                        onClick = {},
                                        onLongClick = { previewImage = "${media.userPreferredName} [Cover]" to media.cover },
                                    ),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = media.userPreferredName,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.combinedClickable(
                                        onClick = {},
                                        onLongClick = {
                                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                            cm.setPrimaryClip(android.content.ClipData.newPlainText("Title", media.userPreferredName))
                                        },
                                    ),
                                )
                                Text(
                                    text = listOfNotNull(
                                        media.format,
                                        media.status,
                                        media.meanScore?.let { "$it%" },
                                    ).joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = { showListEditor = true },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Icon(
                                        imageVector = if (media.userStatus != null) Icons.Rounded.Edit else Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = media.userStatus?.let { "$it (${media.userProgress ?: 0})" } ?: "Add to List",
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }

                    PrimaryTabRow(selectedTabIndex = state.activeTab) {
                        Tab(
                            selected = state.activeTab == 0,
                            onClick = { viewModel.selectTab(0) },
                            text = { Text("Info") },
                        )
                        Tab(
                            selected = state.activeTab == 1,
                            onClick = { viewModel.selectTab(1) },
                            text = {
                                Text(
                                    when {
                                        media.isAnime -> "Watch"
                                        media.isNovel -> "Novels"
                                        else -> "Read"
                                    },
                                )
                            },
                        )
                    }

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
                        )
                    }
                }
            }
        }
    }

    previewImage?.let { (title, url) ->
        ImagePreviewDialog(title = title, imageUrl = url, onDismiss = { previewImage = null })
    }

    if (showListEditor && media != null) {
        val customListNames = if (media.isAnime) {
            userProfile?.animeCustomLists.orEmpty()
        } else {
            userProfile?.mangaCustomLists.orEmpty()
        }
        MediaListEditorSheet(
            media = media,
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
    val mediaTypeStr = if (media.isAnime) "ANIME" else "MANGA"

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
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
                                title = rel.userPreferredName,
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
                                title = rec.userPreferredName,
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

@OptIn(ExperimentalMaterial3Api::class)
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
) {
    var sourceDropdownExpanded by remember { mutableStateOf(false) }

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
                statusHint = state.parserStatus,
                onSearchSource = onOpenSourceSearch,
                onOpenExtensions = onOpenExtensions,
            )
            media.isNovel && state.novelResults.isEmpty() -> EmptySourceNotice(
                statusHint = state.parserStatus,
                onSearchSource = onOpenSourceSearch,
                onOpenExtensions = onOpenExtensions,
            )
            !media.isAnime && !media.isNovel && state.chapters.isEmpty() -> EmptySourceNotice(
                statusHint = state.parserStatus,
                onSearchSource = onOpenSourceSearch,
                onOpenExtensions = onOpenExtensions,
            )
            media.isAnime -> {
                val list = state.episodes.values.toList().let {
                    if (state.selected.recyclerReversed) it.reversed() else it
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(list, key = { idx, ep -> "${ep.number}#${ep.link}#$idx" }) { _, ep ->
                        val watched = (media.userProgress ?: 0) >= (ep.number.toFloatOrNull()?.toInt() ?: Int.MAX_VALUE)
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onClickEpisode(ep) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (watched) {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                            ),
                            border = if (ep.isFiller) BorderStroke(1.dp, MaterialTheme.shenryuColors.fillerBadge) else null,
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
                                        modifier = Modifier.size(92.dp, 58.dp).clip(MaterialTheme.shapes.small),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Episode ${ep.number}${ep.title?.let { " • $it" } ?: ""}",
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (ep.isFiller) {
                                        Text(
                                            text = "FILLER",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.shenryuColors.fillerBadge,
                                        )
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
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play")
                            }
                        }
                    }
                }
            }
            media.isNovel -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(130.dp),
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
                val list = state.chapters.values.toList().let {
                    if (state.selected.recyclerReversed) it.reversed() else it
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(list, key = { idx, ch -> "${ch.link}#$idx" }) { _, ch ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onClickChapter(ch) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        ) {
                            ListItem(
                                headlineContent = { Text("Chapter ${ch.number}${ch.title?.let { " — $it" } ?: ""}") },
                                supportingContent = ch.scanlator?.let { { Text(it) } },
                            )
                        }
                    }
                }
            }
        }
    }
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
                Text("Save to AniList & MAL")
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
