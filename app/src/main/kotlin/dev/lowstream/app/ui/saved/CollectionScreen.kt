package dev.lowstream.app.ui.saved

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.lowstream.app.model.BookmarkItem
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.model.LocalPlaylist
import dev.lowstream.app.model.VideoItem
import dev.lowstream.app.ui.components.EmptyState
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.IconKind
import dev.lowstream.app.ui.components.LowIcon
import dev.lowstream.app.ui.components.NavRow
import dev.lowstream.app.ui.components.TopBar
import dev.lowstream.app.ui.components.VideoRow
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens

@Composable
fun WatchLaterScreen(
    videos: List<VideoItem>,
    onBack: () -> Unit,
    onPlay: (VideoItem) -> Unit,
    onRemove: (VideoItem) -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    Column(modifier = Modifier.fillMaxSize().background(colors.surface)) {
        TopBar(title = "Watch Later", isSubScreen = true, onBack = onBack)
        if (videos.isEmpty()) {
            EmptyState("Watch Later is empty", "Choose Save, then Watch Later.")
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(videos, key = { it.id }) { v ->
                    VideoRow(
                        video = v,
                        onClick = { onPlay(v) },
                        trailing = {
                            Box(
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clickable(role = Role.Button) { onRemove(v) },
                                contentAlignment = Alignment.Center,
                            ) {
                                LowIcon(IconKind.CLOSE, contentDescription = "Remove", size = 18.dp, tint = colors.muted)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun PlaylistsScreen(
    playlists: List<LocalPlaylist>,
    onBack: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onOpenPlaylist: (LocalPlaylist) -> Unit,
    choosing: Boolean = false,
) {
    val colors = LowstreamThemeTokens.colors
    var draft by rememberSaveable { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().background(colors.surface)) {
        if (!choosing) TopBar(title = "Playlists", isSubScreen = true, onBack = onBack)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minHeight = 48.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .border(1.dp, colors.rule, RoundedCornerShape(4.dp))
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (draft.isEmpty()) {
                    Text("New playlist name", color = colors.muted, fontFamily = InterFontFamily, fontSize = 14.sp)
                }
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    textStyle = TextStyle(color = colors.ink, fontFamily = InterFontFamily, fontSize = 14.sp),
                    cursorBrush = SolidColor(colors.ink),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "New playlist name" },
                )
            }
            Text(
                text = "Create",
                color = colors.surface,
                fontFamily = InterFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.ink)
                    .sizeIn(minHeight = 48.dp, minWidth = 48.dp)
                    .clickable(enabled = draft.isNotBlank() && playlists.none { it.name == draft.trim() }, role = Role.Button) {
                        if (draft.isNotBlank()) {
                            onCreatePlaylist(draft.trim())
                            draft = ""
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 13.dp),
            )
        }
        HairlineRule()
        if (playlists.any { it.name == draft.trim() }) {
            Text("That name is already in use.", modifier = Modifier.padding(16.dp), color = colors.ink)
        }
        if (playlists.isEmpty()) {
            EmptyState("No playlists yet", "Enter a name to create one.")
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(playlists, key = { it.id }) { pl ->
                    NavRow(
                        title = pl.name,
                        subtitle = "${pl.count} ${if (pl.count == 1) "video" else "videos"}",
                        onClick = { onOpenPlaylist(pl) },
                    )
                }
            }
        }
    }
}

@Composable
fun BookmarksScreen(
    bookmarks: List<BookmarkItem>,
    onBack: () -> Unit,
    onJump: (BookmarkItem) -> Unit,
    onDelete: (BookmarkItem) -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    Column(modifier = Modifier.fillMaxSize().background(colors.surface)) {
        TopBar(title = "Audio Bookmarks", isSubScreen = true, onBack = onBack)
        if (bookmarks.isEmpty()) {
            EmptyState("No audio bookmarks", "Save a timestamped clip from the Audio Player.")
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(bookmarks, key = { it.id }) { bm ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onJump(bm) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = Formatters.durationMs(bm.positionMs),
                                color = colors.ink,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bm.video.title,
                                    color = colors.ink,
                                    fontFamily = InterFontFamily,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(bm.note, color = colors.muted, fontFamily = InterFontFamily, fontSize = 13.sp)
                            }
                            Box(
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clickable(role = Role.Button) { onDelete(bm) },
                                contentAlignment = Alignment.Center,
                            ) {
                                LowIcon(IconKind.CLOSE, contentDescription = "Delete bookmark", size = 18.dp, tint = colors.muted)
                            }
                        }
                        HairlineRule(modifier = Modifier.padding(horizontal = 22.dp))
                    }
                }
            }
        }
    }
}
