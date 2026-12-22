package app.shenryu

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.shenryu.core.model.AnimeInfo
import app.shenryu.core.model.Media
import app.shenryu.core.storage.CustomCategory
import app.shenryu.core.storage.LocalLibraryEntry
import app.shenryu.core.storage.LocalLibraryState
import app.shenryu.core.storage.LocalLibraryStore
import app.shenryu.core.storage.db.ShenryuDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalLibraryRoomMigrationTest {

    private lateinit var context: Context
    private lateinit var db: ShenryuDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("shenryu_room_migration", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        db = Room.inMemoryDatabaseBuilder(context, ShenryuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun roomCrudCustomCategoriesAndOrdering() = runTest {
        val store = LocalLibraryStore(context = context, database = db, legacyStateLoader = { null })
        val media = Media(
            id = 21,
            name = "One Piece",
            userPreferredName = "One Piece",
            anime = AnimeInfo(totalEpisodes = 1100),
        )

        val favCat = store.createCategory("Weekend")
        assertNotNull(favCat)
        val catId = favCat!!.id

        store.addOrUpdateEntry(
            media = media,
            status = LocalLibraryState.KEY_CURRENT,
            progress = 500,
            categoryIds = setOf(catId),
        )

        val fetched = store.getEntry(true, 21)
        assertNotNull(fetched)
        assertEquals(500, fetched?.progress)
        assertTrue(catId in fetched!!.categoryIds)

        store.renameCategory(catId, "Long Watch")
        store.moveCategory(LocalLibraryState.customKey(catId), -1)

        val tabs = LocalLibraryStore.resolveTabs(store.stateFlow.first())
        assertEquals(LocalLibraryState.customKey(catId), tabs.first().key)
        assertEquals("Long Watch", tabs.first().label)
        assertEquals(LocalLibraryState.KEY_ALL, tabs.last().key)

        store.deleteCategory(catId)
        assertTrue(store.getEntry(true, 21)?.categoryIds.orEmpty().isEmpty())

        store.removeEntry(true, 21)
        assertNull(store.getEntry(true, 21))
    }

    @Test
    fun migratesLegacyDataStoreStateOnceIntoRoom() = runTest {
        val legacyMedia = Media(
            id = -999,
            name = "Local Manga",
            userPreferredName = "Local Manga",
        )
        val legacyCat = CustomCategory(id = "c1", name = "Favorites")
        val legacyState = LocalLibraryState(
            entries = mapOf(
                LocalLibraryState.mediaKey(false, -999) to LocalLibraryEntry(
                    media = legacyMedia,
                    status = LocalLibraryState.KEY_PLANNING,
                    progress = 12,
                    isFav = true,
                    categoryIds = setOf("c1"),
                ),
            ),
            customCategories = listOf(legacyCat),
            categoryOrder = listOf(
                LocalLibraryState.KEY_CURRENT,
                LocalLibraryState.customKey("c1"),
                LocalLibraryState.KEY_PLANNING,
                LocalLibraryState.KEY_ALL,
            ),
        )

        val store = LocalLibraryStore(
            context = context,
            database = db,
            legacyStateLoader = { legacyState },
        )

        val migrated = store.getState()
        assertEquals(1, migrated.entries.size)
        val entry = store.getEntry(false, -999)
        assertNotNull(entry)
        assertEquals(12, entry?.progress)
        assertEquals(LocalLibraryState.KEY_PLANNING, entry?.status)
        assertTrue(entry?.isFav == true)
        assertTrue("c1" in entry!!.categoryIds)

        val tabs = LocalLibraryStore.resolveTabs(migrated)
        assertEquals(LocalLibraryState.KEY_CURRENT, tabs.first().key)
        assertEquals(LocalLibraryState.KEY_ALL, tabs.last().key)
        assertTrue(tabs.any { it.categoryId == "c1" && it.label == "Favorites" })

        // Verify pending tracker sync & last-notified release tracking in Room v2
        store.markPendingTrackerSync(false, -999, true)
        // A legacy flag with no owner cannot authorize an upload.
        assertEquals(0, store.countPendingTrackerSync())
        val dao = db.libraryDao()
        val id = dao.enqueue(app.shenryu.core.storage.db.TrackerOperation(
            entryKey = "false:-999", mal = false, owner = 7, payload = "{}",
        ))
        assertEquals(1, store.countPendingTrackerSync())
        assertEquals(id, dao.firstSequence("false:-999", false, 7))
        assertNull(dao.firstSequence("false:-999", false, 8))
        assertNull(dao.firstSequence("false:-999", true, 7))
        dao.acknowledge(id)
        store.addOrUpdateEntry(legacyMedia, progress = 3, status = "CURRENT", merge = true)
        val merged = store.getEntry(false, -999)!!
        assertEquals(12, merged.progress)
        assertTrue("c1" in merged.categoryIds)
        assertTrue(merged.isFav)
        store.updateLastNotified(false, -999, 14f)
        assertEquals(14f, store.getEntry(false, -999)?.lastNotifiedNumber ?: 0f, 0.001f)
        store.markTrackerSynced(false, -999)
        assertEquals(0, store.countPendingTrackerSync())
    }
}
