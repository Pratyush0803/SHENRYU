package app.shenryu.core.model

import kotlinx.serialization.Serializable

@Serializable
data class FileUrl(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
) {
    companion object {
        fun orNull(url: String?, headers: Map<String, String> = emptyMap()): FileUrl? =
            url?.takeIf { it.isNotBlank() }?.let { FileUrl(it, headers) }
    }
}
