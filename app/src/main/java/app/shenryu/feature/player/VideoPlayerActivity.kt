package app.shenryu.feature.player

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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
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
import app.shenryu.core.storage.PlayerSettings
import app.shenryu.data.metadata.AniSkipApi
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
    private var inPipMode by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        viewModel.initFromHandoff()

        setContent {
            SHENRYUTheme(darkTheme = true) {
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

    LaunchedEffect(video?.file?.url, subtitle?.file?.url, settings.subtitles) {
        if (video == null) return@LaunchedEffect
        playerError = null
        val mergedHeaders = NetworkDefaults.defaultHeaders + video.file.headers + subtitle?.file?.headers.orEmpty()
        val dataSourceFactory = DataSource.Factory {
            OkHttpDataSource.Factory(networkManager.okHttpClient).createDataSource().apply {
                mergedHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }
        }
        val mimeType = when (video.format) {
            VideoType.M3U8 -> MimeTypes.APPLICATION_M3U8
            VideoType.DASH -> MimeTypes.APPLICATION_MPD
            VideoType.CONTAINER -> MimeTypes.APPLICATION_MP4
        }
        val builder = MediaItem.Builder()
            .setUri(Uri.parse(video.file.url))
            .setMimeType(mimeType)
        if (subtitle != null && settings.subtitles) {
            val fallbackMime = when (subtitle.type) {
                app.shenryu.core.model.SubtitleType.VTT -> MimeTypes.TEXT_VTT
                app.shenryu.core.model.SubtitleType.ASS -> MimeTypes.TEXT_SSA
                app.shenryu.core.model.SubtitleType.SRT -> MimeTypes.APPLICATION_SUBRIP
            }
            val subMime = detectSubtitleMimeType(
                client = networkManager.okHttpClient,
                url = subtitle.file.url,
                headers = mergedHeaders,
                fallbackMime = fallbackMime,
            )
            builder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle.file.url))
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
    LaunchedEffect(exoPlayer, settings.autoSkipOpEd) {
        while (true) {
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            viewModel.onPlaybackProgress(currentPositionMs, durationMs)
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
            Button(
                onClick = { exoPlayer.seekTo((activeStamp.interval.endTime * 1000.0).toLong()) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 24.dp, bottom = 92.dp),
            ) {
                Text("Skip ${activeStamp.displayType()}")
            }
        }

        if (!inPipMode) {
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
                            color = ComposeColor.Black.copy(alpha = 0.65f),
                            modifier = Modifier.align(Alignment.TopEnd),
                        ) {
                            IconButton(onClick = { isLocked = false }) {
                                Icon(Icons.Rounded.Lock, contentDescription = "Unlock", tint = ComposeColor.White)
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ComposeColor.Black.copy(alpha = 0.42f))
                            .systemBarsPadding()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Top bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f),
                            ) {
                                IconButton(onClick = onBack) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ComposeColor.White)
                                }
                                Column {
                                    Text(
                                        text = state.media?.userPreferredName.orEmpty(),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = ComposeColor.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Episode ${state.currentEpisode?.number ?: ""}${state.currentEpisode?.title?.let { " — $it" } ?: ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ComposeColor.White.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Row {
                                IconButton(onClick = { showServerSheet = true }) {
                                    Icon(Icons.Rounded.VideoSettings, contentDescription = "Quality / Server", tint = ComposeColor.White)
                                }
                                IconButton(onClick = { showSubSheet = true }) {
                                    Icon(Icons.Rounded.Subtitles, contentDescription = "Subtitles", tint = ComposeColor.White)
                                }
                                if (video != null) {
                                    IconButton(onClick = {
                                        VideoDownloadHelper.startDownload(
                                            context = context,
                                            title = "${state.media?.userPreferredName} Ep ${state.currentEpisode?.number}",
                                            video = video,
                                            subtitle = subtitle,
                                        )
                                    }) {
                                        Icon(Icons.Rounded.Download, contentDescription = "Download", tint = ComposeColor.White)
                                    }
                                }
                                if (settings.pip) {
                                    IconButton(onClick = onEnterPip) {
                                        Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "PiP", tint = ComposeColor.White)
                                    }
                                }
                            }
                        }

                        // Center transport controls
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { viewModel.switchEpisode(-1) },
                                enabled = state.currentEpisodeIndex > 0,
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous Episode", tint = ComposeColor.White, modifier = Modifier.size(34.dp))
                            }
                            IconButton(onClick = {
                                exoPlayer.seekTo((exoPlayer.currentPosition - settings.seekTime * 1000L).coerceAtLeast(0L))
                            }) {
                                Icon(Icons.Rounded.FastRewind, contentDescription = "Rewind", tint = ComposeColor.White, modifier = Modifier.size(34.dp))
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.shenryuColors.dragonGold,
                                modifier = Modifier.size(64.dp),
                            ) {
                                IconButton(onClick = { if (isPlaying) exoPlayer.pause() else exoPlayer.play() }) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = "Play/Pause",
                                        tint = MaterialTheme.shenryuColors.sumiInk,
                                        modifier = Modifier.size(36.dp),
                                    )
                                }
                            }
                            IconButton(onClick = {
                                exoPlayer.seekTo((exoPlayer.currentPosition + settings.seekTime * 1000L).coerceAtMost(durationMs))
                            }) {
                                Icon(Icons.Rounded.FastForward, contentDescription = "Forward", tint = ComposeColor.White, modifier = Modifier.size(34.dp))
                            }
                            IconButton(
                                onClick = { viewModel.switchEpisode(1) },
                                enabled = state.currentEpisodeIndex < state.episodes.lastIndex,
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next Episode", tint = ComposeColor.White, modifier = Modifier.size(34.dp))
                            }
                        }

                        // Bottom timeline + tools
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(formatMs(currentPositionMs), color = ComposeColor.White, style = MaterialTheme.typography.labelSmall)
                                Slider(
                                    value = if (durationMs > 0L) currentPositionMs.toFloat() / durationMs.toFloat() else 0f,
                                    onValueChange = { frac ->
                                        exoPlayer.seekTo((frac * durationMs).toLong())
                                    },
                                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                                )
                                Text(formatMs(durationMs), color = ComposeColor.White, style = MaterialTheme.typography.labelSmall)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row {
                                    TextButton(onClick = {
                                        exoPlayer.seekTo((exoPlayer.currentPosition + settings.skipTime * 1000L).coerceAtMost(durationMs))
                                    }) {
                                        Icon(Icons.Rounded.Forward30, contentDescription = null, tint = ComposeColor.White)
                                        Spacer(Modifier.width(4.dp))
                                        Text("+${settings.skipTime}s", color = ComposeColor.White)
                                    }
                                    TextButton(onClick = { showSpeedSheet = true }) {
                                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = ComposeColor.White)
                                        Spacer(Modifier.width(4.dp))
                                        Text("${currentSpeed}x", color = ComposeColor.White)
                                    }
                                }
                                Row {
                                    IconButton(onClick = { resizeMode = (resizeMode + 1) % 3 }) {
                                        Icon(Icons.Rounded.AspectRatio, contentDescription = "Resize", tint = ComposeColor.White)
                                    }
                                    IconButton(onClick = onToggleOrientation) {
                                        Icon(Icons.Rounded.ScreenRotation, contentDescription = "Rotate", tint = ComposeColor.White)
                                    }
                                    IconButton(onClick = { isLocked = true }) {
                                        Icon(Icons.Rounded.LockOpen, contentDescription = "Lock", tint = ComposeColor.White)
                                    }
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
                Text("Playback Speed", style = MaterialTheme.typography.titleMedium)
                speeds.forEach { spd ->
                    ListItem(
                        headlineContent = { Text("${spd}x") },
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
