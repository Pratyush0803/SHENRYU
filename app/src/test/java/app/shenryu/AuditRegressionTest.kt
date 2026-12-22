package app.shenryu

import app.shenryu.core.model.Media
import app.shenryu.core.storage.ItemProgressStore
import app.shenryu.core.storage.MalTokenData
import app.shenryu.core.storage.MediaItemProgressRecord
import app.shenryu.data.backup.BackupDecoder
import app.shenryu.data.backup.BackupImporter
import app.shenryu.data.metadata.AppUpdater
import app.shenryu.data.repository.TrackerChange
import app.shenryu.data.repository.shouldAdvanceAutomatically
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class AuditRegressionTest {
    @Test fun safeAutomaticUpdates() {
        assertFalse(shouldAdvanceAutomatically("COMPLETED", 12, 3))
        assertFalse(shouldAdvanceAutomatically("completed", 12, 13))
        assertFalse(shouldAdvanceAutomatically("CURRENT", 12, 3))
        assertFalse(shouldAdvanceAutomatically("CURRENT", 12, 12))
        assertTrue(shouldAdvanceAutomatically("CURRENT", 12, 13))
        assertTrue(shouldAdvanceAutomatically(null, 0, 0))
    }

    @Test fun refuseUnrelatedAndAmbiguousTitles() {
        val media = Media(id = 1, userPreferredName = "青の箱")
        assertNull(BackupImporter.pickBestSearchMatch("Different", listOf(media)))
        assertNull(BackupImporter.pickBestSearchMatch("青の箱", listOf(media, media.copy(id = 2))))
        assertEquals(media, BackupImporter.pickBestSearchMatch("青 の 箱", listOf(media)))
        assertNull(BackupImporter.pickBestSearchMatch("...", listOf(media)))
    }

    @Test fun rejectEmptyCredentials() {
        assertFalse(Json { ignoreUnknownKeys = true }.decodeFromString<MalTokenData>("""{"error":"invalid_grant"}""").valid())
        assertTrue(MalTokenData(expiresIn = 120, accessToken = "a", refreshToken = "b").valid())
    }

    @Test fun preserveEditsEvenAtUnchangedProgress() {
        val edit = TrackerChange(Media(id = 3), progress = 9, score = 0, repeat = 0,
            notes = "", status = "PAUSED", private = true, customLists = emptyList())
        assertEquals(edit, Json.decodeFromString<TrackerChange>(Json.encodeToString(edit)))
    }

    @Test fun fractionalItemsNeedExactCompletion() {
        val record = MediaItemProgressRecord()
        assertFalse(ItemProgressStore.isCompleted(record, "", "0", null))
        assertFalse(ItemProgressStore.isCompleted(record, "", "3.9", 3))
        assertTrue(ItemProgressStore.isCompleted(record.copy(readNumbers = setOf("3.9")), "", "3.9", 3))
    }

    @Test fun boundedInputAcceptsExactLimitAndRejectsOverflow() {
        assertEquals(4, BackupDecoder.readBounded(ByteArray(4).inputStream(), 4).size)
        assertThrows(IOException::class.java) { BackupDecoder.readBounded(ByteArray(5).inputStream(), 4) }
    }

    @Test fun rejectWrongArchitectureAndDebugPackages() {
        val apks = listOf("app-x86_64-release.apk", "app-universal-debug.apk", "app-arm64-v8a-release-unsigned.apk")
            .map { AppUpdater.GithubAsset(it, "https://example.invalid/$it") }
        assertNull(AppUpdater.selectApkAsset(apks, listOf("arm64-v8a")))
        assertNull(AppUpdater.selectApkAsset(apks, listOf("x86")))
    }
}
