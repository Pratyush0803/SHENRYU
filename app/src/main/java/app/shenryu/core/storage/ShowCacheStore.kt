package app.shenryu.core.storage

import android.content.Context
import app.shenryu.core.network.NetworkDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Lightweight JSON file cache for per-media selections, playback positions,
 * chapter reading positions, and extension trust metadata.
 */
class ShowCacheStore(
    private val context: Context,
    val json: Json = NetworkDefaults.json,
) {
    private val cacheDir = File(context.filesDir, "shenryu_state").apply { mkdirs() }

    @PublishedApi internal val ioLock = Any()

    suspend inline fun <reified T> save(key: String, value: T) = withContext(Dispatchers.IO) {
        runCatching {
            val file = fileForKey(key)
            val bytes = json.encodeToString(value).encodeToByteArray()
            synchronized(ioLock) {
                val atomic = androidx.core.util.AtomicFile(file)
                val stream = atomic.startWrite()
                try {
                    stream.write(bytes)
                    atomic.finishWrite(stream)
                } catch (error: Throwable) {
                    atomic.failWrite(stream)
                    throw error
                }
            }
        }
    }

    suspend inline fun <reified T> load(key: String): T? = withContext(Dispatchers.IO) {
        val file = fileForKey(key)
        runCatching {
            val bytes = synchronized(ioLock) { androidx.core.util.AtomicFile(file).readFully() }
            json.decodeFromString<T>(bytes.decodeToString())
        }.getOrNull()
    }

    suspend fun listKeysWithPrefix(prefix: String): List<String> = withContext(Dispatchers.IO) {
        val safePrefix = prefix.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        cacheDir.listFiles()
            ?.asSequence()
            ?.filter { it.isFile && it.name.startsWith(safePrefix) && it.name.endsWith(".json") }
            ?.map { it.name.removeSuffix(".json") }
            ?.toList()
            .orEmpty()
    }

    suspend fun remove(key: String) = withContext(Dispatchers.IO) {
        fileForKey(key).delete()
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    fun fileForKey(key: String): File {
        val safe = key.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(cacheDir, "$safe.json")
    }
}
