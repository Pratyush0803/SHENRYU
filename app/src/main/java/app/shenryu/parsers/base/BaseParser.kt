package app.shenryu.parsers.base

import android.graphics.drawable.Drawable
import app.shenryu.core.model.Media
import app.shenryu.core.model.ShowResponse
import app.shenryu.core.network.HttpClient
import app.shenryu.core.storage.ShowCacheStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLDecoder
import java.net.URLEncoder

abstract class BaseParser(
    protected val httpClient: HttpClient,
    protected val cacheStore: ShowCacheStore,
) {
    abstract val name: String
    abstract val saveName: String
    abstract val hostUrl: String
    open val isNSFW: Boolean = false
    open val language: String = "English"
    open val iconDrawable: Drawable? = null

    private val _statusMessage = MutableStateFlow("")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    protected fun setUserText(text: String) {
        _statusMessage.value = text
    }

    fun clearStatus() {
        _statusMessage.value = ""
    }

    open val supportsLatest: Boolean = false

    abstract suspend fun search(query: String): List<ShowResponse>

    open suspend fun loadPopular(page: Int): SourcePageResult {
        val items = if (page <= 1) search("") else emptyList()
        return SourcePageResult(items = items, hasNextPage = false)
    }

    open suspend fun loadLatest(page: Int): SourcePageResult =
        SourcePageResult(items = emptyList(), hasNextPage = false)

    open suspend fun searchPage(page: Int, query: String, useFilters: Boolean = false): SourcePageResult {
        val items = if (page <= 1) search(query) else emptyList()
        return SourcePageResult(items = items, hasNextPage = false)
    }

    open fun getFilterItems(): List<SourceFilterItem> = emptyList()

    open fun resetFilters() {}

    open suspend fun loadShowDetails(show: ShowResponse): SourceShowDetails? = null

    open suspend fun autoSearch(mediaObj: Media): ShowResponse? {
        var response = loadSavedShowResponse(mediaObj.id)
        if (response != null) {
            saveShowResponse(mediaObj.id, response, selected = true)
            return response
        }
        setUserText("Searching: ${mediaObj.mainName()}")
        response = search(mediaObj.mainName()).firstOrNull()
        if (response == null) {
            setUserText("Searching: ${mediaObj.nameRomaji}")
            response = search(mediaObj.nameRomaji).firstOrNull()
        }
        saveShowResponse(mediaObj.id, response)
        return response
    }

    open suspend fun loadSavedShowResponse(mediaId: Int): ShowResponse? =
        cacheStore.load("${saveName}_$mediaId")

    open suspend fun saveShowResponse(mediaId: Int, response: ShowResponse?, selected: Boolean = false) {
        if (response != null) {
            setUserText("${if (selected) "Selected" else "Found"}: ${response.name}")
            cacheStore.save("${saveName}_$mediaId", response)
        }
    }

    fun encode(input: String): String = URLEncoder.encode(input, "utf-8").replace("+", "%20")
    fun decode(input: String): String = URLDecoder.decode(input, "utf-8")

    val defaultImage: String = "https://s4.anilist.co/file/anilistcdn/media/manga/cover/medium/default.jpg"
}
