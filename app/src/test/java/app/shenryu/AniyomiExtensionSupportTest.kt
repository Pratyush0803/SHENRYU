package app.shenryu

import app.shenryu.parsers.extensions.ExtensionLoader
import app.shenryu.parsers.extensions.ExtensionRepoClient
import app.shenryu.parsers.extensions.ExtensionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class AniyomiExtensionSupportTest {

    @Test
    fun `trustKey scopes trust per package even with shared repo signing hash`() {
        val sharedHash = "deadbeef1234"
        val keyA = ExtensionLoader.trustKey("eu.kanade.tachiyomi.animeextension.en.animepahe", sharedHash)
        val keyB = ExtensionLoader.trustKey("eu.kanade.tachiyomi.animeextension.en.anizone", sharedHash)
        val trusted = setOf(keyA)
        assertTrue(keyA in trusted)
        assertFalse(keyB in trusted)
    }

    @Test
    fun `extractLanguageFromPackage parses both anime and manga extension packages`() {
        assertEquals("en", ExtensionLoader.extractLanguageFromPackage("eu.kanade.tachiyomi.animeextension.en.animepahe"))
        assertEquals("all", ExtensionLoader.extractLanguageFromPackage("eu.kanade.tachiyomi.animeextension.all.kayoanime"))
        assertEquals("ja", ExtensionLoader.extractLanguageFromPackage("eu.kanade.tachiyomi.extension.ja.rawkuma"))
    }

    @Test
    fun `cleanExtensionName removes Aniyomi Tachiyomi and Mihon prefixes`() {
        assertEquals("AnimePahe", ExtensionLoader.cleanExtensionName("Aniyomi: AnimePahe", "pkg"))
        assertEquals("MangaDex", ExtensionLoader.cleanExtensionName("Tachiyomi: MangaDex", "pkg"))
        assertEquals("Asura", ExtensionLoader.cleanExtensionName("Mihon: Asura", "pkg"))
    }

    @Test
    fun `parseRepoPayload handles legacy index min json for anime and manga`() {
        val payload = """
            [
              {"name":"Aniyomi: AnimePahe","pkg":"eu.kanade.tachiyomi.animeextension.en.animepahe","apk":"aniyomi-en.animepahe.apk","lang":"en","code":44,"version":"1.4.44","nsfw":0},
              {"name":"Tachiyomi: MangaKakalot","pkg":"eu.kanade.tachiyomi.extension.en.mangakakalot","apk":"tachiyomi-en.mangakakalot.apk","lang":"en","code":51,"version":"1.4.51","nsfw":1}
            ]
        """.trimIndent().toByteArray()

        val parsed = ExtensionRepoClient.parseRepoPayload("https://example.com/repo/index.min.json", payload)
        assertEquals(2, parsed.size)

        val (animeUrl, anime) = parsed[0]
        assertEquals("https://example.com/repo/apk/aniyomi-en.animepahe.apk", animeUrl)
        assertEquals("AnimePahe", anime.name)
        assertEquals(ExtensionType.ANIME, anime.type)
        assertFalse(anime.isNsfw)

        val (mangaUrl, manga) = parsed[1]
        assertEquals("https://example.com/repo/apk/tachiyomi-en.mangakakalot.apk", mangaUrl)
        assertEquals("MangaKakalot", manga.name)
        assertEquals(ExtensionType.MANGA, manga.type)
        assertTrue(manga.isNsfw)
    }

    @Test
    fun `parseRepoPayload handles gzipped Aniyomi v2 extension store`() {
        val json = """
            {
              "name": "Aniyomi Repo",
              "badgeLabel": "AN",
              "extensionList": {
                "extensions": [
                  {
                    "name": "Aniyomi: HiAnime",
                    "packageName": "eu.kanade.tachiyomi.animeextension.en.hianime",
                    "resources": {
                      "apkUrl": "apk/hianime.apk",
                      "iconUrl": "icon/hianime.png"
                    },
                    "versionCode": 60,
                    "versionName": "1.4.60",
                    "contentWarning": "CONTENT_WARNING_SAFE",
                    "sources": [
                      {"id": 123456, "name": "HiAnime", "language": "en", "homeUrl": "https://hianime.to"}
                    ]
                  }
                ]
              }
            }
        """.trimIndent()
        val gzipped = ByteArrayOutputStream().use { baos ->
            GZIPOutputStream(baos).use { it.write(json.toByteArray()) }
            baos.toByteArray()
        }

        val parsed = ExtensionRepoClient.parseRepoPayload("https://example.com/v2/index.json", gzipped)
        assertEquals(1, parsed.size)
        val (apkUrl, entry) = parsed[0]
        assertEquals("https://example.com/v2/apk/hianime.apk", apkUrl)
        assertEquals("HiAnime", entry.name)
        assertEquals(ExtensionType.ANIME, entry.type)
        assertEquals("en", entry.lang)
        assertFalse(entry.isNsfw)
        assertEquals(1, entry.sources.size)
    }
}
