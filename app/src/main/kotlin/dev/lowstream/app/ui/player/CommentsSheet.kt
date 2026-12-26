package dev.lowstream.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.lowstream.app.data.extractor.CommentsPage
import dev.lowstream.app.model.CommentItem
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.ui.components.ChannelAvatar
import dev.lowstream.app.ui.components.EmptyState
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import dev.lowstream.app.ui.theme.tactileClickable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsSheet(
    page: CommentsPage,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    failed: Boolean,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val repliesByComment = remember { mutableStateMapOf<String, List<CommentItem>>() }
    val loadingReplies = remember { mutableStateMapOf<String, Boolean>() }
    val expandedReplies = remember { mutableStateMapOf<String, Boolean>() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.ink,
        scrimColor = Color.Black.copy(alpha = 0.48f),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = 10.dp)
                    .sizeIn(minWidth = 36.dp, minHeight = 4.dp)
                    .background(colors.rule, RoundedCornerShape(99.dp)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "Comments",
                        color = colors.ink,
                        fontFamily = InterFontFamily,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.03).em,
                    )
                    if (page.totalCount >= 0L) {
                        Text(
                            text = "(${Formatters.countShort(page.totalCount)})",
                            color = colors.muted,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 13.sp,
                        )
                    }
                }
                Text(
                    text = "Done",
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .tactileClickable(role = Role.Button, onClick = onDismiss)
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                )
            }
            HairlineRule(alpha = 0.55f)

            when {
                isLoading && page.items.isEmpty() -> {
                    CommentSkeletons(count = 5)
                }
                page.disabled -> {
                    EmptyState(
                        title = "Comments are off",
                        subtitle = "The uploader disabled comments for this video.",
                    )
                }
                failed && page.items.isEmpty() -> {
                    EmptyState(
                        title = "Couldn’t load comments",
                        subtitle = "Check your connection and try again.",
                        actionLabel = "Retry",
                        onAction = onRetry,
                    )
                }
                page.items.isEmpty() -> {
                    EmptyState(
                        title = "No comments yet",
                        subtitle = "Nothing has been posted under this video.",
                    )
                }
                else -> {
                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        items(page.items, key = { it.id }, contentType = { "comment" }) { comment ->
                            val replies = repliesByComment[comment.id].orEmpty()
                            val isRepliesLoading = loadingReplies[comment.id] == true
                            val isRepliesOpen = expandedReplies[comment.id] == true
                            CommentRow(
                                comment = comment,
                                replies = replies,
                                isRepliesOpen = isRepliesOpen,
                                isRepliesLoading = isRepliesLoading,
                                onToggleReplies = {
                                    if (isRepliesOpen) {
                                        expandedReplies[comment.id] = false
                                    } else {
                                        expandedReplies[comment.id] = true
                                        if (replies.isEmpty() && !isRepliesLoading) {
                                            val loader = page.replyLoaders[comment.id] ?: return@CommentRow
                                            loadingReplies[comment.id] = true
                                            scope.launch {
                                                try {
                                                    val loaded = loader()
                                                    repliesByComment[comment.id] = loaded.items
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (_: Exception) {
                                                    // Keep clean empty reply state if fetch fails
                                                } finally {
                                                    loadingReplies[comment.id] = false
                                                }
                                            }
                                        }
                                    }
                                },
                            )
                        }
                        if (page.next != null) {
                            item(key = "comments_more", contentType = "more") {
                                TextButton(
                                    onClick = onLoadMore,
                                    enabled = !isLoadingMore,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                ) {
                                    Text(
                                        text = if (isLoadingMore) "Loading…" else "Load more comments",
                                        color = colors.ink,
                                        fontFamily = InterFontFamily,
                                        fontSize = 14.sp,
                                    )
                                }
                            }
                        }
                        item(key = "comments_pad", contentType = "spacer") {
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(
    comment: CommentItem,
    replies: List<CommentItem>,
    isRepliesOpen: Boolean,
    isRepliesLoading: Boolean,
    onToggleReplies: () -> Unit,
    isReply: Boolean = false,
) {
    val colors = LowstreamThemeTokens.colors
    var expanded by remember(comment.id) { mutableStateOf(false) }
    val isLong = comment.text.length > 260 || comment.text.count { it == '\n' } >= 5

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (isReply) 48.dp else 20.dp,
                    end = 20.dp,
                    top = if (isReply) 10.dp else 14.dp,
                    bottom = if (isReply) 10.dp else 14.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (isReply) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(28.dp)
                        .background(colors.rule),
                )
            }
            ChannelAvatar(
                name = comment.author,
                avatarUrl = comment.authorAvatarUrl,
                size = if (isReply) 22.dp else 28.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = comment.author,
                        color = colors.ink,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (comment.isUploader) {
                        Text(
                            text = "Creator",
                            color = colors.accent,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    } else if (comment.isPinned) {
                        Text(
                            text = "Pinned",
                            color = colors.muted,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.5.sp,
                        )
                    }
                    if (comment.publishedText.isNotBlank()) {
                        Text(
                            text = comment.publishedText,
                            color = colors.muted,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = comment.text,
                    color = colors.ink.copy(alpha = 0.92f),
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    maxLines = if (expanded) Int.MAX_VALUE else 6,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isLong) {
                    Text(
                        text = if (expanded) "Show less" else "Read more",
                        color = colors.muted,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.5.sp,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .tactileClickable(role = Role.Button) { expanded = !expanded }
                            .padding(vertical = 4.dp),
                    )
                }

                val metaParts = buildList {
                    if (comment.likeCount > 0L) add("${Formatters.countShort(comment.likeCount)} likes")
                    if (comment.isHearted) add("♥ creator")
                }
                if (metaParts.isNotEmpty() || (!isReply && comment.hasReplies)) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (metaParts.isNotEmpty()) {
                            Text(
                                text = metaParts.joinToString(" · "),
                                color = colors.muted,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.5.sp,
                            )
                        }
                        if (!isReply && comment.hasReplies) {
                            val replyLabel = when {
                                isRepliesLoading -> "Loading replies…"
                                isRepliesOpen -> "Hide replies"
                                else -> "${comment.replyCount} ${if (comment.replyCount == 1) "reply" else "replies"}"
                            }
                            Text(
                                text = replyLabel,
                                color = colors.ink,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .tactileClickable(role = Role.Button, onClick = onToggleReplies)
                                    .padding(vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        if (!isReply && isRepliesOpen && replies.isNotEmpty()) {
            replies.forEach { reply ->
                CommentRow(
                    comment = reply,
                    replies = emptyList(),
                    isRepliesOpen = false,
                    isRepliesLoading = false,
                    onToggleReplies = {},
                    isReply = true,
                )
            }
        }
        if (!isReply) {
            HairlineRule(modifier = Modifier.padding(horizontal = 20.dp), alpha = 0.4f)
        }
    }
}

@Composable
private fun CommentSkeletons(count: Int) {
    val colors = LowstreamThemeTokens.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        repeat(count) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.sizeIn(minWidth = 28.dp, minHeight = 28.dp).background(colors.soft, RoundedCornerShape(99.dp)))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Box(Modifier.fillMaxWidth(0.35f).height(11.dp).background(colors.soft, RoundedCornerShape(4.dp)))
                    Box(Modifier.fillMaxWidth(0.92f).height(13.dp).background(colors.soft, RoundedCornerShape(4.dp)))
                    Box(Modifier.fillMaxWidth(0.68f).height(13.dp).background(colors.soft, RoundedCornerShape(4.dp)))
                }
            }
            HairlineRule(modifier = Modifier.padding(horizontal = 20.dp), alpha = 0.4f)
        }
    }
}
