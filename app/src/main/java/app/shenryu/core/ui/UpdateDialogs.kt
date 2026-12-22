package app.shenryu.core.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.shenryu.data.metadata.AppUpdater
import kotlinx.coroutines.launch

@Composable
fun UpdateAvailableDialog(
    release: AppUpdater.UpdateRelease,
    appUpdater: AppUpdater,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isDownloading by remember { mutableStateOf(false) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(release.apkSizeBytes) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        title = { Text("Update Available: v${release.version}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (release.apkSizeBytes > 0L) {
                    Text(
                        text = "Package size: ${formatMb(release.apkSizeBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = formatChangelogNotes(release.notes),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (isDownloading) {
                    val progress = if (totalBytes > 0L) {
                        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else {
                        null
                    }
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = "Downloading ${formatMb(downloadedBytes)} / ${formatMb(totalBytes)} (${(progress * 100).toInt()}%)",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "Downloading ${formatMb(downloadedBytes)}...",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                errorMsg?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            if (!isDownloading) {
                Button(onClick = {
                    errorMsg = null
                    isDownloading = true
                    scope.launch {
                        val outcome = appUpdater.downloadAndInstall(
                            activityContext = context,
                            release = release,
                            onProgress = { dl, total ->
                                downloadedBytes = dl
                                if (total > 0L) totalBytes = total
                            },
                        )
                        isDownloading = false
                        when (outcome) {
                            AppUpdater.InstallOutcome.InstallerLaunched,
                            AppUpdater.InstallOutcome.OpenedBrowser -> onDismiss()
                            AppUpdater.InstallOutcome.NeedsInstallPermission -> {
                                Toast.makeText(
                                    context,
                                    "Allow SHENRYU to install apps, then tap Update Now again.",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                            is AppUpdater.InstallOutcome.Failed -> {
                                errorMsg = outcome.message
                            }
                        }
                    }
                }) {
                    Text(if (release.apkDownloadUrl != null) "Update Now" else "Download")
                }
            }
        },
        dismissButton = {
            if (!isDownloading) {
                if (errorMsg != null) {
                    TextButton(onClick = {
                        appUpdater.openReleaseInBrowser(context, release)
                        onDismiss()
                    }) { Text("Open Browser") }
                } else {
                    TextButton(onClick = onDismiss) { Text("Later") }
                }
            }
        },
    )
}

@Composable
fun WhatsNewDialog(
    release: AppUpdater.UpdateRelease,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What's New in v${release.version}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = formatChangelogNotes(release.notes),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Got it")
            }
        },
    )
}

private fun formatChangelogNotes(raw: String): AnnotatedString = buildAnnotatedString {
    val lines = raw.trim().lines()
    lines.forEachIndexed { index, rawLine ->
        val trimmed = rawLine.trim()
        when {
            trimmed.startsWith("### ") -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(trimmed.removePrefix("### ").trim())
                pop()
            }
            trimmed.startsWith("## ") -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(trimmed.removePrefix("## ").trim())
                pop()
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                append("• ")
                appendInlineMarkdown(trimmed.drop(2).trim())
            }
            else -> appendInlineMarkdown(trimmed)
        }
        if (index < lines.lastIndex) append('\n')
    }
}

private fun AnnotatedString.Builder.appendInlineMarkdown(text: String) {
    var i = 0
    val cleaned = text.replace("`", "")
    while (i < cleaned.length) {
        if (cleaned.startsWith("**", i)) {
            val end = cleaned.indexOf("**", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                append(cleaned.substring(i + 2, end))
                pop()
                i = end + 2
                continue
            }
        }
        append(cleaned[i])
        i++
    }
}

private fun formatMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(java.util.Locale.getDefault(), "%.1f MB", mb)
}
