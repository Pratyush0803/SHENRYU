package app.shenryu.core.storage

import kotlinx.serialization.Serializable

@Serializable
data class UiSettings(
    val darkMode: Boolean? = false, // false = Light (default), true = Dark, null = Follow System
    val showYtButton: Boolean = true,
    val animeDefaultView: Int = 0, // 0 = List, 1 = Grid, 2 = Compact
    val mangaDefaultView: Int = 0, // 0 = List, 1 = Compact
    val immersiveMode: Boolean = false,
    val smallView: Boolean = true,
    val defaultStartUpTab: Int = 0, // 0 = Library, 1 = Updates, 2 = Browse, 3 = More
    val downloadedOnly: Boolean = false,
    val incognitoMode: Boolean = false,
    val homeLayoutShow: List<Boolean> = listOf(true, false, false, true, false, false, true),
    val bannerAnimations: Boolean = true,
    val layoutAnimations: Boolean = true,
    val animationSpeed: Float = 1f,
)

@Serializable
data class PlayerSettings(
    val videoInfo: Boolean = true,
    val defaultSpeed: Int = 5, // index into speeds list (1.0x)
    val cursedSpeeds: Boolean = false,
    val resize: Int = 0, // 0 = Fit, 1 = Zoom, 2 = Stretch

    val subtitles: Boolean = true,
    val primaryColor: Int = 4,
    val secondaryColor: Int = 0,
    val outline: Int = 0,
    val subBackground: Int = 0,
    val subWindow: Int = 0,
    val font: Int = 0,
    val fontSize: Int = 20,
    val locale: Int = 2,

    val timeStampsEnabled: Boolean = true,
    val useProxyForTimeStamps: Boolean = true,
    val showTimeStampButton: Boolean = true,

    val autoSkipOpEd: Boolean = false,
    val autoPlay: Boolean = true,
    val autoSkipFiller: Boolean = false,

    val askIndividual: Boolean = true,
    val updateForH: Boolean = false,
    val watchPercentage: Float = 0.8f,

    val alwaysContinue: Boolean = true,
    val focusPause: Boolean = true,
    val gestures: Boolean = true,
    val doubleTap: Boolean = true,
    val seekTime: Int = 10,
    val skipTime: Int = 85,

    val cast: Boolean = false,
    val pip: Boolean = true,
)

@Serializable
data class CurrentReaderSettings(
    val direction: Directions = Directions.TOP_TO_BOTTOM,
    val layout: Layouts = Layouts.CONTINUOUS,
    val dualPageMode: DualPageModes = DualPageModes.Automatic,
    val overScrollMode: Boolean = true,
    val trueColors: Boolean = false,
    val rotation: Boolean = true,
    val padding: Boolean = true,
    val hidePageNumbers: Boolean = false,
    val horizontalScrollBar: Boolean = true,
    val keepScreenOn: Boolean = false,
    val volumeButtons: Boolean = false,
    val wrapImages: Boolean = false,
    val longClickImage: Boolean = true,
    val cropBorders: Boolean = false,
    val cropBorderThreshold: Int = 10,
) {
    @Serializable
    enum class Directions {
        TOP_TO_BOTTOM,
        RIGHT_TO_LEFT,
        BOTTOM_TO_TOP,
        LEFT_TO_RIGHT,
    }

    @Serializable
    enum class Layouts {
        PAGED,
        CONTINUOUS_PAGED,
        CONTINUOUS,
    }

    @Serializable
    enum class DualPageModes {
        No,
        Automatic,
        Force,
    }

    fun asWebtoon(): CurrentReaderSettings = copy(
        layout = Layouts.CONTINUOUS,
        direction = Directions.TOP_TO_BOTTOM,
        dualPageMode = DualPageModes.No,
        padding = false,
    )
}

@Serializable
data class ReaderSettings(
    val showSource: Boolean = true,
    val showSystemBars: Boolean = false,
    val autoDetectWebtoon: Boolean = true,
    val default: CurrentReaderSettings = CurrentReaderSettings(),
    val askIndividual: Boolean = true,
    val updateForH: Boolean = false,
)

@Serializable
data class CurrentNovelReaderSettings(
    val currentThemeName: String = "SHENRYU Washi",
    val layout: Layouts = Layouts.PAGED,
    val dualPageMode: CurrentReaderSettings.DualPageModes = CurrentReaderSettings.DualPageModes.Automatic,
    val lineHeight: Float = 1.4f,
    val margin: Float = 0.06f,
    val justify: Boolean = true,
    val hyphenation: Boolean = true,
    val useDarkTheme: Boolean = false,
    val invert: Boolean = false,
    val maxInlineSize: Int = 720,
    val maxBlockSize: Int = 1440,
    val horizontalScrollBar: Boolean = true,
    val keepScreenOn: Boolean = false,
    val volumeButtons: Boolean = false,
) {
    @Serializable
    enum class Layouts(val label: String) {
        PAGED("Paged"),
        SCROLLED("Scrolled"),
    }
}

@Serializable
data class NovelReaderSettings(
    val showSource: Boolean = true,
    val showSystemBars: Boolean = false,
    val default: CurrentNovelReaderSettings = CurrentNovelReaderSettings(),
    val askIndividual: Boolean = true,
)

@Serializable
enum class TitleLanguage(val label: String) {
    ENGLISH("English"),
    ROMAJI("Romaji"),
    ANILIST_PREFERRED("AniList Default"),
}

@Serializable
data class AppGeneralSettings(
    val defaultAnimeSource: Int = 0,
    val defaultMangaSource: Int = 0,
    val defaultNovelSource: Int = 0,
    val downloadManager: Int = 0, // 0 = Default, 1 = 1DM, 2 = ADM
    val downloadInSd: Boolean = false,
    val continueMedia: Boolean = true,
    val recentlyListOnly: Boolean = false,
    val dnsProvider: Int = 0, // 0 = None, 1 = Google, 2 = Cloudflare, 3 = AdGuard
    val preferDub: Boolean = false,
    val checkUpdate: Boolean = true,
    val subscriptionTimeIndex: Int = 8, // 120 minutes
    val subscriptionCheckingNotifications: Boolean = true,
    val notifyLibraryUpdates: Boolean = true,
    val titleLanguage: TitleLanguage = TitleLanguage.ENGLISH,
    val autoSyncTrackersOnLogin: Boolean = true,
    val lastTrackerSyncMs: Long = 0L,
    val allowOpeningLinksPrompted: Boolean = false,
)
