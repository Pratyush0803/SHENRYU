package app.shenryu.core.storage

import androidx.core.content.edit

import androidx.room.withTransaction

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.shenryu.core.model.Media
import app.shenryu.core.network.NetworkDefaults
import app.shenryu.core.storage.db.CategoryOrderEntity
import app.shenryu.core.storage.db.CustomCategoryEntity
import app.shenryu.core.storage.db.LibraryDao
import app.shenryu.core.storage.db.LibraryEntryCategoryCrossRef
import app.shenryu.core.storage.db.LibraryEntryEntity
import app.shenryu.core.storage.db.LibraryEntryWithCategories
import app.shenryu.core.storage.db.ShenryuDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.legacyLocalLibraryDataStore: DataStore<Preferences> by preferencesDataStore(name = "shenryu_local_library")

@Serializable
data class CustomCategory(
    val id: String,
    val name: String,
)

@Serializable
data class LocalLibraryEntry(
    val media: Media,
    val status: String = "CURRENT",
    val progress: Int = 0,
    val score: Int = 0,
    val repeat: Int = 0,
    val notes: String? = null,
    val isFav: Boolean = false,
    val categoryIds: Set<String> = emptySet(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val pendingTrackerSync: Boolean = false,
    val lastNotifiedNumber: Float = 0f,
) {
    fun toDomainMedia(): Media = media.copy(
        userStatus = status,
        userProgress = progress,
        userScore = score,
        userRepeat = repeat,
        notes = notes,
        isFav = isFav || media.isFav,
        userUpdatedAt = updatedAtMs / 1000L,
    )
}

@Serializable
data class LocalLibraryState(
    val entries: Map<String, LocalLibraryEntry> = emptyMap(),
    val customCategories: List<CustomCategory> = emptyList(),
    val categoryOrder: List<String> = DEFAULT_CATEGORY_ORDER,
) {
    companion object {
        const val KEY_CURRENT = "CURRENT"
        const val KEY_COMPLETED = "COMPLETED"
        const val KEY_PAUSED = "PAUSED"
        const val KEY_PLANNING = "PLANNING"
        const val KEY_ALL = "ALL"
        const val CUSTOM_PREFIX = "custom:"

        val DEFAULT_CATEGORY_ORDER = listOf(
            KEY_CURRENT,
            KEY_COMPLETED,
            KEY_PAUSED,
            KEY_PLANNING,
            KEY_ALL,
        )

        fun customKey(id: String): String = "$CUSTOM_PREFIX$id"
        fun mediaKey(isAnime: Boolean, id: Int): String = "$isAnime:$id"
    }
}

data class ResolvedLibraryTab(
    val key: String,
    val label: String,
    val isCustom: Boolean,
    val categoryId: String? = null,
)

class LocalLibraryStore(
    private val context: Context,
    private val database: ShenryuDatabase,
    private val json: Json = NetworkDefaults.json,
    private val legacyStateLoader: (suspend () -> LocalLibraryState?)? = null,
) {
    internal suspend fun <T> transaction(block: suspend LibraryDao.() -> T): T {
        ensureMigrated()
        return database.withTransaction { dao.block() }
    }

    internal val dao: LibraryDao = database.libraryDao()
    private val migrationMutex = Mutex()

    @Volatile
    private var initialized = false

    private val migrationPrefs by lazy {
        context.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
    }

    val stateFlow: Flow<LocalLibraryState> = combine(
        dao.observeEntriesWithCategories(),
        dao.observeCustomCategories(),
        dao.observeCategoryOrder(),
    ) { entries, categories, order ->
        assembleState(entries, categories, order)
    }.onStart {
        ensureMigrated()
    }

    val pendingTrackerSyncCountFlow: Flow<Int> = dao.observePendingTrackerSyncCount()
        .onStart { ensureMigrated() }

    suspend fun countPendingTrackerSync(): Int {
        ensureMigrated()
        return dao.countPendingTrackerSync()
    }

    suspend fun getPendingSyncEntries(): List<LocalLibraryEntry> {
        ensureMigrated()
        return dao.getPendingTrackerSyncEntries().map { it.toDomainEntry() }
    }

    suspend fun markTrackerSynced(isAnime: Boolean, id: Int) {
        ensureMigrated()
        dao.updatePendingTrackerSync(LocalLibraryState.mediaKey(isAnime, id), false)
    }

    suspend fun markPendingTrackerSync(isAnime: Boolean, id: Int, pending: Boolean = true) {
        ensureMigrated()
        dao.updatePendingTrackerSync(LocalLibraryState.mediaKey(isAnime, id), pending)
    }

    suspend fun updateLastNotified(isAnime: Boolean, id: Int, number: Float) {
        ensureMigrated()
        dao.updateLastNotifiedNumber(LocalLibraryState.mediaKey(isAnime, id), number)
    }

    suspend fun getState(): LocalLibraryState {
        ensureMigrated()
        return assembleState(
            entries = dao.getAllEntriesWithCategories(),
            categories = dao.getCustomCategories(),
            order = dao.getCategoryOrder(),
        )
    }

    suspend fun getEntry(isAnime: Boolean, id: Int): LocalLibraryEntry? {
        ensureMigrated()
        return dao.getEntryWithCategories(LocalLibraryState.mediaKey(isAnime, id))?.toDomainEntry()
    }

    suspend fun addOrUpdateEntry(
        media: Media,
        status: String? = null,
        progress: Int? = null,
        score: Int? = null,
        repeat: Int? = null,
        notes: String? = null,
        isFav: Boolean? = null,
        categoryIds: Set<String>? = null,
        pendingTrackerSync: Boolean? = null,
        lastNotifiedNumber: Float? = null,
        merge: Boolean = false,
    ): LocalLibraryEntry {
        ensureMigrated()
        return database.withTransaction {
            val key = LocalLibraryState.mediaKey(media.isAnime, media.id)
            val prev = dao.getEntryWithCategories(key)?.toDomainEntry()
            val resolvedStatus = when {
                merge && (prev?.status == "COMPLETED" || media.userStatus == "COMPLETED") -> "COMPLETED"
                merge && prev != null && prev.progress >= (progress ?: 0) -> prev.status
                else -> status ?: prev?.status ?: media.userStatus ?: LocalLibraryState.KEY_CURRENT
            }
            val resolvedProgress = if (merge) {
                maxOf(progress ?: 0, prev?.progress ?: 0, media.userProgress ?: 0)
            } else progress ?: prev?.progress ?: media.userProgress ?: 0
            val resolvedScore = score ?: prev?.score ?: media.userScore
            val resolvedRepeat = repeat ?: prev?.repeat ?: media.userRepeat
            val resolvedNotes = notes ?: prev?.notes ?: media.notes
            val resolvedFav = if (merge) prev?.isFav == true || isFav == true || media.isFav else isFav ?: prev?.isFav ?: media.isFav
            val resolvedCats = if (merge) prev?.categoryIds.orEmpty() + categoryIds.orEmpty() else categoryIds ?: prev?.categoryIds ?: emptySet()
            val resolvedPending = pendingTrackerSync ?: prev?.pendingTrackerSync ?: false
            val defaultBaseline = maxOf(
                resolvedProgress.toFloat(),
                (media.anime?.nextAiringEpisode?.minus(1) ?: 0).coerceAtLeast(0).toFloat(),
            )
            val resolvedNotified = lastNotifiedNumber ?: prev?.lastNotifiedNumber ?: defaultBaseline
            val updatedMedia = media.copy(
                userStatus = resolvedStatus,
                userProgress = resolvedProgress,
                userScore = resolvedScore,
                userRepeat = resolvedRepeat,
                notes = resolvedNotes,
                isFav = resolvedFav,
            )
            val saved = LocalLibraryEntry(
                media = updatedMedia,
                status = resolvedStatus,
                progress = resolvedProgress,
                score = resolvedScore,
                repeat = resolvedRepeat,
                notes = resolvedNotes,
                isFav = resolvedFav,
                categoryIds = resolvedCats,
                updatedAtMs = System.currentTimeMillis(),
                pendingTrackerSync = resolvedPending,
                lastNotifiedNumber = resolvedNotified,
            )
            dao.saveEntryAndCategories(
                entry = saved.toEntity(key),
                categoryIds = if (categoryIds != null) resolvedCats else null,
            )
            saved
        }
    }

    suspend fun toggleFavorite(media: Media): LocalLibraryEntry {
        ensureMigrated()
        val key = LocalLibraryState.mediaKey(media.isAnime, media.id)
        val prev = dao.getEntryWithCategories(key)?.toDomainEntry()
        val newFav = !(prev?.isFav ?: media.isFav)
        val saved = if (prev != null) {
            prev.copy(
                isFav = newFav,
                media = prev.media.copy(isFav = newFav),
                updatedAtMs = System.currentTimeMillis(),
            )
        } else {
            LocalLibraryEntry(
                media = media.copy(isFav = newFav),
                status = media.userStatus ?: LocalLibraryState.KEY_CURRENT,
                progress = media.userProgress ?: 0,
                score = media.userScore,
                repeat = media.userRepeat,
                notes = media.notes,
                isFav = newFav,
                updatedAtMs = System.currentTimeMillis(),
            )
        }
        dao.upsertEntry(saved.toEntity(key))
        return saved
    }

    suspend fun setEntryCategories(
        media: Media,
        categoryIds: Set<String>,
        status: String? = null,
    ): LocalLibraryEntry {
        return addOrUpdateEntry(
            media = media,
            status = status,
            categoryIds = categoryIds,
        )
    }

    suspend fun removeEntry(isAnime: Boolean, id: Int) {
        ensureMigrated()
        dao.deleteEntryByKey(LocalLibraryState.mediaKey(isAnime, id))
    }

    suspend fun removeEntries(entries: Collection<Pair<Boolean, Int>>) {
        ensureMigrated()
        for ((isAnime, id) in entries) {
            dao.deleteEntryByKey(LocalLibraryState.mediaKey(isAnime, id))
        }
    }

    suspend fun getOrCreateCategory(rawName: String): CustomCategory? {
        ensureMigrated()
        val name = rawName.trim()
        if (name.isBlank()) return null
        val created = createCategory(name)
        if (created != null) return created
        return dao.getCustomCategories()
            .firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?.let { CustomCategory(id = it.id, name = it.name) }
    }

    suspend fun createCategory(rawName: String): CustomCategory? {
        ensureMigrated()
        val name = rawName.trim()
        if (name.isBlank()) return null
        val existing = dao.getCustomCategories()
        if (existing.any { it.name.equals(name, ignoreCase = true) }) {
            return null
        }
        val cat = CustomCategory(id = UUID.randomUUID().toString().take(8), name = name)
        val nextSortOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val catKey = LocalLibraryState.customKey(cat.id)
        val currentOrder = normalizedOrderKeys(
            rawOrder = dao.getCategoryOrder().map { it.categoryKey },
            validCustomKeys = (existing.map { LocalLibraryState.customKey(it.id) } + catKey).toSet(),
        )
        val baseOrder = currentOrder.filter { it != LocalLibraryState.KEY_ALL && it != catKey }.toMutableList()
        val insertIdx = if (baseOrder.firstOrNull() == LocalLibraryState.KEY_CURRENT) 1 else baseOrder.size
        baseOrder.add(insertIdx.coerceAtMost(baseOrder.size), catKey)
        baseOrder.add(LocalLibraryState.KEY_ALL)

        dao.createCustomCategoryAndOrder(
            category = CustomCategoryEntity(id = cat.id, name = cat.name, sortOrder = nextSortOrder),
            updatedOrder = baseOrder.mapIndexed { idx, k -> CategoryOrderEntity(categoryKey = k, position = idx) },
        )
        return cat
    }

    suspend fun renameCategory(id: String, rawName: String) {
        ensureMigrated()
        val name = rawName.trim()
        if (name.isBlank()) return
        dao.renameCustomCategory(id, name)
    }

    suspend fun deleteCategory(id: String) {
        ensureMigrated()
        val remainingCategories = dao.getCustomCategories().filterNot { it.id == id }
        val customKey = LocalLibraryState.customKey(id)
        val validCustomKeys = remainingCategories.mapTo(linkedSetOf()) { LocalLibraryState.customKey(it.id) }
        val updatedOrder = normalizedOrderKeys(
            rawOrder = dao.getCategoryOrder().map { it.categoryKey }.filterNot { it == customKey },
            validCustomKeys = validCustomKeys,
        )
        dao.deleteCustomCategoryAndOrder(
            id = id,
            updatedOrder = updatedOrder.mapIndexed { idx, k -> CategoryOrderEntity(categoryKey = k, position = idx) },
        )
    }

    suspend fun moveCategory(key: String, delta: Int) {
        ensureMigrated()
        if (key == LocalLibraryState.KEY_ALL) return
        val validCustomKeys = dao.getCustomCategories().mapTo(linkedSetOf()) { LocalLibraryState.customKey(it.id) }
        val current = normalizedOrderKeys(
            rawOrder = dao.getCategoryOrder().map { it.categoryKey },
            validCustomKeys = validCustomKeys,
        )
        val movable = current.filter { it != LocalLibraryState.KEY_ALL }.toMutableList()
        val idx = movable.indexOf(key)
        if (idx < 0) return
        val targetIdx = (idx + delta).coerceIn(0, movable.lastIndex)
        if (idx == targetIdx) return
        val moved = movable.removeAt(idx)
        movable.add(targetIdx, moved)
        movable.add(LocalLibraryState.KEY_ALL)
        dao.replaceCategoryOrder(
            movable.mapIndexed { pos, k -> CategoryOrderEntity(categoryKey = k, position = pos) },
        )
    }

    suspend fun resetCategoryOrder() {
        ensureMigrated()
        val customKeys = dao.getCustomCategories().map { LocalLibraryState.customKey(it.id) }
        val reset = listOf(LocalLibraryState.KEY_CURRENT) +
            customKeys +
            listOf(
                LocalLibraryState.KEY_COMPLETED,
                LocalLibraryState.KEY_PAUSED,
                LocalLibraryState.KEY_PLANNING,
                LocalLibraryState.KEY_ALL,
            )
        dao.replaceCategoryOrder(
            reset.mapIndexed { pos, k -> CategoryOrderEntity(categoryKey = k, position = pos) },
        )
    }

    internal suspend fun ensureMigrated() {
        if (initialized) return
        migrationMutex.withLock {
            if (initialized) return
            if (!migrationPrefs.getBoolean(KEY_MIGRATED_V1, false)) {
                val legacy = loadLegacyState()
                if (legacy != null) {
                    val norm = legacy.normalized()
                    val catEntities = norm.customCategories.mapIndexed { idx, cat ->
                        CustomCategoryEntity(id = cat.id, name = cat.name, sortOrder = idx)
                    }
                    val validCatIds = catEntities.mapTo(HashSet()) { it.id }
                    val entryEntities = mutableListOf<LibraryEntryEntity>()
                    val crossRefs = mutableListOf<LibraryEntryCategoryCrossRef>()
                    norm.entries.forEach { (key, entry) ->
                        entryEntities += entry.toEntity(key)
                        entry.categoryIds
                            .filter { it in validCatIds }
                            .forEach { cid ->
                                crossRefs += LibraryEntryCategoryCrossRef(entryKey = key, categoryId = cid)
                            }
                    }
                    val orderEntities = norm.categoryOrder.mapIndexed { idx, k ->
                        CategoryOrderEntity(categoryKey = k, position = idx)
                    }
                    dao.migrateFromLegacyState(
                        categories = catEntities,
                        entries = entryEntities,
                        crossRefs = crossRefs,
                        order = orderEntities,
                    )
                } else if (dao.getCategoryOrder().isEmpty()) {
                    dao.replaceCategoryOrder(
                        LocalLibraryState.DEFAULT_CATEGORY_ORDER.mapIndexed { idx, k ->
                            CategoryOrderEntity(categoryKey = k, position = idx)
                        },
                    )
                }
                migrationPrefs.edit { putBoolean(KEY_MIGRATED_V1, true) }
            } else if (dao.getCategoryOrder().isEmpty()) {
                dao.replaceCategoryOrder(
                    LocalLibraryState.DEFAULT_CATEGORY_ORDER.mapIndexed { idx, k ->
                        CategoryOrderEntity(categoryKey = k, position = idx)
                    },
                )
            }
            initialized = true
        }
    }

    private suspend fun loadLegacyState(): LocalLibraryState? {
        legacyStateLoader?.let { return it() }
        val legacyKey = stringPreferencesKey("local_library_state_v1")
        val raw = context.legacyLocalLibraryDataStore.data.first()[legacyKey] ?: return null
        return json.decodeFromString<LocalLibraryState>(raw)
    }

    private fun assembleState(
        entries: List<LibraryEntryWithCategories>,
        categories: List<CustomCategoryEntity>,
        order: List<CategoryOrderEntity>,
    ): LocalLibraryState {
        val domainCategories = categories.map { CustomCategory(id = it.id, name = it.name) }
        val entryMap = linkedMapOf<String, LocalLibraryEntry>()
        entries.forEach { rel ->
            entryMap[rel.entry.entryKey] = rel.toDomainEntry()
        }
        val orderList = if (order.isEmpty()) {
            LocalLibraryState.DEFAULT_CATEGORY_ORDER
        } else {
            order.sortedBy { it.position }.map { it.categoryKey }
        }
        return LocalLibraryState(
            entries = entryMap,
            customCategories = domainCategories,
            categoryOrder = orderList,
        ).normalized()
    }

    private fun LocalLibraryEntry.toEntity(entryKey: String): LibraryEntryEntity =
        LibraryEntryEntity(
            entryKey = entryKey,
            mediaId = media.id,
            isAnime = media.isAnime,
            title = media.mainName(),
            status = status,
            progress = progress,
            score = score,
            repeat = repeat,
            notes = notes,
            isFav = isFav,
            updatedAtMs = updatedAtMs,
            mediaJson = json.encodeToString(media),
            pendingTrackerSync = pendingTrackerSync,
            lastNotifiedNumber = lastNotifiedNumber,
        )

    private fun LibraryEntryWithCategories.toDomainEntry(): LocalLibraryEntry {
        val decodedMedia = runCatching {
            json.decodeFromString<Media>(entry.mediaJson)
        }.getOrNull() ?: Media(
            id = entry.mediaId,
            name = entry.title,
            userPreferredName = entry.title,
            userStatus = entry.status,
            userProgress = entry.progress,
            userScore = entry.score,
            userRepeat = entry.repeat,
            notes = entry.notes,
            isFav = entry.isFav,
        )
        return LocalLibraryEntry(
            media = decodedMedia,
            status = entry.status,
            progress = entry.progress,
            score = entry.score,
            repeat = entry.repeat,
            notes = entry.notes,
            isFav = entry.isFav,
            categoryIds = categories.mapTo(linkedSetOf()) { it.id },
            updatedAtMs = entry.updatedAtMs,
            pendingTrackerSync = entry.pendingTrackerSync,
            lastNotifiedNumber = entry.lastNotifiedNumber,
        )
    }

    companion object {
        private const val MIGRATION_PREFS = "shenryu_room_migration"
        private const val KEY_MIGRATED_V1 = "local_library_v1_migrated"

        fun resolveTabs(state: LocalLibraryState): List<ResolvedLibraryTab> {
            val catById = state.customCategories.associateBy { it.id }
            val result = mutableListOf<ResolvedLibraryTab>()
            val seen = mutableSetOf<String>()
            val normalizedOrder = state.normalized().categoryOrder
            for (key in normalizedOrder) {
                if (!seen.add(key)) continue
                when {
                    key == LocalLibraryState.KEY_ALL -> continue // always added last
                    key == LocalLibraryState.KEY_CURRENT -> result += ResolvedLibraryTab(key, "Current", false)
                    key == LocalLibraryState.KEY_COMPLETED -> result += ResolvedLibraryTab(key, "Completed", false)
                    key == LocalLibraryState.KEY_PAUSED -> result += ResolvedLibraryTab(key, "Paused", false)
                    key == LocalLibraryState.KEY_PLANNING -> result += ResolvedLibraryTab(key, "Plan", false)
                    key.startsWith(LocalLibraryState.CUSTOM_PREFIX) -> {
                        val id = key.removePrefix(LocalLibraryState.CUSTOM_PREFIX)
                        val cat = catById[id] ?: continue
                        result += ResolvedLibraryTab(key, cat.name, true, categoryId = cat.id)
                    }
                }
            }
            result += ResolvedLibraryTab(LocalLibraryState.KEY_ALL, "All", false)
            return result
        }
    }
}

private fun normalizedOrderKeys(
    rawOrder: List<String>,
    validCustomKeys: Set<String>,
): List<String> {
    val requiredBuiltins = listOf(
        LocalLibraryState.KEY_CURRENT,
        LocalLibraryState.KEY_COMPLETED,
        LocalLibraryState.KEY_PAUSED,
        LocalLibraryState.KEY_PLANNING,
    )
    val ordered = mutableListOf<String>()
    val seen = mutableSetOf<String>()
    for (k in rawOrder) {
        if (k == LocalLibraryState.KEY_ALL) continue
        if ((k in requiredBuiltins || k in validCustomKeys) && seen.add(k)) {
            ordered += k
        }
    }
    for (b in requiredBuiltins) {
        if (seen.add(b)) ordered += b
    }
    for (c in validCustomKeys) {
        if (seen.add(c)) ordered += c
    }
    ordered += LocalLibraryState.KEY_ALL
    return ordered
}

private fun LocalLibraryState.normalized(): LocalLibraryState {
    val validCustomKeys = customCategories.mapTo(linkedSetOf()) { LocalLibraryState.customKey(it.id) }
    return copy(categoryOrder = normalizedOrderKeys(categoryOrder, validCustomKeys))
}
