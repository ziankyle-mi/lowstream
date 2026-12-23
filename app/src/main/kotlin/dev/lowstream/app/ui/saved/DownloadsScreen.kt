package dev.lowstream.app.ui.saved

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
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
                item { SectionLabel("Files (${downloads.size})", uppercase = false) }
                items(downloads, key = { it.video.id }) { dl ->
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
                                    .clickable(role = Role.Button) { onDelete(dl) },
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
}
