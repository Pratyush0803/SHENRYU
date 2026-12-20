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

    suspend inline fun <reified T> save(key: String, value: T) = withContext(Dispatchers.IO) {
        runCatching {
            val file = fileForKey(key)
            file.writeText(json.encodeToString(value))
        }
    }

    suspend inline fun <reified T> load(key: String): T? = withContext(Dispatchers.IO) {
        val file = fileForKey(key)
        if (!file.exists()) return@withContext null
        runCatching { json.decodeFromString<T>(file.readText()) }.getOrNull()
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
