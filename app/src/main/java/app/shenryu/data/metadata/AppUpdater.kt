package app.shenryu.data.metadata

import androidx.core.content.edit

import androidx.core.net.toUri

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import app.shenryu.BuildConfig
import app.shenryu.core.network.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File

class AppUpdater(
    private val context: Context,
    private val httpClient: HttpClient,
) {
    private val updatePrefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    @Serializable
    data class UpdateRelease(
        val version: String,
        val tagName: String = "v$version",
        val notes: String,
        val htmlUrl: String,
        val apkDownloadUrl: String? = null,
        val apkName: String? = null,
        val apkSizeBytes: Long = 0L,
    )

    sealed interface InstallOutcome {
        data object InstallerLaunched : InstallOutcome
        data object NeedsInstallPermission : InstallOutcome
        data object OpenedBrowser : InstallOutcome
        data class Failed(val message: String) : InstallOutcome
    }

    @Serializable
    internal data class GithubAsset(
        val name: String = "",
        @SerialName("browser_download_url") val browserDownloadUrl: String = "",
        val size: Long = 0L,
    )

    @Serializable
    private data class GithubRelease(
        @SerialName("tag_name") val tagName: String = "",
        val body: String? = null,
        @SerialName("html_url") val htmlUrl: String = "",
        val prerelease: Boolean = false,
        val draft: Boolean = false,
        val assets: List<GithubAsset> = emptyList(),
    )

    suspend fun checkForUpdate(currentVersion: String): UpdateRelease? {
        val releases = fetchReleases() ?: return null
        val latest = releases.firstOrNull { !it.draft && !it.prerelease }
            ?: releases.firstOrNull { !it.draft }
            ?: return null
        val remoteVer = latest.tagName.removePrefix("v").removePrefix("V")
        if (isNewerVersion(currentVersion, remoteVer)) {
            return latest.toUpdateRelease(remoteVer)
        }
        return null
    }

    suspend fun fetchReleaseByVersion(version: String): UpdateRelease? {
        val clean = version.removePrefix("v").removePrefix("V")
        val releases = fetchReleases() ?: return null
        val matched = releases.firstOrNull { rel ->
            val tagClean = rel.tagName.removePrefix("v").removePrefix("V")
            tagClean.equals(clean, ignoreCase = true)
        } ?: return null
        return matched.toUpdateRelease(clean)
    }

    private suspend fun fetchReleases(): List<GithubRelease>? {
        val repo = BuildConfig.GITHUB_REPO
        if (repo.isBlank() || repo == "shenryu-app/shenryu") return null
        return runCatching {
            httpClient.get("https://api.github.com/repos/$repo/releases")
                .parsed<List<GithubRelease>>(httpClient.json)
        }.getOrNull()
    }

    private fun GithubRelease.toUpdateRelease(cleanVersion: String): UpdateRelease {
        val apkAsset = selectApkAsset(assets)
        return UpdateRelease(
            version = cleanVersion,
            tagName = tagName.ifBlank { "v$cleanVersion" },
            notes = body.orEmpty().ifBlank { "SHENRYU v$cleanVersion is available." },
            htmlUrl = htmlUrl,
            apkDownloadUrl = apkAsset?.browserDownloadUrl?.takeIf { it.isNotBlank() },
            apkName = apkAsset?.name?.takeIf { it.isNotBlank() },
            apkSizeBytes = apkAsset?.size ?: 0L,
        )
    }

    suspend fun downloadAndInstall(
        activityContext: Context,
        release: UpdateRelease,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): InstallOutcome = withContext(Dispatchers.IO) {
        updatePrefs.edit {
            putString(pendingNotesKey(release.version), release.notes)
        }

        val apkUrl = release.apkDownloadUrl
        if (apkUrl.isNullOrBlank()) {
            withContext(Dispatchers.Main) {
                openReleaseInBrowser(activityContext, release)
            }
            return@withContext InstallOutcome.OpenedBrowser
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeName = (release.apkName ?: "SHENRYU-v${release.version}.apk")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val targetApk = File(updatesDir, safeName)

        // Reuse cached APK only if its expected size matches
        val alreadyDownloaded = targetApk.exists() &&
            targetApk.length() > 0L &&
            (release.apkSizeBytes <= 0L || targetApk.length() == release.apkSizeBytes)

        if (!alreadyDownloaded) {
            updatesDir.listFiles()?.forEach { old ->
                if (old.name != safeName) old.delete()
            }
            val dlResult = runCatching {
                httpClient.downloadFile(apkUrl, targetApk, onProgress = onProgress)
            }
            if (dlResult.isFailure || !targetApk.exists() || targetApk.length() == 0L) {
                val msg = dlResult.exceptionOrNull()?.message ?: "Download failed"
                return@withContext InstallOutcome.Failed(msg)
            }
        } else {
            onProgress(targetApk.length(), targetApk.length())
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            withContext(Dispatchers.Main) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    "package:${context.packageName}".toUri(),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                activityContext.startActivity(permIntent)
            }
            return@withContext InstallOutcome.NeedsInstallPermission
        }

        val contentUri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.provider", targetApk)
        }.getOrElse { err ->
            return@withContext InstallOutcome.Failed(err.message ?: "Unable to share APK file")
        }

        withContext(Dispatchers.Main) {
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activityContext.startActivity(installIntent)
        }
        InstallOutcome.InstallerLaunched
    }

    suspend fun resolvePostUpdateChangelog(
        currentVersionCode: Int,
        currentVersionName: String,
    ): UpdateRelease? {
        val lastCode = updatePrefs.getInt(KEY_LAST_CODE, 0)
        val lastName = updatePrefs.getString(KEY_LAST_NAME, "").orEmpty()

        if (lastCode == 0 && lastName.isBlank()) {
            markChangelogSeen(currentVersionCode, currentVersionName)
            return null
        }

        if (!shouldShowChangelog(lastCode, lastName, currentVersionCode, currentVersionName)) {
            return null
        }

        return loadVersionChangelog(currentVersionName)
    }

    suspend fun getCurrentVersionChangelog(currentVersionName: String): UpdateRelease =
        loadVersionChangelog(currentVersionName)

    private suspend fun loadVersionChangelog(versionName: String): UpdateRelease {
        val cachedNotes = updatePrefs.getString(pendingNotesKey(versionName), null)
        if (!cachedNotes.isNullOrBlank()) {
            return UpdateRelease(
                version = versionName,
                tagName = "v$versionName",
                notes = cachedNotes,
                htmlUrl = releaseTagUrl(versionName),
            )
        }
        val remote = fetchReleaseByVersion(versionName)
        if (remote != null && remote.notes.isNotBlank()) {
            return remote
        }
        return UpdateRelease(
            version = versionName,
            tagName = "v$versionName",
            notes = extractChangelogForVersion(BuildConfig.CHANGELOG_MD, versionName),
            htmlUrl = releaseTagUrl(versionName),
        )
    }

    fun markChangelogSeen(versionCode: Int, versionName: String) {
        updatePrefs.edit {
            putInt(KEY_LAST_CODE, versionCode)
            putString(KEY_LAST_NAME, versionName)
            remove(pendingNotesKey(versionName))
        }
    }

    fun openReleaseInBrowser(context: Context, release: UpdateRelease) {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, release.htmlUrl.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun selectApkAsset(assets: List<GithubAsset>): GithubAsset? =
        selectApkAsset(assets, Build.SUPPORTED_ABIS?.toList().orEmpty())

    private fun releaseTagUrl(versionName: String): String {
        val repo = BuildConfig.GITHUB_REPO
        return "https://github.com/$repo/releases/tag/v$versionName"
    }

    companion object {
        private const val PREFS_NAME = "shenryu_update_prefs"
        private const val KEY_LAST_CODE = "last_seen_version_code"
        private const val KEY_LAST_NAME = "last_seen_version_name"

        private fun pendingNotesKey(version: String): String = "pending_changelog_$version"

        fun shouldShowChangelog(
            lastCode: Int,
            lastName: String,
            currentCode: Int,
            currentName: String,
        ): Boolean {
            if (lastCode == 0 && lastName.isBlank()) return false
            if (currentCode > lastCode) return true
            return lastName.isNotBlank() && lastName != currentName
        }

        fun isNewerVersion(current: String, remote: String): Boolean {
            val cParts = current.removePrefix("v").removePrefix("V").split(".")
                .mapNotNull { it.substringBefore("-").toIntOrNull() }
            val rParts = remote.removePrefix("v").removePrefix("V").split(".")
                .mapNotNull { it.substringBefore("-").toIntOrNull() }
            val max = maxOf(cParts.size, rParts.size)
            for (i in 0 until max) {
                val c = cParts.getOrElse(i) { 0 }
                val r = rParts.getOrElse(i) { 0 }
                if (r > c) return true
                if (r < c) return false
            }
            return false
        }

        fun extractChangelogForVersion(markdown: String, version: String): String {
            if (markdown.isBlank()) return DEFAULT_CHANGELOG
            val clean = version.removePrefix("v").removePrefix("V")
            val lines = markdown.lines()
            val sections = mutableListOf<Pair<String, List<String>>>()
            var currentHeader: String? = null
            var currentBody = mutableListOf<String>()
            for (line in lines) {
                if (line.startsWith("## ")) {
                    if (currentHeader != null) {
                        sections.add(currentHeader to currentBody.toList())
                    }
                    currentHeader = line.removePrefix("## ").trim()
                    currentBody = mutableListOf()
                } else if (currentHeader != null) {
                    currentBody.add(line)
                }
            }
            if (currentHeader != null) {
                sections.add(currentHeader to currentBody.toList())
            }
            val matched = sections.firstOrNull { (hdr, _) ->
                hdr.contains("[$clean]", ignoreCase = true) ||
                    hdr.contains("[v$clean]", ignoreCase = true) ||
                    hdr.startsWith(clean, ignoreCase = true) ||
                    hdr.startsWith("v$clean", ignoreCase = true)
            } ?: sections.firstOrNull()

            return matched?.second
                ?.joinToString("\n")
                ?.trim()
                ?.ifBlank { DEFAULT_CHANGELOG }
                ?: DEFAULT_CHANGELOG
        }

        internal fun selectApkAsset(
            assets: List<GithubAsset>,
            supportedAbis: List<String>,
        ): GithubAsset? {
            val apks = assets.filter {
                it.name.endsWith(".apk", ignoreCase = true) &&
                    it.name.endsWith("-release.apk", true) && !it.name.contains("debug", true) &&
                    !it.name.contains("androidTest", ignoreCase = true)
            }
            if (apks.isEmpty()) return null

            for (abi in supportedAbis) {
                val pattern = Regex("(?i)(?:^|[^a-z0-9])${Regex.escape(abi)}(?:$|[^a-z0-9_])")
                apks.firstOrNull { asset -> pattern.containsMatchIn(asset.name) }?.let { return it }
            }

            return apks.firstOrNull { asset ->
                asset.name.contains("universal", ignoreCase = true)
            }
        }

        private const val DEFAULT_CHANGELOG =
            "Performance improvements, extension compatibility updates, and bug fixes."
    }
}
