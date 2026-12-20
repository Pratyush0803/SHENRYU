package app.shenryu.parsers.extensions

import android.graphics.drawable.Drawable
import kotlinx.serialization.Serializable

enum class ExtensionType {
    MANGA,
    ANIME,
}

@Serializable
data class ExtensionRepoConfig(
    val url: String,
    val name: String = url,
)

@Serializable
data class RemoteExtensionEntry(
    val name: String = "",
    val pkg: String = "",
    val apk: String = "",
    val lang: String = "en",
    val code: Long = 0L,
    val version: String = "",
    val nsfw: Int = 0,
    val icon: String = "",
    val sources: List<RemoteSourceInfo> = emptyList(),
    val type: ExtensionType = ExtensionType.MANGA,
) {
    val isNsfw: Boolean get() = nsfw == 1
}

@Serializable
data class RemoteSourceInfo(
    val name: String = "",
    val lang: String = "en",
    val id: String = "",
    val baseUrl: String = "",
)

data class InstalledExtension(
    val name: String,
    val pkgName: String,
    val versionName: String,
    val versionCode: Long,
    val lang: String,
    val isNsfw: Boolean,
    val signatureHash: String,
    val isTrusted: Boolean,
    val type: ExtensionType,
    val sourceClassNames: List<String>,
    val apkPath: String,
    val nativeLibraryDir: String? = null,
    val icon: Drawable? = null,
    val hasUpdate: Boolean = false,
)
