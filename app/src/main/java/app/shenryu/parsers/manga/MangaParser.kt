package app.shenryu.parsers.manga

import app.shenryu.core.model.MangaChapter
import app.shenryu.core.model.MangaImage
import app.shenryu.core.model.Media
import app.shenryu.core.model.ShowResponse
import app.shenryu.core.network.HttpClient
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.parsers.base.BaseParser

abstract class MangaParser(
    httpClient: HttpClient,
    cacheStore: ShowCacheStore,
) : BaseParser(httpClient, cacheStore) {

    abstract suspend fun loadChapters(mangaLink: String, extra: Map<String, String>?): List<MangaChapter>

    open suspend fun getLatestChapter(mangaLink: String, extra: Map<String, String>?, latest: Float): MangaChapter? {
        return loadChapters(mangaLink, extra)
            .maxByOrNull { it.number.toFloatOrNull() ?: 0f }
            ?.takeIf { latest < (it.number.toFloatOrNull() ?: 0.001f) }
    }

    abstract suspend fun loadImages(chapterLink: String): List<MangaImage>

    open suspend fun loadImages(chapter: MangaChapter): List<MangaImage> = loadImages(chapter.link)

    override suspend fun autoSearch(mediaObj: Media): ShowResponse? {
        var response = loadSavedShowResponse(mediaObj.id)
        if (response != null) {
            saveShowResponse(mediaObj.id, response, selected = true)
            return response
        }
        setUserText("Searching: ${mediaObj.mangaName()}")
        response = search(mediaObj.mangaName()).firstOrNull()
        if (response == null) {
            setUserText("Searching: ${mediaObj.nameRomaji}")
            response = search(mediaObj.nameRomaji).firstOrNull()
        }
        saveShowResponse(mediaObj.id, response)
        return response
    }
}
