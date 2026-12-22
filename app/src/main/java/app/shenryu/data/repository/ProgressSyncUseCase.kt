package app.shenryu.data.repository

import app.shenryu.core.model.Media
import app.shenryu.core.storage.ItemProgressStore
import app.shenryu.core.storage.SettingsStore

class ProgressSyncUseCase(
    private val mediaRepository: MediaRepository,
    private val settingsStore: SettingsStore,
    private val itemProgressStore: ItemProgressStore? = null,
) {
    /**
     * Updates watch/read progress locally (and on AniList/MAL if authenticated),
     * unless Incognito Mode is active.
     */
    suspend operator fun invoke(
        media: Media,
        numberText: String,
        itemLink: String = "",
    ): Boolean {
        if (settingsStore.getUiSettings().incognitoMode) return false
        itemProgressStore?.setItemsCompleted(
            isAnime = media.isAnime,
            mediaId = media.id,
            items = listOf(itemLink to numberText),
            completed = true,
        )
        val targetProgress = numberText.toFloatOrNull()?.takeIf { it.isFinite() && it > 0 && it % 1f == 0f }?.toInt() ?: return false
        if (targetProgress <= (media.userProgress ?: 0) || media.userStatus == "COMPLETED") return false

        val status = if (media.userStatus == "REPEATING") "REPEATING" else "CURRENT"
        return mediaRepository.saveListEntry(
            media = media,
            progress = targetProgress,
            status = status,
            automatic = true,
        )
    }
}
