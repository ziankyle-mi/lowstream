package dev.lowstream.app.ui.saved

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.lowstream.app.model.DownloadItem
import dev.lowstream.app.model.DownloadStatus
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.ui.components.EmptyState
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.IconKind
import dev.lowstream.app.ui.components.LowIcon
import dev.lowstream.app.ui.components.SectionLabel
import dev.lowstream.app.ui.components.StorageBar
import dev.lowstream.app.ui.components.TopBar
import dev.lowstream.app.ui.components.VideoRow
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import dev.lowstream.app.ui.theme.tactileClickable

@Composable
fun DownloadsScreen(
    downloads: List<DownloadItem>,
    offlineBytes: Long,
    freeBytes: Long,
    onBack: () -> Unit,
    onPlay: (DownloadItem) -> Unit,
    onRetry: (DownloadItem) -> Unit,
    onDelete: (DownloadItem) -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    var confirmRemove by remember { mutableStateOf<DownloadItem?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(colors.surface)) {
        TopBar(title = "Downloads", isSubScreen = true, onBack = onBack)
        StorageBar(offlineBytes = offlineBytes, freeBytes = freeBytes)
        HairlineRule()

        if (downloads.isEmpty()) {
            EmptyState(
                title = "No offline files",
                subtitle = "Use Download in the player to save video or audio.",
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item(key = "dl_header", contentType = "label") { SectionLabel("Files (${downloads.size})", uppercase = false) }
                items(downloads, key = { it.video.id }, contentType = { "download" }) { dl ->
                    val statusMeta = when (dl.status) {
                        DownloadStatus.DOWNLOADING -> "Downloading ${(dl.progress * 100).toInt()}%"
                        DownloadStatus.QUEUED -> "Queued"
                        DownloadStatus.FAILED -> "Download failed · Retry"
                        DownloadStatus.COMPLETED -> "${dl.qualityLabel} · ${Formatters.bytes(dl.sizeBytes)} · ${Formatters.duration(dl.video.durationSec)}"
                    }
                    VideoRow(
                        video = dl.video,
                        subtitleOverride = statusMeta,
                        enabled = dl.status == DownloadStatus.COMPLETED || dl.status == DownloadStatus.FAILED,
                        onClick = {
                            when (dl.status) {
                                DownloadStatus.COMPLETED -> onPlay(dl)
                                DownloadStatus.FAILED -> onRetry(dl)
                                else -> Unit
                            }
                        },
                        trailing = {
                            Box(
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .tactileClickable(role = Role.Button) {
                                        if (dl.status == DownloadStatus.COMPLETED) confirmRemove = dl
                                        else onDelete(dl)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                LowIcon(
                                    kind = IconKind.CLOSE,
                                    contentDescription = if (dl.status == DownloadStatus.DOWNLOADING || dl.status == DownloadStatus.QUEUED) "Cancel download" else "Remove ${dl.video.title}",
                                    size = 18.dp,
                                    tint = colors.muted,
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    confirmRemove?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            containerColor = colors.surface,
            titleContentColor = colors.ink,
            textContentColor = colors.muted,
            title = { Text("Remove offline file?") },
            text = { Text("“${target.video.title}” (${Formatters.bytes(target.sizeBytes)}) will be deleted from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = null
                    onDelete(target)
                }) { Text("Remove", color = colors.ink) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = null }) { Text("Cancel", color = colors.muted) }
            },
        )
    }
}
