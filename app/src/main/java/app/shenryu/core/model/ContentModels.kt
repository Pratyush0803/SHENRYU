package app.shenryu.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
data class ShowResponse(
    val name: String,
    val link: String,
    val coverUrl: FileUrl,
    val otherNames: List<String> = emptyList(),
    val total: Int? = null,
    val extra: Map<String, String>? = null,
) {
    constructor(
        name: String,
        link: String,
        coverUrl: String,
        otherNames: List<String> = emptyList(),
        total: Int? = null,
        extra: Map<String, String>? = null,
    ) : this(name, link, FileUrl(coverUrl), otherNames, total, extra)
}

@Serializable
data class Episode(
    val number: String,
    val link: String = "",
    val title: String? = null,
    val thumbnail: FileUrl? = null,
    val description: String? = null,
    val isFiller: Boolean = false,
    val extra: Map<String, String>? = null,
    val memoJson: String? = null,
)

@Serializable
data class MangaChapter(
    val number: String,
    val link: String,
    val title: String? = null,
    val description: String? = null,
    val scanlator: String? = null,
    val dateUpload: Long = 0L,
    val memoJson: String? = null,
)

@Serializable
data class MangaImage(
    val url: FileUrl,
    val useTransformation: Boolean = false,
    @Transient val pageLoader: (suspend () -> Pair<ByteArray, String?>?)? = null,
) {
    constructor(url: String, useTransformation: Boolean = false) : this(FileUrl(url), useTransformation)
}

class ExtensionImageRequest(
    val key: String,
    val loader: suspend () -> Pair<ByteArray, String?>?,
) {
    override fun equals(other: Any?): Boolean = other is ExtensionImageRequest && other.key == key
    override fun hashCode(): Int = key.hashCode()
}

@Serializable
data class Book(
    val name: String,
    val img: FileUrl,
    val description: String? = null,
    val links: List<FileUrl>,
)

@Serializable
enum class VideoType {
    CONTAINER,
    M3U8,
    DASH,
}

@Serializable
data class Video(
    val quality: Int?,
    val format: VideoType,
    val file: FileUrl,
    val size: Double? = null,
    val extraNote: String? = null,
)

@Serializable
enum class SubtitleType {
    VTT,
    ASS,
    SRT,
}

@Serializable
data class Subtitle(
    val language: String,
    val file: FileUrl,
    val type: SubtitleType = SubtitleType.VTT,
)

@Serializable
data class VideoServer(
    val name: String,
    val embed: FileUrl,
    val extraData: Map<String, String>? = null,
    val subtitles: List<Subtitle> = emptyList(),
)

@Serializable
data class VideoContainer(
    val serverName: String,
    val videos: List<Video> = emptyList(),
    val subtitles: List<Subtitle> = emptyList(),
)
