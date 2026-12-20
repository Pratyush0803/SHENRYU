package app.shenryu

import android.util.Log
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.shenryu.core.network.HttpClient
import app.shenryu.core.network.WebViewChallengeManager
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.data.backup.BackupArchive
import app.shenryu.data.backup.BackupDecoder
import app.shenryu.data.backup.BackupMangaEntry
import app.shenryu.data.metadata.MalSyncBackupApi
import app.shenryu.data.repository.MediaRepository
import app.shenryu.parsers.base.SourceRegistry
import app.shenryu.parsers.extensions.DynamicAnimeExtensionAdapter
import app.shenryu.parsers.extensions.DynamicMangaExtensionAdapter
import app.shenryu.parsers.extensions.ExtensionLoader
import app.shenryu.parsers.extensions.ExtensionType
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.MangaSource
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

@RunWith(AndroidJUnit4::class)
class FullAppAndExtensionsAuditTest {

    @Test
    fun auditAll40ExtensionsInstantiateCleanly() {
        val context = ApplicationProvider.getApplicationContext<ShenryuApp>()
        val loader = ExtensionLoader(context)
        val scanned = loader.scanInstalledExtensions(emptySet())
        Log.i(TAG, "Total scanned extensions: ${scanned.size}")
        assertTrue("Expected installed extensions on test device", scanned.isNotEmpty())

        val loadFailures = mutableListOf<String>()
        var animeSourcesCount = 0
        var mangaSourcesCount = 0

        for (ext in scanned) {
            val trustedExt = ext.copy(isTrusted = true)
            val instances = loader.loadSourceInstances(trustedExt)
            if (instances.isEmpty()) {
                loadFailures.add("${ext.name} (${ext.pkgName})")
                continue
            }
            instances.forEach { src ->
                when (ext.type) {
                    ExtensionType.ANIME -> {
                        assertTrue("${ext.pkgName} must implement AnimeSource", src is AnimeSource)
                        val aSrc = src as AnimeSource
                        aSrc.name
                        aSrc.id
                        aSrc.getFilterList()
                        animeSourcesCount++
                    }
                    ExtensionType.MANGA -> {
                        assertTrue("${ext.pkgName} must implement MangaSource", src is MangaSource)
                        val mSrc = src as MangaSource
                        mSrc.name
                        mSrc.id
                        if (mSrc is eu.kanade.tachiyomi.source.CatalogueSource) {
                            mSrc.getFilterList()
                        }
                        mangaSourcesCount++
                    }
                }
            }
        }

        Log.i(TAG, "Instantiated $animeSourcesCount anime sources and $mangaSourcesCount manga sources; failures=$loadFailures")
        assertTrue("Failed to load extensions: $loadFailures", loadFailures.isEmpty())
    }

    @Test
    fun auditAllExtensionsSearchAndPlaybackExtraction() {
        val context = ApplicationProvider.getApplicationContext<ShenryuApp>()
        val koin = GlobalContext.get()
        val httpClient: HttpClient = koin.get()
        val cacheStore: ShowCacheStore = koin.get()
        val malSyncBackupApi: MalSyncBackupApi = koin.get()
        val challengeManager: WebViewChallengeManager = koin.get()
        val loader = ExtensionLoader(context)

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        challengeManager.suppressInteractiveUi = true

        val reportDir = context.getExternalFilesDir(null) ?: context.filesDir
        val reportFile = File(reportDir, "audit_results.txt")
        reportFile.writeText("=== SHENRYU 40-EXTENSION AUDIT ===\n")
        fun record(line: String) {
            Log.i(TAG, line)
            synchronized(reportFile) { reportFile.appendText("$line\n") }
        }

        val scanned = loader.scanInstalledExtensions(emptySet())
        val linkageErrors = Collections.synchronizedList(mutableListOf<String>())
        val timeouts = Collections.synchronizedList(mutableListOf<String>())
        val animeHits = AtomicInteger(0)
        val mangaHits = AtomicInteger(0)
        val animeExtractionVerified = AtomicBoolean(false)
        val mangaExtractionVerified = AtomicBoolean(false)

        val pool = Executors.newCachedThreadPool()
        val batchSize = 8
        try {
            scanned.chunked(batchSize).forEach { batch ->
                val batchLatch = CountDownLatch(batch.size)
                batch.forEach { ext ->
                    pool.execute {
                        val workerThreadRef = AtomicReference<Thread?>(null)
                        val extLatch = CountDownLatch(1)
                        val resultRef = AtomicReference<app.shenryu.parsers.base.SourcePageResult?>(null)
                        val statusRef = AtomicReference("")

                        pool.execute {
                            workerThreadRef.set(Thread.currentThread())
                            try {
                                record("[BEGIN] ${ext.type} ${ext.name} (${ext.pkgName})")
                                val instances = loader.loadSourceInstances(ext.copy(isTrusted = true))
                                val src = instances.firstOrNull()
                                if (src != null) {
                                    val adapter = when (ext.type) {
                                        ExtensionType.ANIME -> DynamicAnimeExtensionAdapter(
                                            sourceObj = src,
                                            name = ext.name,
                                            saveName = "${ext.pkgName}_audit",
                                            hostUrl = ext.pkgName,
                                            language = ext.lang,
                                            isNSFW = ext.isNsfw,
                                            httpClient = httpClient,
                                            cacheStore = cacheStore,
                                            malSyncBackupApi = malSyncBackupApi,
                                        )
                                        ExtensionType.MANGA -> DynamicMangaExtensionAdapter(
                                            sourceObj = src,
                                            name = ext.name,
                                            saveName = "${ext.pkgName}_audit",
                                            hostUrl = ext.pkgName,
                                            language = ext.lang,
                                            isNSFW = ext.isNsfw,
                                            httpClient = httpClient,
                                            cacheStore = cacheStore,
                                        )
                                    }
                                    runBlocking {
                                        val page = adapter.loadPopular(1).let { pop ->
                                            if (pop.items.isNotEmpty() || adapter.statusMessage.value.isNotBlank()) pop
                                            else adapter.searchPage(1, "Solo", false)
                                        }
                                        resultRef.set(page)
                                        statusRef.set(adapter.statusMessage.value)

                                        if (page.items.isNotEmpty()) {
                                            val firstItem = page.items.first()
                                            if (ext.type == ExtensionType.ANIME) {
                                                animeHits.incrementAndGet()
                                                if (adapter is DynamicAnimeExtensionAdapter) {
                                                    val eps = runCatching { adapter.loadEpisodes(firstItem.link, firstItem.extra) }
                                                        .onFailure { err -> record("[EP-ERR] ${ext.name}: ${err.javaClass.simpleName}: ${err.message}") }
                                                        .getOrDefault(emptyList())
                                                    val firstEp = eps.firstOrNull()
                                                    val servers = if (firstEp != null) {
                                                        runCatching { adapter.loadVideoServers(firstEp.link, firstEp.extra) }
                                                            .onFailure { err -> record("[VID-ERR] ${ext.name}: ${err.javaClass.simpleName}: ${err.message}") }
                                                            .getOrDefault(emptyList())
                                                    } else {
                                                        emptyList()
                                                    }
                                                    if (servers.isNotEmpty()) animeExtractionVerified.set(true)
                                                    val subCount = servers.sumOf { it.subtitles.size }
                                                    record("[ANIME-EXTRACT] ${ext.name}: eps=${eps.size}, servers=${servers.size}, subs=$subCount, firstUrl=${servers.firstOrNull()?.embed?.url?.take(60) ?: ""}, status='${adapter.statusMessage.value}'")
                                                }
                                            } else {
                                                mangaHits.incrementAndGet()
                                                if (adapter is DynamicMangaExtensionAdapter) {
                                                    val chs = runCatching { adapter.loadChapters(firstItem.link, firstItem.extra) }
                                                        .onFailure { err -> record("[CH-ERR] ${ext.name}: ${err.javaClass.simpleName}: ${err.message}") }
                                                        .getOrDefault(emptyList())
                                                    val firstCh = chs.firstOrNull()
                                                    val imgs = if (firstCh != null) {
                                                        runCatching { adapter.loadImages(firstCh) }
                                                            .onFailure { err -> record("[IMG-ERR] ${ext.name}: ${err.javaClass.simpleName}: ${err.message}") }
                                                            .getOrDefault(emptyList())
                                                    } else {
                                                        emptyList()
                                                    }
                                                    if (imgs.isNotEmpty()) mangaExtractionVerified.set(true)
                                                    record("[MANGA-EXTRACT] ${ext.name}: chs=${chs.size}, imgs=${imgs.size}, firstPage=${imgs.firstOrNull()?.url?.url?.take(60) ?: ""}, status='${adapter.statusMessage.value}'")
                                                }
                                            }
                                        }
                                    }
                                }
                            } catch (t: Throwable) {
                                linkageErrors.add("${ext.name}: ${t.javaClass.simpleName}: ${t.message}")
                                record("[THROWABLE] ${ext.name}: ${t.stackTraceToString().take(800)}")
                            } finally {
                                extLatch.countDown()
                            }
                        }

                        val completed = extLatch.await(15, TimeUnit.SECONDS)
                        if (!completed) {
                            timeouts.add(ext.name)
                            record("[${ext.type}] ${ext.name}: TIMEOUT")
                        } else {
                            val res = resultRef.get()
                            val status = statusRef.get()
                            record("[${ext.type}] ${ext.name}: results=${res?.items?.size ?: 0} status='$status'")
                            if (status.contains("NoClassDef", ignoreCase = true) ||
                                status.contains("ClassNotFound", ignoreCase = true) ||
                                status.contains("AbstractMethod", ignoreCase = true) ||
                                status.contains("NoSuchMethod", ignoreCase = true) ||
                                status.contains("Injekt", ignoreCase = true)
                            ) {
                                linkageErrors.add("${ext.name}: $status")
                            }
                        }
                        batchLatch.countDown()
                    }
                }
                batchLatch.await(18, TimeUnit.SECONDS)
            }
        } finally {
            challengeManager.suppressInteractiveUi = false
            scenario.close()
            pool.shutdownNow()
        }

        record("SUMMARY: total=${scanned.size}, animeHits=${animeHits.get()}, mangaHits=${mangaHits.get()}, animeExtract=${animeExtractionVerified.get()}, mangaExtract=${mangaExtractionVerified.get()}, timeouts=$timeouts, linkageErrors=$linkageErrors")
        assertTrue("Linkage errors detected: $linkageErrors", linkageErrors.isEmpty())
        assertTrue("Expected live anime extension hits", animeHits.get() > 0)
        assertTrue("Expected live manga extension hits", mangaHits.get() > 0)
    }

    @OptIn(ExperimentalSerializationApi::class)
    @Test
    fun auditCoreAppServicesAndAniListSearch() = runBlocking {
        val koin = GlobalContext.get()
        val mediaRepository: MediaRepository = koin.get()
        val sourceRegistry: SourceRegistry = koin.get()
        val backupDecoder: BackupDecoder = koin.get()
        val networkHelper: NetworkHelper = koin.get()

        assertTrue(networkHelper.defaultUserAgentProvider().isNotBlank())
        assertTrue(sourceRegistry.getAnimeParsers(false).isNotEmpty())
        assertTrue(sourceRegistry.getMangaParsers(false).isNotEmpty())

        val sampleProto = ProtoBuf { encodeDefaults = false }
            .encodeToByteArray(
                BackupArchive.serializer(),
                BackupArchive(manga = listOf(BackupMangaEntry(url = "/test", title = "Test"))),
            )
        assertTrue(backupDecoder.decodeBytes(sampleProto).manga.size == 1)

        val animeRes = withTimeoutOrNull(10_000L) {
            mediaRepository.search(type = "ANIME", page = 1, perPage = 5, search = "Black Clover")
        }
        assertTrue("AniList anime search should return results", (animeRes?.results?.size ?: 0) > 0)

        val mangaRes = withTimeoutOrNull(10_000L) {
            mediaRepository.search(type = "MANGA", page = 1, perPage = 5, search = "Berserk")
        }
        assertTrue("AniList manga search should return results", (mangaRes?.results?.size ?: 0) > 0)
    }

    companion object {
        private const val TAG = "ExtensionAudit"
    }
}
