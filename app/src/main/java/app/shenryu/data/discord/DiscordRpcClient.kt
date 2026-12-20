package app.shenryu.data.discord

import app.shenryu.core.network.HttpClient
import app.shenryu.core.storage.TokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

class DiscordRpcClient(
    private val httpClient: HttpClient,
    private val tokenStore: TokenStore,
) {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }
    private val wsClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var webSocket: WebSocket? = null
    private var heartbeatJob: Job? = null

    @Volatile
    var cachedUser: DiscordUser? = null
        private set

    suspend fun getUserData(forceRefresh: Boolean = false): DiscordUser? {
        if (!forceRefresh && cachedUser != null) return cachedUser
        val token = tokenStore.getDiscordToken() ?: return null
        val user = runCatching {
            httpClient.get(
                url = "https://discord.com/api/v10/users/@me",
                headers = mapOf("Authorization" to token),
            ).parsed<DiscordUser>(httpClient.json)
        }.getOrNull() ?: return null
        cachedUser = user
        return user
    }

    fun updatePresence(
        activityName: String,
        details: String?,
        state: String?,
        type: Int = 3, // WATCHING
        largeImageUrl: String? = null,
        largeText: String? = null,
        startTimestamp: Long? = null,
        stopTimestamp: Long? = null,
    ) {
        scope.launch {
            val token = tokenStore.getDiscordToken() ?: return@launch
            close()
            val presence = PresenceUpdatePayload(
                d = PresenceUpdatePayload.PresenceData(
                    activities = listOf(
                        PresenceUpdatePayload.Activity(
                            name = activityName,
                            type = type,
                            details = details,
                            state = state,
                            applicationId = "876336799774056754",
                            timestamps = if (startTimestamp != null) {
                                PresenceUpdatePayload.Timestamps(startTimestamp, stopTimestamp)
                            } else null,
                            assets = PresenceUpdatePayload.Assets(
                                largeImage = largeImageUrl?.toDiscordExternalAsset(),
                                largeText = largeText,
                                smallText = "SHENRYU",
                            ),
                        )
                    ),
                ),
            )

            val request = Request.Builder()
                .url("wss://gateway.discord.gg/?encoding=json&v=10")
                .build()

            webSocket = wsClient.newWebSocket(
                request,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        val identify = IdentifyPayload(
                            d = IdentifyPayload.IdentifyData(token = token),
                        )
                        webSocket.send(json.encodeToString(identify))
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        val payload = runCatching { json.decodeFromString<GatewayPayload>(text) }.getOrNull()
                            ?: return
                        if (payload.op == 10 && payload.d != null) {
                            val hello = runCatching {
                                json.decodeFromJsonElement<GatewayHello>(payload.d)
                            }.getOrNull() ?: return
                            heartbeatJob?.cancel()
                            heartbeatJob = scope.launch {
                                while (isActive) {
                                    delay(hello.heartbeatInterval)
                                    webSocket.send(json.encodeToString(GatewayPayload(op = 1, d = JsonPrimitive(0))))
                                }
                            }
                            webSocket.send(json.encodeToString(presence))
                        }
                    }
                },
            )
        }
    }

    fun close() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        webSocket?.close(1000, "Closed by SHENRYU")
        webSocket = null
    }

    private fun String.toDiscordExternalAsset(): String =
        if (startsWith("https://")) "mp:external/${substringAfter("https://")}" else this
}
