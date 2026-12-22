package app.shenryu.parsers.anime.extractors

import androidx.core.net.toUri

import android.net.Uri
import android.util.Base64
import app.shenryu.core.model.FileUrl
import app.shenryu.core.model.Video
import app.shenryu.core.model.VideoContainer
import app.shenryu.core.model.VideoServer
import app.shenryu.core.model.VideoType
import app.shenryu.core.network.HttpClient
import app.shenryu.parsers.anime.VideoExtractor
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class GogoCDN(httpClient: HttpClient, override val server: VideoServer) : VideoExtractor(httpClient) {

    @Serializable
    private data class SourceResponse(
        @SerialName("source") val source: List<Source>? = null,
        @SerialName("source_bk") val sourceBk: List<Source>? = null,
    ) {
        @Serializable
        data class Source(
            @SerialName("file") val file: String? = null,
            @SerialName("label") val label: String? = null,
            @SerialName("type") val type: String? = null,
        )
    }

    override suspend fun extract(): VideoContainer {
        val url = server.embed.url
        val hostHeader = server.embed.headers["referer"]
        val doc = httpClient.get(url).document()
        val dataVal = doc.select("script[data-name=\"episode\"]").attr("data-value")
        if (dataVal.isBlank()) return VideoContainer(server.name)

        val decrypted = cryptoHandler(dataVal, keys.key, keys.iv, encrypt = false)?.replace("\t", "")
            ?: return VideoContainer(server.name)
        val id = decrypted.substringBefore("&")
        val end = decrypted.substringAfter(id)
        val encryptedId = cryptoHandler(id, keys.key, keys.iv, encrypt = true)
            ?: return VideoContainer(server.name)

        val host = url.toUri().host ?: return VideoContainer(server.name)
        val encryptedUrl = "https://$host/encrypt-ajax.php?id=$encryptedId$end&alias=$id"
        val resText = httpClient.get(
            url = encryptedUrl,
            headers = mapOf("X-Requested-With" to "XMLHttpRequest"),
            referer = hostHeader,
        ).text

        val start = resText.indexOf("""{"data":"""")
        val payload = if (start >= 0) resText.substring(start + 9).substringBefore("\"}") else return VideoContainer(server.name)
        val jumbled = cryptoHandler(payload, keys.secondKey, keys.iv, encrypt = false)
            ?.replace("""o"<P{#meme":""", """e":[{"file":""")
            ?: return VideoContainer(server.name)

        val trimmed = jumbled.substring(0, (jumbled.lastIndexOf('}') + 1).coerceAtLeast(0))
        val parsed = runCatching { httpClient.json.decodeFromString<SourceResponse>(trimmed) }.getOrNull()
            ?: return VideoContainer(server.name)

        suspend fun mapSource(src: SourceResponse.Source, backup: Boolean): Video? {
            val label = src.label?.lowercase() ?: return null
            val fileUrl = FileUrl(src.file ?: return null, mapOf("referer" to url))
            return if (label != "auto p" && label != "hls p") {
                Video(
                    quality = label.replace(" ", "").replace("p", "").toIntOrNull(),
                    format = VideoType.CONTAINER,
                    file = fileUrl,
                    size = if (!backup) getSizeBytes(fileUrl.url, fileUrl.headers) else null,
                    extraNote = if (backup) "Backup" else null,
                )
            } else {
                Video(null, VideoType.M3U8, fileUrl, null, if (backup) "Backup" else null)
            }
        }

        val videos = coroutineScope {
            val main = parsed.source.orEmpty().map { async { mapSource(it, false) } }
            val bk = parsed.sourceBk.orEmpty().map { async { mapSource(it, true) } }
            (main + bk).awaitAll().filterNotNull()
        }
        return VideoContainer(server.name, videos)
    }

    private data class Keys(val key: String, val secondKey: String, val iv: String)

    companion object {
        private val keys = Keys(
            key = "37911490979715163134003223491201",
            secondKey = "54674138327930866480207815084989",
            iv = "3134003223491201",
        )

        private fun cryptoHandler(input: String, key: String, iv: String, encrypt: Boolean): String? = runCatching {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            val secretKey = SecretKeySpec(key.toByteArray(), "AES")
            val ivSpec = IvParameterSpec(iv.toByteArray())
            if (encrypt) {
                cipher.init(Cipher.ENCRYPT_MODE, secretKey, ivSpec)
                Base64.encodeToString(cipher.doFinal(input.toByteArray()), Base64.NO_WRAP)
            } else {
                cipher.init(Cipher.DECRYPT_MODE, secretKey, ivSpec)
                String(cipher.doFinal(Base64.decode(input, Base64.NO_WRAP)))
            }
        }.getOrNull()
    }
}
