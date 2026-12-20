package app.shenryu

import android.app.UiModeManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.shenryu.core.navigation.ShenryuNavHost
import app.shenryu.core.navigation.ShenryuRoute
import app.shenryu.core.network.WebViewChallengeManager
import app.shenryu.core.storage.AppGeneralSettings
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.TitleLanguage
import app.shenryu.core.storage.UiSettings
import app.shenryu.core.ui.UpdateAvailableDialog
import app.shenryu.core.ui.WebViewChallengeSheet
import app.shenryu.core.ui.WhatsNewDialog
import app.shenryu.data.metadata.AppUpdater
import app.shenryu.data.repository.AuthRepository
import app.shenryu.data.repository.TrackerSyncManager
import app.shenryu.parsers.extensions.ExtensionManager
import app.shenryu.ui.theme.SHENRYUTheme
import app.shenryu.worker.SubscriptionManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import kotlin.math.cos
import kotlin.math.sin

open class MainActivity : ComponentActivity() {

    private val settingsStore: SettingsStore by inject()
    private val authRepository: AuthRepository by inject()
    private val extensionManager: ExtensionManager by inject()
    private val webViewChallengeManager: WebViewChallengeManager by inject()
    private val appUpdater: AppUpdater by inject()
    private val trackerSyncManager: TrackerSyncManager by inject()

    private val deepLinkEvents = MutableSharedFlow<ShenryuRoute>(extraBufferCapacity = 4)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                splashScreen.setOnExitAnimationListener { splashView -> splashView.remove() }
            }
        }
        val cachedDarkMode = settingsStore.getCachedDarkMode()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { setTranslucent(false) }
        }
        applyAppNightMode(this@MainActivity, cachedDarkMode)
        enableEdgeToEdge()

        lifecycleScope.launch {
            settingsStore.uiSettings
                .map { it.darkMode }
                .distinctUntilChanged()
                .collect { darkMode ->
                    applyAppNightMode(this@MainActivity, darkMode)
                }
        }

        lifecycleScope.launch {
            extensionManager.refreshExtensions()
            val gen = settingsStore.getGeneralSettings()
            if (gen.notifyLibraryUpdates || gen.subscriptionCheckingNotifications) {
                SubscriptionManager.schedule(this@MainActivity, gen.subscriptionTimeIndex)
            } else {
                SubscriptionManager.schedule(this@MainActivity, 0)
            }
        }

        handleIntent(intent)

        setContent {
            val initialUi = remember { UiSettings(darkMode = cachedDarkMode) }
            val uiSettings by settingsStore.uiSettings.collectAsStateWithLifecycle(initialValue = initialUi)
            val generalSettings by settingsStore.generalSettings.collectAsStateWithLifecycle(initialValue = AppGeneralSettings())
            val activeChallenge by webViewChallengeManager.activeChallenge.collectAsStateWithLifecycle()
            val darkTheme = uiSettings.darkMode ?: isSystemInDarkTheme()
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            var lastBackPressMs by remember { mutableLongStateOf(0L) }
            var showSplash by remember { mutableStateOf(true) }
            var whatsNewRelease by remember { mutableStateOf<AppUpdater.UpdateRelease?>(null) }
            var availableUpdate by remember { mutableStateOf<AppUpdater.UpdateRelease?>(null) }

            LaunchedEffect(Unit) {
                val changelog = runCatching {
                    appUpdater.resolvePostUpdateChangelog(
                        currentVersionCode = BuildConfig.VERSION_CODE,
                        currentVersionName = BuildConfig.VERSION_NAME,
                    )
                }.getOrNull()
                if (changelog != null) {
                    whatsNewRelease = changelog
                }
                val checkEnabled = runCatching { settingsStore.getGeneralSettings().checkUpdate }.getOrDefault(true)
                if (checkEnabled) {
                    availableUpdate = runCatching {
                        appUpdater.checkForUpdate(BuildConfig.VERSION_NAME)
                    }.getOrNull()
                }
            }

            LaunchedEffect(darkTheme) {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    )
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            BackHandler(enabled = navController.previousBackStackEntry == null && backStackEntry != null) {
                val now = System.currentTimeMillis()
                if (now - lastBackPressMs < 2000L) {
                    finish()
                } else {
                    lastBackPressMs = now
                    Toast.makeText(this@MainActivity, "Press back again to exit", Toast.LENGTH_SHORT).show()
                }
            }

            LaunchedEffect(Unit) {
                deepLinkEvents.collect { route ->
                    navController.navigate(route)
                }
            }

            SHENRYUTheme(darkTheme = darkTheme, titleLanguage = generalSettings.titleLanguage) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        ShenryuNavHost(
                            navController = navController,
                            defaultStartUpTab = uiSettings.defaultStartUpTab,
                        )
                    }

                    AnimatedVisibility(
                        visible = showSplash,
                        exit = slideOutVertically(animationSpec = tween(260)) { -it } + fadeOut(tween(260)),
                    ) {
                        ShenryuNativeSplash(
                            darkTheme = darkTheme,
                            onFinished = { showSplash = false },
                        )
                    }
                }

                activeChallenge?.let { challenge ->
                    WebViewChallengeSheet(
                        challenge = challenge,
                        onResult = { cookies -> webViewChallengeManager.complete(cookies) },
                    )
                }

                val startupNotificationRequester =
                    app.shenryu.core.ui.rememberNotificationPermissionRequester { _ -> }
                val activitySettingsStore: app.shenryu.core.storage.SettingsStore =
                    org.koin.compose.koinInject()
                androidx.compose.runtime.LaunchedEffect(
                    showSplash,
                    whatsNewRelease,
                    availableUpdate,
                ) {
                    if (!showSplash &&
                        whatsNewRelease == null &&
                        availableUpdate == null &&
                        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                        !app.shenryu.worker.LibraryReleaseChecker.hasNotificationPermission(this@MainActivity) &&
                        !activitySettingsStore.hasPromptedNotifications()
                    ) {
                        activitySettingsStore.markNotificationsPrompted()
                        startupNotificationRequester()
                    }
                }

                if (!showSplash) {
                    val pendingChangelog = whatsNewRelease
                    val pendingUpdate = availableUpdate
                    when {
                        pendingChangelog != null -> {
                            WhatsNewDialog(
                                release = pendingChangelog,
                                onDismiss = {
                                    appUpdater.markChangelogSeen(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
                                    whatsNewRelease = null
                                },
                            )
                        }
                        pendingUpdate != null -> {
                            UpdateAvailableDialog(
                                release = pendingUpdate,
                                appUpdater = appUpdater,
                                onDismiss = { availableUpdate = null },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val notifMediaId = intent.getIntExtra("mediaId", 0)
        if (notifMediaId != 0) {
            deepLinkEvents.tryEmit(ShenryuRoute.MediaDetails(mediaId = notifMediaId))
            return
        }

        val uri: Uri = intent.data ?: return
        if (uri.scheme == "shenryu") {
            lifecycleScope.launch {
                val handled = authRepository.handleOAuthRedirect(uri)
                if (handled) {
                    Toast.makeText(this@MainActivity, "Signed in to ${uri.host?.uppercase()}", Toast.LENGTH_SHORT).show()
                    if (uri.host == "anilist") {
                        runCatching {
                            val res = trackerSyncManager.syncPendingIfEnabledOnLogin()
                            if (res != null && res.synced > 0) {
                                Toast.makeText(
                                    this@MainActivity,
                                    "Auto-synced ${res.synced} items to AniList & MAL",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }
                }
            }
            return
        }

        if (uri.host?.contains("anilist.co") == true || uri.host?.contains("myanimelist.net") == true) {
            val isMal = uri.host?.contains("myanimelist.net") == true
            val id = uri.pathSegments.getOrNull(1)?.toIntOrNull() ?: return
            deepLinkEvents.tryEmit(ShenryuRoute.MediaDetails(mediaId = id, isMal = isMal))
        }
    }

    companion object {
        private const val ALIAS_LIGHT = "app.shenryu.LauncherLight"
        private const val ALIAS_DARK = "app.shenryu.LauncherDark"
        private const val ALIAS_SYSTEM = "app.shenryu.LauncherSystem"

        fun targetActivityClass(darkMode: Boolean?): Class<out MainActivity> = when (darkMode) {
            false -> MainActivity::class.java
            true -> MainDarkActivity::class.java
            null -> MainSystemActivity::class.java
        }

        fun applyAppNightMode(context: Context, darkMode: Boolean?) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    val uiModeManager = context.getSystemService(UiModeManager::class.java)
                    if (uiModeManager != null) {
                        val mode = when (darkMode) {
                            true -> UiModeManager.MODE_NIGHT_YES
                            false -> UiModeManager.MODE_NIGHT_NO
                            null -> UiModeManager.MODE_NIGHT_AUTO
                        }
                        uiModeManager.setApplicationNightMode(mode)
                    }
                }
            }
            applyLauncherIcon(context, darkMode)
        }

        fun applyLauncherIcon(context: Context, darkMode: Boolean?) {
            runCatching {
                val pm = context.packageManager
                val pkg = context.packageName
                val targetAlias = when (darkMode) {
                    false -> ALIAS_LIGHT
                    true -> ALIAS_DARK
                    null -> ALIAS_SYSTEM
                }
                val aliases = listOf(ALIAS_LIGHT, ALIAS_DARK, ALIAS_SYSTEM)

                fun isEffectivelyEnabled(alias: String): Boolean {
                    val state = pm.getComponentEnabledSetting(ComponentName(pkg, alias))
                    return when (state) {
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
                        else -> alias == ALIAS_LIGHT
                    }
                }

                if (isEffectivelyEnabled(targetAlias) && aliases.none { it != targetAlias && isEffectivelyEnabled(it) }) {
                    return
                }

                // Enable target alias before disabling others so the launcher never loses the app entry
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, targetAlias),
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
                aliases.filter { it != targetAlias }.forEach { alias ->
                    if (isEffectivelyEnabled(alias)) {
                        pm.setComponentEnabledSetting(
                            ComponentName(pkg, alias),
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP,
                        )
                    }
                }
            }
        }
    }
}

class MainDarkActivity : MainActivity()

class MainSystemActivity : MainActivity()

@Composable
private fun ShenryuNativeSplash(
    darkTheme: Boolean,
    onFinished: () -> Unit,
) {
    val bgColor = if (darkTheme) Color(0xFF0E0B08) else Color(0xFFFEF5E6)
    val rippleColor = if (darkTheme) Color(0xFF5E4F33) else Color(0xFFCDB98F)
    val sparkColor = Color(0xFFFFE9A0)
    val artworkRes = if (darkTheme) R.drawable.ic_splash_dark else R.drawable.ic_splash_light

    val timeline = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        timeline.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2150, easing = LinearEasing),
        )
        onFinished()
    }

    val p = timeline.value
    val artAlpha = ((p - 0.05f) / 0.08f).coerceIn(0f, 1f)
    val ringRaw = ((p - 0.06f) / 0.48f).coerceIn(0f, 1f)
    val ringSweep = FastOutSlowInEasing.transform(ringRaw)
    val dragonRaw = ((p - 0.24f) / 0.44f).coerceIn(0f, 1f)
    val dragonBloom = FastOutSlowInEasing.transform(dragonRaw)
    val glintRaw = ((p - 0.58f) / 0.28f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        // Outer concentric ink/gold ripples radiating from frame 0
        Canvas(modifier = Modifier.fillMaxSize()) {
            val maxR = size.minDimension * 0.56f
            val r1Phase = (p / 0.52f).coerceIn(0f, 1f)
            val r2Phase = ((p - 0.09f) / 0.52f).coerceIn(0f, 1f)

            if (r1Phase > 0f && r1Phase < 1f) {
                val alpha1 = if (r1Phase < 0.35f) (r1Phase / 0.35f) * 0.55f else ((1f - r1Phase) / 0.65f) * 0.55f
                drawCircle(
                    color = rippleColor.copy(alpha = alpha1),
                    radius = r1Phase * maxR,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            if (r2Phase > 0f && r2Phase < 1f) {
                val alpha2 = if (r2Phase < 0.35f) (r2Phase / 0.35f) * 0.35f else ((1f - r2Phase) / 0.65f) * 0.35f
                drawCircle(
                    color = rippleColor.copy(alpha = alpha2),
                    radius = r2Phase * maxR,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .widthIn(max = 360.dp)
                .aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
            // Transparent crest + masked gold glint (BlendMode.SrcAtop glints ONLY on brush strokes)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = artworkRes),
                    contentDescription = "SHENRYU",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(artAlpha),
                )

                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (glintRaw > 0f && glintRaw < 1f) {
                        val w = size.width
                        val h = size.height
                        val glintAlpha = sin(glintRaw * Math.PI).toFloat() * 0.28f
                        val shift = (glintRaw - 0.5f) * w * 1.4f
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0xFFFFF1B8).copy(alpha = glintAlpha),
                                    Color.Transparent,
                                ),
                                start = Offset(shift - w * 0.3f, 0f),
                                end = Offset(shift + w * 0.3f, h),
                            ),
                            blendMode = BlendMode.SrcAtop,
                        )
                    }
                }
            }

            // Native 120fps clockwise Ensō sweep, golden spark, and inner bloom
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val center = Offset(w / 2f, size.height / 2f)

                // 1. Inner dragon kanji bloom veil
                val innerAlpha = (1f - dragonBloom).coerceIn(0f, 1f)
                if (innerAlpha > 0.005f) {
                    drawCircle(
                        color = bgColor.copy(alpha = innerAlpha),
                        radius = w * 0.348f,
                        center = center,
                    )
                }

                // 2. Clockwise Ensō brush sweep mask
                val remainingSweep = (1f - ringSweep) * 360f
                if (remainingSweep > 0.5f) {
                    val arcDiameter = w * 0.83f
                    val arcOffset = Offset((w - arcDiameter) / 2f, (size.height - arcDiameter) / 2f)
                    drawArc(
                        color = bgColor,
                        startAngle = -25f + ringSweep * 360f,
                        sweepAngle = remainingSweep,
                        useCenter = false,
                        topLeft = arcOffset,
                        size = Size(arcDiameter, arcDiameter),
                        style = Stroke(width = w * 0.148f, cap = StrokeCap.Butt),
                    )
                }

                // 3. Orbiting golden spark along the Ensō arc
                if (ringRaw > 0.02f && ringRaw < 0.98f) {
                    val sparkAlpha = when {
                        ringRaw < 0.1f -> ringRaw / 0.1f
                        ringRaw > 0.85f -> (1f - ringRaw) / 0.15f
                        else -> 1f
                    }.coerceIn(0f, 1f)
                    val angleRad = Math.toRadians((-25f + ringSweep * 360f).toDouble())
                    val ringRadius = w * 0.415f
                    val sparkPos = Offset(
                        x = center.x + (ringRadius * cos(angleRad)).toFloat(),
                        y = center.y + (ringRadius * sin(angleRad)).toFloat(),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                sparkColor.copy(alpha = 0.85f * sparkAlpha),
                                Color(0xFFE9C25A).copy(alpha = 0.35f * sparkAlpha),
                                Color.Transparent,
                            ),
                            center = sparkPos,
                            radius = 18.dp.toPx(),
                        ),
                        radius = 18.dp.toPx(),
                        center = sparkPos,
                    )
                    drawCircle(
                        color = sparkColor.copy(alpha = sparkAlpha),
                        radius = 4.5.dp.toPx(),
                        center = sparkPos,
                    )
                }
            }
        }
    }
}
