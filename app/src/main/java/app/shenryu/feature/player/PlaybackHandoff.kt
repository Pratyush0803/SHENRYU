package app.shenryu.feature.player

import app.shenryu.core.model.Episode
import app.shenryu.core.model.MangaChapter
import app.shenryu.core.model.Media
import app.shenryu.core.model.VideoContainer

import android.content.Context
import android.content.Intent
import app.shenryu.core.network.NetworkDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
data class PlaybackSession(
    val media: Media,
    val episodes: List<Episode> = emptyList(),
    val episodeIndex: Int = 0,
    val containers: List<VideoContainer> = emptyList(),
    val containerIndex: Int = 0,
    val videoIndex: Int = 0,
    val chapters: List<MangaChapter> = emptyList(),
    val chapterIndex: Int = 0,
) {
    suspend fun open(context: Context, activity: Class<*>) {
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "sessions").apply { mkdirs() }
            dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86400000L }?.forEach { it.delete() }
            File.createTempFile("session", ".json", dir).apply {
                writeText(NetworkDefaults.json.encodeToString(serializer(), this@PlaybackSession))
            }
        }
        context.startActivity(Intent(context, activity).putExtra("session", file.name))
    }

    companion object {
        suspend fun read(context: Context, intent: Intent): PlaybackSession? = withContext(Dispatchers.IO) {
            val name = intent.getStringExtra("session") ?: return@withContext null
            if (!Regex("session-?[0-9]+[.]json").matches(name)) return@withContext null
            runCatching {
                val file = File(context.cacheDir, "sessions/$name")
                NetworkDefaults.json.decodeFromString(serializer(), file.readText())
            }.getOrNull()
        }
    }
}
