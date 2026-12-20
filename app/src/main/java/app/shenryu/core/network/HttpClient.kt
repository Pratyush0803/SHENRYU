package app.shenryu.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.CacheControl
import okhttp3.FormBody
import okhttp3.Headers.Companion.toHeaders
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class HttpResponse(
    val code: Int,
    val url: String,
    val text: String,
    val headers: Map<String, String>,
) {
    val isSuccessful: Boolean get() = code in 200..299

    inline fun <reified T> parsed(json: Json = NetworkDefaults.json): T =
        json.decodeFromString(text)

    fun document(): Document = Jsoup.parse(text, url)
}

class HttpClient(
    private val networkManager: NetworkManager,
    val json: Json = NetworkDefaults.json,
) {
    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
        params: Map<String, String> = emptyMap(),
        referer: String? = null,
        cacheMinutes: Int? = null,
    ): HttpResponse = withContext(Dispatchers.IO) {
        val targetUrl = buildUrl(url, params)
        val mergedHeaders = buildHeaders(headers, referer)
        val requestBuilder = Request.Builder()
            .url(targetUrl)
            .headers(mergedHeaders.toHeaders())
            .get()

        if (cacheMinutes != null) {
            requestBuilder.cacheControl(
                CacheControl.Builder().maxAge(cacheMinutes, TimeUnit.MINUTES).build()
            )
        }
        execute(requestBuilder.build())
    }

    suspend fun getBytes(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): ByteArray = withContext(Dispatchers.IO) {
        val mergedHeaders = buildHeaders(headers, null)
        val request = Request.Builder()
            .url(url)
            .headers(mergedHeaders.toHeaders())
            .get()
            .build()
        networkManager.okHttpClient.newCall(request).execute().use { res ->
            if (!res.isSuccessful) {
                throw IOException("HTTP ${res.code} for ${request.url}")
            }
            res.body?.bytes() ?: ByteArray(0)
        }
    }

    suspend fun downloadFile(
        url: String,
        destination: File,
        headers: Map<String, String> = emptyMap(),
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): File = withContext(Dispatchers.IO) {
        destination.parentFile?.mkdirs()
        val tempFile = File(destination.parentFile, "${destination.name}.part")
        val mergedHeaders = buildHeaders(headers, null)
        val request = Request.Builder()
            .url(url)
            .headers(mergedHeaders.toHeaders())
            .get()
            .build()
        networkManager.okHttpClient.newCall(request).execute().use { res ->
            if (!res.isSuccessful) {
                throw IOException("HTTP ${res.code} downloading ${request.url}")
            }
            val body = res.body
            val total = body.contentLength()
            var downloaded = 0L
            var lastReported = 0L
            tempFile.outputStream().use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                        downloaded += read
                        if (downloaded - lastReported >= 64 * 1024) {
                            lastReported = downloaded
                            onProgress(downloaded, total)
                        }
                    }
                }
            }
            onProgress(downloaded, total)
        }
        if (destination.exists()) destination.delete()
        if (!tempFile.renameTo(destination)) {
            tempFile.copyTo(destination, overwrite = true)
            tempFile.delete()
        }
        destination
    }

    suspend fun post(
        url: String,
        headers: Map<String, String> = emptyMap(),
        data: Map<String, String> = emptyMap(),
        jsonBody: String? = null,
        requestBody: RequestBody? = null,
        referer: String? = null,
    ): HttpResponse = withContext(Dispatchers.IO) {
        val mergedHeaders = buildHeaders(headers, referer)
        val body: RequestBody = when {
            requestBody != null -> requestBody
            jsonBody != null -> jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType())
            else -> FormBody.Builder().apply {
                data.forEach { (k, v) -> add(k, v) }
            }.build()
        }
        val request = Request.Builder()
            .url(url)
            .headers(mergedHeaders.toHeaders())
            .post(body)
            .build()
        execute(request)
    }

    suspend fun postJson(
        url: String,
        jsonBody: String,
        headers: Map<String, String> = emptyMap(),
    ): HttpResponse = post(
        url = url,
        headers = mapOf("Content-Type" to "application/json", "Accept" to "application/json") + headers,
        jsonBody = jsonBody,
    )

    suspend fun put(
        url: String,
        headers: Map<String, String> = emptyMap(),
        data: Map<String, String> = emptyMap(),
    ): HttpResponse = withContext(Dispatchers.IO) {
        val mergedHeaders = buildHeaders(headers, null)
        val body = FormBody.Builder().apply {
            data.forEach { (k, v) -> add(k, v) }
        }.build()
        val request = Request.Builder()
            .url(url)
            .headers(mergedHeaders.toHeaders())
            .put(body)
            .build()
        execute(request)
    }

    suspend fun delete(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): HttpResponse = withContext(Dispatchers.IO) {
        val mergedHeaders = buildHeaders(headers, null)
        val request = Request.Builder()
            .url(url)
            .headers(mergedHeaders.toHeaders())
            .delete()
            .build()
        execute(request)
    }

    private fun execute(request: Request): HttpResponse {
        val response: Response = networkManager.okHttpClient.newCall(request).execute()
        response.use { res ->
            val bodyString = res.body?.string().orEmpty()
            val headerMap = buildMap {
                for (i in 0 until res.headers.size) {
                    put(res.headers.name(i), res.headers.value(i))
                }
            }
            if (!res.isSuccessful && res.code >= 500) {
                throw IOException("HTTP ${res.code} for ${request.url}")
            }
            return HttpResponse(
                code = res.code,
                url = res.request.url.toString(),
                text = bodyString,
                headers = headerMap,
            )
        }
    }

    private fun buildUrl(url: String, params: Map<String, String>): String {
        if (params.isEmpty()) return url
        val parsed = url.toHttpUrlOrNull() ?: return url
        return parsed.newBuilder().apply {
            params.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build().toString()
    }

    private fun buildHeaders(headers: Map<String, String>, referer: String?): Map<String, String> {
        val merged = NetworkDefaults.defaultHeaders.toMutableMap()
        merged.putAll(headers)
        if (!referer.isNullOrBlank()) {
            merged["Referer"] = referer
        }
        return merged
    }
}
