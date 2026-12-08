package com.example.caprichometro.infrastructure.ui.voting

import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.example.caprichometro.infrastructure.ui.home.localizedCapriceType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.example.caprichometro.domain.model.CapricePrice
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.caprichometro.R
import com.example.caprichometro.application.usecase.voting.CalculateVerdictUseCase
import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.domain.model.PollState
import com.example.caprichometro.infrastructure.util.ImageModelHelper
import com.example.caprichometro.infrastructure.ui.components.BlockAuthorAfterReportDialog
import com.example.caprichometro.infrastructure.ui.components.CapriceReportModal
import com.example.caprichometro.infrastructure.ui.components.FullScreenImageViewer
import com.example.caprichometro.infrastructure.ui.components.PollVotersButton
import com.example.caprichometro.infrastructure.ui.components.PollVotersSheet
import com.example.caprichometro.infrastructure.ui.components.AppIcons
import com.example.caprichometro.infrastructure.ui.components.UserAvatar
import com.example.caprichometro.infrastructure.ui.components.localizedUiMessage
import com.example.caprichometro.infrastructure.ui.home.CapriceCommentsModalSheet
import androidx.compose.material.icons.filled.Search
import kotlinx.coroutines.launch

private val DarkBackground = Color(0xFF0F0F0F)
private val LimeGreen = Color(0xFFD4FF00)
private val TextGray = Color(0xFFAAAAAA)

@Composable
fun ResultScreen(
    caprice: Caprice?,
    viewModel: ActivePollViewModel? = null,
    currentUserId: String = "",
    authorUsername: String? = null,
    authorPhotoUrl: String? = null,
    authorLocationCell: String? = null,
    onCapriceUpdated: ((Caprice) -> Unit)? = null,
    onGoHome: () -> Unit,
    onNavigateToAuthorProfile: ((String) -> Unit)? = null,
    onOpenPublicAuthorInfo: (() -> Unit)? = null,
    canOpenAuthorProfileOverride: Boolean = true,
    approximateDistanceMeters: Double? = null,
    currentUsername: String = "",
    onCapriceDeleted: (String) -> Unit = {},
    onCapriceReported: (String) -> Unit = {},
    onBlockAuthor: (suspend (String) -> Result<Unit>)? = null
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var isImageExpanded by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showReportModal by remember { mutableStateOf(false) }
    var isSubmittingReport by remember { mutableStateOf(false) }
    var reportError by remember { mutableStateOf<String?>(null) }
    var showBlockAuthorPrompt by remember { mutableStateOf(false) }
    var isBlockingAuthor by remember { mutableStateOf(false) }
    var showCommentsSheet by remember { mutableStateOf(false) }
    val rawVmState by viewModel?.state?.collectAsState() ?: remember { mutableStateOf(null) }
    val vmState = rawVmState?.takeIf { it.caprice?.id == caprice?.id }
    val displayedCaprice = vmState?.caprice ?: caprice
    val isPublicNearby = !displayedCaprice?.nearbyCell.isNullOrBlank()

    val imageModel = com.example.caprichometro.infrastructure.util.rememberImageModel(
        displayedCaprice?.imageUrl.orEmpty()
    )
    val resolvedUsername = authorUsername?.trim()?.removePrefix("@")
        ?.takeIf { it.isNotBlank() }
        ?: vmState?.authorUsername?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }
    val authorInitial = resolvedUsername?.firstOrNull()?.uppercaseChar()?.toString()
        ?: displayedCaprice?.userId?.firstOrNull()?.uppercaseChar()?.toString()
        ?: "A"

    LaunchedEffect(caprice?.id, caprice?.finalDecision, currentUserId, approximateDistanceMeters, authorLocationCell) {
        val effectiveUserId = currentUserId.ifBlank { caprice?.userId.orEmpty() }
        if (caprice != null && viewModel != null) {
            viewModel.clearError()
            viewModel.initialize(caprice, effectiveUserId, resolvedUsername, approximateDistanceMeters, authorLocationCell)
            viewModel.refreshFinalDecision()
        }
    }

    val verdict = remember(vmState?.votes, vmState?.pollState, displayedCaprice) {
        if (displayedCaprice != null) {
            val expiredVerdict = (vmState?.pollState as? PollState.Expired)?.verdictResult
            expiredVerdict ?: CalculateVerdictUseCase().execute(displayedCaprice, vmState?.votes.orEmpty())
        } else null
    }
    var showVotersSheet by remember { mutableStateOf(false) }
    val pollVotes = vmState?.votes.orEmpty()
    LaunchedEffect(pollVotes, displayedCaprice?.id) {
        if (pollVotes.isNotEmpty() && viewModel != null) {
            viewModel.resolveVoterProfilesIfNeeded(pollVotes)
        }
    }
    val avatarUsername = resolvedUsername
        ?: displayedCaprice?.userId?.takeIf { it.isNotBlank() }
        ?: authorInitial
    val authorTapAction = resolveAuthorTapAction(
        authorUserId = displayedCaprice?.userId ?: caprice?.userId,
        fallbackUserId = currentUserId,
        canOpenAuthorProfile = canOpenAuthorProfileOverride,
        onNavigateToAuthorProfile = onNavigateToAuthorProfile,
        onOpenPublicAuthorInfo = onOpenPublicAuthorInfo
    )

    Scaffold(
        containerColor = DarkBackground,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onGoHome) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = Color.White
                    )
                }
                Text(
                    text = stringResource(R.string.result_screen_title),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                    textAlign = TextAlign.Center
                )
                if (viewModel != null && displayedCaprice != null) {
                    IconButton(onClick = { showCommentsSheet = true }) {
                        Icon(
                            imageVector = AppIcons.CommentBubble,
                            contentDescription = stringResource(R.string.comments_button_label),
                            tint = Color.White
                        )
                    }
                }
                if (viewModel != null && displayedCaprice != null) {
                    val isAuthor = currentUserId.isNotBlank() && displayedCaprice.userId == currentUserId
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(
                                imageVector = AppIcons.MoreHorizontal,
                                contentDescription = stringResource(
                                    if (isAuthor) R.string.poll_delete_button else R.string.caprice_report_action
                                ),
                                tint = Color.White
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            containerColor = Color(0xFF1A1A1D)
                        ) {
                            if (isAuthor) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.poll_delete_button), color = Color(0xFFFF6B6B)) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showDeleteConfirm = true
                                    }
                                )
                            } else {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.caprice_report_action), color = Color(0xFFFF6B6B)) },
                                    onClick = {
                                        showOverflowMenu = false
                                        reportError = null
                                        showReportModal = true
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            val isAuthor = displayedCaprice?.userId == currentUserId && currentUserId.isNotBlank()
            val finalDecisionSummary = displayedCaprice?.finalDecision?.let { decision ->
                val chosenAnswer = if (decision == 1) displayedCaprice.answer1 else displayedCaprice.answer2
                val prefix = stringResource(
                    if (isAuthor) R.string.result_decision_your_final
                    else R.string.result_decision_author_final
                )
                prefix + ": «" + chosenAnswer + "»"
            }
            val hasImage = !displayedCaprice?.imageUrl.isNullOrBlank()
            val authorDisplayName = resolvedUsername?.let { "@" + it }
                ?: if (isAuthor) stringResource(R.string.poll_detail_own_title) else avatarUsername
            val openProfileAction = resolvedUsername?.let {
                stringResource(R.string.feed_open_author_profile_action, it)
            }

            PollAuthorHeader(
                displayName = authorDisplayName,
                avatarUsername = avatarUsername,
                photoUrl = authorPhotoUrl,
                locationDistanceMeters = vmState?.approximateDistanceMeters ?: approximateDistanceMeters,
                locationPlaceName = vmState?.approximatePlaceName,
                isResolvingPlaceName = vmState?.isResolvingPlaceName == true,
                hasDistanceCell = !displayedCaprice?.effectiveDistanceCell(authorLocationCell).isNullOrBlank(),
                openProfileLabel = openProfileAction,
                onOpenProfile = authorTapAction
            )

            if (displayedCaprice?.question?.isNotBlank() == true) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = displayedCaprice.question,
                    color = Color.White,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Start,
                    lineHeight = 36.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .background(Color(0xFF1C1C1E), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = localizedCapriceType(
                            context,
                            displayedCaprice?.type ?: stringResource(R.string.poll_fallback_type)
                        ),
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                displayedCaprice?.price?.let { capricePrice ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(LimeGreen.copy(alpha = 0.14f))
                            .border(1.dp, LimeGreen.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = CapricePrice.formatEuros(capricePrice),
                            color = LimeGreen,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (hasImage) {
                val enlargePhotoCd = stringResource(R.string.poll_enlarge_photo_cd)
                Spacer(modifier = Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF1C1C1E))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = enlargePhotoCd
                        ) { isImageExpanded = true }
                ) {
                    AsyncImage(
                        model = imageModel,
                        contentDescription = enlargePhotoCd,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    if (finalDecisionSummary != null) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .fillMaxWidth()
                                .padding(12.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color.Black.copy(alpha = 0.76f))
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(LimeGreen)
                                    .padding(3.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = finalDecisionSummary,
                                color = LimeGreen,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                            .padding(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            } else if (finalDecisionSummary != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF1A1A1D))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = LimeGreen,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = finalDecisionSummary,
                        color = LimeGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .background(Color(0xFF1A1A1A), RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text(
                    text = stringResource(R.string.result_badge_closed),
                    color = LimeGreen,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            val opt1Pct = verdict?.option1Percentage?.toInt() ?: 0
            val opt2Pct = verdict?.option2Percentage?.toInt() ?: 0
            val winner = verdict?.winningOption

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ResultBar(
                    answerText = displayedCaprice?.answer1 ?: stringResource(R.string.result_option_a_fallback),
                    percentage = opt1Pct,
                    isWinner = winner == 1,
                    modifier = Modifier.weight(1f)
                )
                ResultBar(
                    answerText = displayedCaprice?.answer2 ?: stringResource(R.string.result_option_b_fallback),
                    percentage = opt2Pct,
                    isWinner = winner == 2,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            val totalVotes = verdict?.totalVotes ?: 0
            if (pollVotes.isNotEmpty() && displayedCaprice != null) {
                Spacer(modifier = Modifier.height(14.dp))
                PollVotersButton(
                    votes = pollVotes,
                    voterProfiles = vmState?.voterProfiles.orEmpty(),
                    onClick = { showVotersSheet = true },
                    modifier = Modifier.fillMaxWidth(),
                    resultStyle = true
                )
            }

            if (showVotersSheet && displayedCaprice != null) {
                PollVotersSheet(
                    caprice = displayedCaprice,
                    votes = pollVotes,
                    voterProfiles = vmState?.voterProfiles.orEmpty(),
                    onDismiss = { showVotersSheet = false }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (displayedCaprice != null && isAuthor) {
                FinalDecisionCard(
                    caprice = displayedCaprice,
                    isAuthor = true,
                    totalVotes = totalVotes,
                    finalDecision = displayedCaprice.finalDecision,
                    isSaving = vmState?.isSavingFinalDecision == true,
                    errorMessage = vmState?.errorMessage?.let { localizedUiMessage(it) },
                    onClearError = { viewModel?.clearError() },
                    onSelectDecision = { option ->
                        viewModel?.confirmFinalDecision(option) { updated ->
                            onCapriceUpdated?.invoke(updated)
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    if (isImageExpanded && !displayedCaprice?.imageUrl.isNullOrBlank()) {
        FullScreenImageViewer(
            imageUrl = displayedCaprice.imageUrl,
            contentDescription = displayedCaprice.question,
            onDismiss = { isImageExpanded = false }
        )
    }

    if (showCommentsSheet && viewModel != null && displayedCaprice != null) {
        CapriceCommentsModalSheet(
            capriceId = displayedCaprice.id,
            capriceQuestion = displayedCaprice.question,
            observeComments = viewModel::observeComments,
            currentUserId = currentUserId,
            onAddComment = { text ->
                viewModel.addComment(
                    capriceId = displayedCaprice.id,
                    capriceOwnerUserId = displayedCaprice.userId,
                    username = currentUsername.ifBlank { "usuario" },
                    text = text
                )
            },
            onDeleteComment = { commentId ->
                viewModel.deleteComment(displayedCaprice.id, commentId)
            },
            onDismiss = { showCommentsSheet = false }
        )
    }

    if (showDeleteConfirm && viewModel != null && displayedCaprice != null) {
        val isMutating = vmState?.isMutatingCaprice == true
        AlertDialog(
            onDismissRequest = { if (!isMutating) showDeleteConfirm = false },
            containerColor = Color(0xFF1A1A1D),
            title = {
                Text(
                    text = stringResource(R.string.poll_delete_dialog_title),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.poll_delete_dialog_body),
                    color = TextGray,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val res = viewModel.deleteCurrentCaprice()
                            if (res.isSuccess) {
                                showDeleteConfirm = false
                                android.widget.Toast.makeText(
                                    context,
                                    resources.getString(R.string.poll_deleted_toast),
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                onCapriceDeleted(displayedCaprice.id)
                                onGoHome()
                            } else {
                                showDeleteConfirm = false
                            }
                        }
                    },
                    enabled = !isMutating,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFF5252),
                        contentColor = Color.White
                    )
                ) {
                    Text(stringResource(R.string.poll_delete_button), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    enabled = !isMutating
                ) {
                    Text(stringResource(R.string.action_cancel), color = TextGray)
                }
            }
        )
    }

    if (showReportModal && viewModel != null && displayedCaprice != null) {
        CapriceReportModal(
            isSubmitting = isSubmittingReport,
            errorMessage = reportError,
            onDismiss = {
                showReportModal = false
                reportError = null
            },
            onSubmit = { reason, details ->
                isSubmittingReport = true
                reportError = null
                scope.launch {
                    val res = viewModel.reportCurrentCaprice(reason, details)
                    isSubmittingReport = false
                    if (res.isSuccess) {
                        showReportModal = false
                        android.widget.Toast.makeText(
                            context,
                            resources.getString(R.string.caprice_report_success_toast),
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                        onCapriceReported(displayedCaprice.id)
                        if (onBlockAuthor != null && displayedCaprice.userId.isNotBlank()) {
                            showBlockAuthorPrompt = true
                        } else {
                            onGoHome()
                        }
                    } else {
                        reportError = res.exceptionOrNull()?.message
                    }
                }
            }
        )
    }

    if (showBlockAuthorPrompt && displayedCaprice != null) {
        BlockAuthorAfterReportDialog(
            authorUsername = resolvedUsername ?: authorInitial,
            isBlocking = isBlockingAuthor,
            onDismiss = {
                showBlockAuthorPrompt = false
                onGoHome()
            },
            onConfirmBlock = {
                val blockFn = onBlockAuthor ?: return@BlockAuthorAfterReportDialog
                isBlockingAuthor = true
                scope.launch {
                    blockFn(displayedCaprice.userId)
                    isBlockingAuthor = false
                    showBlockAuthorPrompt = false
                    onGoHome()
                }
            }
        )
    }
}
