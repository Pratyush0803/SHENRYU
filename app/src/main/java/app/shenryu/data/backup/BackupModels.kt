package app.shenryu.data.backup

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BackupArchive(
    @ProtoNumber(1) val manga: List<BackupMangaEntry> = emptyList(),
    @ProtoNumber(2) val categories: List<BackupCategoryEntry> = emptyList(),
    @ProtoNumber(101) val sources: List<BackupSourceEntry> = emptyList(),
    @ProtoNumber(106) val mangaRepos: List<BackupRepoEntry> = emptyList(),
    @ProtoNumber(500) val isLegacy: Boolean = true,
    @ProtoNumber(501) val anime: List<BackupAnimeEntry> = emptyList(),
    @ProtoNumber(502) val animeCategories: List<BackupCategoryEntry> = emptyList(),
    @ProtoNumber(503) val animeSources: List<BackupSourceEntry> = emptyList(),
    @ProtoNumber(505) val animeStores: List<BackupStoreEntry> = emptyList(),
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class LegacyBackupArchive(
    @ProtoNumber(1) val manga: List<BackupMangaEntry> = emptyList(),
    @ProtoNumber(2) val categories: List<BackupCategoryEntry> = emptyList(),
    @ProtoNumber(3) val anime: List<BackupAnimeEntry> = emptyList(),
    @ProtoNumber(4) val animeCategories: List<BackupCategoryEntry> = emptyList(),
    @ProtoNumber(101) val sources: List<BackupSourceEntry> = emptyList(),
    @ProtoNumber(103) val animeSources: List<BackupSourceEntry> = emptyList(),
    @ProtoNumber(107) val animeStores: List<BackupStoreEntry> = emptyList(),
    @ProtoNumber(108) val mangaRepos: List<BackupRepoEntry> = emptyList(),
) {
    fun toBackupArchive(): BackupArchive = BackupArchive(
        manga = manga,
        categories = categories,
        sources = sources,
        mangaRepos = mangaRepos,
        isLegacy = false,
        anime = anime,
        animeCategories = animeCategories,
        animeSources = animeSources,
        animeStores = animeStores,
    )
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BackupMangaEntry(
    @ProtoNumber(1) val source: Long = 0L,
    @ProtoNumber(2) val url: String = "",
    @ProtoNumber(3) val title: String = "",
    @ProtoNumber(4) val artist: String? = null,
    @ProtoNumber(5) val author: String? = null,
    @ProtoNumber(6) val description: String? = null,
    @ProtoNumber(7) val genre: List<String> = emptyList(),
    @ProtoNumber(8) val status: Int = 0,
    @ProtoNumber(9) val thumbnailUrl: String? = null,
    @ProtoNumber(13) val dateAdded: Long = 0L,
    @ProtoNumber(14) val viewer: Int = 0,
    @ProtoNumber(16) val chapters: List<BackupChapterEntry> = emptyList(),
    @ProtoNumber(17) val categories: List<Long> = emptyList(),
    @ProtoNumber(18) val tracking: List<BackupTrackingEntry> = emptyList(),
    @ProtoNumber(100) val favorite: Boolean = true,
    @ProtoNumber(101) val chapterFlags: Int = 0,
    @ProtoNumber(103) val viewerFlags: Int? = null,
    @ProtoNumber(104) val history: List<BackupHistoryEntry> = emptyList(),
    @ProtoNumber(105) val updateStrategy: Int = 0,
    @ProtoNumber(106) val lastModifiedAt: Long = 0L,
    @ProtoNumber(107) val favoriteModifiedAt: Long? = null,
    @ProtoNumber(108) val excludedScanlators: List<String> = emptyList(),
    @ProtoNumber(109) val version: Long = 0L,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BackupAnimeEntry(
    @ProtoNumber(1) val source: Long = 0L,
    @ProtoNumber(2) val url: String = "",
    @ProtoNumber(3) val title: String = "",
    @ProtoNumber(4) val artist: String? = null,
    @ProtoNumber(5) val author: String? = null,
    @ProtoNumber(6) val description: String? = null,
    @ProtoNumber(7) val genre: List<String> = emptyList(),
    @ProtoNumber(8) val status: Int = 0,
    @ProtoNumber(9) val thumbnailUrl: String? = null,
    @ProtoNumber(13) val dateAdded: Long = 0L,
    @ProtoNumber(16) val episodes: List<BackupEpisodeEntry> = emptyList(),
    @ProtoNumber(17) val categories: List<Long> = emptyList(),
    @ProtoNumber(18) val tracking: List<BackupTrackingEntry> = emptyList(),
    @ProtoNumber(100) val favorite: Boolean = true,
    @ProtoNumber(101) val episodeFlags: Int = 0,
    @ProtoNumber(103) val viewerFlags: Int = 0,
    @ProtoNumber(104) val history: List<BackupHistoryEntry> = emptyList(),
    @ProtoNumber(105) val updateStrategy: Int = 0,
    @ProtoNumber(106) val lastModifiedAt: Long = 0L,
    @ProtoNumber(107) val favoriteModifiedAt: Long? = null,
    @ProtoNumber(109) val version: Long = 0L,
    @ProtoNumber(112) val memo: ByteArray = byteArrayOf(),
    @ProtoNumber(500) val backgroundUrl: String? = null,
    @ProtoNumber(502) val parentId: Long? = null,
    @ProtoNumber(503) val id: Long? = null,
    @ProtoNumber(504) val seasonFlags: Long = 0L,
    @ProtoNumber(505) val seasonNumber: Double = -1.0,
    @ProtoNumber(506) val seasonSourceOrder: Long = 0L,
    @ProtoNumber(507) val fetchType: Int = 1,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BackupChapterEntry(
    @ProtoNumber(1) val url: String = "",
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(3) val scanlator: String? = null,
    @ProtoNumber(4) val read: Boolean = false,
    @ProtoNumber(5) val bookmark: Boolean = false,
    @ProtoNumber(6) val lastPageRead: Long = 0L,
    @ProtoNumber(7) val dateFetch: Long = 0L,
    @ProtoNumber(8) val dateUpload: Long = 0L,
    @ProtoNumber(9) val chapterNumber: Float = 0F,
    @ProtoNumber(10) val sourceOrder: Long = 0L,
    @ProtoNumber(11) val lastModifiedAt: Long = 0L,
    @ProtoNumber(12) val version: Long = 0L,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BackupEpisodeEntry(
    @ProtoNumber(1) val url: String = "",
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(3) val scanlator: String? = null,
    @ProtoNumber(4) val seen: Boolean = false,
    @ProtoNumber(5) val bookmark: Boolean = false,
    @ProtoNumber(6) val lastSecondSeen: Long = 0L,
    @ProtoNumber(16) val totalSeconds: Long = 0L,
    @ProtoNumber(7) val dateFetch: Long = 0L,
    @ProtoNumber(8) val dateUpload: Long = 0L,
    @ProtoNumber(9) val episodeNumber: Float = 0F,
    @ProtoNumber(10) val sourceOrder: Long = 0L,
    @ProtoNumber(11) val lastModifiedAt: Long = 0L,
    @ProtoNumber(12) val version: Long = 0L,
    @ProtoNumber(13) val memo: ByteArray = byteArrayOf(),
    @ProtoNumber(501) val fillermark: Boolean = false,
    @ProtoNumber(502) val summary: String? = null,
    @ProtoNumber(503) val previewUrl: String? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BackupTrackingEntry(
    @ProtoNumber(1) val syncId: Int = 0,
    @ProtoNumber(2) val libraryId: Long = 0L,
    @ProtoNumber(3) val mediaIdInt: Int = 0,
    @ProtoNumber(4) val trackingUrl: String = "",
    @ProtoNumber(5) val title: String = "",
    @ProtoNumber(6) val lastProgress: Float = 0F,
    @ProtoNumber(7) val totalCount: Int = 0,
    @ProtoNumber(8) val score: Float = 0F,
    @ProtoNumber(9) val status: Int = 0,
    @ProtoNumber(10) val startedDate: Long = 0L,
    @ProtoNumber(11) val finishedDate: Long = 0L,
    @ProtoNumber(12) val private: Boolean = false,
    @ProtoNumber(100) val mediaId: Long = 0L,
) {
    val resolvedMediaId: Long
        get() = if (mediaId != 0L) mediaId else mediaIdInt.toLong()
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BackupHistoryEntry(
    @ProtoNumber(1) val url: String = "",
    @ProtoNumber(2) val lastRead: Long = 0L,
    @ProtoNumber(3) val readDuration: Long = 0L,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BackupCategoryEntry(
    @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val order: Long = 0L,
    @ProtoNumber(3) val id: Long = 0L,
    @ProtoNumber(100) val flags: Long = 0L,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BackupSourceEntry(
    @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val sourceId: Long = 0L,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BackupRepoEntry(
    @ProtoNumber(1) val baseUrl: String = "",
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(3) val shortName: String? = null,
    @ProtoNumber(4) val website: String = "",
    @ProtoNumber(5) val signingKeyFingerprint: String = "",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BackupStoreEntry(
    @ProtoNumber(1) val indexUrl: String = "",
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(3) val badgeLabel: String? = null,
    @ProtoNumber(5) val signingKey: String = "",
    @ProtoNumber(4) val contactWebsite: String = "",
    @ProtoNumber(6) val contactDiscord: String? = null,
    @ProtoNumber(7) val isLegacy: Boolean? = null,
    @ProtoNumber(8) val extensionListUrl: String? = null,
)
