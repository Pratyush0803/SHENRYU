package app.shenryu

import app.shenryu.core.storage.CurrentReaderSettings
import app.shenryu.core.storage.CurrentReaderSettings.Directions
import app.shenryu.core.storage.CurrentReaderSettings.DualPageModes
import app.shenryu.core.storage.CurrentReaderSettings.Layouts
import app.shenryu.data.anilist.AnilistConstants
import app.shenryu.data.metadata.AppUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase8And9VerificationTest {

    @Test
    fun `AppUpdater compares semantic versions accurately`() {
        assertTrue(AppUpdater.isNewerVersion("1.0.0", "1.0.1"))
        assertTrue(AppUpdater.isNewerVersion("1.0.0", "v1.0.1-rc1"))
        assertTrue(AppUpdater.isNewerVersion("1.2.5", "2.0.0"))
        assertFalse(AppUpdater.isNewerVersion("1.2.5", "1.2.5"))
        assertFalse(AppUpdater.isNewerVersion("2.0.0", "1.9.9"))
    }

    @Test
    fun `AppUpdater detects post-update changelog only after upgrade`() {
        assertFalse(AppUpdater.shouldShowChangelog(0, "", 1, "1.0.0"))
        assertFalse(AppUpdater.shouldShowChangelog(1, "1.0.0", 1, "1.0.0"))
        assertTrue(AppUpdater.shouldShowChangelog(1, "1.0.0", 2, "1.0.1"))
        assertTrue(AppUpdater.shouldShowChangelog(1, "1.0.0", 1, "1.0.1"))
    }

    @Test
    fun `AppUpdater extracts matching version section from CHANGELOG markdown`() {
        val sample = """
            # Changelog

            ## [1.0.1] - 2026-12-21
            - Added feature X

            ## [1.0.0] - 2026-12-20
            - Initial release
        """.trimIndent()
        assertEquals("- Initial release", AppUpdater.extractChangelogForVersion(sample, "1.0.0"))
        assertEquals("- Added feature X", AppUpdater.extractChangelogForVersion(sample, "1.0.1"))
        assertEquals("- Added feature X", AppUpdater.extractChangelogForVersion(sample, "9.9.9"))
    }

    @Test
    fun `AnilistConstants produces 3 ordered seasons around current`() {
        val seasons = AnilistConstants.currentSeasons()
        assertEquals(3, seasons.size)
        seasons.forEach { (season, year) ->
            assertTrue(season in AnilistConstants.seasons)
            assertTrue(year >= 2020)
        }
    }

    @Test
    fun `CurrentReaderSettings asWebtoon sets continuous top-to-bottom single page`() {
        val webtoon = CurrentReaderSettings(
            direction = Directions.RIGHT_TO_LEFT,
            layout = Layouts.PAGED,
            dualPageMode = DualPageModes.Force,
            padding = true,
        ).asWebtoon()

        assertEquals(Layouts.CONTINUOUS, webtoon.layout)
        assertEquals(Directions.TOP_TO_BOTTOM, webtoon.direction)
        assertEquals(DualPageModes.No, webtoon.dualPageMode)
        assertFalse(webtoon.padding)
    }
}
