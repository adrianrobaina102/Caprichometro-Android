package com.example.caprichometro.infrastructure.ui.voting

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.example.caprichometro.domain.model.CapricePrice
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.caprichometro.R
import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.infrastructure.ui.home.formatLocalizedDistanceMeters
import com.example.caprichometro.domain.model.PollState
import com.example.caprichometro.domain.model.PollTiming
import com.example.caprichometro.infrastructure.notification.PollNotificationHelper
import com.example.caprichometro.infrastructure.notification.PollNotificationScheduler
import com.example.caprichometro.infrastructure.util.ImageModelHelper
import com.example.caprichometro.infrastructure.ui.components.BlockAuthorAfterReportDialog
import com.example.caprichometro.infrastructure.ui.components.CapriceReportModal
import com.example.caprichometro.infrastructure.ui.components.EditCapriceSheet
import com.example.caprichometro.infrastructure.ui.components.FullScreenImageViewer
import com.example.caprichometro.infrastructure.ui.components.PollVotersButton
import com.example.caprichometro.infrastructure.ui.components.PollVotersSheet
import com.example.caprichometro.infrastructure.ui.components.UserAvatar
import com.example.caprichometro.infrastructure.ui.components.localizedUiMessage
import com.example.caprichometro.infrastructure.ui.home.CapriceCommentsModalSheet
import androidx.compose.material.icons.filled.Search
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DarkBackground = Color(0xFF0F0F0F)
private val LimeGreen = Color(0xFFD4FF00)
private val TextGray = Color(0xFFAAAAAA)
private val OptionCardBg = Color(0xFF1A1A1D)
private val OptionCardBorder = Color(0xFF2C2C30)


@Composable
fun ActivePollScreen(
    caprice: Caprice?,
    authorUsername: String? = null,
    authorPhotoUrl: String? = null,
    viewModel: ActivePollViewModel? = null,
    currentUserId: String = "",
    onNavigateBack: () -> Unit = {},
    onTimerFinished: () -> Unit = {},
    onNavigateToAuthorProfile: ((String) -> Unit)? = null,
    canOpenAuthorProfileOverride: Boolean = true,
    approximateDistanceMeters: Double? = null,
    authorLocationCell: String? = null,
    onOpenPublicAuthorInfo: (() -> Unit)? = null,
    currentUsername: String = "",
    onCapriceDeleted: (String) -> Unit = {},
    onCapriceUpdated: (Caprice) -> Unit = {},
    onCapriceReported: (String) -> Unit = {},
    onBlockAuthor: (suspend (String) -> Result<Unit>)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isFriendPoll = when {
        caprice != null && currentUserId.isNotBlank() -> caprice.userId != currentUserId
        else -> !authorUsername.isNullOrBlank()
    }
    val questionText = caprice?.question ?: stringResource(R.string.poll_loading_question)

    var isImageExpanded by remember { mutableStateOf(false) }
    val imageModel = com.example.caprichometro.infrastructure.util.rememberImageModel(
        caprice?.imageUrl.orEmpty()
    )

    // Inicialización del ViewModel reactivo si está presente
    LaunchedEffect(caprice?.id, currentUserId, approximateDistanceMeters, authorLocationCell) {
        if (caprice != null && currentUserId.isNotBlank() && viewModel != null) {
            viewModel.initialize(caprice, currentUserId, authorUsername, approximateDistanceMeters, authorLocationCell)
        }
    }

    val rawVmState by viewModel?.state?.collectAsState() ?: remember { mutableStateOf(null) }
    val vmState = rawVmState?.takeIf { it.caprice?.id == caprice?.id }
    val activeCaprice = vmState?.caprice ?: caprice

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showEditSheet by remember { mutableStateOf(false) }
    var showReportModal by remember { mutableStateOf(false) }
    var isSubmittingReport by remember { mutableStateOf(false) }
    var reportError by remember { mutableStateOf<String?>(null) }
    var showBlockAuthorPrompt by remember { mutableStateOf(false) }
    var isBlockingAuthor by remember { mutableStateOf(false) }
    var showCommentsSheet by remember { mutableStateOf(false) }

    // Fallback de tiempo local si no hay ViewModel conectado
    var localTimeDisplay by remember { mutableStateOf("--:--") }
    var localIsExpired by remember { mutableStateOf(false) }

    LaunchedEffect(caprice, isFriendPoll) {
        if (caprice != null && viewModel == null) {
            while (true) {
                val remainingTime = PollTiming.calculateTriggerTime(caprice.timestamp) - System.currentTimeMillis()

                if (remainingTime <= 0) {
                    localTimeDisplay = "00:00"
                    localIsExpired = true
                    if (!isFriendPoll) {
                        PollNotificationHelper.showPollClosedNotification(
                            context = context,
                            capriceQuestion = caprice.question,
                            capriceId = caprice.id,
                            recipientUserId = currentUserId
                        )
                        onTimerFinished()
                    }
                    break
                }

                localIsExpired = false
                val minutes = (remainingTime / 1000) / 60
                val seconds = (remainingTime / 1000) % 60
                localTimeDisplay = String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
                delay(1000L)
            }
        }
    }

    // Solo programa la notificación local en segundo plano cuando la duda es propia y aún sigue activa
    LaunchedEffect(caprice?.timestamp, caprice?.question, isFriendPoll, currentUserId) {
        if (caprice != null && !isFriendPoll && !PollTiming.isPollExpired(caprice.timestamp)) {
            PollNotificationScheduler.schedulePollExpiration(context, caprice, currentUserId)
        }
    }

    // Resolución del estado según el Patrón Estado
    val currentPollState = vmState?.pollState
    val isPollExpired = when {
        currentPollState is PollState.Expired -> true
        viewModel == null -> localIsExpired
        else -> false
    }
    val userOption = (currentPollState as? PollState.Voted)?.selectedOption
    var isRectifyingVote by remember(caprice?.id, userOption) { mutableStateOf(false) }
    var wasOpenBeforeExpire by remember(caprice?.id) { mutableStateOf(false) }
    var wasUnvotedBeforeExpire by remember(caprice?.id) { mutableStateOf(false) }
    LaunchedEffect(currentPollState) {
        if (currentPollState is PollState.Active ||
            currentPollState is PollState.Voted ||
            currentPollState is PollState.Author
        ) {
            wasOpenBeforeExpire = true
            wasUnvotedBeforeExpire = currentPollState is PollState.Active
        }
    }

    val resources = androidx.compose.ui.platform.LocalResources.current
    LaunchedEffect(vmState?.closureNotice, vmState?.caprice?.id) {
        val notice = vmState?.closureNotice ?: return@LaunchedEffect
        Toast.makeText(
            context,
            com.example.caprichometro.infrastructure.ui.components.UiErrorTranslator.translate(notice, resources),
            Toast.LENGTH_LONG
        ).show()
        viewModel?.consumeClosureNotice()
    }

    // Auto-transición suave al expirar el temporizador + aviso si cerró justo al votar o rectificar
    LaunchedEffect(isPollExpired) {
        if (isPollExpired) {
            if (wasOpenBeforeExpire) {
                when {
                    isRectifyingVote -> {
                        isRectifyingVote = false
                        Toast.makeText(
                            context,
                            resources.getString(R.string.err_vote_closed_while_rectifying),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    wasUnvotedBeforeExpire -> {
                        Toast.makeText(
                            context,
                            resources.getString(R.string.poll_closed_notice_toast),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            delay(1200L)
            onTimerFinished()
        }
    }

    val timeDisplay = when (currentPollState) {
        is PollState.Active -> {
            val mins = (currentPollState.remainingMillis / 1000) / 60
            val secs = (currentPollState.remainingMillis / 1000) % 60
            String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
        }
        is PollState.Voted -> {
            val mins = (currentPollState.remainingMillis / 1000) / 60
            val secs = (currentPollState.remainingMillis / 1000) % 60
            String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
        }
        is PollState.Author -> {
            val mins = (currentPollState.remainingMillis / 1000) / 60
            val secs = (currentPollState.remainingMillis / 1000) % 60
            String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
        }
        is PollState.Expired -> "00:00"
        null -> localTimeDisplay
    }

    val cleanAuthor = authorUsername?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }
    var showVotersSheet by remember { mutableStateOf(false) }
    val showVotersPreview = (currentPollState is PollState.Voted ||
        currentPollState is PollState.Author ||
        isPollExpired) && (vmState?.votes?.isNotEmpty() == true)

    LaunchedEffect(showVotersPreview, vmState?.votes, vmState?.caprice?.id) {
        if (showVotersPreview && viewModel != null) {
            viewModel.resolveVoterProfilesIfNeeded(vmState?.votes.orEmpty())
        }
    }
    val headerTitle = if (isFriendPoll && cleanAuthor != null) {
        stringResource(R.string.poll_friend_title, cleanAuthor)
    } else {
        stringResource(R.string.poll_own_title)
    }
    val avatarUsername = cleanAuthor
        ?: caprice?.userId?.takeIf { it.isNotBlank() }
        ?: "C"
    val authorTapAction = resolveAuthorTapAction(
        authorUserId = caprice?.userId,
        fallbackUserId = currentUserId.takeIf { !isFriendPoll },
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
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = Color.White
                    )
                }
                Text(
                    text = headerTitle,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                    textAlign = TextAlign.Center
                )
                val openAuthorLabel = cleanAuthor?.let { stringResource(R.string.feed_open_author_profile_action, it) }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .then(
                            if (authorTapAction != null) {
                                Modifier.clickable(
                                    role = Role.Button,
                                    onClickLabel = openAuthorLabel
                                ) { authorTapAction() }
                            } else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    UserAvatar(
                        photoUrl = authorPhotoUrl.orEmpty(),
                        username = avatarUsername,
                        size = 32.dp,
                        backgroundColor = LimeGreen,
                        fontSize = 14.sp,
                        decorative = true
                    )
                }
                if (viewModel != null && activeCaprice != null) {
                    val canEditCaprice = !isFriendPoll &&
                        !isPollExpired &&
                        (vmState?.votes?.isEmpty() == true)
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(
                                    if (isFriendPoll) R.string.caprice_report_action else R.string.poll_delete_button
                                ),
                                tint = Color.White
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            containerColor = OptionCardBg
                        ) {
                            if (!isFriendPoll) {
                                if (canEditCaprice) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.poll_edit_button), color = Color.White) },
                                        onClick = {
                                            showOverflowMenu = false
                                            viewModel.clearError()
                                            showEditSheet = true
                                        }
                                    )
                                }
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
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            val isPublicNearby = !caprice?.nearbyCell.isNullOrBlank()
            val rawType = caprice?.type.orEmpty()
            val localizedType = when {
                rawType.contains("compra", ignoreCase = true) -> stringResource(R.string.type_compra)
                rawType.contains("plan", ignoreCase = true) -> stringResource(R.string.type_plan)
                rawType.contains("ropa", ignoreCase = true) -> stringResource(R.string.category_ropa)
                rawType.isNotBlank() -> rawType
                else -> stringResource(R.string.poll_fallback_type)
            }
            val localizedTypeUpper = localizedType.uppercase(Locale.getDefault())
            val openAuthorPillLabel = cleanAuthor?.let { stringResource(R.string.feed_open_author_profile_action, it) }
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF1A1A1A), RoundedCornerShape(50))
                    .then(
                        if (authorTapAction != null) {
                            Modifier.clickable(
                                role = Role.Button,
                                onClickLabel = openAuthorPillLabel
                            ) { authorTapAction() }
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when {
                        isFriendPoll && cleanAuthor != null -> "@$cleanAuthor · $localizedTypeUpper"
                        isFriendPoll -> localizedTypeUpper
                        isPublicNearby -> stringResource(R.string.poll_audience_general_type, localizedTypeUpper)
                        else -> stringResource(R.string.poll_audience_friends_only)
                    },
                    color = TextGray,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            CapriceLocationPill(
                distanceMeters = vmState?.approximateDistanceMeters ?: approximateDistanceMeters,
                placeName = vmState?.approximatePlaceName,
                isResolvingPlaceName = vmState?.isResolvingPlaceName == true,
                hasDistanceCell = !caprice?.effectiveDistanceCell(authorLocationCell).isNullOrBlank()
            )

            caprice?.price?.let { capricePrice ->
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(LimeGreen.copy(alpha = 0.14f))
                        .border(1.dp, LimeGreen.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = CapricePrice.formatEuros(capricePrice),
                        color = LimeGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            val timerRemainingMillis = when (currentPollState) {
                is PollState.Active -> currentPollState.remainingMillis
                is PollState.Voted -> currentPollState.remainingMillis
                is PollState.Author -> currentPollState.remainingMillis
                else -> 0L
            }
            val countdownCd = if (isPollExpired) {
                stringResource(R.string.poll_countdown_expired_cd)
            } else {
                val mins = ((timerRemainingMillis / 1000L) / 60L).toInt()
                val secs = ((timerRemainingMillis / 1000L) % 60L).toInt()
                stringResource(R.string.poll_countdown_cd, mins, secs)
            }
            Text(
                text = timeDisplay,
                color = if (isPollExpired) TextGray else LimeGreen,
                fontSize = 80.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 80.sp,
                modifier = Modifier.semantics { contentDescription = countdownCd }
            )
            Text(
                text = when {
                    isPollExpired -> stringResource(R.string.poll_status_closed_final)
                    currentPollState is PollState.Voted -> stringResource(R.string.poll_status_vote_saved)
                    currentPollState is PollState.Author -> if (isPublicNearby) {
                        stringResource(R.string.poll_status_community_voting)
                    } else {
                        stringResource(R.string.poll_status_friends_voting)
                    }
                    isFriendPoll -> stringResource(R.string.poll_status_pick_option)
                    else -> if (isPublicNearby) {
                        stringResource(R.string.poll_subtitle_community_opine)
                    } else {
                        stringResource(R.string.poll_subtitle_friends_opine)
                    }
                },
                color = if (isPollExpired || currentPollState is PollState.Voted) LimeGreen else TextGray,
                fontSize = 14.sp,
                fontWeight = if (isPollExpired || currentPollState is PollState.Voted) FontWeight.SemiBold else FontWeight.Normal
            )

            // Hora explícita local de cierre acordada ("Cierra a las HH:mm" / "Cerró a las HH:mm")
            val closeTimeFormatted = remember(caprice?.timestamp) {
                if (caprice != null && caprice.timestamp > 0L) {
                    val closeTimestamp = PollTiming.calculateTriggerTime(caprice.timestamp)
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(closeTimestamp))
                } else null
            }
            if (closeTimeFormatted != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        if (isPollExpired) R.string.poll_closed_at else R.string.poll_closes_at,
                        closeTimeFormatted
                    ),
                    color = TextGray.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Banner explicativo y visual del veredicto si la votación ya cerró
            if (isPollExpired) {
                val verdict = (currentPollState as? PollState.Expired)?.verdictResult
                val headline = verdict?.headline ?: stringResource(R.string.poll_expired_headline_fallback)
                val subtitle = verdict?.subtitle ?: stringResource(R.string.poll_expired_subtitle_fallback)

                Spacer(modifier = Modifier.height(18.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E2815)),
                    border = BorderStroke(1.dp, LimeGreen.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = headline,
                            color = LimeGreen,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = subtitle,
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        if (!isFriendPoll) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onTimerFinished,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LimeGreen,
                                    contentColor = Color.Black
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(stringResource(R.string.poll_view_verdict_cta), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (!caprice?.imageUrl.isNullOrBlank()) {
                val enlargePhotoCd = stringResource(R.string.poll_enlarge_photo_cd)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(16.dp))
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
                    Box(
                        modifier = Modifier
                            .padding(12.dp)
                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = localizedType,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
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
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = questionText,
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )

            if (caprice != null && (caprice.answer1.isNotBlank() || caprice.answer2.isNotBlank())) {
                Spacer(modifier = Modifier.height(20.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val canVote = (currentPollState is PollState.Active ||
                        (currentPollState is PollState.Voted && isRectifyingVote)) &&
                        !isPollExpired && !(vmState?.isCastingVote ?: false)
                    val showPercentages = currentPollState is PollState.Voted ||
                            currentPollState is PollState.Author ||
                            isPollExpired

                    val opt1Pct = when (currentPollState) {
                        is PollState.Voted -> currentPollState.option1Percentage
                        is PollState.Author -> currentPollState.option1Percentage
                        is PollState.Expired -> currentPollState.verdictResult.option1Percentage
                        else -> 0f
                    }
                    val opt2Pct = when (currentPollState) {
                        is PollState.Voted -> currentPollState.option2Percentage
                        is PollState.Author -> currentPollState.option2Percentage
                        is PollState.Expired -> currentPollState.verdictResult.option2Percentage
                        else -> 0f
                    }
                    val winningOption = (currentPollState as? PollState.Expired)?.verdictResult?.winningOption

                    PollOptionCard(
                        label = "A",
                        text = caprice.answer1,
                        percentage = opt1Pct,
                        showPercentage = showPercentages,
                        isSelectedByUser = userOption == 1,
                        isWinner = isPollExpired && winningOption == 1,
                        clickable = canVote,
                        onClick = {
                            val changing = currentPollState is PollState.Voted && isRectifyingVote
                            isRectifyingVote = false
                            viewModel?.castVote(1, allowChange = changing)
                        }
                    )

                    PollOptionCard(
                        label = "B",
                        text = caprice.answer2,
                        percentage = opt2Pct,
                        showPercentage = showPercentages,
                        isSelectedByUser = userOption == 2,
                        isWinner = isPollExpired && winningOption == 2,
                        clickable = canVote,
                        onClick = {
                            val changing = currentPollState is PollState.Voted && isRectifyingVote
                            isRectifyingVote = false
                            viewModel?.castVote(2, allowChange = changing)
                        }
                    )

                    if (currentPollState is PollState.Voted && !isPollExpired) {
                        Spacer(modifier = Modifier.height(4.dp))
                        if (!isRectifyingVote) {
                            OutlinedButton(
                                onClick = {
                                    viewModel?.clearError()
                                    isRectifyingVote = true
                                },
                                enabled = !(vmState?.isCastingVote ?: false),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, LimeGreen.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = LimeGreen),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.poll_vote_rectify_button),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF1A1A1D))
                                    .border(1.dp, Color(0xFFFFD54F).copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                    .padding(14.dp)
                                    .semantics { liveRegion = LiveRegionMode.Polite }
                            ) {
                                Text(
                                    text = stringResource(R.string.poll_vote_rectify_title),
                                    color = Color(0xFFFFD54F),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.poll_vote_rectify_subtitle),
                                    color = TextGray,
                                    fontSize = 13.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                TextButton(
                                    onClick = {
                                        viewModel?.clearError()
                                        isRectifyingVote = false
                                    },
                                    colors = ButtonDefaults.textButtonColors(contentColor = TextGray),
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text(stringResource(R.string.action_cancel), fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }

            vmState?.errorMessage?.let { voteError ->
                Spacer(modifier = Modifier.height(14.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2B181A)),
                    border = BorderStroke(1.dp, Color(0xFFFF6B6B).copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Assertive }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = localizedUiMessage(voteError),
                            color = Color(0xFFFFB4B4),
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (vmState?.pendingVoteRetry != null) {
                            TextButton(
                                onClick = { viewModel?.retryPendingVoteIfAny() },
                                enabled = vmState?.isCastingVote != true,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    stringResource(R.string.action_retry),
                                    color = LimeGreen,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        TextButton(
                            onClick = { viewModel?.clearError() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(stringResource(R.string.action_close), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Contador real de votos en Firestore
            val totalVotesCount = when (currentPollState) {
                is PollState.Voted -> currentPollState.totalVotes
                is PollState.Author -> currentPollState.totalVotes
                is PollState.Expired -> currentPollState.verdictResult.totalVotes
                else -> vmState?.votes?.size ?: 0
            }

            Text(
                text = when {
                    totalVotesCount == 0 -> stringResource(
                        if (isPublicNearby) R.string.poll_votes_empty_public else R.string.poll_votes_empty_friends
                    )
                    isPublicNearby -> pluralStringResource(R.plurals.result_votes_public, totalVotesCount, totalVotesCount)
                    else -> pluralStringResource(R.plurals.result_votes_friends, totalVotesCount, totalVotesCount)
                },
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = when {
                    isPollExpired -> stringResource(R.string.poll_votes_hint_closed)
                    currentPollState is PollState.Active -> stringResource(
                        if (isPublicNearby) R.string.poll_votes_hint_active_public else R.string.poll_votes_hint_active_friends
                    )
                    else -> stringResource(R.string.poll_votes_hint_live)
                },
                color = TextGray,
                fontSize = 12.sp
            )

            if (showVotersPreview && caprice != null) {
                Spacer(modifier = Modifier.height(14.dp))
                PollVotersButton(
                    votes = vmState?.votes.orEmpty(),
                    voterProfiles = vmState?.voterProfiles.orEmpty(),
                    onClick = { showVotersSheet = true }
                )
            }

            if (showVotersSheet && caprice != null) {
                PollVotersSheet(
                    caprice = caprice,
                    votes = vmState?.votes.orEmpty(),
                    voterProfiles = vmState?.voterProfiles.orEmpty(),
                    onDismiss = { showVotersSheet = false }
                )
            }

            if (viewModel != null && activeCaprice != null) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { showCommentsSheet = true },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, OptionCardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.comments_button_label),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (isImageExpanded && !caprice?.imageUrl.isNullOrBlank()) {
        FullScreenImageViewer(
            imageUrl = caprice!!.imageUrl,
            contentDescription = questionText,
            onDismiss = { isImageExpanded = false }
        )
    }

    if (showCommentsSheet && viewModel != null && activeCaprice != null) {
        CapriceCommentsModalSheet(
            capriceId = activeCaprice.id,
            capriceQuestion = activeCaprice.question,
            observeComments = viewModel::observeComments,
            currentUserId = currentUserId,
            onAddComment = { text ->
                viewModel.addComment(
                    capriceId = activeCaprice.id,
                    capriceOwnerUserId = activeCaprice.userId,
                    username = currentUsername.ifBlank { "usuario" },
                    text = text
                )
            },
            onDeleteComment = { commentId ->
                viewModel.deleteComment(activeCaprice.id, commentId)
            },
            onDismiss = { showCommentsSheet = false }
        )
    }

    if (showDeleteConfirm && viewModel != null && activeCaprice != null) {
        val isMutating = vmState?.isMutatingCaprice == true
        AlertDialog(
            onDismissRequest = { if (!isMutating) showDeleteConfirm = false },
            containerColor = OptionCardBg,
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
                                PollNotificationScheduler.cancelPollExpiration(context, activeCaprice)
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.poll_deleted_toast),
                                    Toast.LENGTH_SHORT
                                ).show()
                                onCapriceDeleted(activeCaprice.id)
                                onNavigateBack()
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

    if (showEditSheet && viewModel != null && activeCaprice != null) {
        EditCapriceSheet(
            caprice = activeCaprice,
            isSaving = vmState?.isMutatingCaprice == true,
            errorMessage = vmState?.errorMessage,
            onDismiss = { showEditSheet = false },
            onSave = { newType, newQuestion, newAnswer1, newAnswer2, newPrice ->
                scope.launch {
                    val res = viewModel.updateCurrentCaprice(
                        newType = newType,
                        newQuestion = newQuestion,
                        newAnswer1 = newAnswer1,
                        newAnswer2 = newAnswer2,
                        newPrice = newPrice
                    )
                    res.onSuccess { updated ->
                        showEditSheet = false
                        PollNotificationScheduler.schedulePollExpiration(context, updated, currentUserId)
                        Toast.makeText(
                            context,
                            resources.getString(R.string.poll_edited_toast),
                            Toast.LENGTH_SHORT
                        ).show()
                        onCapriceUpdated(updated)
                    }
                }
            }
        )
    }

    if (showReportModal && viewModel != null && activeCaprice != null) {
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
                        Toast.makeText(
                            context,
                            resources.getString(R.string.caprice_report_success_toast),
                            Toast.LENGTH_SHORT
                        ).show()
                        onCapriceReported(activeCaprice.id)
                        if (onBlockAuthor != null && activeCaprice.userId.isNotBlank()) {
                            showBlockAuthorPrompt = true
                        } else {
                            onNavigateBack()
                        }
                    } else {
                        reportError = res.exceptionOrNull()?.message
                    }
                }
            }
        )
    }

    if (showBlockAuthorPrompt && activeCaprice != null) {
        BlockAuthorAfterReportDialog(
            authorUsername = cleanAuthor ?: avatarUsername,
            isBlocking = isBlockingAuthor,
            onDismiss = {
                showBlockAuthorPrompt = false
                onNavigateBack()
            },
            onConfirmBlock = {
                val blockFn = onBlockAuthor ?: return@BlockAuthorAfterReportDialog
                isBlockingAuthor = true
                scope.launch {
                    blockFn(activeCaprice.userId)
                    isBlockingAuthor = false
                    showBlockAuthorPrompt = false
                    onNavigateBack()
                }
            }
        )
    }
}
