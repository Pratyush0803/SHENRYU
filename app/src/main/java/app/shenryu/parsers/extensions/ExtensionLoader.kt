package app.shenryu.parsers.extensions

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.AnimeSourceFactory
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.SourceFactory
import eu.kanade.tachiyomi.util.system.ChildFirstPathClassLoader
import java.io.File
import java.security.MessageDigest

class ExtensionLoader(private val context: Context) {

    @Suppress("DEPRECATION")
    private val packageFlags: Int = PackageManager.GET_CONFIGURATIONS or
        PackageManager.GET_META_DATA or
        PackageManager.GET_SIGNATURES or
        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0)

    fun privateExtDir(): File = File(context.filesDir, "exts").apply { mkdirs() }

    fun scanInstalledExtensions(trustedKeys: Set<String>): List<InstalledExtension> {
        val pm = context.packageManager
        val systemPackages = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(packageFlags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(packageFlags)
            }
        }.getOrDefault(emptyList())

        val privateFiles = privateExtDir().listFiles()?.filter { it.extension in listOf("ext", "apk") }.orEmpty()
        val privateInfos = privateFiles.mapNotNull { file ->
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(file.absolutePath, packageFlags)?.apply {
                applicationInfo?.sourceDir = file.absolutePath
                applicationInfo?.publicSourceDir = file.absolutePath
            }
        }

        return (systemPackages + privateInfos)
            .mapNotNull { pkg -> parseExtensionPackage(pm, pkg, trustedKeys) }
            .sortedByDescending { it.versionCode }
            .distinctBy { it.pkgName }
            .sortedWith(compareBy({ it.name.lowercase() }, { it.lang.lowercase() }))
    }

    private fun parseExtensionPackage(
        pm: PackageManager,
        pkg: PackageInfo,
        trustedKeys: Set<String>,
    ): InstalledExtension? {
        val appInfo = pkg.applicationInfo ?: return null
        val meta = appInfo.metaData ?: return null
        val reqFeatures = pkg.reqFeatures.orEmpty().mapNotNull { it.name }

        val type = when {
            FEATURE_ANIME in reqFeatures ||
                meta.containsKey(META_ANIME_CLASS) ||
                meta.containsKey(META_ANIME_FACTORY) -> ExtensionType.ANIME
            FEATURE_MANGA in reqFeatures ||
                FEATURE_SHENRYU in reqFeatures ||
                meta.containsKey(META_MANGA_CLASS) ||
                meta.containsKey(META_MANGA_FACTORY) ||
                meta.containsKey(META_SHENRYU_CLASS) -> ExtensionType.MANGA
            else -> return null
        }

        val rawClasses = when (type) {
            ExtensionType.ANIME -> listOfNotNull(
                meta.getString(META_ANIME_CLASS),
                meta.getString(META_ANIME_FACTORY),
            )
            ExtensionType.MANGA -> listOfNotNull(
                meta.getString(META_MANGA_CLASS),
                meta.getString(META_MANGA_FACTORY),
                meta.getString(META_SHENRYU_CLASS),
            )
        }
        val classNames = rawClasses
            .flatMap { it.split(";") }
            .map { part ->
                val trimmed = part.trim()
                if (trimmed.startsWith(".")) "${pkg.packageName}$trimmed" else trimmed
            }
            .filter { it.isNotBlank() }
            .distinct()

        if (classNames.isEmpty()) return null

        val sigHash = extractSignatureHash(pkg)
        val isTrusted = sigHash.isNotBlank() && trustKey(pkg.packageName, sigHash) in trustedKeys
        val rawLabel = meta.getString(META_ANIME_NAME)
            ?: meta.getString(META_NAME)
            ?: runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkg.packageName)

        val cleanedLabel = cleanExtensionName(rawLabel, pkg.packageName)

        val lang = extractLanguageFromPackage(pkg.packageName)
        @Suppress("DEPRECATION")
        val rawWarning = meta.get(META_ANIME_CONTENT_WARNING)
        val hasContentWarning = when (rawWarning) {
            is Int -> rawWarning >= 2
            is String -> rawWarning.isNotBlank() && rawWarning != "0" && rawWarning != "1"
            else -> false
        }
        val isNsfw = meta.getInt(META_ANIME_NSFW, meta.getInt(META_NSFW, 0)) == 1 || hasContentWarning
        val icon = runCatching { pm.getApplicationIcon(appInfo) }.getOrNull()

        return InstalledExtension(
            name = cleanedLabel,
            pkgName = pkg.packageName,
            versionName = pkg.versionName.orEmpty(),
            versionCode = PackageInfoCompat.getLongVersionCode(pkg),
            lang = lang,
            isNsfw = isNsfw,
            signatureHash = sigHash,
            isTrusted = isTrusted,
            type = type,
            sourceClassNames = classNames,
            apkPath = appInfo.sourceDir.orEmpty(),
            nativeLibraryDir = appInfo.nativeLibraryDir,
            icon = icon,
        )
    }

    fun loadSourceInstances(extension: InstalledExtension): List<Any> {
        if (!extension.isTrusted || extension.apkPath.isBlank()) return emptyList()
        val classLoader = ChildFirstPathClassLoader(
            dexPath = extension.apkPath,
            librarySearchPath = extension.nativeLibraryDir,
            parent = context.classLoader,
        )
        return extension.sourceClassNames.flatMap { className ->
            runCatching {
                val clazz = Class.forName(className, false, classLoader)
                val instance = clazz.getDeclaredConstructor().newInstance()
                when (instance) {
                    is AnimeSource -> listOf(instance)
                    is AnimeSourceFactory -> instance.createSources()
                    is MangaSource -> listOf(instance)
                    is SourceFactory -> instance.createSources()
                    else -> {
                        val getSources = clazz.methods.firstOrNull {
                            it.name == "createSources" && it.parameterCount == 0
                        }
                        if (getSources != null) {
                            @Suppress("UNCHECKED_CAST")
                            (getSources.invoke(instance) as? List<Any>).orEmpty()
                        } else {
                            listOf(instance)
                        }
                    }
                }
            }.onFailure { err ->
                Log.e(TAG, "Failed to load extension class $className (${extension.pkgName})", err)
            }.getOrDefault(emptyList())
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSignatureHash(pkg: PackageInfo): String {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkg.signingInfo?.apkContentsSigners
        } else {
            pkg.signatures
        }
        val first = sigs?.firstOrNull()?.toByteArray() ?: return ""
        return MessageDigest.getInstance("SHA-256").digest(first).joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val TAG = "ExtensionLoader"
        private const val FEATURE_MANGA = "tachiyomi.extension"
        private const val FEATURE_ANIME = "tachiyomi.animeextension"
        private const val FEATURE_SHENRYU = "shenryu.extension"
        private const val META_MANGA_CLASS = "tachiyomi.extension.class"
        private const val META_MANGA_FACTORY = "tachiyomi.extension.factory"
        private const val META_ANIME_CLASS = "tachiyomi.animeextension.class"
        private const val META_ANIME_FACTORY = "tachiyomi.animeextension.factory"
        private const val META_SHENRYU_CLASS = "shenryu.extension.class"
        private const val META_NAME = "tachiyomix.name"
        private const val META_ANIME_NAME = "aniyomix.name"
        private const val META_NSFW = "tachiyomi.extension.nsfw"
        private const val META_ANIME_NSFW = "tachiyomi.animeextension.nsfw"
        private const val META_ANIME_CONTENT_WARNING = "aniyomix.contentWarning"

        internal fun trustKey(pkgName: String, signatureHash: String): String =
            "$pkgName:$signatureHash"

        internal fun cleanExtensionName(rawLabel: String, packageName: String): String {
            return rawLabel
                .removePrefix("Aniyomi: ")
                .removePrefix("Tachiyomi: ")
                .removePrefix("Mihon: ")
                .trim()
                .ifBlank { packageName }
        }

        internal fun extractLanguageFromPackage(packageName: String): String {
            return when {
                "animeextension." in packageName ->
                    packageName.substringAfter("animeextension.").substringBefore(".", "en")
                "extension." in packageName ->
                    packageName.substringAfter("extension.").substringBefore(".", "en")
                else -> "en"
            }.ifBlank { "en" }
        }
    }
}
