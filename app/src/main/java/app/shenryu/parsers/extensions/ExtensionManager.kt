package app.shenryu.parsers.extensions

import android.content.Context
import app.shenryu.core.network.HttpClient
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.data.metadata.MalSyncBackupApi
import app.shenryu.parsers.anime.AnimeParser
import app.shenryu.parsers.manga.MangaParser
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ExtensionManager(
    private val context: Context,
    private val httpClient: HttpClient,
    private val cacheStore: ShowCacheStore,
    private val malSyncBackupApi: MalSyncBackupApi,
) {
    private val loader = ExtensionLoader(context)

    private val _installed = MutableStateFlow<List<InstalledExtension>>(emptyList())
    val installed: StateFlow<List<InstalledExtension>> = _installed.asStateFlow()

    private val _animeParsers = MutableStateFlow<List<AnimeParser>>(emptyList())
    val animeParsers: StateFlow<List<AnimeParser>> = _animeParsers.asStateFlow()

    private val _mangaParsers = MutableStateFlow<List<MangaParser>>(emptyList())
    val mangaParsers: StateFlow<List<MangaParser>> = _mangaParsers.asStateFlow()

    suspend fun refreshExtensions() {
        val trusted = cacheStore.load<Set<String>>(TRUSTED_KEY).orEmpty()
        val found = loader.scanInstalledExtensions(trusted)
        _installed.value = found

        val loadedAnime = mutableListOf<AnimeParser>()
        val loadedManga = mutableListOf<MangaParser>()

        found.filter { it.isTrusted }.forEach { ext ->
            val instances = loader.loadSourceInstances(ext)
            val orderedInstances = if (instances.size > 1) {
                instances.sortedWith(
                    compareBy<Any> {
                        val lang = when (it) {
                            is AnimeSource -> it.lang
                            is MangaSource -> it.lang
                            else -> ext.lang
                        }.lowercase()
                        when (lang) {
                            "en", "en-us", "en-gb" -> 0
                            "all", "mul", "" -> 1
                            else -> 2
                        }
                    }.thenBy {
                        when (it) {
                            is AnimeSource -> it.lang.lowercase()
                            is MangaSource -> it.lang.lowercase()
                            else -> ""
                        }
                    },
                )
            } else {
                instances
            }

            orderedInstances.forEachIndexed { idx, src ->
                val rawName = when (src) {
                    is AnimeSource -> src.name
                    is MangaSource -> src.name
                    else -> "${ext.name} #${idx + 1}"
                }
                val baseUrl = when (src) {
                    is AnimeHttpSource -> src.baseUrl
                    is HttpSource -> src.baseUrl
                    else -> ext.pkgName
                }
                val lang = when (src) {
                    is AnimeSource -> src.lang.ifBlank { ext.lang }
                    is MangaSource -> src.lang.ifBlank { ext.lang }
                    else -> ext.lang
                }
                val srcName = if (orderedInstances.size > 1 && !rawName.contains("(${lang.uppercase()})", ignoreCase = true)) {
                    "$rawName (${lang.uppercase()})"
                } else {
                    rawName
                }

                when (ext.type) {
                    ExtensionType.ANIME -> loadedAnime.add(
                        DynamicAnimeExtensionAdapter(
                            sourceObj = src,
                            name = srcName,
                            saveName = "${ext.pkgName}_$idx",
                            hostUrl = baseUrl,
                            language = lang,
                            isNSFW = ext.isNsfw,
                            httpClient = httpClient,
                            cacheStore = cacheStore,
                            malSyncBackupApi = malSyncBackupApi,
                            iconDrawable = ext.icon,
                        )
                    )
                    ExtensionType.MANGA -> loadedManga.add(
                        DynamicMangaExtensionAdapter(
                            sourceObj = src,
                            name = srcName,
                            saveName = "${ext.pkgName}_$idx",
                            hostUrl = baseUrl,
                            language = lang,
                            isNSFW = ext.isNsfw,
                            httpClient = httpClient,
                            cacheStore = cacheStore,
                            iconDrawable = ext.icon,
                        )
                    )
                }
            }
        }
        _animeParsers.value = loadedAnime
        _mangaParsers.value = loadedManga
    }

    suspend fun trustExtension(pkgName: String, signatureHash: String) {
        if (pkgName.isBlank() || signatureHash.isBlank()) return
        val key = ExtensionLoader.trustKey(pkgName, signatureHash)
        val current = cacheStore.load<Set<String>>(TRUSTED_KEY).orEmpty() + key
        cacheStore.save(TRUSTED_KEY, current)
        refreshExtensions()
    }

    suspend fun untrustExtension(pkgName: String, signatureHash: String) {
        val key = ExtensionLoader.trustKey(pkgName, signatureHash)
        val current = cacheStore.load<Set<String>>(TRUSTED_KEY).orEmpty() - key
        cacheStore.save(TRUSTED_KEY, current)
        refreshExtensions()
    }

    companion object {
        private const val TRUSTED_KEY = "trusted_extension_entries"
    }
}
