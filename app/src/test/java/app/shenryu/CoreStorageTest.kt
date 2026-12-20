package app.shenryu

import app.shenryu.core.network.DnsProvider
import app.shenryu.core.network.NetworkDefaults
import app.shenryu.core.storage.MalTokenData
import app.shenryu.core.storage.PlayerSettings
import app.shenryu.core.storage.UiSettings
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreStorageTest {

    @Test
    fun `UiSettings defaults to light theme`() {
        assertEquals(false, UiSettings().darkMode)
    }

    @Test
    fun `UiSettings round-trips through kotlinx serialization`() {
        val original = UiSettings(
            darkMode = true,
            animeDefaultView = 2,
            homeLayoutShow = listOf(true, true, false, true, false, false, true),
            animationSpeed = 1.5f,
        )
        val encoded = NetworkDefaults.json.encodeToString(original)
        val decoded = NetworkDefaults.json.decodeFromString<UiSettings>(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun `PlayerSettings defaults match expected values`() {
        val defaults = PlayerSettings()
        assertEquals(0.8f, defaults.watchPercentage, 0.001f)
        assertEquals(10, defaults.seekTime)
        assertEquals(85, defaults.skipTime)
        assertTrue(defaults.timeStampsEnabled)
    }

    @Test
    fun `MalTokenData expiry detection respects 60s buffer`() {
        val now = 1_000_000L
        val valid = MalTokenData(expiresIn = 3600L, savedAtMs = now)
        assertFalse(valid.isExpired(now + 100_000L))
        assertTrue(valid.isExpired(now + 3600_000L))
    }

    @Test
    fun `DnsProvider fromId resolves known ids and falls back to NONE`() {
        assertEquals(DnsProvider.GOOGLE, DnsProvider.fromId(1))
        assertEquals(DnsProvider.CLOUDFLARE, DnsProvider.fromId(2))
        assertEquals(DnsProvider.ADGUARD, DnsProvider.fromId(3))
        assertEquals(DnsProvider.NONE, DnsProvider.fromId(99))
    }
}
