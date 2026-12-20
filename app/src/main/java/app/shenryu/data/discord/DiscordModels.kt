package app.shenryu.data.discord

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class GatewayPayload(
    val op: Int,
    val d: JsonElement? = null,
    val s: Int? = null,
    val t: String? = null,
)

@Serializable
data class GatewayHello(
    @SerialName("heartbeat_interval") val heartbeatInterval: Long,
)

@Serializable
data class DiscordUser(
    val id: String? = null,
    val username: String? = null,
    val discriminator: String? = null,
    val avatar: String? = null,
) {
    fun avatarUrl(): String? =
        if (!id.isNullOrBlank() && !avatar.isNullOrBlank()) {
            "https://cdn.discordapp.com/avatars/$id/$avatar.png"
        } else null
}

@Serializable
data class IdentifyPayload(
    val op: Int = 2,
    val d: IdentifyData,
) {
    @Serializable
    data class IdentifyData(
        val token: String,
        val properties: Properties = Properties(),
        val compress: Boolean = false,
        val intents: Int = 0,
    )

    @Serializable
    data class Properties(
        val os: String = "Android",
        val browser: String = "SHENRYU",
        val device: String = "SHENRYU",
    )
}

@Serializable
data class PresenceUpdatePayload(
    val op: Int = 3,
    val d: PresenceData,
) {
    @Serializable
    data class PresenceData(
        val since: Long? = 0L,
        val activities: List<Activity>,
        val status: String = "online",
        val afk: Boolean = false,
    )

    @Serializable
    data class Activity(
        val name: String,
        val type: Int = 3, // WATCHING
        val details: String? = null,
        val state: String? = null,
        @SerialName("application_id") val applicationId: String? = null,
        val timestamps: Timestamps? = null,
        val assets: Assets? = null,
        val buttons: List<String>? = null,
    )

    @Serializable
    data class Timestamps(
        val start: Long? = null,
        val end: Long? = null,
    )

    @Serializable
    data class Assets(
        @SerialName("large_image") val largeImage: String? = null,
        @SerialName("large_text") val largeText: String? = null,
        @SerialName("small_image") val smallImage: String? = null,
        @SerialName("small_text") val smallText: String? = null,
    )
}
