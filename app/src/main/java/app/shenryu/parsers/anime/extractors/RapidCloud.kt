package app.shenryu.parsers.anime.extractors

import androidx.core.net.toUri

import android.net.Uri
import android.util.Base64
import app.shenryu.core.model.FileUrl
import app.shenryu.core.model.Subtitle
import app.shenryu.core.model.Video
import app.shenryu.core.model.VideoContainer
import app.shenryu.core.model.VideoServer
import app.shenryu.core.model.VideoType
import app.shenryu.core.network.HttpClient
import app.shenryu.parsers.anime.VideoExtractor
import kotlinx.serialization.Serializable
import org.json.JSONArray
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class RapidCloud(httpClient: HttpClient, override val server: VideoServer) : VideoExtractor(httpClient) {

    @Serializable
    private data class SourceResponse(
        val encrypted: Boolean? = null,
        val sources: List<Track>? = null,
        val sourcesBackup: List<Track>? = null,
        val tracks: List<Track>? = null,
    ) {
        @Serializable
        data class Encrypted(
            val sources: String? = null,
            val tracks: List<Track>? = null,
            val encrypted: Boolean? = null,
        )

        @Serializable
        data class Track(
            val file: String? = null,
            val label: String? = null,
            val kind: String? = null,
        )
    }

    override suspend fun extract(): VideoContainer {
        val videos = mutableListOf<Video>()
        val subtitles = mutableListOf<Subtitle>()
        val keyCoords = fetchDecryptKeyCoords()
        if (keyCoords.isEmpty()) return VideoContainer(server.name)

        val embedUri = server.embed.url.toUri()
        val id = embedUri.path?.substringAfterLast("/") ?: return VideoContainer(server.name)
        val jsonLink = "https://${embedUri.host}/ajax/embed-6-v2/getSources?id=$id"
        val res = httpClient.get(jsonLink)

        val sourceObject = if (res.text.contains("encrypted")) {
            val encryptedMap = runCatching { httpClient.json.decodeFromString<SourceResponse.Encrypted>(res.text) }.getOrNull()
            val rawSources = encryptedMap?.sources
            if (rawSources == null || encryptedMap.encrypted == false) {
                runCatching { httpClient.json.decodeFromString<SourceResponse>(res.text) }.getOrNull()
            } else {
                val chars = rawSources.split("").toMutableList()
                val keyBuilder = StringBuilder()
                for (pair in keyCoords) {
                    for (i in (pair[0] + 1) until (pair[1] + 1)) {
                        if (i in chars.indices) {
                            keyBuilder.append(chars[i])
                            chars[i] = ""
                        }
                    }
                }
                val decryptedJson = decrypt(chars.joinToString(""), keyBuilder.toString())
                val tracks = runCatching {
                    httpClient.json.decodeFromString<List<SourceResponse.Track>>(decryptedJson)
                }.getOrNull()
                SourceResponse(sources = tracks, tracks = encryptedMap.tracks)
            }
        } else {
            runCatching { httpClient.json.decodeFromString<SourceResponse>(res.text) }.getOrNull()
        }

        sourceObject?.sources.orEmpty().forEach { t ->
            t.file?.let { videos.add(Video(0, VideoType.M3U8, FileUrl(it))) }
        }
        sourceObject?.sourcesBackup.orEmpty().forEach { t ->
            t.file?.let { videos.add(Video(0, VideoType.M3U8, FileUrl(it), extraNote = "Backup")) }
        }
        sourceObject?.tracks.orEmpty().forEach { t ->
            if (t.kind == "captions" && t.label != null && t.file != null) {
                subtitles.add(Subtitle(t.label, FileUrl(t.file)))
            }
        }
        return VideoContainer(server.name, videos, subtitles)
    }

    private suspend fun fetchDecryptKeyCoords(): List<List<Int>> {
        val text = runCatching {
            httpClient.get("https://raw.githubusercontent.com/enimax-anime/key/e0/key.txt").text
        }.getOrNull() ?: return emptyList()
        return runCatching {
            val arr = JSONArray(text)
            List(arr.length()) { i ->
                val inner = arr.getJSONArray(i)
                List(inner.length()) { j -> inner.getInt(j) }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private fun md5(input: ByteArray): ByteArray = MessageDigest.getInstance("MD5").digest(input)

        private fun generateKey(salt: ByteArray, secret: ByteArray): ByteArray {
            var key = md5(secret + salt)
            var currentKey = key
            while (currentKey.size < 48) {
                key = md5(key + secret + salt)
                currentKey += key
            }
            return currentKey
        }

        private fun decrypt(input: String, secret: String): String {
            val raw = Base64.decode(input, Base64.DEFAULT)
            val salt = raw.copyOfRange(8, 16)
            val key = generateKey(salt, secret.toByteArray())
            val encrypted = raw.copyOfRange(16, raw.size)
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key.copyOfRange(0, 32), "AES"),
                IvParameterSpec(key.copyOfRange(32, key.size)),
            )
            return String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
        }
    }
}
