package eu.kanade.tachiyomi

import app.shenryu.BuildConfig
import eu.kanade.tachiyomi.source.model.SManga

/**
 * Host application info exposed to Mihon/Aniyomi extensions.
 */
@Suppress("UNUSED")
object AppInfo {
    fun getVersionCode(): Int = BuildConfig.VERSION_CODE

    fun getVersionName(): String = BuildConfig.VERSION_NAME

    fun getSupportedImageMimeTypes(): List<String> = listOf(
        "image/jpeg",
        "image/png",
        "image/webp",
        "image/gif",
        "image/avif",
        "image/heif",
        "image/heic",
    )

    fun getMaxContentRating(): SManga.ContentRating = SManga.ContentRating.Adults
}
