package app.shenryu.parsers.anime

import androidx.core.net.toUri

import android.net.Uri
import app.shenryu.core.model.VideoServer
import app.shenryu.core.network.HttpClient
import app.shenryu.parsers.anime.extractors.ALions
import app.shenryu.parsers.anime.extractors.AWish
import app.shenryu.parsers.anime.extractors.DoodStream
import app.shenryu.parsers.anime.extractors.FileMoon
import app.shenryu.parsers.anime.extractors.FPlayer
import app.shenryu.parsers.anime.extractors.GogoCDN
import app.shenryu.parsers.anime.extractors.MixDrop
import app.shenryu.parsers.anime.extractors.Mp4Upload
import app.shenryu.parsers.anime.extractors.OkRu
import app.shenryu.parsers.anime.extractors.RapidCloud
import app.shenryu.parsers.anime.extractors.StreamTape
import app.shenryu.parsers.anime.extractors.VidStreaming

object AnimeExtractors {
    fun getExtractor(httpClient: HttpClient, server: VideoServer): VideoExtractor? {
        val rawHost = server.embed.url.toUri().host ?: return null
        val domain = rawHost.removePrefix("www.")
        return when {
            domain == "filemoon.to" || domain == "filemoon.sx" -> FileMoon(httpClient, server)
            domain == "rapid-cloud.co" -> RapidCloud(httpClient, server)
            domain == "streamtape.com" -> StreamTape(httpClient, server)
            domain == "vidstream.pro" -> VidStreaming(httpClient, server)
            domain == "mp4upload.com" -> Mp4Upload(httpClient, server)
            domain == "playtaku.net" || domain == "goone.pro" -> GogoCDN(httpClient, server)
            domain == "alions.pro" -> ALions(httpClient, server)
            domain == "awish.pro" -> AWish(httpClient, server)
            domain == "dood.wf" -> DoodStream(httpClient, server)
            domain == "ok.ru" -> OkRu(httpClient, server)
            domain.contains("mixdrop") -> MixDrop(httpClient, server)
            domain.contains("fembed") || domain.contains("fplayer") -> FPlayer(httpClient, server)
            else -> null
        }
    }
}
