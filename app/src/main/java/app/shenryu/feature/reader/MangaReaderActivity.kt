package app.shenryu.feature.reader

import androidx.lifecycle.lifecycleScope

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Brightness4
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shenryu.core.model.ExtensionImageRequest
import app.shenryu.core.model.MangaImage
import app.shenryu.core.storage.AppGeneralSettings
import app.shenryu.core.storage.CurrentReaderSettings
import app.shenryu.core.storage.CurrentReaderSettings.Directions
import app.shenryu.core.storage.CurrentReaderSettings.DualPageModes
import app.shenryu.core.storage.CurrentReaderSettings.Layouts
import app.shenryu.core.storage.SettingsStore
import app.shenryu.ui.theme.LocalTitleLanguage
import app.shenryu.ui.theme.SHENRYUTheme
import app.shenryu.ui.theme.shenryuColors
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import kotlin.math.roundToInt

class MangaReaderActivity : ComponentActivity() {

    private val viewModel: MangaReaderViewModel by viewModel()
    private val settingsStore: SettingsStore by inject()
    private var volumePageHandler: ((Int) -> Unit)? = null

    private var loadingSession: kotlinx.coroutines.Job? = null

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openSession(intent)
    }

    private fun openSession(request: android.content.Intent) {
        loadingSession?.cancel()
        loadingSession = lifecycleScope.launch {
            val session = app.shenryu.feature.player.PlaybackSession.read(this@MangaReaderActivity, request)
            if (session == null) {
                android.widget.Toast.makeText(applicationContext, "Session expired. Reopen the title.", android.widget.Toast.LENGTH_SHORT).show()
                finish()
            } else viewModel.initFromHandoff(session)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openSession(intent)

        setContent {
            val generalSettings by settingsStore.generalSettings.collectAsStateWithLifecycle(initialValue = AppGeneralSettings())
            SHENRYUTheme(darkTheme = true, titleLanguage = generalSettings.titleLanguage) {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val global by viewModel.readerSettings.collectAsStateWithLifecycle()

                LaunchedEffect(state.currentSettings.keepScreenOn) {
                    if (state.currentSettings.keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
                LaunchedEffect(state.currentSettings.rotation) {
                    requestedOrientation = if (state.currentSettings.rotation) {
                        ActivityInfo.SCREEN_ORIENTATION_USER
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    }
                }
                LaunchedEffect(global.showSystemBars) {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    if (global.showSystemBars) controller.show(WindowInsetsCompat.Type.systemBars())
                    else controller.hide(WindowInsetsCompat.Type.systemBars())
                }

                MangaReaderScreen(
                    viewModel = viewModel,
                    registerVolumeCallback = { volumePageHandler = it },
                    onBack = { finish() },
                )
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val useVolume = viewModel.uiState.value.currentSettings.volumeButtons
        if (useVolume) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    volumePageHandler?.invoke(-1)
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    volumePageHandler?.invoke(1)
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MangaReaderScreen(
    viewModel: MangaReaderViewModel,
    registerVolumeCallback: ((Int) -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val global by viewModel.readerSettings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var showHud by remember { mutableStateOf(true) }
    var showChapterMenu by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var dimPage by remember { mutableStateOf(false) }

    val settings = state.currentSettings
    val useDual = when (settings.dualPageMode) {
        DualPageModes.Force -> true
        DualPageModes.Automatic -> isLandscape
        DualPageModes.No -> false
    } && settings.layout != Layouts.CONTINUOUS

    val pageChunks = remember(state.images, useDual) {
        if (useDual) state.images.chunked(2) else state.images.map { listOf(it) }
    }

    val colorFilter = remember(settings.trueColors) {
        if (settings.trueColors) null
        else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.95f) })
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when {
            state.isLoading -> CircularProgressIndicator(
                color = MaterialTheme.shenryuColors.dragonGold,
                modifier = Modifier.align(Alignment.Center),
            )
            state.images.isEmpty() -> Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("No pages returned from source", color = Color.White)
                Button(onClick = onBack) { Text("Go Back") }
            }
            settings.layout == Layouts.CONTINUOUS -> {
                val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.currentPage)
                val visibleIndex by remember { derivedStateOf { listState.firstVisibleItemIndex } }
                LaunchedEffect(visibleIndex) { viewModel.onPageChanged(visibleIndex) }
                LaunchedEffect(listState) {
                    registerVolumeCallback { delta ->
                        scope.launch {
                            val next = (listState.firstVisibleItemIndex + delta).coerceIn(0, state.images.lastIndex)
                            listState.animateScrollToItem(next)
                        }
                    }
                }
                if (settings.direction == Directions.LEFT_TO_RIGHT || settings.direction == Directions.RIGHT_TO_LEFT) {
                    LazyRow(
                        state = listState,
                        reverseLayout = settings.direction == Directions.RIGHT_TO_LEFT,
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) { detectTapGestures(onTap = { showHud = !showHud }) },
                    ) {
                        itemsIndexed(state.images) { _, img ->
                            MangaPageImage(
                                image = img,
                                colorFilter = colorFilter,
                                paddingDp = if (settings.padding) 8 else 0,
                                modifier = Modifier.fillParentMaxHeight(),
                                contentScale = ContentScale.FillHeight,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        reverseLayout = settings.direction == Directions.BOTTOM_TO_TOP,
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) { detectTapGestures(onTap = { showHud = !showHud }) },
                    ) {
                        itemsIndexed(state.images) { _, img ->
                            MangaPageImage(
                                image = img,
                                colorFilter = colorFilter,
                                paddingDp = if (settings.padding) 8 else 0,
                                modifier = Modifier.fillMaxWidth(),
                                contentScale = ContentScale.FillWidth,
                            )
                        }
                    }
                }
            }
            else -> {
                val chunkIndex = (state.currentPage / if (useDual) 2 else 1).coerceIn(0, (pageChunks.size - 1).coerceAtLeast(0))
                val pagerState = rememberPagerState(initialPage = chunkIndex, pageCount = { pageChunks.size })
                LaunchedEffect(pagerState.currentPage) {
                    viewModel.onPageChanged(pagerState.currentPage * if (useDual) 2 else 1)
                }
                LaunchedEffect(pagerState) {
                    registerVolumeCallback { delta ->
                        scope.launch {
                            val next = (pagerState.currentPage + delta).coerceIn(0, pageChunks.lastIndex)
                            pagerState.animateScrollToPage(next)
                        }
                    }
                }

                val isVertical = settings.direction == Directions.TOP_TO_BOTTOM || settings.direction == Directions.BOTTOM_TO_TOP
                val isReverse = settings.direction == Directions.RIGHT_TO_LEFT || settings.direction == Directions.BOTTOM_TO_TOP

                val pagerContent: @Composable (Int) -> Unit = { idx ->
                    val chunk = pageChunks[idx]
                    ZoomablePageContainer(
                        onTap = { showHud = !showHud },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            chunk.forEach { img ->
                                MangaPageImage(
                                    image = img,
                                    colorFilter = colorFilter,
                                    paddingDp = if (settings.padding) 4 else 0,
                                    modifier = Modifier.weight(1f).fillMaxSize(),
                                    contentScale = ContentScale.Fit,
                                )
                            }
                        }
                    }
                }

                if (isVertical) {
                    VerticalPager(state = pagerState, reverseLayout = isReverse, modifier = Modifier.fillMaxSize()) {
                        pagerContent(it)
                    }
                } else {
                    HorizontalPager(state = pagerState, reverseLayout = isReverse, modifier = Modifier.fillMaxSize()) {
                        pagerContent(it)
                    }
                }
            }
        }

        if (dimPage) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f)),
            )
        }

        val sumiOverlay = Color(0xEB14120E)
        val sumiSurface = Color(0xE6231F17)
        val sumiBorder = Color(0xFF443D32)
        val creamText = Color(0xFFF3ECE0)
        val extended = MaterialTheme.shenryuColors

        if (!settings.hidePageNumbers && state.images.isNotEmpty()) {
            Surface(
                color = sumiSurface,
                shape = CircleShape,
                border = BorderStroke(1.dp, sumiBorder),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .systemBarsPadding()
                    .padding(end = 16.dp, bottom = if (showHud) 136.dp else 18.dp),
            ) {
                Text(
                    text = "${state.currentPage + 1} / ${state.images.size}",
                    color = creamText,
                    style = extended.monoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top Bar (Stitch Manga Reader — Sumi Dark)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = sumiOverlay,
                    border = BorderStroke(1.dp, sumiBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = sumiSurface,
                            border = BorderStroke(1.dp, sumiBorder),
                            modifier = Modifier.size(40.dp),
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = creamText, modifier = Modifier.size(20.dp))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showChapterMenu = true },
                        ) {
                            Column {
                                Text(
                                    text = state.media?.displayTitle(LocalTitleLanguage.current).orEmpty(),
                                    color = creamText,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Ch. ${state.currentChapter?.number ?: ""}${if (global.showSource && state.sourceName.isNotBlank()) " • ${state.sourceName}" else ""}",
                                    color = extended.dragonGold,
                                    style = extended.monoStyle.copy(fontSize = 11.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            DropdownMenu(expanded = showChapterMenu, onDismissRequest = { showChapterMenu = false }) {
                                state.chapters.forEachIndexed { idx, ch ->
                                    DropdownMenuItem(
                                        text = { Text("Chapter ${ch.number}${ch.title?.let { " — $it" } ?: ""}") },
                                        onClick = {
                                            showChapterMenu = false
                                            viewModel.loadChapter(idx)
                                        },
                                    )
                                }
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = sumiSurface,
                            border = BorderStroke(1.dp, sumiBorder),
                            modifier = Modifier.size(40.dp),
                        ) {
                            IconButton(onClick = { showSettingsSheet = true }) {
                                Icon(Icons.Rounded.Tune, contentDescription = "Reader Settings", tint = creamText, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }

                // Bottom Floating Dock (Stitch Manga Reader — Sumi Dark)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = sumiOverlay,
                    border = BorderStroke(1.dp, sumiBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = sumiSurface,
                                border = BorderStroke(1.dp, sumiBorder),
                                modifier = Modifier.size(36.dp),
                            ) {
                                IconButton(
                                    onClick = { viewModel.loadChapter(state.currentChapterIndex - 1) },
                                    enabled = state.currentChapterIndex > 0,
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.NavigateBefore,
                                        contentDescription = "Previous Chapter",
                                        tint = creamText.copy(alpha = if (state.currentChapterIndex > 0) 1f else 0.35f),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Text(
                                text = "${(state.currentPage + 1).coerceAtMost(state.images.size.coerceAtLeast(1))}",
                                color = creamText,
                                style = extended.monoStyle.copy(fontSize = 11.sp),
                            )
                            val maxPage = (state.images.size - 1).coerceAtLeast(1)
                            Slider(
                                value = state.currentPage.toFloat().coerceIn(0f, maxPage.toFloat()),
                                onValueChange = { viewModel.onPageChanged(it.roundToInt()) },
                                valueRange = 0f..maxPage.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = extended.dragonGold,
                                    activeTrackColor = extended.dragonGold,
                                    inactiveTrackColor = sumiBorder,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${state.images.size.coerceAtLeast(1)}",
                                color = creamText.copy(alpha = 0.7f),
                                style = extended.monoStyle.copy(fontSize = 11.sp),
                            )
                            Surface(
                                shape = CircleShape,
                                color = sumiSurface,
                                border = BorderStroke(1.dp, sumiBorder),
                                modifier = Modifier.size(36.dp),
                            ) {
                                IconButton(
                                    onClick = { viewModel.loadChapter(state.currentChapterIndex + 1) },
                                    enabled = state.currentChapterIndex < state.chapters.lastIndex,
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.NavigateNext,
                                        contentDescription = "Next Chapter",
                                        tint = creamText.copy(alpha = if (state.currentChapterIndex < state.chapters.lastIndex) 1f else 0.35f),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ReaderQuickPill(
                                label = "RTL",
                                selected = settings.layout != Layouts.CONTINUOUS && settings.direction == Directions.RIGHT_TO_LEFT,
                                bgColor = sumiSurface,
                                borderColor = sumiBorder,
                                textColor = creamText,
                                onClick = {
                                    viewModel.updateCurrentSettings {
                                        it.copy(layout = Layouts.PAGED, direction = Directions.RIGHT_TO_LEFT)
                                    }
                                },
                            )
                            ReaderQuickPill(
                                label = "LTR",
                                selected = settings.layout != Layouts.CONTINUOUS && settings.direction == Directions.LEFT_TO_RIGHT,
                                bgColor = sumiSurface,
                                borderColor = sumiBorder,
                                textColor = creamText,
                                onClick = {
                                    viewModel.updateCurrentSettings {
                                        it.copy(layout = Layouts.PAGED, direction = Directions.LEFT_TO_RIGHT)
                                    }
                                },
                            )
                            ReaderQuickPill(
                                label = "Webtoon",
                                selected = settings.layout == Layouts.CONTINUOUS,
                                bgColor = sumiSurface,
                                borderColor = sumiBorder,
                                textColor = creamText,
                                onClick = {
                                    viewModel.updateCurrentSettings {
                                        it.copy(layout = Layouts.CONTINUOUS, direction = Directions.TOP_TO_BOTTOM)
                                    }
                                },
                            )
                            ReaderQuickPill(
                                label = if (settings.padding) "Fit Padded" else "Fit Width",
                                selected = !settings.padding,
                                bgColor = sumiSurface,
                                borderColor = sumiBorder,
                                textColor = creamText,
                                onClick = {
                                    viewModel.updateCurrentSettings { it.copy(padding = !it.padding) }
                                },
                            )
                            ReaderQuickPill(
                                label = "Dim",
                                selected = dimPage,
                                bgColor = sumiSurface,
                                borderColor = sumiBorder,
                                textColor = creamText,
                                onClick = { dimPage = !dimPage },
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.askProgressUpdate) {
        AlertDialog(
            onDismissRequest = viewModel::dismissProgressPrompt,
            title = { Text("Update Progress?") },
            text = { Text("Mark Chapter ${state.currentChapter?.number} as read on AniList & MAL?") },
            confirmButton = { Button(onClick = viewModel::confirmProgressUpdate) { Text("Update") } },
            dismissButton = { TextButton(onClick = viewModel::dismissProgressPrompt) { Text("Skip") } },
        )
    }

    if (showSettingsSheet) {
        ReaderQuickSettingsSheet(
            current = settings,
            onUpdate = viewModel::updateCurrentSettings,
            onDismiss = { showSettingsSheet = false },
        )
    }
}

@Composable
private fun MangaPageImage(
    image: MangaImage,
    colorFilter: ColorFilter?,
    paddingDp: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var retryTick by remember { mutableIntStateOf(0) }
    var painterState by remember(image.url, retryTick) {
        mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty)
    }
    val req = remember(image.url, retryTick) {
        val pageLoader = image.pageLoader
        if (pageLoader != null) {
            ImageRequest.Builder(context)
                .data(ExtensionImageRequest(image.url.url, pageLoader))
                .memoryCacheKey("${image.url.url}_$retryTick")
                .build()
        } else {
            val headers = NetworkHeaders.Builder().apply {
                image.url.headers.forEach { (k, v) -> add(k, v) }
            }.build()
            ImageRequest.Builder(context)
                .data(image.url.url)
                .httpHeaders(headers)
                .memoryCacheKey("${image.url.url}_$retryTick")
                .build()
        }
    }
    val isLoaded = painterState is AsyncImagePainter.State.Success
    val sizingModifier = if (!isLoaded && contentScale == ContentScale.FillWidth) {
        modifier.padding(paddingDp.dp).heightIn(min = 480.dp)
    } else {
        modifier.padding(paddingDp.dp)
    }
    Box(
        modifier = sizingModifier,
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = req,
            contentDescription = null,
            contentScale = contentScale,
            colorFilter = colorFilter,
            onState = { state ->
                painterState = state
                if (state is AsyncImagePainter.State.Error) {
                    Log.e("MangaReader", "Page image failed (${image.url.url})", state.result.throwable)
                }
            },
            modifier = if (contentScale == ContentScale.FillWidth) Modifier.fillMaxWidth() else Modifier.fillMaxSize(),
        )
        when (val s = painterState) {
            is AsyncImagePainter.State.Empty,
            is AsyncImagePainter.State.Loading -> {
                CircularProgressIndicator(color = MaterialTheme.shenryuColors.dragonGold)
            }
            is AsyncImagePainter.State.Error -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    Text(
                        text = s.result.throwable.message ?: "Failed to load page",
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(onClick = { retryTick++ }) {
                        Text("Retry")
                    }
                }
            }
            is AsyncImagePainter.State.Success -> Unit
        }
    }
}

@Composable
private fun ZoomablePageContainer(
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.2f
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        if (pointerCount > 1 || scale > 1.02f) {
                            val next = (scale * zoomChange).coerceIn(1f, 4f)
                            scale = next
                            offset = if (next > 1.02f) offset + panChange else Offset.Zero
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
    ) {
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ReaderQuickSettingsSheet(
    current: CurrentReaderSettings,
    onUpdate: ((CurrentReaderSettings) -> CurrentReaderSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Reader Settings", style = MaterialTheme.typography.titleLarge)

            Text("Layout", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Layouts.entries.forEach { l ->
                    FilterChip(
                        selected = current.layout == l,
                        onClick = { onUpdate { it.copy(layout = l) } },
                        label = { Text(l.name.replace('_', ' ')) },
                    )
                }
            }

            Text("Direction", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Directions.entries.forEach { d ->
                    FilterChip(
                        selected = current.direction == d,
                        onClick = { onUpdate { it.copy(direction = d) } },
                        label = { Text(d.name.replace('_', ' ')) },
                    )
                }
            }

            Text("Dual Page Mode", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DualPageModes.entries.forEach { m ->
                    FilterChip(
                        selected = current.dualPageMode == m,
                        onClick = { onUpdate { it.copy(dualPageMode = m) } },
                        label = { Text(m.name) },
                    )
                }
            }

            SettingSwitchRow("True Colors", current.trueColors) { v -> onUpdate { it.copy(trueColors = v) } }
            SettingSwitchRow("Page Padding", current.padding) { v -> onUpdate { it.copy(padding = v) } }
            SettingSwitchRow("Crop Borders", current.cropBorders) { v -> onUpdate { it.copy(cropBorders = v) } }
            SettingSwitchRow("Hide Page Numbers", current.hidePageNumbers) { v -> onUpdate { it.copy(hidePageNumbers = v) } }
            SettingSwitchRow("Keep Screen On", current.keepScreenOn) { v -> onUpdate { it.copy(keepScreenOn = v) } }
            SettingSwitchRow("Volume Key Navigation", current.volumeButtons) { v -> onUpdate { it.copy(volumeButtons = v) } }
            SettingSwitchRow("Allow Rotation", current.rotation) { v -> onUpdate { it.copy(rotation = v) } }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ReaderQuickPill(
    label: String,
    selected: Boolean,
    bgColor: Color,
    borderColor: Color,
    textColor: Color,
    onClick: () -> Unit,
) {
    val gold = MaterialTheme.shenryuColors.dragonGold
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) gold.copy(alpha = 0.22f) else bgColor,
        border = BorderStroke(1.dp, if (selected) gold.copy(alpha = 0.68f) else borderColor),
    ) {
        Text(
            text = label,
            style = MaterialTheme.shenryuColors.monoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = if (selected) gold else textColor,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
