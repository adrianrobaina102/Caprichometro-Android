package com.example.caprichometro.infrastructure.ui.home

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.domain.model.CapricePrice
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.caprichometro.R
import com.example.caprichometro.application.usecase.voting.FeedPollResult
import kotlin.math.roundToInt
import com.example.caprichometro.domain.model.CapriceComment
import com.example.caprichometro.domain.model.CapriceFeedItem
import com.example.caprichometro.domain.model.CapriceFeedSections
import com.example.caprichometro.domain.model.NearbyCellGrid
import com.example.caprichometro.domain.model.PollTiming
import com.example.caprichometro.domain.model.UserProfile
import com.example.caprichometro.domain.model.splitByDistanceRadius
import com.example.caprichometro.infrastructure.ui.components.UserAvatar
import com.example.caprichometro.infrastructure.util.ImageModelHelper
import kotlinx.coroutines.flow.collect


@Composable
internal fun FeedItemsList(
    items: List<CapriceFeedItem>,
    hasMore: Boolean,
    isBackgroundSyncing: Boolean,
    showDistantSection: Boolean,
    onLoadMore: () -> Unit,
    nowMillis: Long,
    closedPollResults: Map<String, FeedPollResult> = emptyMap(),
    onRequestClosedPollResult: (String) -> Unit = {},
    capriceImages: Map<String, String> = emptyMap(),
    onRequestCapriceImage: (com.example.caprichometro.domain.model.Caprice) -> Unit = {},
    onSelectFeedItem: (CapriceFeedItem) -> Unit,
    onNavigateToUserProfile: (String) -> Unit,
    onOpenNonFriendProfile: (UserProfile) -> Unit,
    onImageClick: (String) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    liveCommentsMode: Boolean = false,
    latestComments: Map<String, CapriceComment?> = emptyMap(),
    onRequestLatestComment: (String) -> Unit = {},
    observeComments: ((String) -> kotlinx.coroutines.flow.Flow<List<CapriceComment>>)? = null,
    currentUserId: String = "",
    onAddComment: (suspend (CapriceFeedItem, String) -> Result<CapriceComment>)? = null,
    onDeleteComment: (suspend (String, String) -> Result<Unit>)? = null,
    onReportClick: ((CapriceFeedItem) -> Unit)? = null
) {
    val sections = remember(items, showDistantSection) {
        if (showDistantSection) {
            splitByDistanceRadius(items)
        } else {
            CapriceFeedSections(localItems = items, farItems = emptyList())
        }
    }
    var selectedCommentItem by remember { mutableStateOf<CapriceFeedItem?>(null) }
    val latestOnLoadMore = rememberUpdatedState(onLoadMore)
    val lastCapriceIndex = items.lastIndex + if (sections.farItems.isNotEmpty()) 1 else 0

    LaunchedEffect(listState, lastCapriceIndex, hasMore, isBackgroundSyncing) {
        if (lastCapriceIndex < 0 || !hasMore || isBackgroundSyncing) return@LaunchedEffect

        val prefetchIndex = (lastCapriceIndex - HomeFeedViewModel.FEED_PREFETCH_THRESHOLD + 1)
            .coerceAtLeast(0)
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { lastVisibleIndex ->
                if (lastVisibleIndex >= prefetchIndex) {
                    latestOnLoadMore.value()
                }
            }
    }

    LaunchedEffect(listState, hasMore, isBackgroundSyncing, items.size) {
        if (!hasMore || isBackgroundSyncing || items.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to layoutInfo.totalItemsCount
        }.collect { (lastVisible, totalItems) ->
            if (totalItems > 0 && lastVisible >= totalItems - 3) {
                onLoadMore()
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // En General se separan los lejanos; Amigos conserva el orden cronológico completo.
        items(
            items = sections.localItems,
            key = { "${it.author.uid}_${it.caprice.id}_${it.caprice.timestamp}" }
        ) { item ->
            CapriceFeedCard(
                item = item,
                nowMillis = nowMillis,
                closedPollResult = closedPollResults[item.caprice.id],
                onRequestClosedPollResult = onRequestClosedPollResult,
                resolvedImageUrl = capriceImages[item.caprice.id],
                onRequestCapriceImage = onRequestCapriceImage,
                onClick = { onSelectFeedItem(item) },
                onNavigateToUserProfile = onNavigateToUserProfile,
                onOpenNonFriendProfile = onOpenNonFriendProfile,
                onImageClick = onImageClick,
                onCommentsClick = { selectedCommentItem = item },
                liveCommentsMode = liveCommentsMode,
                latestComment = latestComments[item.caprice.id],
                onRequestLatestComment = onRequestLatestComment,
                onReportClick = if (onReportClick != null && item.caprice.userId != currentUserId) {
                    { onReportClick(item) }
                } else null
            )
        }

        if (sections.farItems.isNotEmpty()) {
            item(key = "far_caprices_section_header") {
                FarCapricesSectionHeader()
            }
            items(
                items = sections.farItems,
                key = { "far_${it.author.uid}_${it.caprice.id}_${it.caprice.timestamp}" }
            ) { item ->
                CapriceFeedCard(
                    item = item,
                    nowMillis = nowMillis,
                    closedPollResult = closedPollResults[item.caprice.id],
                    onRequestClosedPollResult = onRequestClosedPollResult,
                    resolvedImageUrl = capriceImages[item.caprice.id],
                    onRequestCapriceImage = onRequestCapriceImage,
                    onClick = { onSelectFeedItem(item) },
                    onNavigateToUserProfile = onNavigateToUserProfile,
                    onOpenNonFriendProfile = onOpenNonFriendProfile,
                    onImageClick = onImageClick,
                    onCommentsClick = { selectedCommentItem = item },
                    liveCommentsMode = liveCommentsMode,
                    latestComment = latestComments[item.caprice.id],
                    onRequestLatestComment = onRequestLatestComment,
                    onReportClick = if (onReportClick != null && item.caprice.userId != currentUserId) {
                        { onReportClick(item) }
                    } else null
                )
            }
        }

    }

    selectedCommentItem?.let { commentItem ->
        FeedCommentsPreviewSheet(
            item = commentItem,
            onDismiss = { selectedCommentItem = null },
            observeComments = observeComments,
            currentUserId = currentUserId,
            onAddComment = onAddComment?.let { addFn ->
                { text -> addFn(commentItem, text) }
            },
            onDeleteComment = onDeleteComment?.let { delFn ->
                { commentId -> delFn(commentItem.caprice.id, commentId) }
            }
        )
    }
}

@Composable
private fun FarCapricesSectionHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = CardBorder
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(CardBg)
                .border(1.dp, CardBorder, RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = stringResource(R.string.home_far_section_title),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = stringResource(R.string.home_far_section_badge),
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = CardBorder
        )
    }
}
