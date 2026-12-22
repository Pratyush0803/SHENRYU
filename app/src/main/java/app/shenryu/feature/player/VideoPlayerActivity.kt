package app.shenryu.feature.player

import kotlinx.coroutines.launch

import androidx.lifecycle.lifecycleScope

import androidx.core.net.toUri

import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import app.shenryu.core.model.VideoType
import app.shenryu.core.network.NetworkDefaults
import app.shenryu.core.network.NetworkManager
import app.shenryu.core.storage.AppGeneralSettings
import app.shenryu.core.storage.PlayerSettings
import app.shenryu.core.storage.SettingsStore
import app.shenryu.data.metadata.AniSkipApi
import app.shenryu.ui.theme.LocalTitleLanguage
import app.shenryu.ui.theme.SHENRYUTheme
import app.shenryu.ui.theme.shenryuColors
import app.shenryu.worker.VideoDownloadHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
class VideoPlayerActivity : ComponentActivity() {

    private val viewModel: VideoPlayerViewModel by viewModel()
    private val networkManager: NetworkManager by inject()
    private val settingsStore: SettingsStore by inject()
    private var inPipMode by mutableStateOf(false)

    private var loadingSession: kotlinx.coroutines.Job? = null

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openSession(intent)
    }

    private fun openSession(request: android.content.Intent) {
        loadingSession?.cancel()
        loadingSession = lifecycleScope.launch {
            val session = app.shenryu.feature.player.PlaybackSession.read(this@VideoPlayerActivity, request)
            if (session == null) {
                android.widget.Toast.makeText(applicationContext, "Session expired. Reopen the title.", android.widget.Toast.LENGTH_SHORT).show()
                finish()
            } else viewModel.initFromHandoff(session)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        openSession(intent)

        setContent {
            val generalSettings by settingsStore.generalSettings.collectAsStateWithLifecycle(initialValue = AppGeneralSettings())
            SHENRYUTheme(darkTheme = true, titleLanguage = generalSettings.titleLanguage) {
                VideoPlayerScreen(
                    viewModel = viewModel,
                    networkManager = networkManager,
                    inPipMode = inPipMode,
                    onBack = { finish() },
                    onEnterPip = { enterPipIfSupported() },
                    onToggleOrientation = {
                        requestedOrientation = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        }
                    },
                    onAdjustBrightness = { delta ->
                        val lp = window.attributes
                        val next = ((if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness) + delta).coerceIn(0.02f, 1f)
                        lp.screenBrightness = next
                        window.attributes = lp
                    },
                )
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPipMode = isInPictureInPictureMode
    }

    private fun enterPipIfSupported() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .apply {
                        if (Build.VERSION.SDK_INT >= 31) setAutoEnterEnabled(true)
                        val bounds = android.graphics.Rect()
                        if (window.decorView.getGlobalVisibleRect(bounds)) setSourceRectHint(bounds)
                    }
                    .setAspectRatio(Rational(16, 9))
                    .build(),
            )
        }
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoPlayerScreen(
    viewModel: VideoPlayerViewModel,
    networkManager: NetworkManager,
    inPipMode: Boolean,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleOrientation: () -> Unit,
    onAdjustBrightness: (Float) -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.playerSettings.collectAsStateWithLifecycle()

    val video = state.currentVideo
    val subtitle = state.currentSubtitle

    val speeds = remember(settings.cursedSpeeds) {
        if (settings.cursedSpeeds) {
            listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 5f, 10f)
        } else {
            listOf(0.25f, 0.5f, 0.75f, 0.9f, 1f, 1.15f, 1.25f, 1.5f, 1.75f, 2f)
        }
    }
    var currentSpeed by remember { mutableFloatStateOf(speeds.getOrElse(settings.defaultSpeed) { 1f }) }
    var resizeMode by remember { mutableIntStateOf(settings.resize) }
    var showHud by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var showServerSheet by remember { mutableStateOf(false) }
    var showSubSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showUpNextSheet by remember { mutableStateOf(false) }

    var isPlaying by remember { mutableStateOf(true) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isBuffering by remember { mutableStateOf(true) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var textTracks by remember { mutableStateOf<List<Tracks.Group>>(emptyList()) }
    var selectedEmbeddedKey by remember { mutableStateOf<String?>(null) }

    val exoPlayer = remember {
        ExoPlayer.Builder(context)
            .setHandleAudioBecomingNoisy(true)
            .build()
    }
    val mediaSession = remember(exoPlayer) { MediaSession.Builder(context, exoPlayer).build() }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onTracksChanged(tracks: Tracks) {
                textTracks = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.length > 0 }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    playerError = null
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    viewModel.loadAniSkip(durationMs / 1000L)
                } else if (playbackState == Player.STATE_ENDED && settings.autoPlay) {
                    viewModel.switchEpisode(1)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                playerError = error.localizedMessage ?: "Failed to play video stream"
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            viewModel.savePosition(exoPlayer.currentPosition)
            exoPlayer.removeListener(listener)
            mediaSession.release()
            exoPlayer.release()
        }
    }

    LaunchedEffect(video?.file?.url, subtitle?.file?.url, settings.subtitles, state.savedPositionMs) {
        if (video == null || state.savedPositionMs < 0) return@LaunchedEffect
        playerError = null
        val dataSourceFactory = withContext(Dispatchers.IO) {
            VideoDownloadHelper.playbackSource(context, video, subtitle)
        }
        val mimeType = when (video.format) {
            VideoType.M3U8 -> MimeTypes.APPLICATION_M3U8
            VideoType.DASH -> MimeTypes.APPLICATION_MPD
            VideoType.CONTAINER -> MimeTypes.APPLICATION_MP4
        }
        val builder = MediaItem.Builder()
            .setUri(video.file.url.toUri())
            .setMimeType(mimeType)
        if (subtitle != null && settings.subtitles) {
            val fallbackMime = when (subtitle.type) {
                app.shenryu.core.model.SubtitleType.VTT -> MimeTypes.TEXT_VTT
                app.shenryu.core.model.SubtitleType.ASS -> MimeTypes.TEXT_SSA
                app.shenryu.core.model.SubtitleType.SRT -> MimeTypes.APPLICATION_SUBRIP
            }
            val subMime = if (state.currentServer?.serverName == "Downloads") fallbackMime else detectSubtitleMimeType(
                client = networkManager.okHttpClient,
                url = subtitle.file.url,
                headers = NetworkDefaults.defaultHeaders + subtitle.file.headers,
                fallbackMime = fallbackMime,
            )
            builder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(subtitle.file.url.toUri())
                        .setMimeType(subMime)
                        .setLanguage(subtitle.language)
                        .setLabel(subtitle.language)
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build(),
                ),
            )
        }
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !settings.subtitles)
            .setPreferredTextLanguages("en", "eng")
            .build()
        exoPlayer.setMediaSource(DefaultMediaSourceFactory(dataSourceFactory).createMediaSource(builder.build()))
        exoPlayer.playbackParameters = PlaybackParameters(currentSpeed)
        exoPlayer.prepare()
        if (state.savedPositionMs > 2000L) exoPlayer.seekTo(state.savedPositionMs)
        exoPlayer.playWhenReady = true
    }

    // Progress & Auto-Skip AniSkip poll loop
    LaunchedEffect(exoPlayer, settings.autoSkipOpEd, state.currentEpisode) {
        var lastSaved = -1L
        while (true) {
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            if (!state.isLoadingStreams && state.savedPositionMs >= 0 && exoPlayer.playbackState == Player.STATE_READY) {
                viewModel.onPlaybackProgress(currentPositionMs, durationMs)
                if (currentPositionMs > 0 && currentPositionMs / 10000L != lastSaved) {
                    lastSaved = currentPositionMs / 10000L
                    viewModel.savePosition(currentPositionMs)
                }
            }
            val currentSec = currentPositionMs / 1000.0
            val activeStamp = state.aniSkipStamps.firstOrNull {
                currentSec in it.interval.startTime..it.interval.endTime
            }
            if (activeStamp != null && settings.autoSkipOpEd) {
                exoPlayer.seekTo((activeStamp.interval.endTime * 1000.0).toLong())
            }
            delay(500L)
        }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ComposeColor.Black)
            .pointerInput(isLocked, settings.gestures, settings.doubleTap) {
                detectTapGestures(
                    onTap = { showHud = !showHud },
                    onDoubleTap = { offset ->
                        if (isLocked || !settings.doubleTap) return@detectTapGestures
                        val delta = if (offset.x < size.width / 2f) -settings.seekTime * 1000L else settings.seekTime * 1000L
                        exoPlayer.seekTo((exoPlayer.currentPosition + delta).coerceIn(0L, durationMs.coerceAtLeast(0L)))
                    },
                )
            }
            .pointerInput(isLocked, settings.gestures) {
                if (isLocked || !settings.gestures) return@pointerInput
                detectVerticalDragGestures { change, dragAmount ->
                    val fraction = -dragAmount / size.height.coerceAtLeast(1)
                    if (change.position.x < size.width / 2f) {
                        onAdjustBrightness(fraction)
                    } else {
                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        val nextVol = (curVol + (fraction * maxVol * 1.2f).roundToInt()).coerceIn(0, maxVol)
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                    }
                }
            },
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = exoPlayer
                    subtitleView?.setStyle(buildCaptionStyle(settings))
                    subtitleView?.setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, settings.fontSize.toFloat())
                }
            },
            update = { view ->
                view.resizeMode = when (resizeMode) {
                    1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
                view.subtitleView?.visibility = if (settings.subtitles) android.view.View.VISIBLE else android.view.View.GONE
                view.subtitleView?.setStyle(buildCaptionStyle(settings))
                view.subtitleView?.setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, settings.fontSize.toFloat())
            },
        )

        if (isBuffering || state.isLoadingStreams) {
            CircularProgressIndicator(
                color = MaterialTheme.shenryuColors.dragonGold,
                modifier = Modifier.align(Alignment.Center),
            )
        } else if (playerError != null) {
            Surface(
                color = ComposeColor.Black.copy(alpha = 0.8f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = playerError ?: "Playback failed",
                        color = ComposeColor.White,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { showServerSheet = true }) {
                            Text("Switch Server")
                        }
                        TextButton(onClick = {
                            playerError = null
                            exoPlayer.prepare()
                            exoPlayer.playWhenReady = true
                        }) {
                            Text("Retry", color = MaterialTheme.shenryuColors.dragonGold)
                        }
                    }
                }
            }
        }

        val currentSec = currentPositionMs / 1000.0
        val activeStamp: AniSkipApi.Stamp? = state.aniSkipStamps.firstOrNull {
            currentSec in it.interval.startTime..it.interval.endTime
        }

        if (!inPipMode && activeStamp != null && settings.showTimeStampButton) {
            val stampSec = (activeStamp.interval.endTime - activeStamp.interval.startTime)
                .roundToInt()
                .coerceAtLeast(1)
            Surface(
                onClick = { exoPlayer.seekTo((activeStamp.interval.endTime * 1000.0).toLong()) },
                shape = CircleShape,
                color = ComposeColor(0xE6231F17),
                border = BorderStroke(1.dp, MaterialTheme.shenryuColors.dragonGold.copy(alpha = 0.72f)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 24.dp, bottom = if (showHud) 124.dp else 28.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = MaterialTheme.shenryuColors.dragonGold,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Skip ${activeStamp.displayType()} +${stampSec}s",
                        color = MaterialTheme.shenryuColors.dragonGold,
                        style = MaterialTheme.shenryuColors.monoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    )
                }
            }
        }

        if (!inPipMode) {
            val sumiOverlay = ComposeColor(0xD914120E)
            val sumiChip = ComposeColor(0xE6231F17)
            val sumiBorder = ComposeColor(0xFF443D32)
            val extended = MaterialTheme.shenryuColors
            val creamText = ComposeColor(0xFFF3ECE0)
            val qualityBadge = video?.quality?.let { "${it}p" } ?: "Auto"
            val activeSubLabel = subtitle?.language ?: if (selectedEmbeddedKey != null) "CC" else "Off"

            AnimatedVisibility(
                visible = showHud,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (isLocked) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .systemBarsPadding()
                            .padding(20.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = sumiChip,
                            border = BorderStroke(1.dp, sumiBorder),
                            modifier = Modifier.align(Alignment.TopEnd).size(42.dp),
                        ) {
                            IconButton(onClick = { isLocked = false }) {
                                Icon(Icons.Rounded.Lock, contentDescription = "Unlock", tint = extended.dragonGold)
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ComposeColor.Black.copy(alpha = 0.48f))
                            .systemBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Top bar (Stitch Video Player — Sumi Dark)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = sumiChip,
                                    border = BorderStroke(1.dp, sumiBorder),
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    IconButton(onClick = onBack) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = creamText, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = extended.dragonGold.copy(alpha = 0.2f),
                                    border = BorderStroke(1.dp, extended.dragonGold.copy(alpha = 0.5f)),
                                ) {
                                    Text(
                                        text = "EP ${state.currentEpisode?.number ?: "-"}",
                                        style = extended.monoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                        color = extended.dragonGold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                                Column {
                                    val titleLang = LocalTitleLanguage.current
                                    Text(
                                        text = state.media?.displayTitle(titleLang).orEmpty(),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = creamText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = listOfNotNull(
                                            state.currentEpisode?.title?.takeIf { it.isNotBlank() },
                                            qualityBadge,
                                            state.servers.getOrNull(state.currentServerIndex)?.serverName,
                                        ).joinToString(" • ").ifBlank { "Now Playing" },
                                        style = extended.monoStyle.copy(fontSize = 11.sp),
                                        color = creamText.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PlayerCircleButton(
                                    icon = Icons.Rounded.VideoSettings,
                                    contentDescription = "Quality / Server",
                                    tint = creamText,
                                    bgColor = sumiChip,
                                    borderColor = sumiBorder,
                                    onClick = { showServerSheet = true },
                                )
                                PlayerCircleButton(
                                    icon = Icons.Rounded.Subtitles,
                                    contentDescription = "Subtitles",
                                    tint = if (activeSubLabel != "Off") extended.dragonGold else creamText,
                                    bgColor = sumiChip,
                                    borderColor = sumiBorder,
                                    onClick = { showSubSheet = true },
                                )
                                if (video != null) {
                                    PlayerCircleButton(
                                        icon = Icons.Rounded.Download,
                                        contentDescription = "Download",
                                        tint = creamText,
                                        bgColor = sumiChip,
                                        borderColor = sumiBorder,
                                        onClick = {
                                            VideoDownloadHelper.startDownload(
                                                context = context,
                                                media = state.media ?: return@PlayerCircleButton,
                                                episode = state.currentEpisode ?: return@PlayerCircleButton,
                                                video = video,
                                                subtitle = subtitle,
                                            )
                                        },
                                    )
                                }
                                if (settings.pip) {
                                    PlayerCircleButton(
                                        icon = Icons.Rounded.PictureInPictureAlt,
                                        contentDescription = "PiP",
                                        tint = creamText,
                                        bgColor = sumiChip,
                                        borderColor = sumiBorder,
                                        onClick = onEnterPip,
                                    )
                                }
                            }
                        }

                        // Center transport controls
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PlayerCircleButton(
                                icon = Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous Episode",
                                tint = creamText.copy(alpha = if (state.currentEpisodeIndex > 0) 1f else 0.35f),
                                bgColor = sumiChip,
                                borderColor = sumiBorder,
                                size = 44.dp,
                                iconSize = 24.dp,
                                enabled = state.currentEpisodeIndex > 0,
                                onClick = { viewModel.switchEpisode(-1) },
                            )
                            PlayerCircleButton(
                                icon = Icons.Rounded.FastRewind,
                                contentDescription = "Rewind",
                                tint = creamText,
                                bgColor = sumiChip,
                                borderColor = sumiBorder,
                                size = 48.dp,
                                iconSize = 26.dp,
                                onClick = {
                                    exoPlayer.seekTo((exoPlayer.currentPosition - settings.seekTime * 1000L).coerceAtLeast(0L))
                                },
                            )
                            Surface(
                                shape = CircleShape,
                                color = extended.dragonGold,
                                modifier = Modifier.size(68.dp),
                            ) {
                                IconButton(onClick = { if (isPlaying) exoPlayer.pause() else exoPlayer.play() }) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = "Play/Pause",
                                        tint = ComposeColor(0xFF14120E),
                                        modifier = Modifier.size(36.dp),
                                    )
                                }
                            }
                            PlayerCircleButton(
                                icon = Icons.Rounded.FastForward,
                                contentDescription = "Forward",
                                tint = creamText,
                                bgColor = sumiChip,
                                borderColor = sumiBorder,
                                size = 48.dp,
                                iconSize = 26.dp,
                                onClick = {
                                    exoPlayer.seekTo((exoPlayer.currentPosition + settings.seekTime * 1000L).coerceAtMost(durationMs))
                                },
                            )
                            PlayerCircleButton(
                                icon = Icons.Rounded.SkipNext,
                                contentDescription = "Next Episode",
                                tint = creamText.copy(alpha = if (state.currentEpisodeIndex < state.episodes.lastIndex) 1f else 0.35f),
                                bgColor = sumiChip,
                                borderColor = sumiBorder,
                                size = 44.dp,
                                iconSize = 24.dp,
                                enabled = state.currentEpisodeIndex < state.episodes.lastIndex,
                                onClick = { viewModel.switchEpisode(1) },
                            )
                        }

                        // Bottom timeline + Sumi pill toolbar
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = sumiOverlay,
                            border = BorderStroke(1.dp, sumiBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        formatMs(currentPositionMs),
                                        color = creamText,
                                        style = extended.monoStyle.copy(fontSize = 11.sp),
                                    )
                                    Slider(
                                        value = if (durationMs > 0L) currentPositionMs.toFloat() / durationMs.toFloat() else 0f,
                                        onValueChange = { frac ->
                                            exoPlayer.seekTo((frac * durationMs).toLong())
                                        },
                                        colors = SliderDefaults.colors(
                                            thumbColor = extended.dragonGold,
                                            activeTrackColor = extended.dragonGold,
                                            inactiveTrackColor = sumiBorder,
                                        ),
                                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                                    )
                                    Text(
                                        formatMs(durationMs),
                                        color = creamText.copy(alpha = 0.75f),
                                        style = extended.monoStyle.copy(fontSize = 11.sp),
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    PlayerQuickPill(
                                        label = "+${settings.skipTime}s",
                                        icon = Icons.Rounded.Forward30,
                                        highlighted = false,
                                        bgColor = sumiChip,
                                        borderColor = sumiBorder,
                                        textColor = creamText,
                                        onClick = {
                                            exoPlayer.seekTo((exoPlayer.currentPosition + settings.skipTime * 1000L).coerceAtMost(durationMs))
                                        },
                                    )
                                    PlayerQuickPill(
                                        label = "${currentSpeed}x",
                                        icon = Icons.Rounded.Speed,
                                        highlighted = currentSpeed != 1f,
                                        bgColor = sumiChip,
                                        borderColor = sumiBorder,
                                        textColor = creamText,
                                        onClick = { showSpeedSheet = true },
                                    )
                                    PlayerQuickPill(
                                        label = "CC: $activeSubLabel",
                                        icon = Icons.Rounded.Subtitles,
                                        highlighted = activeSubLabel != "Off",
                                        bgColor = sumiChip,
                                        borderColor = sumiBorder,
                                        textColor = creamText,
                                        onClick = { showSubSheet = true },
                                    )
                                    if (state.episodes.size > 1) {
                                        PlayerQuickPill(
                                            label = "Up Next",
                                            icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                            highlighted = false,
                                            bgColor = sumiChip,
                                            borderColor = sumiBorder,
                                            textColor = creamText,
                                            onClick = { showUpNextSheet = true },
                                        )
                                    }
                                    PlayerQuickPill(
                                        label = when (resizeMode) {
                                            1 -> "Zoom"
                                            2 -> "Fill"
                                            else -> "Fit"
                                        },
                                        icon = Icons.Rounded.AspectRatio,
                                        highlighted = false,
                                        bgColor = sumiChip,
                                        borderColor = sumiBorder,
                                        textColor = creamText,
                                        onClick = { resizeMode = (resizeMode + 1) % 3 },
                                    )
                                    PlayerQuickPill(
                                        label = "Rotate",
                                        icon = Icons.Rounded.ScreenRotation,
                                        highlighted = false,
                                        bgColor = sumiChip,
                                        borderColor = sumiBorder,
                                        textColor = creamText,
                                        onClick = onToggleOrientation,
                                    )
                                    PlayerQuickPill(
                                        label = "Lock",
                                        icon = Icons.Rounded.LockOpen,
                                        highlighted = false,
                                        bgColor = sumiChip,
                                        borderColor = sumiBorder,
                                        textColor = creamText,
                                        onClick = { isLocked = true },
                                    )
                                }
                            }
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
            text = { Text("Mark Episode ${state.currentEpisode?.number} as watched on AniList & MAL?") },
            confirmButton = { Button(onClick = viewModel::confirmProgressUpdate) { Text("Update") } },
            dismissButton = { TextButton(onClick = viewModel::dismissProgressPrompt) { Text("Skip") } },
        )
    }

    if (showServerSheet) {
        ModalBottomSheet(onDismissRequest = { showServerSheet = false }) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Select Server / Quality", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.height(300.dp)) {
                    state.servers.forEachIndexed { sIdx, srv ->
                        itemsIndexed(srv.videos) { vIdx, vid ->
                            ListItem(
                                headlineContent = { Text("${srv.serverName} — ${vid.quality?.let { "${it}p" } ?: "Auto"}") },
                                supportingContent = { Text(vid.format.name) },
                                modifier = Modifier.clickable {
                                    viewModel.selectStream(sIdx, vIdx)
                                    showServerSheet = false
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSubSheet) {
        ModalBottomSheet(onDismissRequest = { showSubSheet = false }) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Subtitles", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.fillMaxWidth().height(280.dp)) {
                    item {
                        ListItem(
                            headlineContent = { Text("Off") },
                            modifier = Modifier.clickable {
                                viewModel.selectSubtitle(-1)
                                selectedEmbeddedKey = null
                                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                    .buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                    .build()
                                showSubSheet = false
                            },
                        )
                    }
                    itemsIndexed(state.subtitles) { idx, sub ->
                        val active = idx == state.currentSubtitleIndex && selectedEmbeddedKey == null
                        ListItem(
                            headlineContent = { Text(if (active) "${sub.language} (Active)" else sub.language) },
                            supportingContent = { Text(sub.type.name) },
                            modifier = Modifier.clickable {
                                selectedEmbeddedKey = null
                                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                    .buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                    .build()
                                viewModel.selectSubtitle(idx)
                                showSubSheet = false
                            },
                        )
                    }
                    textTracks.forEachIndexed { gIdx, group ->
                        items(group.length) { tIdx ->
                            val fmt = group.getTrackFormat(tIdx)
                            val key = "${gIdx}_$tIdx"
                            val label = listOfNotNull(fmt.label, fmt.language?.uppercase())
                                .distinct()
                                .joinToString(" • ")
                                .ifBlank { "Embedded Track ${gIdx + 1}" }
                            val selected = selectedEmbeddedKey == key || (state.subtitles.isEmpty() && group.isTrackSelected(tIdx))
                            ListItem(
                                headlineContent = { Text(if (selected) "$label (Active)" else label) },
                                supportingContent = { Text(fmt.sampleMimeType ?: "Embedded Subtitle") },
                                modifier = Modifier.clickable {
                                    selectedEmbeddedKey = key
                                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                        .buildUpon()
                                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, tIdx))
                                        .build()
                                    showSubSheet = false
                                },
                            )
                        }
                    }
                    if (state.subtitles.isEmpty() && textTracks.isEmpty()) {
                        item {
                            Text(
                                "No subtitle tracks reported by this stream.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSpeedSheet) {
        ModalBottomSheet(onDismissRequest = { showSpeedSheet = false }) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Playback Speed", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                speeds.forEach { spd ->
                    ListItem(
                        headlineContent = { Text("${spd}x") },
                        trailingContent = {
                            if (currentSpeed == spd) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.shenryuColors.dragonGold)
                            }
                        },
                        modifier = Modifier.clickable {
                            currentSpeed = spd
                            exoPlayer.playbackParameters = PlaybackParameters(spd)
                            showSpeedSheet = false
                        },
                    )
                }
            }
        }
    }

    if (showUpNextSheet) {
        ModalBottomSheet(onDismissRequest = { showUpNextSheet = false }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Episodes Queue", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.fillMaxWidth().height(300.dp)) {
                    itemsIndexed(state.episodes) { idx, ep ->
                        val active = idx == state.currentEpisodeIndex
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = "EP ${ep.number}${ep.title?.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""}",
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    color = if (active) MaterialTheme.shenryuColors.dragonGold else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            supportingContent = if (ep.isFiller) {
                                { Text("Filler", style = MaterialTheme.shenryuColors.monoStyle.copy(fontSize = 10.sp)) }
                            } else null,
                            trailingContent = {
                                if (active) {
                                    Text("Playing", style = MaterialTheme.shenryuColors.monoStyle.copy(fontSize = 11.sp), color = MaterialTheme.shenryuColors.dragonGold)
                                }
                            },
                            modifier = Modifier.clickable {
                                viewModel.switchEpisode(idx - state.currentEpisodeIndex)
                                showUpNextSheet = false
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: ComposeColor,
    bgColor: ComposeColor,
    borderColor: ComposeColor,
    size: androidx.compose.ui.unit.Dp = 40.dp,
    iconSize: androidx.compose.ui.unit.Dp = 20.dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.size(size),
    ) {
        IconButton(onClick = onClick, enabled = enabled) {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(iconSize))
        }
    }
}

@Composable
private fun PlayerQuickPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlighted: Boolean,
    bgColor: ComposeColor,
    borderColor: ComposeColor,
    textColor: ComposeColor,
    onClick: () -> Unit,
) {
    val gold = MaterialTheme.shenryuColors.dragonGold
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (highlighted) gold.copy(alpha = 0.22f) else bgColor,
        border = BorderStroke(1.dp, if (highlighted) gold.copy(alpha = 0.65f) else borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) gold else textColor,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.shenryuColors.monoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                color = if (highlighted) gold else textColor,
                maxLines = 1,
            )
        }
    }
}

private suspend fun detectSubtitleMimeType(
    client: OkHttpClient,
    url: String,
    headers: Map<String, String>,
    fallbackMime: String,
): String = withContext(Dispatchers.IO) {
    runCatching {
        val req = Request.Builder()
            .url(url)
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        client.newCall(req).execute().use { resp ->
            val ct = resp.header("Content-Type").orEmpty()
            val sample = resp.body.source().let { src ->
                src.request(512)
                src.buffer.clone().readUtf8(minOf(src.buffer.size, 512L))
            }
            when {
                sample.contains("WEBVTT", ignoreCase = true) || ct.contains("vtt", ignoreCase = true) ->
                    MimeTypes.TEXT_VTT
                sample.contains("[Script Info]", ignoreCase = true) ||
                    sample.contains("[V4+ Styles]", ignoreCase = true) ||
                    sample.contains("Dialogue:", ignoreCase = true) ||
                    ct.contains("ssa", ignoreCase = true) ||
                    ct.contains("ass", ignoreCase = true) ->
                    MimeTypes.TEXT_SSA
                sample.contains("-->") ->
                    MimeTypes.APPLICATION_SUBRIP
                else -> fallbackMime
            }
        }
    }.getOrDefault(fallbackMime)
}

@OptIn(UnstableApi::class)
private fun buildCaptionStyle(settings: PlayerSettings): CaptionStyleCompat {
    val palette = intArrayOf(
        Color.WHITE,
        Color.BLACK,
        Color.YELLOW,
        Color.GREEN,
        Color.CYAN,
        Color.MAGENTA,
    )
    val fg = palette.getOrElse(settings.primaryColor) { Color.WHITE }
    val bg = if (settings.subBackground == 0) Color.TRANSPARENT else Color.argb(140, 0, 0, 0)
    val edgeType = if (settings.outline == 0) CaptionStyleCompat.EDGE_TYPE_OUTLINE else CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
    return CaptionStyleCompat(fg, bg, Color.TRANSPARENT, edgeType, Color.BLACK, null)
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%02d:%02d".format(min, sec)
}
