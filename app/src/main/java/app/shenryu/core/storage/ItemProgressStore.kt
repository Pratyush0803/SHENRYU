package app.shenryu.core.storage

import app.shenryu.data.backup.BackupChapterEntry
import app.shenryu.data.backup.BackupEpisodeEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class MediaItemProgressRecord(
    val readUrls: Set<String> = emptySet(),
    val readNumbers: Set<String> = emptySet(),
    val unreadOverrideUrls: Set<String> = emptySet(),
    val unreadOverrideNumbers: Set<String> = emptySet(),
    val resumePositions: Map<String, Long> = emptyMap(),
)

class ItemProgressStore(
    private val cacheStore: ShowCacheStore,
) {
    private val mutex = Mutex()
    private val flows = ConcurrentHashMap<String, MutableStateFlow<MediaItemProgressRecord>>()

    private fun key(isAnime: Boolean, mediaId: Int): String = "item_progress_${isAnime}_$mediaId"

    fun observeRecord(isAnime: Boolean, mediaId: Int): StateFlow<MediaItemProgressRecord> {
        val k = key(isAnime, mediaId)
        return flows.getOrPut(k) {
            MutableStateFlow(MediaItemProgressRecord())
        }.asStateFlow()
    }

    suspend fun getRecord(isAnime: Boolean, mediaId: Int): MediaItemProgressRecord = mutex.withLock {
        val k = key(isAnime, mediaId)
        val loaded = cacheStore.load<MediaItemProgressRecord>(k) ?: MediaItemProgressRecord()
        val flow = flows.getOrPut(k) { MutableStateFlow(loaded) }
        flow.value = loaded
        loaded
    }

    // Copy first so a failed Room transaction can be retried without losing the original.
    suspend fun copyHistory(anime: Boolean, from: Int, to: Int) = mutex.withLock {
        val old = cacheStore.load<MediaItemProgressRecord>(key(anime, from)) ?: return@withLock
        val k = key(anime, to)
        val current = cacheStore.load<MediaItemProgressRecord>(k) ?: MediaItemProgressRecord()
        val merged = MediaItemProgressRecord(
            readUrls = old.readUrls + current.readUrls,
            readNumbers = old.readNumbers + current.readNumbers,
            unreadOverrideUrls = (old.unreadOverrideUrls - current.readUrls) + current.unreadOverrideUrls,
            unreadOverrideNumbers = (old.unreadOverrideNumbers - current.readNumbers) + current.unreadOverrideNumbers,
            resumePositions = old.resumePositions + current.resumePositions,
        )
        cacheStore.save(k, merged).getOrThrow()
        flows.getOrPut(k) { MutableStateFlow(merged) }.value = merged
    }

    suspend fun saveResume(anime: Boolean, id: Int, link: String, number: String, position: Long): Boolean = mutex.withLock {
        val k = key(anime, id)
        val current = cacheStore.load<MediaItemProgressRecord>(k) ?: MediaItemProgressRecord()
        val item = normalizeUrlKey(link).ifBlank { normalizeNumberKey(number) }
        if (item.isEmpty()) return@withLock false
        val next = current.copy(resumePositions = current.resumePositions + (item to position.coerceAtLeast(0)))
        if (cacheStore.save(k, next).isFailure) return@withLock false
        flows.getOrPut(k) { MutableStateFlow(next) }.value = next
        true
    }

    suspend fun setItemsCompleted(
        isAnime: Boolean,
        mediaId: Int,
        items: List<Pair<String, String>>,
        completed: Boolean,
    ): MediaItemProgressRecord = mutex.withLock {
        val k = key(isAnime, mediaId)
        val current = cacheStore.load<MediaItemProgressRecord>(k) ?: MediaItemProgressRecord()
        val readUrls = current.readUrls.toMutableSet()
        val readNumbers = current.readNumbers.toMutableSet()
        val unreadUrls = current.unreadOverrideUrls.toMutableSet()
        val unreadNumbers = current.unreadOverrideNumbers.toMutableSet()

        for ((rawLink, rawNum) in items) {
            val urlKey = normalizeUrlKey(rawLink)
            val numKey = normalizeNumberKey(rawNum)
            if (completed) {
                if (urlKey.isNotEmpty()) {
                    readUrls.add(urlKey)
                    unreadUrls.remove(urlKey)
                }
                if (numKey.isNotEmpty()) {
                    readNumbers.add(numKey)
                    unreadNumbers.remove(numKey)
                }
            } else {
                if (urlKey.isNotEmpty()) {
                    readUrls.remove(urlKey)
                    unreadUrls.add(urlKey)
                }
                if (numKey.isNotEmpty()) {
                    readNumbers.remove(numKey)
                    unreadNumbers.add(numKey)
                }
            }
        }

        val updated = current.copy(
            readUrls = readUrls,
            readNumbers = readNumbers,
            unreadOverrideUrls = unreadUrls,
            unreadOverrideNumbers = unreadNumbers,
        )
        cacheStore.save(k, updated).getOrElse { return@withLock current }
        flows.getOrPut(k) { MutableStateFlow(updated) }.value = updated
        updated
    }

    suspend fun importBackupChapters(mediaId: Int, chapters: List<BackupChapterEntry>) {
        if (chapters.isEmpty()) return
        val mapped = chapters.map { ch ->
            BackupProgressItem(
                url = ch.url,
                number = ch.chapterNumber,
                completed = ch.read,
                resumePosition = ch.lastPageRead,
            )
        }
        importBackupItems(isAnime = false, mediaId = mediaId, items = mapped)
    }

    suspend fun importBackupEpisodes(mediaId: Int, episodes: List<BackupEpisodeEntry>) {
        if (episodes.isEmpty()) return
        val mapped = episodes.map { ep ->
            BackupProgressItem(
                url = ep.url,
                number = ep.episodeNumber,
                completed = ep.seen,
                resumePosition = ep.lastSecondSeen,
            )
        }
        importBackupItems(isAnime = true, mediaId = mediaId, items = mapped)
    }

    private data class BackupProgressItem(
        val url: String,
        val number: Float,
        val completed: Boolean,
        val resumePosition: Long,
    )

    private suspend fun importBackupItems(
        isAnime: Boolean,
        mediaId: Int,
        items: List<BackupProgressItem>,
    ) = mutex.withLock {
        val k = key(isAnime, mediaId)
        val current = cacheStore.load<MediaItemProgressRecord>(k) ?: MediaItemProgressRecord()
        val readUrls = current.readUrls.toMutableSet()
        val readNumbers = current.readNumbers.toMutableSet()
        val unreadUrls = current.unreadOverrideUrls.toMutableSet()
        val unreadNumbers = current.unreadOverrideNumbers.toMutableSet()
        val resumePositions = current.resumePositions.toMutableMap()

        val completedNumsInArchive = mutableSetOf<String>()
        for (item in items) {
            val urlKey = normalizeUrlKey(item.url)
            val numKey = normalizeNumberKey(item.number)
            if (item.completed) {
                if (urlKey.isNotEmpty()) {
                    readUrls.add(urlKey)
                    unreadUrls.remove(urlKey)
                }
                if (numKey.isNotEmpty()) {
                    readNumbers.add(numKey)
                    unreadNumbers.remove(numKey)
                    completedNumsInArchive.add(numKey)
                }
            }
            if (item.resumePosition > 0L) {
                if (urlKey.isNotEmpty()) resumePositions.putIfAbsent(urlKey, item.resumePosition)
                else if (numKey.isNotEmpty()) resumePositions.putIfAbsent(numKey, item.resumePosition)
            }
        }

        for (item in items) {
            if (item.completed) continue
            val urlKey = normalizeUrlKey(item.url)
            val numKey = normalizeNumberKey(item.number)
            if (urlKey.isNotEmpty() && urlKey !in readUrls) {
                unreadUrls.add(urlKey)
            }
            if (numKey.isNotEmpty() && numKey !in completedNumsInArchive && numKey !in readNumbers) {
                unreadNumbers.add(numKey)
            }
        }

        val updated = MediaItemProgressRecord(
            readUrls = readUrls,
            readNumbers = readNumbers,
            unreadOverrideUrls = unreadUrls,
            unreadOverrideNumbers = unreadNumbers,
            resumePositions = resumePositions,
        )
        cacheStore.save(k, updated).getOrThrow()
        flows.getOrPut(k) { MutableStateFlow(updated) }.value = updated
    }

    companion object {
        fun normalizeUrlKey(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return ""
            val pathPart = if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                runCatching {
                    val uri = URI(trimmed)
                    buildString {
                        append(uri.rawPath ?: "")
                        if (!uri.rawQuery.isNullOrBlank()) {
                            append('?').append(uri.rawQuery)
                        }
                    }
                }.getOrDefault(trimmed)
            } else {
                trimmed
            }
            return pathPart.trimEnd('/').lowercase()
        }

        fun normalizeNumberKey(rawNumber: String): String {
            val trimmed = rawNumber.trim()
            if (trimmed.isEmpty()) return ""
            val f = trimmed.toFloatOrNull() ?: return trimmed.lowercase()
            return normalizeNumberKey(f)
        }

        fun normalizeNumberKey(number: Float): String {
            if (number.isNaN() || number < 0f) return ""
            return if (number % 1f == 0f) number.toInt().toString() else number.toString()
        }

        fun isCompleted(
            record: MediaItemProgressRecord,
            link: String,
            number: String,
            fallbackProgress: Int?,
        ): Boolean {
            val urlKey = normalizeUrlKey(link)
            val numKey = normalizeNumberKey(number)

            if (urlKey.isNotEmpty() && urlKey in record.unreadOverrideUrls) return false
            if (urlKey.isNotEmpty() && urlKey in record.readUrls) return true
            if (numKey.isNotEmpty() && numKey in record.unreadOverrideNumbers) return false
            if (numKey.isNotEmpty() && numKey in record.readNumbers) return true

            val value = number.toFloatOrNull() ?: return false
            return value > 0f && value % 1f == 0f && (fallbackProgress ?: 0) >= value
        }

        fun getResumePosition(
            record: MediaItemProgressRecord,
            link: String,
            number: String,
        ): Long {
            val urlKey = normalizeUrlKey(link)
            if (urlKey.isNotEmpty()) {
                record.resumePositions[urlKey]?.let { return it }
            }
            val numKey = normalizeNumberKey(number)
            if (numKey.isNotEmpty()) {
                record.resumePositions[numKey]?.let { return it }
            }
            return 0L
        }

        fun computeHighestCompletedNumber(
            items: List<Pair<String, String>>,
            record: MediaItemProgressRecord,
            fallbackProgress: Int?,
        ): Int {
            return items.mapNotNull { (link, number) ->
                if (isCompleted(record, link, number, fallbackProgress)) {
                    number.toFloatOrNull()?.takeIf { it > 0 && it % 1f == 0f }?.toInt()
                } else {
                    null
                }
            }.maxOrNull() ?: 0
        }
    }
}
