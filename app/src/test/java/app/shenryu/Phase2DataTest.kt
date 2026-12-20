package app.shenryu

import app.shenryu.core.model.FuzzyDate
import app.shenryu.core.network.HttpClient
import app.shenryu.core.network.NetworkDefaults
import app.shenryu.core.network.NetworkManager
import app.shenryu.data.anilist.ApiCoverImage
import app.shenryu.data.anilist.ApiMedia
import app.shenryu.data.anilist.ApiMediaTitle
import app.shenryu.data.metadata.AniSkipApi
import app.shenryu.data.metadata.JikanApi
import app.shenryu.data.metadata.TraceMoeApi
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase2DataTest {

    @Test
    fun `FuzzyDate formats GraphQL variables and ISO dates correctly`() {
        val date = FuzzyDate(year = 2026, month = 4, day = 9)
        assertEquals("{year:2026,month:4,day:9}", date.toVariableString())
        assertEquals("2026-04-09", date.toIsoString())
        assertTrue(FuzzyDate(2025, 12, 31) < date)
    }

    @Test
    fun `ApiMedia maps to domain Media with anime info`() {
        val api = ApiMedia(
            id = 21,
            idMal = 21,
            type = "ANIME",
            format = "TV",
            status = "RELEASING",
            episodes = 1100,
            meanScore = 88,
            coverImage = ApiCoverImage(large = "https://example.com/cover.jpg"),
            title = ApiMediaTitle(romaji = "ONE PIECE", english = "One Piece", userPreferred = "One Piece"),
        )
        val domain = api.toDomain()
        assertEquals(21, domain.id)
        assertTrue(domain.isAnime)
        assertEquals(1100, domain.anime?.totalEpisodes)
        assertEquals("One Piece", domain.mainName())
    }

    @Test
    fun `Jikan and AniSkip and TraceMoe DTOs deserialize cleanly`() = runTest {
        val jikanJson = """
            {"pagination":{"has_next_page":false},"data":[{"mal_id":1,"title":"Romance Dawn","filler":false},{"mal_id":54,"title":"Filler Ep","filler":true}]}
        """.trimIndent()
        val jikan = NetworkDefaults.json.decodeFromString<JikanApi.EpisodeResponse>(jikanJson)
        assertEquals(2, jikan.data?.size)
        assertTrue(jikan.data?.get(1)?.filler == true)

        val aniSkipJson = """
            {"found":true,"statusCode":200,"results":[{"skipType":"op","skipId":"123","episodeLength":1440.0,"interval":{"startTime":10.0,"endTime":100.0}}]}
        """.trimIndent()
        val skip = NetworkDefaults.json.decodeFromString<AniSkipApi.AniSkipResponse>(aniSkipJson)
        assertTrue(skip.found)
        assertEquals("Opening", skip.results?.first()?.displayType())

        val traceJson = """
            {"frameCount":1000,"result":[{"anilist":{"id":1,"idMal":1,"title":{"romaji":"Cowboy Bebop"}},"episode":1,"similarity":0.95,"image":"https://img","video":"https://vid"}]}
        """.trimIndent()
        val trace = NetworkDefaults.json.decodeFromString<TraceMoeApi.SearchResult>(traceJson)
        assertNotNull(trace.result?.firstOrNull())
        assertEquals("1", trace.result?.first()?.episode)
    }
}
