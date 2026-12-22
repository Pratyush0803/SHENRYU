package app.shenryu.parsers.anime.extractors

import androidx.core.net.toUri

import android.net.Uri
import app.shenryu.core.model.FileUrl
import app.shenryu.core.model.Video
import app.shenryu.core.model.VideoContainer
import app.shenryu.core.model.VideoServer
import app.shenryu.core.model.VideoType
import app.shenryu.core.network.HttpClient
import app.shenryu.parsers.anime.VideoExtractor
import app.shenryu.parsers.base.JsUnpacker
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable

private val packedRegex = Regex("""eval\(function\(p,a,c,k,e,.*\)\)""")

private fun unpackIfPacked(html: String): String {
    val packed = packedRegex.find(html)?.value ?: return html
    return JsUnpacker(packed).unpack() ?: html
}

private fun String.between(start: String, end: String): String? {
    val s = indexOf(start)
    if (s < 0) return null
    val after = s + start.length
    val e = indexOf(end, after)
    if (e < 0) return null
    return substring(after, e)
}

class ALions(httpClient: HttpClient, override val server: VideoServer) : VideoExtractor(httpClient) {
    override suspend fun extract(): VideoContainer {
        val html = httpClient.get(server.embed.url).document().html()
        val script = Regex("""<script type="text/javascript">(eval.+)\n</script>""").find(html)?.groupValues?.get(1)
            ?: return VideoContainer(server.name)
        val unpacked = JsUnpacker(script).unpack() ?: return VideoContainer(server.name)
        val url = Regex("""file:"([^"]+)"}""").find(unpacked)?.groupValues?.get(1)
            ?: return VideoContainer(server.name)
        return VideoContainer(server.name, listOf(Video(null, VideoType.M3U8, FileUrl(url))))
    }
}

class AWish(httpClient: HttpClient, override val server: VideoServer) : VideoExtractor(httpClient) {
    override suspend fun extract(): VideoContainer {
        val html = httpClient.get(server.embed.url).document().html()
        val url = Regex("""file:"([^"]+)"}""").find(html)?.groupValues?.get(1)
            ?: return VideoContainer(server.name)
        return VideoContainer(server.name, listOf(Video(null, VideoType.M3U8, FileUrl(url))))
    }
}

class DoodStream(httpClient: HttpClient, override val server: VideoServer) : VideoExtractor(httpClient) {
    override suspend fun extract(): VideoContainer {
        val host = server.embed.url.toUri().host ?: return VideoContainer(server.name)
        val domain = "https://$host"
        val res = httpClient.get(server.embed.url).text
        val hash = res.between("/pass_md5/", "'") ?: return VideoContainer(server.name)
        val token = res.between("token=", "&") ?: return VideoContainer(server.name)
        val url = httpClient.get("$domain/pass_md5/$hash", referer = domain).text
        val fileUrl = FileUrl("$url?token=$token&expiry=${System.currentTimeMillis()}", mapOf("referer" to domain))
        return VideoContainer(
            server.name,
            listOf(Video(null, VideoType.CONTAINER, fileUrl, getSizeBytes(fileUrl.url, fileUrl.headers))),
        )
    }
}

class FileMoon(httpClient: HttpClient, override val server: VideoServer) : VideoExtractor(httpClient) {
    override suspend fun extract(): VideoContainer {
        val page = httpClient.get(server.embed.url).text
        val unpacked = unpackIfPacked(page)
        val link = Regex("""file:"(.+?)"""").find(unpacked)?.groupValues?.lastOrNull()
            ?: return VideoContainer(server.name)
        val headers = mapOf("Referer" to server.embed.url)
        return VideoContainer(
            server.name,
            listOf(Video(null, VideoType.M3U8, FileUrl(link, headers), getSizeBytes(link, headers))),
        )
    }
}

class FPlayer(httpClient: HttpClient, override val server: VideoServer) : VideoExtractor(httpClient) {
    @Serializable
    private data class Item(val file: String, val label: String)

    @Serializable
    private data class Response(val success: Boolean, val data: List<Item>? = null)

    override suspend fun extract(): VideoContainer {
        val apiLink = server.embed.url.replace("/v/", "/api/source/")
        val json = runCatching {
            httpClient.post(apiLink, referer = server.embed.url).parsed<Response>(httpClient.json)
        }.getOrNull() ?: return VideoContainer(server.name)
        if (!json.success) return VideoContainer(server.name)

        val videos = coroutineScope {
            json.data.orEmpty().map { item ->
                async {
                    Video(
                        quality = item.label.replace("p", "").toIntOrNull(),
                        format = VideoType.CONTAINER,
                        file = FileUrl(item.file),
                        size = getSizeBytes(item.file),
                    )
                }
            }.awaitAll()
        }
        return VideoContainer(server.name, videos)
    }
}

class MixDrop(httpClient: HttpClient, override val server: VideoServer) : VideoExtractor(httpClient) {
    override suspend fun extract(): VideoContainer {
        val page = httpClient.get(server.embed.url).text
        val unpacked = unpackIfPacked(page)
        val raw = Regex("""wurl.*?=.*?"(.*?)";""").find(unpacked)?.groupValues?.lastOrNull()
            ?: return VideoContainer(server.name)
        val link = if (raw.startsWith("//")) "https:$raw" else raw
        val headers = mapOf("Referer" to server.embed.url)
        return VideoContainer(
            server.name,
            listOf(Video(null, VideoType.CONTAINER, FileUrl(link, headers), getSizeBytes(link, headers))),
        )
    }
}

class Mp4Upload(httpClient: HttpClient, override val server: VideoServer) : VideoExtractor(httpClient) {
    override suspend fun extract(): VideoContainer {
        val link = httpClient.get(server.embed.url).document()
            .select("script").html()
            .substringAfter("src: \"", "")
            .substringBefore("\"", "")
        if (link.isBlank()) return VideoContainer(server.name)
        val host = link.substringAfter("https://").substringBefore("/")
        val headers = mapOf("host" to host)
        return VideoContainer(
            server.name,
            listOf(Video(null, VideoType.CONTAINER, FileUrl(link, headers), getSizeBytes(link, headers))),
        )
    }
}

class OkRu(httpClient: HttpClient, override val server: VideoServer) : VideoExtractor(httpClient) {
    override suspend fun extract(): VideoContainer {
        val html = httpClient.get(server.embed.url).document().html()
        val match = Regex("""https://vd\d+\.mycdn\.me/e[^\\]+""").find(html)
            ?: return VideoContainer(server.name)
        val videos = buildList {
            add(Video(null, VideoType.M3U8, FileUrl(match.value)))
            match.next()?.value?.let { add(Video(null, VideoType.DASH, FileUrl(it))) }
        }
        return VideoContainer(server.name, videos)
    }
}

class StreamTape(httpClient: HttpClient, override val server: VideoServer) : VideoExtractor(httpClient) {
    private val linkRegex = Regex("""'robotlink'\)\.innerHTML = '(.+?)'\+ \('(.+?)'\)""")

    override suspend fun extract(): VideoContainer {
        val text = httpClient.get(server.embed.url.replace("tape.com", "adblocker.xyz")).text
        val match = linkRegex.find(text) ?: return VideoContainer(server.name)
        val extracted = "https:${match.groupValues[1]}${match.groupValues[2].drop(3)}"
        return VideoContainer(
            server.name,
            listOf(Video(null, VideoType.CONTAINER, FileUrl(extracted), getSizeBytes(extracted))),
        )
    }
}

class VidStreaming(httpClient: HttpClient, override val server: VideoServer) : VideoExtractor(httpClient) {
    override suspend fun extract(): VideoContainer {
        if (server.embed.url.contains("srcd")) {
            val link = httpClient.get(server.embed.url).text.between("\"file\": '", "',")
                ?: return VideoContainer(server.name)
            return VideoContainer(server.name, listOf(Video(null, VideoType.M3U8, FileUrl(link))))
        }
        val iframeUrl = httpClient.get(server.embed.url).document().select("iframe").attr("src")
        if (iframeUrl.isBlank()) return VideoContainer(server.name)
        return if (iframeUrl.contains("filemoon")) {
            FileMoon(httpClient, VideoServer("FileMoon", FileUrl(iframeUrl))).extract().copy(serverName = server.name)
        } else {
            GogoCDN(httpClient, VideoServer("GogoCDN", FileUrl(iframeUrl))).extract().copy(serverName = server.name)
        }
    }
}
