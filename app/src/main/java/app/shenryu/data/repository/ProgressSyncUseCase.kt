package app.shenryu.data.repository

import app.shenryu.core.model.Media
import app.shenryu.core.storage.TokenStore
import kotlin.math.roundToInt

class ProgressSyncUseCase(
    private val tokenStore: TokenStore,
    private val mediaRepository: MediaRepository,
) {
    /**
     * Updates watch/read progress on both AniList and MAL if authenticated,
     * preserving REPEATING status or setting status to CURRENT.
     */
    suspend operator fun invoke(media: Media, numberText: String): Boolean {
        if (tokenStore.getAnilistToken().isNullOrBlank()) return false
        val targetProgress = numberText.toFloatOrNull()?.roundToInt() ?: return false
        if (targetProgress == media.userProgress) return false

        val status = if (media.userStatus == "REPEATING") "REPEATING" else "CURRENT"
        return mediaRepository.saveListEntry(
            media = media,
            progress = targetProgress,
            status = status,
        )
    }
}
