package app.shenryu.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import app.shenryu.core.storage.TitleLanguage

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
)

@Immutable
data class ShenryuExtendedColors(
    val dragonGold: Color,
    val antiqueGold: Color,
    val sumiInk: Color,
    val parchmentCream: Color,
    val statusWatching: Color,
    val statusCompleted: Color,
    val statusPaused: Color,
    val statusDropped: Color,
    val statusPlanning: Color,
    val fillerBadge: Color,
    val nsfwBadge: Color,
    val bannerScrimTop: Color,
    val bannerScrimBottom: Color,
    val monoStyle: TextStyle,
)

private val LocalShenryuColors = staticCompositionLocalOf {
    ShenryuExtendedColors(
        dragonGold = DragonGold,
        antiqueGold = AntiqueGold,
        sumiInk = SumiInk,
        parchmentCream = ParchmentCream,
        statusWatching = StatusWatching,
        statusCompleted = StatusCompleted,
        statusPaused = StatusPaused,
        statusDropped = StatusDropped,
        statusPlanning = StatusPlanning,
        fillerBadge = FillerBadgeColor,
        nsfwBadge = NsfwBadgeColor,
        bannerScrimTop = BannerScrimTop,
        bannerScrimBottom = BannerScrimBottom,
        monoStyle = ShenryuMonoStyle,
    )
}

val MaterialTheme.shenryuColors: ShenryuExtendedColors
    @Composable
    @ReadOnlyComposable
    get() = LocalShenryuColors.current

val LocalTitleLanguage = staticCompositionLocalOf { TitleLanguage.ENGLISH }

@Composable
fun SHENRYUTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    titleLanguage: TitleLanguage = LocalTitleLanguage.current,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val extendedColors = ShenryuExtendedColors(
        dragonGold = DragonGold,
        antiqueGold = AntiqueGold,
        sumiInk = SumiInk,
        parchmentCream = ParchmentCream,
        statusWatching = StatusWatching,
        statusCompleted = StatusCompleted,
        statusPaused = StatusPaused,
        statusDropped = StatusDropped,
        statusPlanning = StatusPlanning,
        fillerBadge = FillerBadgeColor,
        nsfwBadge = NsfwBadgeColor,
        bannerScrimTop = BannerScrimTop,
        bannerScrimBottom = BannerScrimBottom,
        monoStyle = ShenryuMonoStyle,
    )

    CompositionLocalProvider(
        LocalShenryuColors provides extendedColors,
        LocalTitleLanguage provides titleLanguage,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = ShenryuShapes,
            content = content,
        )
    }
}
