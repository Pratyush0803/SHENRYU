package app.shenryu.parsers.extensions

import android.util.Log
import app.shenryu.core.network.HttpClient
import app.shenryu.core.storage.ShowCacheStore
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNames
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream

class ExtensionRepoClient(
    private val httpClient: HttpClient,
    private val cacheStore: ShowCacheStore,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun getSavedRepos(): List<ExtensionRepoConfig> =
        cacheStore.load<List<ExtensionRepoConfig>>(REPOS_KEY).orEmpty()

    suspend fun addRepo(url: String): List<ExtensionRepoConfig> {
        val clean = url.trim().trimEnd('/')
        val current = getSavedRepos().toMutableList()
        if (current.none { it.url == clean }) {
            current.add(ExtensionRepoConfig(url = clean, name = clean.substringAfter("://").substringBefore("/")))
            cacheStore.save(REPOS_KEY, current)
        }
        return current
    }

    suspend fun removeRepo(url: String): List<ExtensionRepoConfig> {
        val updated = getSavedRepos().filterNot { it.url == url }
        cacheStore.save(REPOS_KEY, updated)
        return updated
    }

    suspend fun fetchRepoIndex(repoUrl: String): List<Pair<String, RemoteExtensionEntry>> {
        val cleanUrl = repoUrl.trim().trimEnd('/')
        val candidateUrls = when {
            cleanUrl.endsWith(".json") -> listOf(cleanUrl)
            else -> listOf("$cleanUrl/index.json", "$cleanUrl/index.min.json")
        }

        for (indexUrl in candidateUrls) {
            val result = runCatching {
                fetchResolvedIndex(indexUrl, depth = 0)
            }.onFailure { err ->
                Log.w(TAG, "Failed fetching repo index $indexUrl", err)
            }.getOrNull()
            if (!result.isNullOrEmpty()) return result
        }
        return emptyList()
    }

    private suspend fun fetchResolvedIndex(
        indexUrl: String,
        depth: Int,
    ): List<Pair<String, RemoteExtensionEntry>> {
        if (depth > 2) return emptyList()
        val baseUrl = indexUrl.substringBeforeLast("/")
        val rawBytes = httpClient.getBytes(indexUrl)
        val text = decodePossiblyGzippedUtf8(rawBytes).trim()
        if (text.isBlank()) return emptyList()

        // 1. Legacy JSON array `[...]` (Mihon index.min.json or legacy Aniyomi index.min.json)
        if (text.startsWith("[")) {
            if (indexUrl.endsWith("/index.min.json")) {
                val repoMetaText = runCatching {
                    decodePossiblyGzippedUtf8(httpClient.getBytes("$baseUrl/repo.json")).trim()
                }.getOrNull()
                if (!repoMetaText.isNullOrBlank() && repoMetaText.startsWith("{")) {
                    val legacyRepo = runCatching {
                        json.decodeFromString<LegacyRepoMeta>(repoMetaText)
                    }.getOrNull()
                    if (!legacyRepo?.indexV2.isNullOrBlank()) {
                        return fetchResolvedIndex(legacyRepo!!.indexV2!!, depth + 1)
                    }
                }
            }
            return decodeLegacyEntries(text, baseUrl)
        }

        // 2. JSON object `{...}` (either LegacyRepoMeta with `index_v2` or Aniyomi v2 Store / ExtensionList)
        if (text.startsWith("{")) {
            val legacyRepo = runCatching {
                json.decodeFromString<LegacyRepoMeta>(text)
            }.getOrNull()
            if (legacyRepo?.indexV2 != null) {
                return fetchResolvedIndex(legacyRepo.indexV2, depth + 1)
            }
            if (legacyRepo?.meta != null && indexUrl.endsWith("/repo.json")) {
                return fetchResolvedIndex("$baseUrl/index.min.json", depth + 1)
            }

            val v2Store = runCatching {
                json.decodeFromString<AniyomiV2Store>(text)
            }.getOrNull()

            if (v2Store != null) {
                val listFromInline = v2Store.extensionList?.extensions
                if (!listFromInline.isNullOrEmpty()) {
                    return mapV2Extensions(listFromInline, baseUrl)
                }
                val listUrl = v2Store.extensionListUrl
                if (!listUrl.isNullOrBlank()) {
                    val extText = decodePossiblyGzippedUtf8(httpClient.getBytes(listUrl)).trim()
                    val listWrapper = runCatching {
                        json.decodeFromString<AniyomiV2ExtensionList>(extText)
                    }.getOrNull()
                    if (listWrapper != null) {
                        val listBase = listUrl.substringBeforeLast("/")
                        return mapV2Extensions(listWrapper.extensions, listBase)
                    }
                }
            }

            val directList = runCatching {
                json.decodeFromString<AniyomiV2ExtensionList>(text)
            }.getOrNull()
            if (directList != null && directList.extensions.isNotEmpty()) {
                return mapV2Extensions(directList.extensions, baseUrl)
            }
        }

        return emptyList()
    }

    private fun decodeLegacyEntries(text: String, baseUrl: String): List<Pair<String, RemoteExtensionEntry>> =
        decodeLegacyEntriesWithJson(json, text, baseUrl)

    private fun mapV2Extensions(
        items: List<AniyomiV2Extension>,
        baseUrl: String,
    ): List<Pair<String, RemoteExtensionEntry>> = mapV2ExtensionsStatic(items, baseUrl)

    private fun decodePossiblyGzippedUtf8(bytes: ByteArray): String = decodeUtf8OrGzip(bytes)

    @Serializable
    private data class LegacyRepoMeta(
        @SerialName("index_v2")
        val indexV2: String? = null,
        val meta: RepoMeta? = null,
    )

    @Serializable
    private data class RepoMeta(
        val name: String = "",
    )

    @Serializable
    internal data class AniyomiV2Store(
        val name: String = "",
        val badgeLabel: String = "",
        val extensionList: AniyomiV2ExtensionList? = null,
        val extensionListUrl: String? = null,
    )

    @Serializable
    internal data class AniyomiV2ExtensionList(
        val extensions: List<AniyomiV2Extension> = emptyList(),
    )

    @Serializable
    internal data class AniyomiV2Extension(
        val name: String = "",
        val packageName: String = "",
        val resources: AniyomiV2Resources = AniyomiV2Resources(),
        val versionCode: Long = 0L,
        val versionName: String = "",
        @JsonNames("contentWarning")
        val contentWarning: String = "",
        val sources: List<AniyomiV2Source> = emptyList(),
    )

    @Serializable
    internal data class AniyomiV2Resources(
        val apkUrl: String = "",
        val iconUrl: String = "",
    )

    @Serializable
    internal data class AniyomiV2Source(
        val id: Long = 0L,
        val name: String = "",
        val language: String = "en",
        val homeUrl: String = "",
    )

    companion object {
        private const val TAG = "ExtensionRepoClient"
        private const val REPOS_KEY = "extension_repos"
        private val companionJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        internal fun parseRepoPayload(indexUrl: String, bytes: ByteArray): List<Pair<String, RemoteExtensionEntry>> {
            val baseUrl = indexUrl.substringBeforeLast("/")
            val text = decodeUtf8OrGzip(bytes).trim()
            if (text.startsWith("[")) {
                return decodeLegacyEntriesWithJson(companionJson, text, baseUrl)
            }
            val store = runCatching { companionJson.decodeFromString<AniyomiV2Store>(text) }.getOrNull()
            if (store?.extensionList != null) {
                return mapV2ExtensionsStatic(store.extensionList.extensions, baseUrl)
            }
            val extList = runCatching { companionJson.decodeFromString<AniyomiV2ExtensionList>(text) }.getOrNull()
            if (extList != null) {
                return mapV2ExtensionsStatic(extList.extensions, baseUrl)
            }
            return emptyList()
        }

        private fun decodeLegacyEntriesWithJson(
            json: Json,
            text: String,
            baseUrl: String,
        ): List<Pair<String, RemoteExtensionEntry>> {
            val entries = runCatching {
                json.decodeFromString<List<RemoteExtensionEntry>>(text)
            }.getOrDefault(emptyList())
            return entries.map { entry ->
                val detectedType = if ("animeextension" in entry.pkg) {
                    ExtensionType.ANIME
                } else {
                    ExtensionType.MANGA
                }
                val apkUrl = if (entry.apk.startsWith("http")) entry.apk else "$baseUrl/apk/${entry.apk}"
                val iconUrl = when {
                    entry.icon.startsWith("http") -> entry.icon
                    entry.icon.isNotBlank() -> "$baseUrl/${entry.icon.trimStart('/')}"
                    entry.pkg.isNotBlank() -> "$baseUrl/icon/${entry.pkg}.png"
                    else -> ""
                }
                apkUrl to entry.copy(
                    name = entry.name.removePrefix("Aniyomi: ").removePrefix("Tachiyomi: ").removePrefix("Mihon: "),
                    icon = iconUrl,
                    type = detectedType,
                )
            }
        }

        private fun mapV2ExtensionsStatic(
            items: List<AniyomiV2Extension>,
            baseUrl: String,
        ): List<Pair<String, RemoteExtensionEntry>> {
            return items.map { ext ->
                val rawApk = ext.resources.apkUrl
                val apkUrl = if (rawApk.startsWith("http")) rawApk else "$baseUrl/${rawApk.trimStart('/')}"
                val langs = ext.sources.mapNotNull { it.language.takeIf(String::isNotBlank) }.toSet()
                val resolvedLang = if (langs.size == 1) langs.first() else "all"
                val isNsfw = ext.contentWarning in setOf("MIXED", "NSFW", "CONTENT_WARNING_MIXED", "CONTENT_WARNING_NSFW")
                val rawIcon = ext.resources.iconUrl
                val iconUrl = when {
                    rawIcon.startsWith("http") -> rawIcon
                    rawIcon.isNotBlank() -> "$baseUrl/${rawIcon.trimStart('/')}"
                    ext.packageName.isNotBlank() -> "$baseUrl/icon/${ext.packageName}.png"
                    else -> ""
                }
                val entry = RemoteExtensionEntry(
                    name = ext.name.removePrefix("Aniyomi: ").trim(),
                    pkg = ext.packageName,
                    apk = rawApk,
                    lang = resolvedLang,
                    code = ext.versionCode,
                    version = ext.versionName,
                    nsfw = if (isNsfw) 1 else 0,
                    icon = iconUrl,
                    sources = ext.sources.map { src ->
                        RemoteSourceInfo(
                            name = src.name,
                            lang = src.language,
                            id = src.id.toString(),
                            baseUrl = src.homeUrl,
                        )
                    },
                    type = ExtensionType.ANIME,
                )
                apkUrl to entry
            }
        }

        internal fun decodeUtf8OrGzip(bytes: ByteArray): String {
            val isGzip = bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()
            return if (isGzip) {
                GZIPInputStream(ByteArrayInputStream(bytes)).bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                bytes.toString(Charsets.UTF_8)
            }
        }
    }
}
