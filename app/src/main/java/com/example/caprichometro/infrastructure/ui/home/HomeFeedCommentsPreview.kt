package com.example.caprichometro.infrastructure.ui.home

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.caprichometro.R
import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.domain.model.CapriceComment
import com.example.caprichometro.domain.model.CapriceFeedItem
import com.example.caprichometro.infrastructure.ui.components.UserAvatar
import com.example.caprichometro.infrastructure.ui.components.localizedUiMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

internal data class SampleFeedComment(
    val author: String,
    val text: String,
    val timeLabel: String
)

internal fun sampleFeedComments(context: Context, caprice: Caprice): List<SampleFeedComment> {
    val isCompra = caprice.type.contains("compra", ignoreCase = true)
    val nowLabel = context.getString(R.string.feed_comment_sample_now)
    val oneMinLabel = context.getString(R.string.feed_comment_sample_1m)
    val twoMinLabel = context.getString(R.string.feed_comment_sample_2m)
    return if (isCompra) {
        listOf(
            SampleFeedComment("lucia", context.getString(R.string.feed_comment_compra_1), oneMinLabel),
            SampleFeedComment("marcos", context.getString(R.string.feed_comment_compra_2), twoMinLabel)
        )
    } else {
        listOf(
            SampleFeedComment("carlos", context.getString(R.string.feed_comment_plan_1), nowLabel),
            SampleFeedComment("sofia", context.getString(R.string.feed_comment_plan_2), oneMinLabel)
        )
    }
}

@Composable
internal fun FeedCommentPreviewButton(
    previewComment: SampleFeedComment,
    sampleCount: Int,
    onClick: () -> Unit,
    liveMode: Boolean = false,
    latestComment: CapriceComment? = null,
    nowMillis: Long = System.currentTimeMillis()
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF141416))
            .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (liveMode) {
            if (latestComment != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UserAvatar(
                        photoUrl = "",
                        username = latestComment.username,
                        size = 20.dp,
                        backgroundColor = LimeAccent.copy(alpha = 0.25f),
                        fontSize = 10.sp,
                        textColor = LimeAccent
                    )
                    Text(
                        text = "@${latestComment.username}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = latestComment.text,
                        color = TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                val rel = remember(latestComment.createdAtMillis, nowMillis, context) {
                    if (latestComment.createdAtMillis > 0L) {
                        formatRelativeTime(context, latestComment.createdAtMillis, nowMillis)
                    } else ""
                }
                Text(
                    text = if (rel.isNotBlank()) {
                        "${stringResource(R.string.comments_button_label)} · $rel"
                    } else {
                        stringResource(R.string.comments_button_label)
                    },
                    color = LimeAccent.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            } else {
                Text(
                    text = stringResource(R.string.comments_preview_empty),
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UserAvatar(
                    photoUrl = "",
                    username = previewComment.author,
                    size = 20.dp,
                    backgroundColor = LimeAccent.copy(alpha = 0.25f),
                    fontSize = 10.sp,
                    textColor = LimeAccent
                )
                Text(
                    text = "@${previewComment.author}",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = previewComment.text,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = stringResource(R.string.feed_comments_preview_count, sampleCount),
                color = LimeAccent.copy(alpha = 0.85f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
internal fun FeedCommentsPreviewSheet(
    item: CapriceFeedItem,
    onDismiss: () -> Unit,
    observeComments: ((String) -> Flow<List<CapriceComment>>)? = null,
    currentUserId: String = "",
    onAddComment: (suspend (String) -> Result<CapriceComment>)? = null,
    onDeleteComment: (suspend (String) -> Result<Unit>)? = null
) {
    if (observeComments != null && onAddComment != null) {
        CapriceCommentsModalSheet(
            capriceId = item.caprice.id,
            capriceQuestion = item.caprice.question,
            observeComments = observeComments,
            currentUserId = currentUserId,
            onAddComment = onAddComment,
            onDeleteComment = onDeleteComment,
            onDismiss = onDismiss
        )
    } else {
        SampleCommentsModalSheet(
            caprice = item.caprice,
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapriceCommentsModalSheet(
    capriceId: String,
    capriceQuestion: String,
    observeComments: (String) -> Flow<List<CapriceComment>>,
    currentUserId: String,
    onAddComment: suspend (String) -> Result<CapriceComment>,
    onDeleteComment: (suspend (String) -> Result<Unit>)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val commentsFlow = remember(capriceId) { observeComments(capriceId) }
    val comments by commentsFlow.collectAsState(initial = emptyList())
    var draftText by remember(capriceId) { mutableStateOf("") }
    var isSending by remember(capriceId) { mutableStateOf(false) }
    var errorMsg by remember(capriceId) { mutableStateOf<String?>(null) }

    val submitComment = {
        val trimmed = draftText.trim()
        if (trimmed.isNotEmpty() && !isSending) {
            isSending = true
            errorMsg = null
            scope.launch {
                val res = onAddComment(trimmed)
                isSending = false
                if (res.isSuccess) {
                    draftText = ""
                } else {
                    errorMsg = res.exceptionOrNull()?.message
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141416),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFF3A3A3C)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.feed_comments_sheet_title),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = capriceQuestion,
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (comments.isEmpty()) {
                Text(
                    text = stringResource(R.string.comments_empty),
                    color = TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(comments, key = { it.id }) { comment ->
                        val nowCommentLabel = stringResource(R.string.feed_comment_sample_now)
                        val relTime = remember(comment.createdAtMillis, context, nowCommentLabel) {
                            if (comment.createdAtMillis > 0L) {
                                formatRelativeTime(context, comment.createdAtMillis, System.currentTimeMillis())
                            } else {
                                nowCommentLabel
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CardBg)
                                .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            UserAvatar(
                                photoUrl = "",
                                username = comment.username,
                                size = 30.dp,
                                backgroundColor = LimeAccent.copy(alpha = 0.25f),
                                fontSize = 12.sp,
                                textColor = LimeAccent,
                                decorative = true
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "@${comment.username}",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = relTime,
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = comment.text,
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                )
                            }
                            if (comment.userId == currentUserId && onDeleteComment != null) {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val delRes = onDeleteComment(comment.id)
                                            if (delRes.isFailure) {
                                                errorMsg = delRes.exceptionOrNull()?.message
                                            }
                                        }
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.comments_delete_cd),
                                        tint = Color(0xFFFF6B6B),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            errorMsg?.let { raw ->
                Text(
                    text = localizedUiMessage(raw),
                    color = Color(0xFFFF6B6B),
                    fontSize = 12.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { if (it.length <= 200) draftText = it },
                    label = {
                        Text(
                            text = stringResource(R.string.comments_input_placeholder),
                            color = TextSecondary,
                            fontSize = 13.sp
                        )
                    },
                    singleLine = true,
                    enabled = !isSending,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitComment() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LimeAccent,
                        unfocusedBorderColor = Color(0xFF65656E),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = LimeAccent,
                        unfocusedLabelColor = TextSecondary,
                        cursorColor = LimeAccent
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = submitComment,
                    enabled = draftText.isNotBlank() && !isSending,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (draftText.isNotBlank() && !isSending) LimeAccent else CardBg)
                ) {
                    if (isSending) {
                        CircularProgressIndicator(
                            color = Color.Black,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.comments_send_cd),
                            tint = if (draftText.isNotBlank()) Color.Black else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SampleCommentsModalSheet(
    caprice: Caprice,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val initialSamples = remember(caprice.id, caprice.type, context) {
        sampleFeedComments(context, caprice)
    }
    var previewComments by remember(caprice.id) { mutableStateOf(initialSamples) }
    var draftText by remember(caprice.id) { mutableStateOf("") }
    val nowLabel = stringResource(R.string.feed_comment_sample_now)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141416),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFF3A3A3C)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.feed_comments_sheet_title),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = caprice.question,
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.feed_comments_preview_badge),
                color = TextSecondary,
                fontSize = 11.sp
            )

            previewComments.forEach { comment ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CardBg)
                        .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UserAvatar(
                        photoUrl = "",
                        username = comment.author,
                        size = 30.dp,
                        backgroundColor = LimeAccent.copy(alpha = 0.25f),
                        fontSize = 12.sp,
                        textColor = LimeAccent,
                        decorative = true
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "@${comment.author}",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = comment.timeLabel,
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = comment.text,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val submitComment = {
                    val trimmed = draftText.trim()
                    if (trimmed.isNotEmpty()) {
                        previewComments = previewComments + SampleFeedComment("tu", trimmed, nowLabel)
                        draftText = ""
                    }
                }
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    label = {
                        Text(
                            text = stringResource(R.string.feed_comments_input_placeholder),
                            color = TextSecondary,
                            fontSize = 13.sp
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitComment() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LimeAccent,
                        unfocusedBorderColor = Color(0xFF65656E),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = LimeAccent,
                        unfocusedLabelColor = TextSecondary,
                        cursorColor = LimeAccent
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = submitComment,
                    enabled = draftText.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (draftText.isNotBlank()) LimeAccent else CardBg)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.feed_comments_send_cd),
                        tint = if (draftText.isNotBlank()) Color.Black else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
