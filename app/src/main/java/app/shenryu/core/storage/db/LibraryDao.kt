package app.shenryu.core.storage.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    @Query("SELECT MIN(sequence) FROM tracker_outbox WHERE entryKey = :key AND mal = :mal AND owner = :owner")
    suspend fun firstSequence(key: String, mal: Boolean, owner: Int): Long?

    @Query("SELECT EXISTS(SELECT 1 FROM tracker_outbox WHERE entryKey = :key)")
    suspend fun hasOperations(key: String): Boolean

    @Insert
    suspend fun enqueue(operation: TrackerOperation): Long

    @Query("SELECT * FROM tracker_outbox ORDER BY sequence")
    suspend fun operations(): List<TrackerOperation>

    @Query("DELETE FROM tracker_outbox WHERE sequence = :sequence")
    suspend fun acknowledge(sequence: Long)

    @Query("DELETE FROM tracker_outbox WHERE entryKey = :key")
    suspend fun forgetOperations(key: String)


    @Transaction
    @Query("SELECT * FROM library_entries ORDER BY updatedAtMs DESC")
    fun observeEntriesWithCategories(): Flow<List<LibraryEntryWithCategories>>

    @Transaction
    @Query("SELECT * FROM library_entries ORDER BY updatedAtMs DESC")
    suspend fun getAllEntriesWithCategories(): List<LibraryEntryWithCategories>

    @Transaction
    @Query("SELECT * FROM library_entries WHERE pendingTrackerSync = 1 ORDER BY updatedAtMs DESC")
    suspend fun getPendingTrackerSyncEntries(): List<LibraryEntryWithCategories>

    @Query("SELECT COUNT(*) FROM tracker_outbox")
    fun observePendingTrackerSyncCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM tracker_outbox")
    suspend fun countPendingTrackerSync(): Int

    @Query("UPDATE library_entries SET pendingTrackerSync = :pending WHERE entryKey = :entryKey")
    suspend fun updatePendingTrackerSync(entryKey: String, pending: Boolean)

    @Query("UPDATE library_entries SET lastNotifiedNumber = :number WHERE entryKey = :entryKey")
    suspend fun updateLastNotifiedNumber(entryKey: String, number: Float)

    @Transaction
    @Query("SELECT * FROM library_entries WHERE entryKey = :entryKey LIMIT 1")
    suspend fun getEntryWithCategories(entryKey: String): LibraryEntryWithCategories?

    @Query("SELECT * FROM custom_categories ORDER BY sortOrder ASC, name ASC")
    fun observeCustomCategories(): Flow<List<CustomCategoryEntity>>

    @Query("SELECT * FROM custom_categories ORDER BY sortOrder ASC, name ASC")
    suspend fun getCustomCategories(): List<CustomCategoryEntity>

    @Query("SELECT * FROM category_order ORDER BY position ASC")
    fun observeCategoryOrder(): Flow<List<CategoryOrderEntity>>

    @Query("SELECT * FROM category_order ORDER BY position ASC")
    suspend fun getCategoryOrder(): List<CategoryOrderEntity>

    @androidx.room.Upsert
    suspend fun upsertEntry(entry: LibraryEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntries(entries: List<LibraryEntryEntity>)

    @Query("DELETE FROM library_entries WHERE entryKey = :entryKey")
    suspend fun deleteEntryByKey(entryKey: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntryCategories(refs: List<LibraryEntryCategoryCrossRef>)

    @Query("DELETE FROM library_entry_categories WHERE entryKey = :entryKey")
    suspend fun deleteCategoriesForEntry(entryKey: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomCategory(category: CustomCategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomCategories(categories: List<CustomCategoryEntity>)

    @Query("UPDATE custom_categories SET name = :name WHERE id = :id")
    suspend fun renameCustomCategory(id: String, name: String)

    @Query("DELETE FROM custom_categories WHERE id = :id")
    suspend fun deleteCustomCategoryById(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategoryOrders(items: List<CategoryOrderEntity>)

    @Query("DELETE FROM category_order")
    suspend fun clearCategoryOrder()

    @Transaction
    suspend fun replaceCategoryOrder(items: List<CategoryOrderEntity>) {
        clearCategoryOrder()
        if (items.isNotEmpty()) {
            insertCategoryOrders(items)
        }
    }

    @Transaction
    suspend fun saveEntryAndCategories(
        entry: LibraryEntryEntity,
        categoryIds: Set<String>?,
    ) {
        upsertEntry(entry)
        if (categoryIds != null) {
            deleteCategoriesForEntry(entry.entryKey)
            if (categoryIds.isNotEmpty()) {
                val existingIds = getCustomCategories().mapTo(HashSet()) { it.id }
                val validRefs = categoryIds
                    .filter { it in existingIds }
                    .map { LibraryEntryCategoryCrossRef(entry.entryKey, it) }
                if (validRefs.isNotEmpty()) {
                    insertEntryCategories(validRefs)
                }
            }
        }
    }

    @Transaction
    suspend fun createCustomCategoryAndOrder(
        category: CustomCategoryEntity,
        updatedOrder: List<CategoryOrderEntity>,
    ) {
        upsertCustomCategory(category)
        replaceCategoryOrder(updatedOrder)
    }

    @Transaction
    suspend fun deleteCustomCategoryAndOrder(
        id: String,
        updatedOrder: List<CategoryOrderEntity>,
    ) {
        deleteCustomCategoryById(id)
        replaceCategoryOrder(updatedOrder)
    }

    @Transaction
    suspend fun migrateFromLegacyState(
        categories: List<CustomCategoryEntity>,
        entries: List<LibraryEntryEntity>,
        crossRefs: List<LibraryEntryCategoryCrossRef>,
        order: List<CategoryOrderEntity>,
    ) {
        if (categories.isNotEmpty()) upsertCustomCategories(categories)
        if (entries.isNotEmpty()) upsertEntries(entries)
        if (crossRefs.isNotEmpty()) insertEntryCategories(crossRefs)
        if (order.isNotEmpty()) replaceCategoryOrder(order)
    }
}
